package com.itzenn.harkgit.ui.screens

import androidx.compose.foundation.horizontalScroll
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.itzenn.harkgit.host.LiveTask
import com.itzenn.harkgit.host.LiveTasks
import com.itzenn.harkgit.host.SetupStep
import com.itzenn.harkgit.host.TaskState
import com.itzenn.harkgit.host.TermuxSetup
import com.itzenn.harkgit.host.UpdateState
import com.itzenn.harkgit.host.Updater
import com.itzenn.harkgit.termux.TermuxBridge
import com.itzenn.harkgit.ui.components.GradientTitle
import com.itzenn.harkgit.ui.theme.Hg
import kotlin.math.roundToInt

fun lineColor(l: String): Color = when {
    l.contains("✖") || l.contains("HG_DIED") || l.contains("CANNOT LINK") || l.startsWith("E:") || l.contains("ERR!") -> Hg.Red
    l.contains("✔") || l.contains("HG_RUNNING") || l.startsWith("▶") || l.contains("HG_SETUP_OK") -> Hg.Lime
    l.contains("⚠") || l.contains("WARN") -> Hg.Amber
    l.contains("🌍") || l.startsWith("☁") || l.contains("trycloudflare") -> Hg.Magenta
    l.startsWith("●") || l.startsWith("⚙") || l.startsWith("↻") || l.startsWith("⇣") || l.startsWith("⬆") || l.startsWith("📦") -> Hg.Cyan
    else -> Hg.Text.copy(alpha = 0.78f)
}

/** Barra de progreso indeterminada con brillo que recorre. */
@Composable
fun ShimmerBar(color: Color, modifier: Modifier = Modifier) {
    val t = rememberInfiniteTransition(label = "shimmer")
    val x by t.animateFloat(-0.4f, 1.2f, infiniteRepeatable(tween(1300, easing = LinearEasing)), label = "x")
    BoxWithConstraints(modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(color.copy(alpha = 0.15f))) {
        Box(
            Modifier.offset(x = maxWidth * x).width(maxWidth * 0.4f).fillMaxHeight()
                .background(Brush.horizontalGradient(listOf(Color.Transparent, color, Color.Transparent)))
        )
    }
}

@Composable
fun LiveTerminal(lines: List<String>, modifier: Modifier = Modifier) {
    val state = rememberLazyListState()
    LaunchedEffect(lines.size) { if (lines.isNotEmpty()) state.scrollToItem(lines.lastIndex) }
    LazyColumn(
        modifier.clip(RoundedCornerShape(18.dp)).background(Hg.Void.copy(alpha = 0.92f))
            .border(1.dp, Hg.Stroke, RoundedCornerShape(18.dp)).padding(12.dp),
        state = state,
    ) {
        if (lines.isEmpty()) item { Text("$ esperando a Termux…", color = Hg.Muted, fontFamily = Hg.Mono, fontSize = 12.sp) }
        itemsIndexed(lines) { _, l -> Text(l, color = lineColor(l), fontFamily = Hg.Mono, fontSize = 11.5.sp, lineHeight = 16.sp) }
    }
}

