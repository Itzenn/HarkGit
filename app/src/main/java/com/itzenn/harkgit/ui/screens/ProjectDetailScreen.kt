package com.itzenn.harkgit.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.itzenn.harkgit.data.Project
import com.itzenn.harkgit.data.ProjectStore
import com.itzenn.harkgit.data.ProjectType
import com.itzenn.harkgit.host.ProjectStatus
import com.itzenn.harkgit.host.Runtime
import com.itzenn.harkgit.ui.theme.Hg

@Composable
fun ProjectDetailScreen(projectId: String, onBack: () -> Unit, onEdit: (Project) -> Unit) {
    val ctx = LocalContext.current
    val projects by ProjectStore.projects.collectAsStateWithLifecycle()
    val status by Runtime.status.collectAsStateWithLifecycle()
    val logs by Runtime.logs.collectAsStateWithLifecycle()
    val p = projects.firstOrNull { it.id == projectId }
    if (p == null) { LaunchedEffect(Unit) { onBack() }; return }
    val s = status[p.id] ?: ProjectStatus()
    val lines = logs[p.id].orEmpty()
    var confirmDelete by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    LaunchedEffect(lines.size) { if (lines.isNotEmpty()) listState.animateScrollToItem(lines.lastIndex) }

    Column(Modifier.fillMaxSize().navigationBarsPadding().padding(horizontal = 18.dp)) {
        Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Volver", tint = Hg.Text) }
            SectionLabel("proyecto", Modifier.weight(1f))
            IconButton(onClick = { onEdit(p) }) { Icon(Icons.Rounded.Edit, "Editar", tint = Hg.Cyan) }
            IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Rounded.DeleteForever, "Eliminar", tint = Hg.Red) }
        }
        ProjectCard(p, s, onOpen = {})
        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            SectionLabel("registro en vivo", Modifier.weight(1f))
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (p.type != ProjectType.STATIC) ActionChip("Salida del proceso", Icons.Rounded.Terminal, Hg.Lime) { Runtime.pullLogs(p) }
            if (p.type != ProjectType.STATIC) ActionChip("Comprobar", Icons.Rounded.Refresh, Hg.Cyan) { Runtime.probe(p) }
            ActionChip("Copiar", Icons.Rounded.ContentCopy, Hg.Violet) { ctx.copy(lines.joinToString("\n")) }
            ActionChip("Limpiar", Icons.Rounded.DeleteForever, Hg.Muted) { Runtime.clearLogs(p.id) }
        }
        Spacer(Modifier.height(10.dp))
        LazyColumn(
            Modifier.fillMaxWidth().weight(1f).padding(bottom = 12.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(Hg.Void.copy(alpha = 0.85f))
                .border(1.dp, Hg.Stroke, RoundedCornerShape(20.dp))
                .padding(12.dp),
            state = listState,
        ) {
            if (lines.isEmpty()) item {
                Text("$ esperando eventos…", color = Hg.Muted, fontFamily = Hg.Mono, fontSize = 12.sp)
            }
            items(lines) { l ->
                val c = when {
                    l.contains("✖") || l.contains("HG_DIED") -> Hg.Red
                    l.contains("✔") || l.contains("HG_RUNNING") || l.contains("▶") -> Hg.Lime
                    l.contains("⚠") -> Hg.Amber
                    l.contains("🌍") || l.contains("☁") -> Hg.Magenta
                    else -> Hg.Text.copy(alpha = 0.85f)
                }
                Text(l, color = c, fontFamily = Hg.Mono, fontSize = 12.sp, lineHeight = 17.sp)
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("¿Eliminar ${p.name}?") },
            text = { Text("Se detiene y se borra de HarkGit. En Termux la carpeta ~/harkgit/${p.slug} se conserva.") },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; Runtime.delete(p); onBack() }) { Text("Eliminar", color = Hg.Red) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancelar") } },
        )
    }
}
