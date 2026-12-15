package com.itzenn.harkgit.host

import android.content.Context
import android.util.Base64
import com.itzenn.harkgit.data.Project
import com.itzenn.harkgit.data.ProjectStore
import com.itzenn.harkgit.data.ProjectType
import com.itzenn.harkgit.data.SecureStore
import com.itzenn.harkgit.github.GitHubApi
import com.itzenn.harkgit.termux.CommandResult
import com.itzenn.harkgit.termux.TermuxBridge
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.net.Inet4Address
import java.net.NetworkInterface
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

enum class RunState { STOPPED, WORKING, RUNNING, ERROR }

data class ProjectStatus(
    val state: RunState = RunState.STOPPED,
    val message: String = "Detenido",
    val localUrl: String? = null,
    val publicUrl: String? = null,
    val sha: String? = null,
    val hits: Long = 0,
)

/** Orquesta el ciclo de vida de cada proyecto: estático en la app, Node/Python en Termux. */
object Runtime {
    private lateinit var app: Context
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val servers = ConcurrentHashMap<String, StaticServer>()

    private val _status = MutableStateFlow<Map<String, ProjectStatus>>(emptyMap())
    val status: StateFlow<Map<String, ProjectStatus>> = _status.asStateFlow()

    private val _logs = MutableStateFlow<Map<String, List<String>>>(emptyMap())
    val logs: StateFlow<Map<String, List<String>>> = _logs.asStateFlow()

    private val timeFmt = SimpleDateFormat("HH:mm:ss", Locale.US)

    fun init(ctx: Context) {
        app = ctx.applicationContext
    }

    fun statusOf(id: String) = _status.value[id] ?: ProjectStatus()

    private fun set(id: String, f: (ProjectStatus) -> ProjectStatus) =
        _status.update { it + (id to f(it[id] ?: ProjectStatus())) }

    fun log(id: String, line: String) {
        val stamped = "${timeFmt.format(Date())}  $line"
        _logs.update { m -> m + (id to ((m[id] ?: emptyList()) + stamped).takeLast(500)) }
        LiveTasks.line(id, line)
    }

    private fun logBlock(id: String, text: String) =
        text.lineSequence().filter { it.isNotBlank() }.forEach { log(id, it) }

    fun clearLogs(id: String) = _logs.update { it - id }

    // ───────────────────────────── Ciclo de vida ─────────────────────────────

    private val jobs = java.util.concurrent.ConcurrentHashMap<String, kotlinx.coroutines.Job>()

    /** Mata el despliegue en Termux (árbol de procesos completo) y libera la app. */
    fun forceCancel(p: Project) {
        jobs.remove(p.id)?.cancel()
        set(p.id) { it.copy(state = RunState.ERROR, message = "Cancelado") }
        scope.launch {
            runCatching {
                TermuxBridge.run(app, """
                    kt() { for c in ${'$'}(pgrep -P "${'$'}1" 2>/dev/null); do kt "${'$'}c"; done; kill -TERM "${'$'}1" 2>/dev/null; }
                    PF="${'$'}HOME/harkgit/.deploy-${p.slug}.pid"
                    [ -f "${'$'}PF" ] && kt "${'$'}(cat "${'$'}PF")"; rm -f "${'$'}PF"
                    pkill -f "harkgit/${p.slug}/.harkgit.install.sh" 2>/dev/null; echo ok
                """.trimIndent(), timeoutMs = 20_000)
            }
            refreshNotification()
        }
    }

    fun start(p: Project): kotlinx.coroutines.Job {
        val j = launchStart(p); jobs[p.id] = j; LiveTasks.onCancel(p.id) { forceCancel(p) }; return j
    }

