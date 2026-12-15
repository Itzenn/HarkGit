package com.itzenn.harkgit.host

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class TaskState { RUNNING, SUCCESS, FAILED }

/** Una operación larga visible en vivo (despliegue, preparación de Termux, túnel). */
data class LiveTask(
    val id: String,
    val title: String,
    val subtitle: String,
    val lines: List<String> = emptyList(),
    val step: String = "Iniciando…",
    val state: TaskState = TaskState.RUNNING,
    val result: String? = null,
    val startedAt: Long = System.currentTimeMillis(),
)

object LiveTasks {
    private val _task = MutableStateFlow<LiveTask?>(null)
    val task: StateFlow<LiveTask?> = _task.asStateFlow()
    private val _visible = MutableStateFlow(false)
    val visible: StateFlow<Boolean> = _visible.asStateFlow()

    private val stepMarks = listOf("↻", "⇣", "●", "⚙", "▶", "☁", "⬆", "📦")

    fun begin(id: String, title: String, subtitle: String) {
        _task.value = LiveTask(id, title, subtitle)
        _visible.value = true
    }

    fun line(id: String, l: String) = _task.update { t ->
        if (t == null || t.id != id) t else t.copy(
            lines = (t.lines + l).takeLast(800),
            step = if (stepMarks.any { l.startsWith(it) }) l else t.step,
        )
    }

    fun finish(id: String, ok: Boolean, result: String) = _task.update { t ->
        if (t == null || t.id != id) t else t.copy(state = if (ok) TaskState.SUCCESS else TaskState.FAILED, result = result)
    }

    private val cancelers = mutableMapOf<String, () -> Unit>()
    fun onCancel(id: String, f: () -> Unit) { cancelers[id] = f }

    /** Corta la tarea en curso: detiene el proceso en Termux (si hay manejador) y la marca como cancelada. */
    fun forceCancel() {
        val t = _task.value ?: return
        cancelers.remove(t.id)?.invoke()
        _task.update { it?.copy(state = TaskState.FAILED, result = "Cancelado por ti", lines = (it.lines + "■ cancelado por ti").takeLast(800)) }
    }

    fun show() { if (_task.value != null) _visible.value = true }
    fun hide() { _visible.value = false }
    fun dismiss() { _visible.value = false; if (_task.value?.state != TaskState.RUNNING) _task.value = null }
}
