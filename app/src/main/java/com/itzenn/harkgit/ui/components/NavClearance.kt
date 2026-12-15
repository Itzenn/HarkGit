package com.itzenn.harkgit.ui.components

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.itzenn.harkgit.host.LiveTasks

/** Espacio inferior para que nada quede escondido detrás de la barra flotante (y la píldora en vivo). */
@Composable
fun navClearance(): Dp {
    val inset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val task by LiveTasks.task.collectAsStateWithLifecycle()
    val visible by LiveTasks.visible.collectAsStateWithLifecycle()
    return inset + 116.dp + if (task != null && !visible) 56.dp else 0.dp
}