/** Modal de ejecución en vivo para despliegues, túneles y la preparación de Termux. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LiveTaskSheet(task: LiveTask) {
    val ctx = LocalContext.current
    val accent = when (task.state) { TaskState.RUNNING -> Hg.Cyan; TaskState.SUCCESS -> Hg.Lime; TaskState.FAILED -> Hg.Red }
    ModalBottomSheet(
        onDismissRequest = { LiveTasks.hide() },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Hg.Deep,
        shape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp),
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).navigationBarsPadding()) {
            SectionLabel(if (task.state == TaskState.RUNNING) "en vivo" else "finalizado")
            Text(task.title, style = androidx.compose.material3.MaterialTheme.typography.headlineSmall)
            Text(task.subtitle, color = Hg.Muted, fontFamily = Hg.Mono, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                when (task.state) {
                    TaskState.RUNNING -> CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = Hg.Cyan)
                    TaskState.SUCCESS -> Icon(Icons.Rounded.CheckCircle, null, tint = Hg.Lime, modifier = Modifier.size(20.dp))
                    TaskState.FAILED -> Icon(Icons.Rounded.Error, null, tint = Hg.Red, modifier = Modifier.size(20.dp))
                }
                Spacer(Modifier.width(10.dp))
                Text(
                    if (task.state == TaskState.RUNNING) task.step else task.result.orEmpty(),
                    color = accent, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(10.dp))
            if (task.state == TaskState.RUNNING) {
                ShimmerBar(accent)
                Spacer(Modifier.height(10.dp))
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Hg.Amber.copy(alpha = 0.1f)).padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Warning, null, tint = Hg.Amber, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "No toques la notificación de Termux ni lo cierres mientras trabaja: cortarías la ejecución.",
                        color = Hg.Amber, fontSize = 12.sp,
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            LiveTerminal(task.lines, Modifier.fillMaxWidth().heightIn(min = 220.dp, max = 420.dp))
            Spacer(Modifier.height(12.dp))
            Row(Modifier.horizontalScroll(androidx.compose.foundation.rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ActionChip("Copiar últimas líneas", Icons.Rounded.ContentCopy, Hg.Violet) { ctx.copy(task.lines.takeLast(150).joinToString("\n")) }
                if (task.state == TaskState.RUNNING) ActionChip("Minimizar", Icons.Rounded.KeyboardArrowDown, Hg.Muted) { LiveTasks.hide() }
                if (task.state == TaskState.RUNNING) ActionChip("Forzar cancelación", Icons.Rounded.Error, Hg.Red) { LiveTasks.forceCancel() }
                else ActionChip("Listo", Icons.Rounded.CheckCircle, accent, filled = true) { LiveTasks.dismiss() }
                if (task.state == TaskState.SUCCESS && task.result?.startsWith("http") == true) {
                    ActionChip("Abrir", Icons.Rounded.Link, Hg.Magenta) { ctx.openUrl(task.result) }
                }
            }
            Spacer(Modifier.height(18.dp))
        }
    }
}

/** Píldora flotante cuando el modal en vivo está minimizado. */
@Composable
fun LiveTaskMini(task: LiveTask, modifier: Modifier = Modifier) {
    val accent = when (task.state) { TaskState.RUNNING -> Hg.Cyan; TaskState.SUCCESS -> Hg.Lime; TaskState.FAILED -> Hg.Red }
    Row(
        modifier.clip(RoundedCornerShape(20.dp)).background(Hg.Deep.copy(alpha = 0.95f))
            .border(1.dp, accent.copy(alpha = 0.6f), RoundedCornerShape(20.dp))
            .clickable { LiveTasks.show() }.padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (task.state == TaskState.RUNNING) CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp, color = accent)
        else Icon(if (task.state == TaskState.SUCCESS) Icons.Rounded.CheckCircle else Icons.Rounded.Error, null, tint = accent, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(8.dp))
        Text(
            "${task.title} · ${if (task.state == TaskState.RUNNING) task.step else task.result.orEmpty()}",
            color = Hg.Text, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.width(260.dp),
        )
    }
}