    private fun launchStart(p: Project) = scope.launch {
        LiveTasks.begin(p.id, "Desplegando ${p.name}", "${p.repoFullName} @ ${p.branch} · ${p.type.label}")
        set(p.id) { it.copy(state = RunState.WORKING, message = "Sincronizando ${p.branch}…") }
        runCatching {
            when (p.type) {
                ProjectType.STATIC -> startStatic(p)
                else -> startInTermux(p)
            }
        }.onSuccess {
            val s = statusOf(p.id)
            LiveTasks.finish(p.id, true, "En línea en ${s.localUrl ?: ":" + p.port}")
            RepoWatcher.clear(p.id)
        }.onFailure { e ->
            val msg = if (e is kotlinx.coroutines.CancellationException) "Cancelado por ti" else e.message ?: "Error"
            log(p.id, "✖ $msg")
            set(p.id) { it.copy(state = RunState.ERROR, message = msg) }
            LiveTasks.finish(p.id, false, msg)
        }
        jobs.remove(p.id)
        refreshNotification()
    }

    private fun saveSha(p: Project, sha: String?) {
        if (sha.isNullOrBlank()) return
        ProjectStore.get(p.id)?.let { ProjectStore.upsert(it.copy(deployedSha = sha)) }
    }

    fun stop(p: Project) = scope.launch {
        set(p.id) { it.copy(state = RunState.WORKING, message = "Deteniendo…") }
        if (p.type == ProjectType.STATIC) {
            servers.remove(p.id)?.stop()
            log(p.id, "■ servidor detenido")
        } else {
            val r = termux(p.id, stopScript(p))
            logBlock(p.id, r.stdout)
        }
        set(p.id) { it.copy(state = RunState.STOPPED, message = "Detenido", localUrl = null) }
        refreshNotification()
    }

    fun restart(p: Project) = scope.launch {
        stop(p).join()
        start(p).join()
    }

    /** Consulta en Termux si el proceso sigue vivo (útil al abrir la app). */
    fun probe(p: Project) = scope.launch {
        if (p.type == ProjectType.STATIC) return@launch
        if (!TermuxBridge.hasPermission(app)) return@launch
        val r = TermuxBridge.run(app, statusScript(p), timeoutMs = 20_000)
        if (r.stdout.contains("HG_RUNNING")) {
            set(p.id) {
                it.copy(state = RunState.RUNNING, message = "En ejecución", localUrl = "http://127.0.0.1:${p.port}")
            }
        } else if (statusOf(p.id).state == RunState.RUNNING) {
            set(p.id) { it.copy(state = RunState.STOPPED, message = "Detenido", localUrl = null) }
        }
        refreshNotification()
    }

    fun pullLogs(p: Project) = scope.launch {
        if (p.type == ProjectType.STATIC) return@launch
        val r = TermuxBridge.run(app, "tail -n 120 \"\$HOME/harkgit/${p.slug}/.harkgit.log\" 2>/dev/null", timeoutMs = 20_000)
        if (r.internalError != null) log(p.id, "✖ ${r.internalError}")
        else {
            log(p.id, "── salida del proceso ──")
            logBlock(p.id, r.stdout.ifBlank { "(sin salida todavía)" })
        }
    }

    fun delete(p: Project) = scope.launch {
        stop(p).join()
        stopTunnel(p).join()
        File(app.filesDir, "sites/${p.slug}").deleteRecursively()
        ProjectStore.remove(p.id)
        _status.update { it - p.id }
        clearLogs(p.id)
    }

    // ───────────────────────────── Estático ─────────────────────────────

