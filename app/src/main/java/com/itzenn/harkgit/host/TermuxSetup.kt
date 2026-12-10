package com.itzenn.harkgit.host

import android.content.Context
import com.itzenn.harkgit.termux.TermuxBridge
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

enum class SetupStep { NOT_INSTALLED, NEEDS_PERMISSION, NEEDS_ENABLE, NEEDS_TOOLS, READY, CHECKING }

/** Estado del puente con Termux y su preparación automática. */
object TermuxSetup {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val _step = MutableStateFlow(SetupStep.CHECKING)
    val step: StateFlow<SetupStep> = _step.asStateFlow()
    private val _detail = MutableStateFlow("")
    val detail: StateFlow<String> = _detail.asStateFlow()
    private val _sheet = MutableStateFlow(false)
    val sheet: StateFlow<Boolean> = _sheet.asStateFlow()

    const val TASK_ID = "termux-setup"

    fun open() { _sheet.value = true }
    fun close() { _sheet.value = false }

    fun recheck(ctx: Context) = scope.launch {
        _step.value = SetupStep.CHECKING
        _step.value = when {
            !TermuxBridge.isInstalled(ctx) -> SetupStep.NOT_INSTALLED
            !TermuxBridge.hasPermission(ctx) -> SetupStep.NEEDS_PERMISSION
            else -> {
                val r = TermuxBridge.run(
                    ctx,
                    "for b in git node npm python cloudflared; do v=\$(\$b --version 2>&1 | head -n 1); " +
                        "if [ -z \"\$v\" ] || echo \"\$v\" | grep -qi 'cannot link\\|not found'; then echo \"MISSING \$b\"; fi; done; echo HG_OK",
                    timeoutMs = 15_000,
                )
                when {
                    !r.stdout.contains("HG_OK") -> { _detail.value = r.internalError.orEmpty(); SetupStep.NEEDS_ENABLE }
                    r.stdout.contains("MISSING") -> {
                        _detail.value = Regex("MISSING (\\w+)").findAll(r.stdout).joinToString(", ") { it.groupValues[1] }
                        SetupStep.NEEDS_TOOLS
                    }
                    else -> SetupStep.READY
                }
            }
        }
    }

    fun runSetup(ctx: Context) = scope.launch {
        LiveTasks.begin(TASK_ID, "Preparando Termux", "pkg upgrade · git · Node.js LTS · Python · cloudflared")
        val r = TermuxBridge.run(
            ctx, TermuxBridge.SETUP_SCRIPT, label = "HarkGit setup", timeoutMs = 45 * 60_000L,
            live = { LiveTasks.line(TASK_ID, it) },
        )
        if (!r.streamed) (r.stdout + "\n" + r.stderr).lineSequence().filter { it.isNotBlank() }.forEach { LiveTasks.line(TASK_ID, it) }
        when {
            r.internalError != null -> LiveTasks.finish(TASK_ID, false, r.internalError)
            r.stdout.contains("HG_SETUP_OK") -> LiveTasks.finish(TASK_ID, true, "Termux listo para desplegar")
            else -> LiveTasks.finish(TASK_ID, false, "Algunas herramientas no quedaron funcionando; revisa el registro")
        }
        recheck(ctx)
    }
}
