package com.itzenn.harkgit.ui.screens

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.itzenn.harkgit.ui.components.navClearance
import com.itzenn.harkgit.termux.Console
import com.itzenn.harkgit.termux.ConsoleEntry
import com.itzenn.harkgit.termux.ShellTarget
import com.itzenn.harkgit.termux.TermuxBridge
import com.itzenn.harkgit.ui.theme.Hg

private val quick = listOf(
    "ls -la", "git status", "cd ~/harkgit && ls", "node -v && npm -v", "python -V",
    "pkg update -y", "df -h ~", "ps -ef | grep -v grep | grep -E 'node|python|cloudflared'",
)

@Composable
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
fun ConsoleScreen() {
    val ctx = LocalContext.current
    val entries by Console.entries.collectAsStateWithLifecycle()
    val cwd by Console.cwd.collectAsStateWithLifecycle()
    var target by rememberSaveable { mutableStateOf(ShellTarget.TERMUX) }
    var input by rememberSaveable { mutableStateOf("") }
    var histIdx by remember { mutableIntStateOf(-1) }
    val listState = rememberLazyListState()
    LaunchedEffect(entries.size, entries.lastOrNull()?.running) {
        if (entries.isNotEmpty()) listState.animateScrollToItem(entries.lastIndex)
    }
    fun send() { Console.submit(ctx, target, input); input = ""; histIdx = -1 }

    val imeOpen = WindowInsets.isImeVisible
    val bottom = if (imeOpen) 8.dp else navClearance()
    Column(Modifier.fillMaxSize().imePadding().padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = bottom)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                SectionLabel("consola nativa")
                Text("~ shell", style = androidx.compose.material3.MaterialTheme.typography.headlineSmall, fontFamily = Hg.Mono)
            }
            IconButton(onClick = { TermuxBridge.openTermux(ctx) }) { Icon(Icons.Rounded.OpenInNew, "Abrir Termux", tint = Hg.Muted) }
            IconButton(onClick = { Console.clear() }) { Icon(Icons.Rounded.DeleteSweep, "Limpiar", tint = Hg.Muted) }
        }
        Spacer(Modifier.height(8.dp))
        // Selector de destino
        Row(
            Modifier.clip(RoundedCornerShape(18.dp)).background(Hg.Glass).border(1.dp, Hg.Stroke, RoundedCornerShape(18.dp)).padding(4.dp)
        ) {
            ShellTarget.entries.forEach { t ->
                val sel = t == target
                Box(
                    Modifier.clip(RoundedCornerShape(14.dp))
                        .background(if (sel) Brush.linearGradient(listOf(Hg.Lime, Hg.Cyan)) else SolidColor(Hg.Void.copy(alpha = 0f)))
                        .clickable { target = t }.padding(horizontal = 16.dp, vertical = 8.dp)
                ) { Text(t.label, color = if (sel) Hg.Void else Hg.Muted, fontWeight = FontWeight.Bold, fontSize = 13.sp) }
            }
        }
        Spacer(Modifier.height(10.dp))
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(22.dp))
                .background(Hg.Void.copy(alpha = 0.88f))
                .border(1.dp, Brush.verticalGradient(listOf(Hg.Lime.copy(alpha = .4f), Hg.Stroke)), RoundedCornerShape(22.dp))
                .padding(14.dp),
            state = listState,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (entries.isEmpty()) item {
                Text(
                    "HarkGit shell · los comandos de Termux corren en su entorno real (git, node, python, pkg).\n" +
                        "Escribe abajo o toca un atajo.",
                    color = Hg.Muted, fontFamily = Hg.Mono, fontSize = 12.sp, lineHeight = 18.sp,
                )
            }
            items(entries, key = { it.id }) { EntryView(it) }
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            val hist = Console.history()
            if (hist.isNotEmpty()) {
                QuickChip("↑ historial") {
                    histIdx = (histIdx + 1).coerceAtMost(hist.lastIndex); input = hist[histIdx]
                }
            }
            quick.forEach { q -> QuickChip(q) { input = q } }
        }
        Spacer(Modifier.height(8.dp))
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Hg.Deep)
                .border(1.dp, Brush.horizontalGradient(listOf(Hg.Lime, Hg.Cyan, Hg.Violet)), RoundedCornerShape(20.dp))
                .padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(Console.prettyCwd(target, cwd[target] ?: "") + " $", color = Hg.Lime, fontFamily = Hg.Mono, fontSize = 12.sp, maxLines = 1)
            Spacer(Modifier.width(8.dp))
            BasicTextField(
                value = input, onValueChange = { input = it },
                modifier = Modifier.weight(1f),
                singleLine = true,
                textStyle = TextStyle(color = Hg.Text, fontFamily = Hg.Mono, fontSize = 14.sp),
                cursorBrush = SolidColor(Hg.Lime),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send, autoCorrect = false),
                keyboardActions = KeyboardActions(onSend = { send() }),
            )
            IconButton(onClick = { send() }) { Icon(Icons.AutoMirrored.Rounded.Send, "Ejecutar", tint = Hg.Lime) }
        }
    }
}

@Composable
private fun QuickChip(text: String, onClick: () -> Unit) {
    Text(
        text, color = Hg.Cyan, fontFamily = Hg.Mono, fontSize = 12.sp,
        modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(Hg.Cyan.copy(alpha = 0.08f))
            .border(1.dp, Hg.Cyan.copy(alpha = 0.25f), RoundedCornerShape(12.dp))
            .clickable(onClick = onClick).padding(horizontal = 10.dp, vertical = 7.dp),
    )
}

@Composable
private fun EntryView(e: ConsoleEntry) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                (if (e.target == ShellTarget.TERMUX) "termux " else "android ") + Console.prettyCwd(e.target, e.cwd),
                color = Hg.Violet, fontFamily = Hg.Mono, fontSize = 11.sp,
            )
            Spacer(Modifier.weight(1f))
            when {
                e.running -> Blink()
                else -> Text(
                    "${if (e.exitCode == 0) "✔" else "✖ ${e.exitCode}"}  ${e.millis} ms",
                    color = if (e.exitCode == 0) Hg.Lime else Hg.Red, fontFamily = Hg.Mono, fontSize = 11.sp,
                )
            }
        }
        Text("$ ${e.command}", color = Hg.Text, fontFamily = Hg.Mono, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        SelectionContainer {
            Column {
                if (e.stdout.isNotEmpty()) Text(e.stdout, color = Hg.Text.copy(alpha = 0.82f), fontFamily = Hg.Mono, fontSize = 12.sp, lineHeight = 17.sp)
                if (e.stderr.isNotEmpty()) Text(e.stderr, color = Hg.Red.copy(alpha = 0.9f), fontFamily = Hg.Mono, fontSize = 12.sp, lineHeight = 17.sp)
            }
        }
    }
}

@Composable
private fun Blink() {
    val t = rememberInfiniteTransition(label = "blink")
    val a by t.animateFloat(0.2f, 1f, infiniteRepeatable(tween(500), RepeatMode.Reverse), label = "a")
    Box(Modifier.size(width = 8.dp, height = 14.dp).alpha(a).background(Hg.Lime))
}