    private suspend fun startStatic(p: Project) {
        val dir = File(app.filesDir, "sites/${p.slug}")
        dir.parentFile?.mkdirs()
        log(p.id, "⇣ descargando ${p.repoFullName}@${p.branch}")
        val sha = GitHubApi.downloadSnapshot(p.repoFullName, p.branch, SecureStore.token.value, dir)
        log(p.id, "✔ snapshot ${sha ?: ""} listo")
        saveSha(p, sha)
        val root = if (p.root.isBlank()) dir else File(dir, p.root.trim('/'))
        if (!File(root, "index.html").exists()) log(p.id, "⚠ no hay index.html en /${p.root}")
        servers.remove(p.id)?.stop()
        val server = StaticServer(p.port, root)
        server.onRequest = { uri, code ->
            log(p.id, "$code  $uri")
            set(p.id) { s -> s.copy(hits = server.hits.get()) }
        }
        server.start(fi.iki.elonen.NanoHTTPD.SOCKET_READ_TIMEOUT, false)
        servers[p.id] = server
        val lan = lanIp()
        log(p.id, "▶ sirviendo en :${p.port}" + (lan?.let { "  ·  LAN http://$it:${p.port}" } ?: ""))
        set(p.id) {
            it.copy(
                state = RunState.RUNNING, message = "Sirviendo", sha = sha,
                localUrl = "http://${lan ?: "127.0.0.1"}:${p.port}",
            )
        }
    }

    // ───────────────────────────── Termux (Node / Python) ─────────────────────────────

    private suspend fun startInTermux(p: Project) {
        log(p.id, "⇢ enviando a Termux…")
        val r = TermuxBridge.run(app, startScript(p), timeoutMs = 30 * 60_000L, live = { log(p.id, it) })
        if (!r.streamed) {
            logBlock(p.id, r.stdout)
            logBlock(p.id, r.stderr)
        }
        r.internalError?.let { log(p.id, "✖ $it") }
        saveSha(p, Regex("● commit (\\w+)").find(r.stdout)?.groupValues?.get(1))
        when {
            r.internalError != null -> throw IllegalStateException(r.internalError)
            r.stdout.contains("HG_RUNNING") -> set(p.id) {
                it.copy(state = RunState.RUNNING, message = "En ejecución", localUrl = "http://127.0.0.1:${p.port}")
            }
            r.stdout.contains("HG_NO_RUNTIME") -> throw IllegalStateException(
                "Falta ${if (p.type == ProjectType.NODE) "Node.js" else "Python"} en Termux: ejecuta el comando de preparación de Ajustes"
            )
            r.stdout.contains("HG_INSTALL_FAILED") -> throw IllegalStateException("Falló la instalación de dependencias (revisa el registro)")
            r.stdout.contains("HG_DIED") -> throw IllegalStateException("El proceso terminó al iniciar (revisa el comando de inicio)")
            else -> throw IllegalStateException("Falló con código ${r.exitCode}")
        }
    }

    private suspend fun termux(id: String, script: String, timeoutMs: Long = 10 * 60_000L): CommandResult {
        val r = TermuxBridge.run(app, script, timeoutMs = timeoutMs)
        if (r.internalError != null) log(id, "✖ ${r.internalError}")
        return r
    }

    // ───────────────────────────── Túnel público ─────────────────────────────

    fun startTunnel(p: Project) = scope.launch {
        LiveTasks.begin(p.id, "Túnel público", "${p.name} · puerto ${p.port}")
        log(p.id, "☁ abriendo túnel Cloudflare…")
        val r = TermuxBridge.run(app, tunnelScript(p), timeoutMs = 60_000, live = { log(p.id, it) })
        if (!r.streamed) logBlock(p.id, r.stdout + "\n" + r.stderr)
        val url = Regex("HG_URL (\\S+)").find(r.stdout)?.groupValues?.get(1)
        when {
            r.internalError != null -> {
                log(p.id, "✖ ${r.internalError}"); LiveTasks.finish(p.id, false, r.internalError)
            }
            url != null -> {
                log(p.id, "🌍 público: $url")
                set(p.id) { it.copy(publicUrl = url) }
                LiveTasks.finish(p.id, true, url)
            }
            r.stdout.contains("HG_NO_CLOUDFLARED") -> {
                log(p.id, "✖ falta cloudflared"); LiveTasks.finish(p.id, false, "Falta cloudflared: usa Preparar Termux en Ajustes")
            }
            else -> LiveTasks.finish(p.id, false, "No se obtuvo la URL del túnel")
        }
    }

