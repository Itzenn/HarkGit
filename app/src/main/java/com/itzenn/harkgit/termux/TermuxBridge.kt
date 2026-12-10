package com.itzenn.harkgit.termux

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

data class CommandResult(
    val stdout: String,
    val stderr: String,
    val exitCode: Int,
    /** Error interno de Termux (por ejemplo, allow-external-apps desactivado). */
    val internalError: String? = null,
    /** true si la salida ya llegó en vivo por LiveLog. */
    val streamed: Boolean = false,
) {
    val ok get() = internalError == null && exitCode == 0
}

/**
 * Puente con Termux usando su RunCommandService.
 * Requiere en Termux: `allow-external-apps=true` en ~/.termux/termux.properties
 * y que HarkGit tenga el permiso com.termux.permission.RUN_COMMAND.
 */
object TermuxBridge {
    const val PACKAGE = "com.termux"
    const val PERMISSION = "com.termux.permission.RUN_COMMAND"
    const val HOME = "/data/data/com.termux/files/home"
    const val BASH = "/data/data/com.termux/files/usr/bin/bash"

    private const val SERVICE = "com.termux.app.RunCommandService"
    private const val ACTION = "com.termux.RUN_COMMAND"
    private const val EXTRA_PATH = "com.termux.RUN_COMMAND_PATH"
    private const val EXTRA_ARGS = "com.termux.RUN_COMMAND_ARGUMENTS"
    private const val EXTRA_WORKDIR = "com.termux.RUN_COMMAND_WORKDIR"
    private const val EXTRA_BACKGROUND = "com.termux.RUN_COMMAND_BACKGROUND"
    private const val EXTRA_SESSION_ACTION = "com.termux.RUN_COMMAND_SESSION_ACTION"
    private const val EXTRA_LABEL = "com.termux.RUN_COMMAND_COMMAND_LABEL"
    private const val EXTRA_PENDING = "com.termux.RUN_COMMAND_PENDING_INTENT"

    internal const val EXTRA_CALL_ID = "harkgit.call_id"

    private val counter = AtomicInteger(1)
    internal val pending = ConcurrentHashMap<Int, CompletableDeferred<CommandResult>>()

    fun isInstalled(ctx: Context): Boolean = runCatching {
        ctx.packageManager.getPackageInfo(PACKAGE, 0); true
    }.getOrDefault(false)

    fun hasPermission(ctx: Context): Boolean =
        ContextCompat.checkSelfPermission(ctx, PERMISSION) == PackageManager.PERMISSION_GRANTED

