package com.itzenn.harkgit.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import com.itzenn.harkgit.data.SecureStore
import com.itzenn.harkgit.github.CommandDetector
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.itzenn.harkgit.data.Project
import com.itzenn.harkgit.data.ProjectStore
import com.itzenn.harkgit.data.ProjectType
import com.itzenn.harkgit.ui.components.GradientTitle
import com.itzenn.harkgit.ui.theme.Hg

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewProjectSheet(initial: Project?, onDismiss: () -> Unit, onSaved: (Project, Boolean) -> Unit) {
    val editing = initial != null && ProjectStore.get(initial.id) != null
    var repo by remember { mutableStateOf(initial?.repoFullName.orEmpty()) }
    var branch by remember { mutableStateOf(initial?.branch ?: "main") }
    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var type by remember { mutableStateOf(initial?.type ?: ProjectType.STATIC) }
    var port by remember { mutableStateOf((initial?.port ?: type.defaultPort).toString()) }
    var install by remember { mutableStateOf(initial?.installCmd ?: type.defaultInstall) }
    var start by remember { mutableStateOf(initial?.startCmd ?: type.defaultStart) }
    var root by remember { mutableStateOf(initial?.root.orEmpty()) }
    var confirmed by remember { mutableStateOf(editing) }
    var detecting by remember { mutableStateOf(false) }
    var notes by remember { mutableStateOf<List<String>>(emptyList()) }
    val scope = rememberCoroutineScope()

    fun detect() = scope.launch {
        detecting = true
        runCatching { CommandDetector.detect(repo.trim(), branch.trim(), SecureStore.token.value) }
            .onSuccess { d ->
                type = d.type; install = d.install; start = d.start; root = d.root
                port = (d.port ?: d.type.defaultPort).toString()
                notes = listOf("Comandos sugeridos a partir del repo. Verifícalos con su guía oficial.") + d.notes
            }
            .onFailure { notes = listOf("✖ No se pudo analizar el repo: ${it.message}") }
        detecting = false
    }
    LaunchedEffect(Unit) { if (!editing && repo.isNotBlank()) detect() }

    val valid = Regex("^[\\w.-]+/[\\w.-]+$").matches(repo.trim()) && branch.isNotBlank() &&
        (port.toIntOrNull() ?: 0) in 1024..65535 && (type == ProjectType.STATIC || start.isNotBlank())

    fun build() = (initial ?: Project(name = "", repoFullName = "", type = type)).copy(
        name = name.ifBlank { repo.substringAfter('/') }.trim(),
        repoFullName = repo.trim(),
        branch = branch.trim(),
        type = type,
        port = port.toIntOrNull() ?: type.defaultPort,
        installCmd = install.trim(),
        startCmd = start.trim(),
        root = root.trim().trim('/'),
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Hg.Deep,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp).imePadding().navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SectionLabel(if (editing) "editar proyecto" else "nuevo despliegue")
            GradientTitle(if (editing) name.ifBlank { "Proyecto" } else "Despliega")

            Field("Repositorio (dueño/repo)", repo) { repo = it.trim() }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Field("Rama", branch, Modifier.weight(1f)) { branch = it }
                Field("Puerto", port, Modifier.weight(1f), KeyboardType.Number) { port = it.filter(Char::isDigit).take(5) }
            }
            Field("Nombre visible", name, placeholder = repo.substringAfter('/', "")) { name = it }

            Row(verticalAlignment = Alignment.CenterVertically) {
                SectionLabel("runtime", Modifier.weight(1f))
                if (detecting) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = Hg.Cyan)
                else ActionChip("Detectar comandos", Icons.Rounded.AutoAwesome, Hg.Cyan, enabled = repo.contains('/')) { detect() }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ProjectType.entries.forEach { t ->
                    FilterChip(
                        selected = type == t,
                        onClick = {
                            if (type != t) {
                                // Si el usuario no cambió los valores por defecto, se ajustan al nuevo runtime.
                                if (port == type.defaultPort.toString()) port = t.defaultPort.toString()
                                if (install == type.defaultInstall) install = t.defaultInstall
                                if (start == type.defaultStart) start = t.defaultStart
                                type = t
                            }
                        },
                        label = { Text(t.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = t.accent().copy(alpha = 0.22f),
                            selectedLabelColor = t.accent(),
                        ),
                    )
                }
            }
            if (type == ProjectType.STATIC) {
                Field("Carpeta a servir (vacío = raíz; ej. dist, docs)", root) { root = it }
                Text("Se sirve directo desde HarkGit, sin Termux.", color = Hg.Muted, fontSize = 12.sp)
            } else {
                Field("Instalación", install, mono = true) { install = it }
                Field("Comando de inicio (usa \$PORT)", start, mono = true) { start = it }
                Text("Corre en Termux dentro de ~/harkgit/. Tu app debe escuchar en \$PORT.", color = Hg.Muted, fontSize = 12.sp)
            }

            notes.forEach { n ->
                Text("• $n", color = if (n.startsWith("✖")) Hg.Red else Hg.Cyan.copy(alpha = 0.85f), fontSize = 12.sp)
            }
            if (type != ProjectType.STATIC) {
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Hg.Amber.copy(alpha = 0.10f))
                        .border(1.dp, Hg.Amber.copy(alpha = 0.4f), RoundedCornerShape(18.dp)).padding(14.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Warning, null, tint = Hg.Amber, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Antes de desplegar", color = Hg.Amber, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Asegúrate de que «Instalación» y «Comando de inicio» sean los que indica la guía oficial del repo " +
                            "(README). Un comando equivocado puede fallar a medias, instalar paquetes de más o dejar el proyecto roto.",
                        color = Hg.Text.copy(alpha = 0.85f), fontSize = 12.sp, lineHeight = 17.sp,
                    )
                    Row(
                        Modifier.padding(top = 6.dp).clickable { confirmed = !confirmed },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = confirmed, onCheckedChange = { confirmed = it },
                            colors = CheckboxDefaults.colors(checkedColor = Hg.Amber, checkmarkColor = Hg.Void),
                        )
                        Text("Revisé la guía del repo y los comandos son correctos", color = Hg.Text, fontSize = 13.sp)
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
            val canDeploy = valid && (type == ProjectType.STATIC || confirmed)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ActionChip("Guardar", Icons.Rounded.Save, Hg.Cyan, enabled = valid) { onSaved(build(), false) }
                ActionChip("Guardar y desplegar", Icons.Rounded.RocketLaunch, Hg.Lime, filled = true, enabled = canDeploy) { onSaved(build(), true) }
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
private fun Field(
    label: String,
    value: String,
    modifier: Modifier = Modifier.fillMaxWidth(),
    keyboard: KeyboardType = KeyboardType.Text,
    mono: Boolean = false,
    placeholder: String = "",
    onChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        placeholder = { if (placeholder.isNotEmpty()) Text(placeholder, color = Hg.Muted) },
        singleLine = true,
        modifier = modifier,
        textStyle = TextStyle(fontFamily = if (mono) Hg.Mono else null, fontSize = 14.sp, color = Hg.Text),
        keyboardOptions = KeyboardOptions(keyboardType = keyboard),
        shape = RoundedCornerShape(16.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = Hg.Cyan,
            unfocusedBorderColor = Hg.Stroke,
            focusedLabelColor = Hg.Cyan,
            cursorColor = Hg.Cyan,
        ),
    )
}
