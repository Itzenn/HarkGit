package com.itzenn.harkgit.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.itzenn.harkgit.host.RunState
import com.itzenn.harkgit.ui.theme.Hg
import kotlin.math.cos
import kotlin.math.sin

/** Fondo "aurora": orbes de color que derivan lentamente, más una rejilla de puntos. */
@Composable
fun AuroraBackground(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val t = rememberInfiniteTransition(label = "aurora")
    val phase by t.animateFloat(
        0f, (2 * Math.PI).toFloat(),
        infiniteRepeatable(tween(28_000, easing = LinearEasing)), label = "phase",
    )
    Box(modifier.fillMaxSize().background(Hg.Void)) {
        Canvas(Modifier.fillMaxSize().blur(90.dp)) {
            val w = size.width; val h = size.height
            fun orb(c: Color, cx: Float, cy: Float, r: Float) =
                drawCircle(Brush.radialGradient(listOf(c.copy(alpha = 0.55f), Color.Transparent), Offset(cx, cy), r), r, Offset(cx, cy))
            orb(Hg.Violet, w * (0.25f + 0.15f * sin(phase)), h * (0.18f + 0.06f * cos(phase)), w * 0.7f)
            orb(Hg.Cyan, w * (0.85f + 0.10f * cos(phase * 1.3f)), h * (0.45f + 0.10f * sin(phase)), w * 0.55f)
            orb(Hg.Magenta, w * (0.15f + 0.12f * cos(phase * 0.7f)), h * (0.85f + 0.05f * sin(phase * 1.7f)), w * 0.5f)
        }
        Canvas(Modifier.fillMaxSize()) {
            val step = 26.dp.toPx()
            var y = 0f
            while (y < size.height) {
                var x = 0f
                while (x < size.width) {
                    drawCircle(Color.White.copy(alpha = 0.035f), 1.1f, Offset(x, y)); x += step
                }
                y += step
            }
        }
        content()
    }
}

/** Tarjeta de vidrio con borde degradado. */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    accent: Color = Hg.Cyan,
    corner: Dp = 26.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(corner)
    Column(
        modifier
            .clip(shape)
            .background(Brush.linearGradient(listOf(Hg.GlassStrong, Hg.Glass)))
            .border(1.dp, Brush.linearGradient(listOf(accent.copy(alpha = 0.6f), Hg.Stroke, Color.Transparent)), shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(18.dp),
        content = content,
    )
}

fun RunState.color(): Color = when (this) {
    RunState.RUNNING -> Hg.Lime
    RunState.WORKING -> Hg.Amber
    RunState.ERROR -> Hg.Red
    RunState.STOPPED -> Hg.Muted
}

/** Punto de estado que late cuando el proyecto está vivo. */
@Composable
fun StatusPulse(state: RunState, size: Dp = 10.dp) {
    val c = state.color()
    val t = rememberInfiniteTransition(label = "pulse")
    val k by t.animateFloat(
        0f, 1f, infiniteRepeatable(tween(1400, easing = FastOutSlowInEasing), RepeatMode.Restart), label = "k",
    )
    val alive = state == RunState.RUNNING || state == RunState.WORKING
    Box(Modifier.size(size * 2.6f), contentAlignment = Alignment.Center) {
        if (alive) {
            Box(
                Modifier.size(size * (1f + 1.6f * k)).clip(CircleShape)
                    .background(c.copy(alpha = 0.45f * (1f - k)))
            )
        }
        Box(Modifier.size(size).clip(CircleShape).background(c).drawBehind { })
    }
}

@Composable
fun Pill(text: String, color: Color, icon: ImageVector? = null) {
    Row(
        Modifier.clip(RoundedCornerShape(50)).background(color.copy(alpha = 0.14f))
            .border(1.dp, color.copy(alpha = 0.35f), RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, null, tint = color, modifier = Modifier.size(13.dp).padding(end = 0.dp))
            Box(Modifier.size(5.dp))
        }
        Text(text, color = color, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, fontFamily = Hg.Mono)
    }
}

/** Texto con degradado (para títulos). */
@Composable
fun GradientTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier = modifier,
        style = androidx.compose.material3.MaterialTheme.typography.displaySmall.copy(
            brush = Brush.linearGradient(listOf(Hg.Cyan, Hg.Violet, Hg.Magenta))
        ),
    )
}