    /** Ejecuta [script] con bash dentro de Termux, en segundo plano, y espera el resultado. */
    suspend fun run(
        ctx: Context,
        script: String,
        workdir: String = HOME,
        label: String = "HarkGit",
        timeoutMs: Long = 10 * 60_000L,
        live: ((String) -> Unit)? = null,
    ): CommandResult {
        if (!isInstalled(ctx)) return CommandResult("", "", -1, "Termux no está instalado")
        if (!hasPermission(ctx)) return CommandResult("", "", -1, "Falta el permiso RUN_COMMAND de Termux")

        val id = counter.getAndIncrement()
        val channel = "c$id"
        val fullScript = if (live != null) {
            LiveLog.open(channel) { l -> if (l != "HG_LIVE") live(l) }
            LiveLog.prelude(channel) + "\n" + script
        } else script
        val deferred = CompletableDeferred<CommandResult>()
        pending[id] = deferred

        val resultIntent = Intent(ctx, TermuxResultReceiver::class.java).putExtra(EXTRA_CALL_ID, id)
        val flags = PendingIntent.FLAG_ONE_SHOT or
            (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
        val pi = PendingIntent.getBroadcast(ctx, id, resultIntent, flags)

        val intent = Intent(ACTION).apply {
            setClassName(PACKAGE, SERVICE)
            putExtra(EXTRA_PATH, BASH)
            putExtra(EXTRA_ARGS, arrayOf("-lc", fullScript))
            putExtra(EXTRA_WORKDIR, workdir)
            putExtra(EXTRA_BACKGROUND, true)
            putExtra(EXTRA_SESSION_ACTION, "0")
            putExtra(EXTRA_LABEL, label)
            putExtra(EXTRA_PENDING, pi)
        }
        try {
            if (Build.VERSION.SDK_INT >= 26) ctx.startForegroundService(intent) else ctx.startService(intent)
        } catch (t: Throwable) {
            pending.remove(id); LiveLog.close(channel)
            return CommandResult("", "", -1, "No se pudo contactar a Termux: ${t.message}")
        }
        val res = withTimeoutOrNull(timeoutMs) { deferred.await() }
        pending.remove(id)
        // Margen para que lleguen las últimas líneas del socket.
        var got = 0
        if (live != null) { kotlinx.coroutines.delay(500); got = LiveLog.received(channel); LiveLog.close(channel) }
        val r = res ?: return CommandResult("", "", -1, "Termux no respondió (¿allow-external-apps=true?)")
        // Solo se da por transmitido si de verdad llegaron líneas por el socket.
        val streamed = r.stdout.contains("HG_LIVE") && got > 1
        return r.copy(stdout = r.stdout.replace("HG_LIVE\n", "").replace("HG_LIVE", ""), streamed = streamed)
    }

    /** Abre Termux en primer plano para que el usuario vea o instale cosas. */
    fun openTermux(ctx: Context) {
        ctx.packageManager.getLaunchIntentForPackage(PACKAGE)?.let {
            it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            ctx.startActivity(it)
        }
    }

    /** Única línea que el usuario pega en Termux: habilita que HarkGit le envíe comandos. */
    const val ENABLE_SNIPPET =
        "mkdir -p ~/.termux && (grep -q '^allow-external-apps=true' ~/.termux/termux.properties 2>/dev/null " +
            "|| echo 'allow-external-apps=true' >> ~/.termux/termux.properties) && termux-reload-settings && echo 'HarkGit conectado ✔'"

    /** Preparación completa que HarkGit ejecuta por sí mismo, con salida en vivo. */
    val SETUP_SCRIPT = """
        export DEBIAN_FRONTEND=noninteractive
        APT_OPTS='-o Dpkg::Options::=--force-confnew -o Dpkg::Options::=--force-confdef'
        echo "⬆ Actualizando repositorios y paquetes (pkg upgrade)…"
        yes | pkg update -y ${'$'}APT_OPTS 2>&1
        yes | pkg upgrade -y ${'$'}APT_OPTS 2>&1
        echo "📦 Instalando git, python y cloudflared…"
        yes | pkg install -y ${'$'}APT_OPTS git python cloudflared 2>&1
        if ! node -v >/dev/null 2>&1; then
          echo "📦 Instalando Node.js LTS…"
          yes | pkg install -y ${'$'}APT_OPTS nodejs-lts 2>&1 || yes | pkg reinstall -y ${'$'}APT_OPTS nodejs-lts 2>&1
        fi
        echo "● Verificando"
        ok=1
        for b in git node npm python cloudflared; do
          if v=${'$'}(${'$'}b --version 2>&1 | head -n 1) && [ -n "${'$'}v" ] && ! echo "${'$'}v" | grep -q 'CANNOT LINK'; then
            echo "  ✔ ${'$'}b ${'$'}v"
          else
            echo "  ✖ ${'$'}b no funciona: ${'$'}v"; ok=0
          fi
        done
        mkdir -p ~/harkgit
        [ ${'$'}ok = 1 ] && echo HG_SETUP_OK || { echo HG_SETUP_PARTIAL; exit 6; }
    """.trimIndent()
}

class TermuxResultReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getIntExtra(TermuxBridge.EXTRA_CALL_ID, -1)
        val bundle: Bundle? = intent.getBundleExtra("result")
        val res = if (bundle == null) {
            CommandResult("", "", -1, "Respuesta vacía de Termux")
        } else {
            val err = bundle.getInt("err", -1)
            val errmsg = bundle.getString("errmsg")
            CommandResult(
                stdout = bundle.getString("stdout").orEmpty(),
                stderr = bundle.getString("stderr").orEmpty(),
                exitCode = bundle.getInt("exitCode", -1),
                // err == -1 significa "sin error" en Termux (Activity.RESULT_OK)
                internalError = if (err != -1 && !errmsg.isNullOrBlank()) errmsg else null,
            )
        }
        TermuxBridge.pending[id]?.complete(res)
    }
}
