package com.itzenn.harkgit.termux

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.TimeUnit

enum class ShellTarget(val label: String) { TERMUX("Termux"), LOCAL("Android") }

data class ConsoleEntry(
    val id: Long,
    val target: ShellTarget,
    val cwd: String,
    val command: String,
    val stdout: String = "",
    val stderr: String = "",
    val exitCode: Int? = null,
    val running: Boolean = true,
    val millis: Long = 0,
)

/**
 * Consola nativa de HarkGit. Cada comando se ejecuta en Termux (vía RUN_COMMAND) o en el
 * shell de Android, conservando el directorio actual entre comandos.
 */
object Console {
    private const val PWD_MARK = "__HG_PWD__"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _entries = MutableStateFlow<List<ConsoleEntry>>(emptyList())
    val entries: StateFlow<List<ConsoleEntry>> = _entries.asStateFlow()

    private val _cwd = MutableStateFlow(mapOf(ShellTarget.TERMUX to TermuxBridge.HOME, ShellTarget.LOCAL to "/"))
    val cwd: StateFlow<Map<ShellTarget, String>> = _cwd.asStateFlow()

    private val history = ArrayDeque<String>()
    fun history(): List<String> = history.toList()

    fun clear() { _entries.value = emptyList() }

    fun prettyCwd(t: ShellTarget, path: String): String =
        if (t == ShellTarget.TERMUX && path.startsWith(TermuxBridge.HOME)) "~" + path.removePrefix(TermuxBridge.HOME) else path

    fun submit(ctx: Context, target: ShellTarget, command: String) {
        val cmd = command.trim()
        if (cmd.isEmpty()) return
        if (cmd == "clear" || cmd == "cls") { clear(); return }
        history.remove(cmd); history.addFirst(cmd); while (history.size > 80) history.removeLast()

        val dir = _cwd.value[target] ?: "/"
        val entry = ConsoleEntry(System.nanoTime(), target, dir, cmd)
        _entries.update { (it + entry).takeLast(200) }
        val started = System.currentTimeMillis()

        scope.launch {
            val wrapped = "cd ${q(dir)} 2>/dev/null; $cmd\n__hg_ec=\$?; echo \"$PWD_MARK\$(pwd)\"; exit \$__hg_ec"
            val res = when (target) {
                ShellTarget.TERMUX -> TermuxBridge.run(ctx, wrapped, workdir = TermuxBridge.HOME, label = cmd.take(40), timeoutMs = 15 * 60_000L)
                ShellTarget.LOCAL -> runLocal(ctx, wrapped)
            }
            var out = res.stdout
            val markIdx = out.lastIndexOf(PWD_MARK)
            if (markIdx >= 0) {
                val newCwd = out.substring(markIdx + PWD_MARK.length).trim()
                out = out.substring(0, markIdx)
                if (newCwd.isNotEmpty()) _cwd.update { it + (target to newCwd) }
            }
            val done = entry.copy(
                stdout = out.trimEnd(),
                stderr = (res.internalError?.let { "HarkGit: $it\n" } ?: "") + res.stderr.trimEnd(),
                exitCode = res.exitCode,
                running = false,
                millis = System.currentTimeMillis() - started,
            )
            _entries.update { list -> list.map { if (it.id == entry.id) done else it } }
        }
    }

    private suspend fun runLocal(ctx: Context, script: String): CommandResult = withContext(Dispatchers.IO) {
        try {
            val pb = ProcessBuilder("/system/bin/sh", "-c", script)
            pb.environment()["HOME"] = ctx.filesDir.absolutePath
            pb.directory(File("/"))
            val proc = pb.start()
            var err = ""
            val errThread = Thread { err = proc.errorStream.bufferedReader().readText() }.apply { start() }
            val out = proc.inputStream.bufferedReader().readText()
            if (!proc.waitFor(120, TimeUnit.SECONDS)) proc.destroyForcibly()
            errThread.join(2000)
            CommandResult(out, err, runCatching { proc.exitValue() }.getOrDefault(-1))
        } catch (t: Throwable) {
            CommandResult("", "", -1, t.message ?: "Error al ejecutar")
        }
    }

    private fun q(s: String) = "'" + s.replace("'", "'\\''") + "'"
}