    fun stopTunnel(p: Project) = scope.launch {
        if (!TermuxBridge.hasPermission(app)) return@launch
        TermuxBridge.run(
            app,
            "PF=\$HOME/harkgit/.tunnel-${p.slug}.pid; [ -f \"\$PF\" ] && kill \"\$(cat \"\$PF\")\" 2>/dev/null; rm -f \"\$PF\"; echo ok",
            timeoutMs = 20_000,
        )
        if (statusOf(p.id).publicUrl != null) log(p.id, "☁ túnel cerrado")
        set(p.id) { it.copy(publicUrl = null) }
    }

    // ───────────────────────────── Scripts ─────────────────────────────

    private fun q(s: String) = "'" + s.replace("'", "'\\''") + "'"

    private fun authFlag(): String {
        val t = SecureStore.token.value ?: return ""
        val b = Base64.encodeToString("x-access-token:$t".toByteArray(), Base64.NO_WRAP)
        return "-c ${q("http.extraHeader=Authorization: Basic $b")}"
    }

    private fun startScript(p: Project): String {
        val a = authFlag()
        val d = "\$HOME/harkgit/${p.slug}"
        return """
            set -e
            termux-wake-lock 2>/dev/null || true
            mkdir -p "${'$'}HOME/harkgit"
            D="$d"
            if [ -d "${'$'}D/.git" ]; then
              echo "↻ git fetch ${p.branch}"
              git -C "${'$'}D" $a fetch --depth 1 origin ${q(p.branch)} 2>&1
              git -C "${'$'}D" reset --hard FETCH_HEAD 2>&1
            else
              echo "⇣ git clone ${p.repoFullName}"
              git $a clone --depth 1 -b ${q(p.branch)} ${q(p.cloneUrl)} "${'$'}D" 2>&1
            fi
            cd "${'$'}D"
            echo "● commit ${'$'}(git rev-parse --short HEAD)"
            ${preflight(p)}
            if [ ! -f .env ] && [ -f .env.example ]; then cp .env.example .env; echo "⚙ .env creado desde .env.example"; fi
            if [ -f .harkgit.pid ] && kill -0 "${'$'}(cat .harkgit.pid)" 2>/dev/null; then
              kill -TERM -- -"${'$'}(cat .harkgit.pid)" 2>/dev/null || kill "${'$'}(cat .harkgit.pid)" 2>/dev/null || true
              sleep 1
            fi
            ${installBlock(p)}
            echo ${q("▶ " + p.startCmd + "  (PORT=" + p.port + ")")}
            export PORT=${p.port}
            setsid nohup bash -lc ${q(p.startCmd)} > .harkgit.log 2>&1 < /dev/null 3>&- &
            echo ${'$'}! > .harkgit.pid
            sleep 3
            if kill -0 "${'$'}(cat .harkgit.pid)" 2>/dev/null; then
              echo "HG_RUNNING ${'$'}(cat .harkgit.pid)"
            else
              echo "HG_DIED"; tail -n 30 .harkgit.log; exit 3
            fi
        """.trimIndent()
    }

    /** Verifica que el runtime exista en Termux; si falta, intenta instalarlo con pkg. */
    /**
     * Verifica que el runtime exista y funcione en Termux. Si falta lo instala; si está roto
     * (por ejemplo "CANNOT LINK EXECUTABLE" tras una actualización a medias) hace pkg upgrade.
     */
    private fun preflight(p: Project): String {
        val (bin, pkg) = when (p.type) {
            ProjectType.NODE -> "node" to "nodejs-lts"
            ProjectType.PYTHON -> "python" to "python"
            ProjectType.STATIC -> return "true"
        }
        val d = "${'$'}"
        return """
            mkdir -p "${d}PREFIX/etc/apt/apt.conf.d"
            printf '%s\n' 'APT::Get::Assume-Yes "true";' 'Dpkg::Options { "--force-confdef"; "--force-confold"; };' > "${d}PREFIX/etc/apt/apt.conf.d/99harkgit"
            export DEBIAN_FRONTEND=noninteractive
            hg_ok() { v=$d($bin --version 2>&1 | head -n 1); [ -n "${d}v" ] && ! echo "${d}v" | grep -qi 'cannot link\|not found'; }
            if ! hg_ok; then
              echo "⚙ $bin no funciona en Termux (${d}v). Reparando: pkg upgrade + $pkg…"
              export DEBIAN_FRONTEND=noninteractive
              yes | pkg upgrade -y -o Dpkg::Options::=--force-confold 2>&1 | tail -n 5
              yes | pkg install -y $pkg 2>&1 | tail -n 5
            fi
            hg_ok || { echo "HG_NO_RUNTIME $bin"; exit 4; }
            echo "● $bin ${d}v"
        """.trimIndent().replace("\n", "\n            ")
    }

