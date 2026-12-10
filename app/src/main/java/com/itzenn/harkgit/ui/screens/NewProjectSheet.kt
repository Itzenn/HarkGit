package com.itzenn.harkgit.ui.screens

import androidx.compose.foundation.layout.Arrangement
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

            SectionLabel("runtime")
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

            Spacer(Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ActionChip("Guardar", Icons.Rounded.Save, Hg.Cyan, enabled = valid) { onSaved(build(), false) }
                ActionChip("Guardar y desplegar", Icons.Rounded.RocketLaunch, Hg.Lime, filled = true, enabled = valid) { onSaved(build(), true) }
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
