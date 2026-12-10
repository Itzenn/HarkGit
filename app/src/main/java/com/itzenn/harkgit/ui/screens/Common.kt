package com.itzenn.harkgit.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.itzenn.harkgit.ui.theme.Hg

fun Context.copy(text: String, label: String = "HarkGit") {
    getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText(label, text))
    Toast.makeText(this, "Copiado", Toast.LENGTH_SHORT).show()
}

fun Context.openUrl(url: String) {
    runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

/** Botón de acción compacto con brillo. */
@Composable
fun ActionChip(
    text: String,
    icon: ImageVector,
    color: Color = Hg.Cyan,
    filled: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(16.dp)
    val alpha = if (enabled) 1f else 0.4f
    Row(
        Modifier
            .clip(shape)
            .background(
                if (filled) Brush.linearGradient(listOf(color, color.copy(alpha = 0.7f)))
                else Brush.linearGradient(listOf(color.copy(alpha = 0.12f), color.copy(alpha = 0.05f)))
            )
            .border(1.dp, color.copy(alpha = 0.4f * alpha), shape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(icon, null, tint = (if (filled) Hg.Void else color).copy(alpha = alpha), modifier = Modifier.size(17.dp))
        Text(
            text, color = (if (filled) Hg.Void else color).copy(alpha = alpha),
            fontSize = 13.sp, fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text.uppercase(), modifier = modifier, color = Hg.Muted,
        fontFamily = Hg.Mono, fontSize = 11.sp, letterSpacing = 2.sp,
    )
}
