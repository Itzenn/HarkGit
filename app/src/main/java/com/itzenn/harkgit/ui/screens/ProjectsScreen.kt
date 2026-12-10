package com.itzenn.harkgit.ui.screens

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.itzenn.harkgit.data.Project
import com.itzenn.harkgit.data.ProjectStore
import com.itzenn.harkgit.data.ProjectType
import com.itzenn.harkgit.host.ProjectStatus
import com.itzenn.harkgit.host.RunState
import com.itzenn.harkgit.host.RepoWatcher
import com.itzenn.harkgit.host.Runtime
import com.itzenn.harkgit.host.SetupStep
import com.itzenn.harkgit.host.TermuxSetup
import com.itzenn.harkgit.ui.components.navClearance
import com.itzenn.harkgit.ui.components.GlassCard
import com.itzenn.harkgit.ui.components.GradientTitle
import com.itzenn.harkgit.ui.components.Pill
import com.itzenn.harkgit.ui.components.StatusPulse
import com.itzenn.harkgit.ui.components.color
import com.itzenn.harkgit.ui.theme.Hg

fun ProjectType.accent() = when (this) {
    ProjectType.STATIC -> Hg.Cyan
    ProjectType.NODE -> Hg.Lime
    ProjectType.PYTHON -> Hg.Amber
}

@Composable
fun ProjectsScreen(onOpen: (Project) -> Unit, onNew: () -> Unit) {
    val projects by ProjectStore.projects.collectAsStateWithLifecycle()
    val status by Runtime.status.collectAsStateWithLifecycle()
    val running = projects.count { status[it.id]?.state == RunState.RUNNING }
    val termuxStep by TermuxSetup.step.collectAsStateWithLifecycle()

    LazyColumn(
        Modifier.fillMaxSize(),
        state = rememberLazyListState(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 18.dp, bottom = navClearance()),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Column {
                SectionLabel("self-hosted · android")
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    GradientTitle("HarkGit", Modifier.weight(1f))
                    Box(
                        Modifier.size(52.dp).clip(RoundedCornerShape(18.dp))
                            .background(Brush.linearGradient(listOf(Hg.Cyan, Hg.Violet, Hg.Magenta)))
                            .clickable(onClick = onNew),
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Rounded.Add, "Nuevo", tint = Hg.Void, modifier = Modifier.size(28.dp)) }
                }
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Stat("$running", "en vivo", Hg.Lime, Modifier.weight(1f))
                    Stat("${projects.size}", "proyectos", Hg.Cyan, Modifier.weight(1f))
                    Stat(Runtime.lanIp() ?: "—", "IP LAN", Hg.Violet, Modifier.weight(1.4f))
                }
            }
        }
        if (termuxStep != SetupStep.READY && termuxStep != SetupStep.CHECKING) item {
            GlassCard(Modifier.fillMaxWidth(), accent = Hg.Amber, corner = 22.dp, onClick = { TermuxSetup.open() }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Build, null, tint = Hg.Amber, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Termux aún no está listo", color = Hg.Text, fontWeight = FontWeight.Bold)
                        Text("Necesario para Node.js y Python. Toca para prepararlo.", color = Hg.Muted, fontSize = 12.sp)
                    }
                }
            }
        }
        if (projects.isEmpty()) item { EmptyHero(onNew) }
        items(projects, key = { it.id }) { p ->
            ProjectCard(p, status[p.id] ?: ProjectStatus(), onOpen = { onOpen(p) })
        }
    }
}

@Composable
private fun Stat(value: String, label: String, color: androidx.compose.ui.graphics.Color, modifier: Modifier) {
    GlassCard(modifier, accent = color, corner = 20.dp) {
        Text(value, color = color, fontWeight = FontWeight.Black, fontSize = 20.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, fontFamily = if (value.contains('.')) Hg.Mono else null)
        Text(label, color = Hg.Muted, fontSize = 11.sp)
    }
}