/** Asistente para dejar Termux listo sin salir de HarkGit (salvo una única línea inicial). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TermuxSetupSheet() {
    val ctx = LocalContext.current
    val step by TermuxSetup.step.collectAsStateWithLifecycle()
    val detail by TermuxSetup.detail.collectAsStateWithLifecycle()
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { TermuxSetup.recheck(ctx) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { TermuxSetup.recheck(ctx) }

    ModalBottomSheet(
        onDismissRequest = { TermuxSetup.close() },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Hg.Deep,
        shape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp),
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SectionLabel("puente termux")
            GradientTitle("Preparar")
            val reached = if (step == SetupStep.CHECKING) -1 else step.ordinal
            StepRow(1, "Termux instalado", reached > 0)
            StepRow(2, "Permiso para ejecutar comandos", reached > 1)
            StepRow(3, "Termux acepta órdenes de HarkGit", reached > 2)
            StepRow(4, "git, Node.js, Python y cloudflared", reached > 3)

            when (step) {
                SetupStep.CHECKING -> Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = Hg.Cyan)
                    Spacer(Modifier.width(10.dp)); Text("Comprobando…", color = Hg.Muted)
                }
                SetupStep.NOT_INSTALLED -> {
                    Text("Instala Termux desde F-Droid o GitHub (la versión de Play Store no sirve).", color = Hg.Muted, fontSize = 13.sp)
                    ActionChip("Descargar Termux", Icons.Rounded.Download, Hg.Cyan, filled = true) {
                        ctx.openUrl("https://github.com/termux/termux-app/releases/latest")
                    }
                }
                SetupStep.NEEDS_PERMISSION -> {
                    Text("HarkGit necesita el permiso «Ejecutar comandos en el entorno de Termux».", color = Hg.Muted, fontSize = 13.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ActionChip("Conceder permiso", Icons.Rounded.Security, Hg.Lime, filled = true) { permLauncher.launch(TermuxBridge.PERMISSION) }
                        ActionChip("Ajustes de la app", Icons.Rounded.Link, Hg.Muted) {
                            ctx.startActivity(
                                Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}"))
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        }
                    }
                }
                SetupStep.NEEDS_ENABLE -> {
                    Text(
                        "Por seguridad, Termux solo acepta órdenes de otras apps si tú lo activas. Es la única vez que entras: " +
                            "copia la línea, ábrelo, pégala y vuelve. HarkGit seguirá solo.",
                        color = Hg.Muted, fontSize = 13.sp,
                    )
                    Text(
                        TermuxBridge.ENABLE_SNIPPET, color = Hg.Lime, fontFamily = Hg.Mono, fontSize = 11.sp, lineHeight = 16.sp,
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Hg.Void.copy(alpha = .85f)).padding(12.dp),
                    )
                    ActionChip("Copiar y abrir Termux", Icons.Rounded.ContentCopy, Hg.Lime, filled = true) {
                        ctx.copy(TermuxBridge.ENABLE_SNIPPET); TermuxBridge.openTermux(ctx)
                    }
                    if (detail.isNotBlank()) Text(detail, color = Hg.Muted, fontSize = 11.sp, fontFamily = Hg.Mono)
                }
                SetupStep.NEEDS_TOOLS -> {
                    Text("Faltan o están rotos: $detail. HarkGit los instala y repara ahora, mostrando todo en vivo.", color = Hg.Muted, fontSize = 13.sp)
                    ActionChip("Instalar y reparar", Icons.Rounded.PlayArrow, Hg.Lime, filled = true) {
                        TermuxSetup.close(); TermuxSetup.runSetup(ctx)
                    }
                }
                SetupStep.READY -> {
                    Text("Todo listo. Ya puedes desplegar Node.js y Python.", color = Hg.Lime, fontSize = 14.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ActionChip("Cerrar", Icons.Rounded.CheckCircle, Hg.Lime, filled = true) { TermuxSetup.close() }
                        ActionChip("Actualizar paquetes", Icons.Rounded.Refresh, Hg.Cyan) { TermuxSetup.close(); TermuxSetup.runSetup(ctx) }
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
        }
    }
}

@Composable
private fun StepRow(n: Int, label: String, done: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(26.dp).clip(RoundedCornerShape(9.dp))
                .background(if (done) Brush.linearGradient(listOf(Hg.Lime, Hg.Cyan)) else Brush.linearGradient(listOf(Hg.Glass, Hg.Glass))),
            contentAlignment = Alignment.Center,
        ) { Text(if (done) "✓" else "$n", color = if (done) Hg.Void else Hg.Muted, fontWeight = FontWeight.Bold, fontSize = 13.sp) }
        Spacer(Modifier.width(10.dp))
        Text(label, color = if (done) Hg.Text else Hg.Muted, fontSize = 14.sp)
    }
}

/** Modal del actualizador nativo. */
@Composable
fun UpdateDialog() {
    val ctx = LocalContext.current
    val state by Updater.state.collectAsStateWithLifecycle()
    Dialog(onDismissRequest = { Updater.dismiss() }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier.padding(22.dp).fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(Hg.Deep)
                .border(1.dp, Brush.linearGradient(listOf(Hg.Cyan, Hg.Violet, Hg.Magenta)), RoundedCornerShape(28.dp))
                .padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(Icons.Rounded.SystemUpdate, null, tint = Hg.Cyan, modifier = Modifier.size(34.dp))
            when (val s = state) {
                UpdateState.Idle, UpdateState.Checking -> {
                    Text("Buscando actualizaciones…", style = androidx.compose.material3.MaterialTheme.typography.titleLarge)
                    ShimmerBar(Hg.Cyan)
                }
                is UpdateState.UpToDate -> {
                    Text("Estás al día", style = androidx.compose.material3.MaterialTheme.typography.titleLarge)
                    Text("HarkGit ${s.current} es la versión más reciente.", color = Hg.Muted)
                    ActionChip("Cerrar", Icons.Rounded.CheckCircle, Hg.Lime, filled = true) { Updater.dismiss() }
                }
                is UpdateState.Failed -> {
                    Text("No se pudo actualizar", style = androidx.compose.material3.MaterialTheme.typography.titleLarge)
                    Text(s.message, color = Hg.Red, fontSize = 13.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ActionChip("Reintentar", Icons.Rounded.Refresh, Hg.Cyan, filled = true) { Updater.check(true) }
                        ActionChip("Cerrar", Icons.Rounded.CheckCircle, Hg.Muted) { Updater.dismiss() }
                    }
                }
                is UpdateState.Available -> {
                    Text("HarkGit ${s.release.tag} disponible", style = androidx.compose.material3.MaterialTheme.typography.titleLarge)
                    Text("Tienes la ${Updater.current} · ${mb(s.release.apkSize)}", color = Hg.Muted, fontSize = 12.sp, fontFamily = Hg.Mono)
                    if (s.release.notes.isNotBlank()) Text(
                        s.release.notes.replace("## ", "").trim(), color = Hg.Text.copy(alpha = 0.85f), fontSize = 13.sp,
                        modifier = Modifier.heightIn(max = 220.dp).verticalScroll(rememberScrollState()),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ActionChip("Descargar", Icons.Rounded.Download, Hg.Cyan, filled = true) { Updater.download(ctx, s.release) }
                        ActionChip("Más tarde", Icons.Rounded.KeyboardArrowDown, Hg.Muted) { Updater.dismiss() }
                    }
                }
                is UpdateState.Downloading -> {
                    val frac = if (s.total > 0) (s.read.toFloat() / s.total).coerceIn(0f, 1f) else 0f
                    val anim by animateFloatAsState(frac, label = "dl")
                    Text("Descargando ${s.release.tag}", style = androidx.compose.material3.MaterialTheme.typography.titleLarge)
                    Text(
                        "${(anim * 100).roundToInt()}%",
                        style = androidx.compose.material3.MaterialTheme.typography.displaySmall.copy(
                            brush = Brush.linearGradient(listOf(Hg.Cyan, Hg.Violet))
                        ),
                    )
                    Box(Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp)).background(Hg.Glass)) {
                        Box(Modifier.fillMaxWidth(anim).fillMaxHeight().background(Brush.horizontalGradient(listOf(Hg.Cyan, Hg.Violet, Hg.Magenta))))
                    }
                    Text("${mb(s.read)} de ${mb(s.total)}", color = Hg.Muted, fontSize = 12.sp, fontFamily = Hg.Mono)
                    ActionChip("Cancelar", Icons.Rounded.Error, Hg.Red) { Updater.cancel() }
                }
                is UpdateState.ReadyToInstall -> {
                    Text("Listo para instalar", style = androidx.compose.material3.MaterialTheme.typography.titleLarge)
                    Text(
                        "Se descargó HarkGit ${s.release.tag}. Android te pedirá confirmar la instalación; tus proyectos se conservan.",
                        color = Hg.Muted, fontSize = 13.sp,
                    )
                    if (!Updater.canInstall(ctx)) {
                        Text("Primero permite que HarkGit instale apps.", color = Hg.Amber, fontSize = 12.sp)
                        ActionChip("Dar permiso", Icons.Rounded.Security, Hg.Amber) { Updater.openInstallPermission(ctx) }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ActionChip("Instalar", Icons.Rounded.InstallMobile, Hg.Lime, filled = true) {
                            if (Updater.canInstall(ctx)) Updater.install(ctx, s.file) else Updater.openInstallPermission(ctx)
                        }
                        ActionChip("Más tarde", Icons.Rounded.KeyboardArrowDown, Hg.Muted) { Updater.dismiss() }
                    }
                }
            }
        }
    }
}

private fun mb(b: Long) = "%.1f MB".format(b / 1_048_576f)