    /** El comando del usuario viaja en base64 y se ejecuta desde un archivo: así nada de lo que escriba rompe el script. */
    private fun b64(text: String) = android.util.Base64.encodeToString(
        ("set -e\n" + text.replace("\r", "") + "\n").toByteArray(), android.util.Base64.NO_WRAP,
    )

    private fun installBlock(p: Project): String {
        if (p.installCmd.isBlank()) return "true"
        val d = "${'$'}"
        return """
            echo $d$d > "${d}HOME/harkgit/.deploy-${p.slug}.pid"
            echo ${b64(p.installCmd)} | base64 -d > .harkgit.install.sh
            # npm 12: permite deps git/URL (EALLOWGIT), scripts de instalación (esbuild…) y devDependencies (vite…).
            export npm_config_allow_git=all npm_config_allow_remote=all npm_config_dangerously_allow_all_scripts=true
            # Anula ajustes de ~/.npmrc que dejan sin binarios (bin-links=false, omit=…).
            export npm_config_bin_links=true npm_config_ignore_scripts=false
            export npm_config_include=dev
            # Menos ruido: solo errores reales, sin avisos ERESOLVE/fund/audit que tapan el fallo.
            export npm_config_loglevel=error npm_config_legacy_peer_deps=true npm_config_fund=false npm_config_audit=false npm_config_update_notifier=false
            unset NODE_ENV
            export PATH="${d}PWD/node_modules/.bin:${d}PATH"
            # Termux mezcla versiones si solo se instala un paquete (ffmpeg pedía libssl.so.4): pkg upgrade una vez al día.
            ST="${d}HOME/harkgit/.last-upgrade"
            if grep -q 'pkg \|apt ' .harkgit.install.sh && [ "${d}(cat "${d}ST" 2>/dev/null)" != "${d}(date +%F)" ]; then
              echo "⚙ Actualizando Termux (pkg upgrade) para evitar librerías desfasadas…"
              yes | pkg upgrade -y 2>&1 | tail -n 8 && date +%F > "${d}ST"
            fi
            hg_install() { bash .harkgit.install.sh 2>&1 | tee .harkgit.install.log; return $d{PIPESTATUS[0]}; }
            echo ${q("⚙ " + p.installCmd)}
            if ! hg_install; then
              if grep -qi 'cannot link\|dpkg was interrupted\|error processing package\|returned an error code' .harkgit.install.log; then
                echo "⚙ Termux tiene paquetes a medias. Reparando (dpkg --configure -a + pkg upgrade) y reintentando…"
                dpkg --configure -a 2>&1 | tail -n 5
                pkg upgrade -y 2>&1 | tail -n 10
                hg_install || { echo "✖ La instalación volvió a fallar: revisa las líneas de arriba"; echo HG_INSTALL_FAILED; exit 2; }
              elif [ -d node_modules ] && grep -qi ': not found\|cannot find module\|ERR_MODULE_NOT_FOUND' .harkgit.install.log; then
                echo "⚙ Faltan binarios de npm. Diagnóstico:"
                echo "  bin-links=$d(npm config get bin-links) omit=$d(npm config get omit) .bin=$d(ls node_modules/.bin 2>/dev/null | wc -l)"
                grep -sH 'bin-links\|omit\|production\|ignore-scripts' "$d{HOME}/.npmrc" "$d{PREFIX}/etc/npmrc" .npmrc 2>/dev/null | sed 's/^/  /'
                echo "⚙ Reinstalando limpio y enlazando binarios (npm rebuild)…"
                rm -rf node_modules package-lock.json
                npm install 2>&1 | tail -n 5; npm rebuild 2>&1 | tail -n 3
                echo "  .bin=$d(ls node_modules/.bin 2>/dev/null | wc -l)"
                hg_install || { echo "✖ La instalación volvió a fallar: revisa las líneas de arriba"; echo HG_INSTALL_FAILED; exit 2; }
              else
                echo "✖ El comando de instalación terminó con error: revisa las líneas de arriba"; echo HG_INSTALL_FAILED; exit 2
              fi
            fi
            echo "✔ dependencias listas"
        """.trimIndent().replace("\n", "\n            ")
    }