@Composable
private fun EmptyHero(onNew: () -> Unit) {
    GlassCard(Modifier.fillMaxWidth(), accent = Hg.Magenta) {
        Icon(Icons.Rounded.RocketLaunch, null, tint = Hg.Magenta, modifier = Modifier.size(40.dp))
        Spacer(Modifier.height(10.dp))
        Text("Tu teléfono ahora es un servidor.", style = androidx.compose.material3.MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(6.dp))
        Text(
            "Elige un repo de GitHub y sírvelo: sitios estáticos directo desde la app, Node y Python a través de Termux, y un túnel público con un toque.",
            color = Hg.Muted,
        )
        Spacer(Modifier.height(14.dp))
        ActionChip("Desplegar mi primer repo", Icons.Rounded.Add, Hg.Magenta, filled = true, onClick = onNew)
    }
}

@Composable
fun ProjectCard(p: Project, s: ProjectStatus, onOpen: () -> Unit) {
    val ctx = LocalContext.current
    val updates by RepoWatcher.updates.collectAsStateWithLifecycle()
    val upd = updates[p.id]
    val accent = if (s.state == RunState.STOPPED) p.type.accent() else s.state.color()
    GlassCard(Modifier.fillMaxWidth().animateContentSize(), accent = accent, onClick = onOpen) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            StatusPulse(s.state)
            Spacer(Modifier.width(6.dp))
            Column(Modifier.weight(1f)) {
                Text(p.name, style = androidx.compose.material3.MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${p.repoFullName} @ ${p.branch}", color = Hg.Muted, fontFamily = Hg.Mono, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Pill(p.type.label, p.type.accent())
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(s.message, color = s.state.color(), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Text(":${p.port}", color = Hg.Muted, fontFamily = Hg.Mono, fontSize = 12.sp)
            if (s.hits > 0) Text("  ·  ${s.hits} req", color = Hg.Muted, fontFamily = Hg.Mono, fontSize = 12.sp)
        }
        if (upd != null) {
            Row(
                Modifier.padding(top = 10.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp))
                    .background(Brush.horizontalGradient(listOf(Hg.Violet.copy(alpha = 0.22f), Hg.Magenta.copy(alpha = 0.12f))))
                    .clickable { Runtime.restart(p) }.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.NewReleases, null, tint = Hg.Violet, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text("Nueva versión en ${p.branch} · ${upd.sha}", color = Hg.Text, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Text(upd.message.lineSequence().firstOrNull().orEmpty(), color = Hg.Muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Text("Redesplegar", color = Hg.Violet, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
        s.localUrl?.let { url -> UrlRow(Icons.Rounded.Language, url, Hg.Cyan) { ctx.openUrl(url) } }
        s.publicUrl?.let { url -> UrlRow(Icons.Rounded.Public, url, Hg.Magenta) { ctx.openUrl(url) } }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val busy = s.state == RunState.WORKING
            if (s.state == RunState.RUNNING) {
                ActionChip("Detener", Icons.Rounded.Stop, Hg.Red, enabled = !busy) { Runtime.stop(p) }
                ActionChip("Redeploy", Icons.Rounded.RestartAlt, Hg.Amber, enabled = !busy) { Runtime.restart(p) }
                if (s.publicUrl == null) ActionChip("Túnel", Icons.Rounded.Cloud, Hg.Magenta, enabled = !busy) { Runtime.startTunnel(p) }
                else ActionChip("Cerrar túnel", Icons.Rounded.CloudOff, Hg.Magenta) { Runtime.stopTunnel(p) }
            } else {
                ActionChip(if (busy) "Trabajando…" else "Desplegar", Icons.Rounded.PlayArrow, Hg.Lime, filled = !busy, enabled = !busy) { Runtime.start(p) }
            }
        }
    }
}

@Composable
private fun UrlRow(icon: androidx.compose.ui.graphics.vector.ImageVector, url: String, color: androidx.compose.ui.graphics.Color, onClick: () -> Unit) {
    val ctx = LocalContext.current
    Row(
        Modifier.padding(top = 8.dp).fillMaxWidth().clip(RoundedCornerShape(12.dp))
            .background(color.copy(alpha = 0.08f)).clickable(onClick = onClick).padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = color, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(8.dp))
        Text(url, color = color, fontFamily = Hg.Mono, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Text("copiar", color = Hg.Muted, fontSize = 11.sp, modifier = Modifier.clickable { ctx.copy(url) }.padding(start = 8.dp))
    }
}
