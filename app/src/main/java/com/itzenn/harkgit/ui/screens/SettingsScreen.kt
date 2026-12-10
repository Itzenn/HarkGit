package com.itzenn.harkgit.ui.screens

import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Logout
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.itzenn.harkgit.data.SecureStore
import com.itzenn.harkgit.github.GitHubApi
import com.itzenn.harkgit.termux.TermuxBridge
import com.itzenn.harkgit.ui.components.GlassCard
import com.itzenn.harkgit.ui.components.GradientTitle
import com.itzenn.harkgit.ui.theme.Hg
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen() {
    val ctx = LocalContext.current
    val login by SecureStore.login.collectAsStateWithLifecycle()
    var tokenInput by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf<String?>(null) }
    var tick by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()

    // Se recalcula al tocar "Revisar"
    val installed = remember(tick) { TermuxBridge.isInstalled(ctx) }
    val perm = remember(tick) { TermuxBridge.hasPermission(ctx) }
    val battery = remember(tick) {
        ctx.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(ctx.packageName)
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(start = 18.dp, end = 18.dp, top = 18.dp, bottom = 120.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        SectionLabel("configuración")
        GradientTitle("Ajustes")

        GlassCard(Modifier.fillMaxWidth(), accent = Hg.Violet) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Key, null, tint = Hg.Violet)
                Spacer(Modifier.width(8.dp))
                Text("Cuenta de GitHub", style = androidx.compose.material3.MaterialTheme.typography.titleMedium)
            }
            Spacer(Modifier.height(8.dp))
            if (login != null) {
                Text("Conectado como @$login", color = Hg.Lime)
                Spacer(Modifier.height(10.dp))
                ActionChip("Cerrar sesión", Icons.Rounded.Logout, Hg.Red) { SecureStore.setAccount(null, null) }
            } else {
                Text(
                    "Pega un token personal (fine-grained con Contents: read, o clásico con repo) para ver y desplegar tus repos privados.",
                    color = Hg.Muted, fontSize = 13.sp,
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = tokenInput, onValueChange = { tokenInput = it.trim() }, singleLine = true,
                    label = { Text("ghp_… / github_pat_…") }, modifier = Modifier.fillMaxWidth(),
                    visualTransformation = PasswordVisualTransformation(), shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Hg.Violet, unfocusedBorderColor = Hg.Stroke),
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ActionChip("Conectar", Icons.Rounded.Key, Hg.Violet, filled = true, enabled = tokenInput.length > 20) {
                        scope.launch {
                            msg = "Verificando…"
                            runCatching { GitHubApi.me(tokenInput) }
                                .onSuccess { SecureStore.setAccount(tokenInput, it); tokenInput = ""; msg = null }
                                .onFailure { msg = "✖ ${it.message}" }
                        }
                    }
                    ActionChip("Crear token", Icons.Rounded.OpenInNew, Hg.Muted) {
                        ctx.openUrl("https://github.com/settings/personal-access-tokens/new")
                    }
                }
                msg?.let { Text(it, color = if (it.startsWith("✖")) Hg.Red else Hg.Muted, fontSize = 12.sp) }
            }
        }

        GlassCard(Modifier.fillMaxWidth(), accent = Hg.Lime) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Puente Termux", style = androidx.compose.material3.MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                ActionChip("Revisar", Icons.Rounded.Refresh, Hg.Lime) { tick++ }
            }
            Spacer(Modifier.height(10.dp))
            Check("Termux instalado (F-Droid o GitHub)", installed)
            Check("Permiso RUN_COMMAND concedido a HarkGit", perm)
            Check("Sin optimización de batería", battery)
            Spacer(Modifier.height(10.dp))
            Text("Pega esto una vez en Termux:", color = Hg.Muted, fontSize = 13.sp)
            Spacer(Modifier.height(6.dp))
            Text(
                TermuxBridge.SETUP_SNIPPET, color = Hg.Lime, fontFamily = Hg.Mono, fontSize = 11.sp, lineHeight = 16.sp,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Hg.Void.copy(alpha = .8f)).padding(12.dp),
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ActionChip("Copiar", Icons.Rounded.ContentCopy, Hg.Lime, filled = true) { ctx.copy(TermuxBridge.SETUP_SNIPPET) }
                ActionChip("Abrir Termux", Icons.Rounded.OpenInNew, Hg.Cyan, enabled = installed) { TermuxBridge.openTermux(ctx) }
            }
            if (!perm && installed) {
                Spacer(Modifier.height(8.dp))
                ActionChip("Dar permiso en Ajustes", Icons.Rounded.OpenInNew, Hg.Amber) {
                    ctx.startActivity(
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}"))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                }
            }
            if (!battery) {
                Spacer(Modifier.height(8.dp))
                ActionChip("Quitar límite de batería", Icons.Rounded.BatteryChargingFull, Hg.Amber) {
                    runCatching {
                        ctx.startActivity(
                            Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${ctx.packageName}"))
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    }
                }
            }
        }

        GlassCard(Modifier.fillMaxWidth(), accent = Hg.Magenta) {
            Text("HarkGit 0.1.0", style = androidx.compose.material3.MaterialTheme.typography.titleMedium)
            Text("Fundada por Abry junto a Hark. Tu teléfono, tus repos, tu servidor.", color = Hg.Muted, fontSize = 13.sp)
        }
    }
}

@Composable
private fun Check(label: String, ok: Boolean) {
    Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(
            if (ok) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked, null,
            tint = if (ok) Hg.Lime else Hg.Muted, modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(label, color = if (ok) Hg.Text else Hg.Muted, fontSize = 14.sp)
    }
}