    private fun stopScript(p: Project) = """
        D="${'$'}HOME/harkgit/${p.slug}"
        P=${'$'}(cat "${'$'}D/.harkgit.pid" 2>/dev/null)
        if [ -n "${'$'}P" ]; then kill -TERM -- -"${'$'}P" 2>/dev/null || kill "${'$'}P" 2>/dev/null; fi
        rm -f "${'$'}D/.harkgit.pid"
        echo "■ proceso detenido"
    """.trimIndent()

    private fun statusScript(p: Project) = """
        P=${'$'}(cat "${'$'}HOME/harkgit/${p.slug}/.harkgit.pid" 2>/dev/null)
        if [ -n "${'$'}P" ] && kill -0 "${'$'}P" 2>/dev/null; then echo HG_RUNNING; else echo HG_STOPPED; fi
    """.trimIndent()

    private fun tunnelScript(p: Project) = """
        command -v cloudflared >/dev/null || { echo HG_NO_CLOUDFLARED; exit 4; }
        mkdir -p "${'$'}HOME/harkgit"
        L="${'$'}HOME/harkgit/.tunnel-${p.slug}.log"; PF="${'$'}HOME/harkgit/.tunnel-${p.slug}.pid"
        [ -f "${'$'}PF" ] && kill "${'$'}(cat "${'$'}PF")" 2>/dev/null
        setsid nohup cloudflared tunnel --no-autoupdate --url http://127.0.0.1:${p.port} > "${'$'}L" 2>&1 < /dev/null 3>&- &
        echo ${'$'}! > "${'$'}PF"
        for i in ${'$'}(seq 1 30); do
          U=${'$'}(grep -o 'https://[a-z0-9-]*\.trycloudflare\.com' "${'$'}L" | head -1)
          [ -n "${'$'}U" ] && { echo "HG_URL ${'$'}U"; exit 0; }
          sleep 1
        done
        echo HG_NO_URL; tail -n 15 "${'$'}L"; exit 5
    """.trimIndent()

    // ───────────────────────────── Utilidades ─────────────────────────────

    fun runningCount() = _status.value.values.count { it.state == RunState.RUNNING }

    private fun refreshNotification() {
        val running = ProjectStore.projects.value.filter { statusOf(it.id).state == RunState.RUNNING }
        if (servers.isEmpty() && running.isEmpty()) {
            HostService.stop(app)
        } else {
            HostService.update(app, running.joinToString(" · ") { "${it.name} :${it.port}" }.ifEmpty { "Activo" })
        }
    }

    fun lanIp(): String? = runCatching {
        NetworkInterface.getNetworkInterfaces().toList()
            .filter { it.isUp && !it.isLoopback }
            .flatMap { it.inetAddresses.toList() }
            .firstOrNull { it is Inet4Address && it.isSiteLocalAddress }?.hostAddress
    }.getOrNull()
}
