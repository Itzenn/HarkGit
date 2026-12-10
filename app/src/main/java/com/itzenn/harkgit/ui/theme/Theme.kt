package com.itzenn.harkgit.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object Hg {
    val Void = Color(0xFF07060D)
    val Deep = Color(0xFF0E0C1A)
    val Cyan = Color(0xFF7CF7FF)
    val Violet = Color(0xFFB388FF)
    val Lime = Color(0xFFC6FF5E)
    val Magenta = Color(0xFFFF5EC8)
    val Amber = Color(0xFFFFC857)
    val Red = Color(0xFFFF5E7A)
    val Text = Color(0xFFF2F0FF)
    val Muted = Color(0xFF9A96B8)
    val Glass = Color(0x14FFFFFF)
    val GlassStrong = Color(0x22FFFFFF)
    val Stroke = Color(0x26FFFFFF)
    val Mono = FontFamily.Monospace
}

private val scheme = darkColorScheme(
    primary = Hg.Cyan,
    onPrimary = Hg.Void,
    secondary = Hg.Violet,
    onSecondary = Hg.Void,
    tertiary = Hg.Lime,
    background = Hg.Void,
    onBackground = Hg.Text,
    surface = Hg.Deep,
    onSurface = Hg.Text,
    surfaceVariant = Color(0xFF1A1730),
    onSurfaceVariant = Hg.Muted,
    surfaceContainerHigh = Color(0xFF16132A),
    surfaceContainer = Color(0xFF120F22),
    outline = Hg.Stroke,
    error = Hg.Red,
)

private val type = Typography(
    displaySmall = TextStyle(fontWeight = FontWeight.Black, fontSize = 40.sp, letterSpacing = (-1.5).sp, lineHeight = 42.sp),
    headlineSmall = TextStyle(fontWeight = FontWeight.ExtraBold, fontSize = 24.sp, letterSpacing = (-0.5).sp),
    titleLarge = TextStyle(fontWeight = FontWeight.Bold, fontSize = 20.sp, letterSpacing = (-0.3).sp),
    titleMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 16.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    labelSmall = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 11.sp, letterSpacing = 0.8.sp),
)

@Composable
fun HarkGitTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = scheme, typography = type, content = content)
}
