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
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.SystemUpdate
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
import com.itzenn.harkgit.host.RepoWatcher
import com.itzenn.harkgit.host.SetupStep
import com.itzenn.harkgit.host.TermuxSetup
import com.itzenn.harkgit.host.Updater
import com.itzenn.harkgit.termux.TermuxBridge
import com.itzenn.harkgit.ui.components.navClearance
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
    val termuxStep by TermuxSetup.step.collectAsStateWithLifecycle()
    val battery = remember(tick) {
        ctx.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(ctx.packageName)
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(start = 18.dp, end = 18.dp, top = 18.dp, bottom = navClearance()),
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
                    "Pega un token personal para ver y desplegar tus repos privados. Sirven los clásicos (ghp_…, con permiso repo) " +
                        "y los fine-grained (github_pat_…, con Contents: read).",
                    color = Hg.Muted, fontSize = 13.sp,
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = tokenInput, onValueChange = { tokenInput = it.filterNot(Char::isWhitespace) }, singleLine = true,
                    label = { Text("ghp_… / github_pat_…") }, modifier = Modifier.fillMaxWidth(),
                    supportingText = {
                        val kind = GitHubApi.tokenKind(tokenInput)
                        if (tokenInput.isNotEmpty()) Text(kind?.let { "Token $it detectado" } ?: "Formato no reconocido", color = if (kind != null) Hg.Lime else Hg.Amber)
                    },
                    visualTransformation = PasswordVisualTransformation(), shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Hg.Violet, unfocusedBorderColor = Hg.Stroke),
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ActionChip("Conectar", Icons.Rounded.Key, Hg.Violet, filled = true, enabled = tokenInput.length >= 36) {
                        scope.launch {
                            msg = "Verificando…"
                            runCatching { GitHubApi.me(tokenInput) }
                                .onSuccess { SecureStore.setAccount(tokenInput, it); tokenInput = ""; msg = null }
                                .onFailure {
                                    msg = if (it is com.itzenn.harkgit.github.GitHubException && it.code == 401)
                                        "✖ GitHub rechazó el token (vencido, revocado o mal copiado)" else "✖ ${it.message}"
                                }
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
                ActionChip("Revisar", Icons.Rounded.Refresh, Hg.Lime) { tick++; TermuxSetup.recheck(ctx) }
            }
            Spacer(Modifier.height(10.dp))
            Check("Termux instalado (F-Droid o GitHub)", installed)
            Check("Permiso RUN_COMMAND concedido a HarkGit", perm)
            Check("Termux listo (herramientas instaladas)", termuxStep == SetupStep.READY)
            Check("Sin optimización de batería", battery)
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ActionChip(
                    if (termuxStep == SetupStep.READY) "Actualizar Termux" else "Preparar Termux",
                    Icons.Rounded.Build, Hg.Lime, filled = true,
                ) { if (termuxStep == SetupStep.READY) TermuxSetup.runSetup(ctx) else TermuxSetup.open() }
                ActionChip("Abrir Termux", Icons.Rounded.OpenInNew, Hg.Cyan, enabled = installed) { TermuxBridge.openTermux(ctx) }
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

        GlassCard(Modifier.fillMaxWidth(), accent = Hg.Cyan) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.SystemUpdate, null, tint = Hg.Cyan)
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text("Actualizaciones", style = androidx.compose.material3.MaterialTheme.typography.titleMedium)
                    Text("Versión instalada ${Updater.current}", color = Hg.Muted, fontSize = 12.sp, fontFamily = Hg.Mono)
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ActionChip("Buscar actualización", Icons.Rounded.SystemUpdate, Hg.Cyan, filled = true) { Updater.check(manual = true) }
                ActionChip("Revisar repos", Icons.Rounded.Refresh, Hg.Violet) { RepoWatcher.refresh() }
            }
        }

        GlassCard(Modifier.fillMaxWidth(), accent = Hg.Magenta) {
            Text("HarkGit ${Updater.current}", style = androidx.compose.material3.MaterialTheme.typography.titleMedium)
            Text("Construida por Hark y Lenoxlkz.", color = Hg.Muted, fontSize = 13.sp)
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
