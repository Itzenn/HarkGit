package com.itzenn.harkgit.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.itzenn.harkgit.data.Project
import com.itzenn.harkgit.data.ProjectType
import com.itzenn.harkgit.data.SecureStore
import com.itzenn.harkgit.github.GitHubApi
import com.itzenn.harkgit.github.Repo
import com.itzenn.harkgit.ui.components.navClearance
import com.itzenn.harkgit.ui.components.GlassCard
import com.itzenn.harkgit.ui.components.GradientTitle
import com.itzenn.harkgit.ui.components.Pill
import com.itzenn.harkgit.ui.theme.Hg
import kotlinx.coroutines.launch

private object RepoCache { var list: List<Repo> = emptyList() }

/** Adivina el runtime a partir del lenguaje principal del repo. */
fun guessType(r: Repo): ProjectType = when (r.language?.lowercase()) {
    "javascript", "typescript" -> if (r.hasPages) ProjectType.STATIC else ProjectType.NODE
    "python" -> ProjectType.PYTHON
    else -> ProjectType.STATIC
}

@Composable
fun ReposScreen(onDeploy: (Project) -> Unit) {
    val token by SecureStore.token.collectAsStateWithLifecycle()
    val login by SecureStore.login.collectAsStateWithLifecycle()
    var user by rememberSaveable { mutableStateOf(login.orEmpty()) }
    var query by rememberSaveable { mutableStateOf("") }
    var repos by remember { mutableStateOf(RepoCache.list) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    fun load() = scope.launch {
        loading = true; error = null
        runCatching { GitHubApi.repos(token, user.trim()) }
            .onSuccess { repos = it; RepoCache.list = it }
            .onFailure { error = it.message }
        loading = false
    }
    LaunchedEffect(token) { if (token != null || user.isNotBlank()) load() else { repos = emptyList(); RepoCache.list = emptyList() } }

    val shown = repos.filter { query.isBlank() || it.fullName.contains(query, true) || it.description.contains(query, true) }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 18.dp, bottom = navClearance()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            SectionLabel(if (token != null) "conectado como @$login" else "modo público")
            GradientTitle("Repos")
            Spacer(Modifier.height(10.dp))
            if (token == null) {
                OutlinedTextField(
                    value = user, onValueChange = { user = it }, singleLine = true,
                    label = { Text("Usuario de GitHub") }, placeholder = { Text("ej. octocat", color = Hg.Muted) }, modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { load() }),
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Hg.Violet, unfocusedBorderColor = Hg.Stroke),
                )
                Spacer(Modifier.height(8.dp))
            }
            OutlinedTextField(
                value = query, onValueChange = { query = it }, singleLine = true,
                leadingIcon = { Icon(Icons.Rounded.Search, null, tint = Hg.Muted) },
                placeholder = { Text("Filtrar repos…") }, modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Hg.Cyan, unfocusedBorderColor = Hg.Stroke),
            )
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${shown.size} repos", color = Hg.Muted, fontSize = 12.sp, modifier = Modifier.weight(1f))
                if (loading) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = Hg.Cyan)
                else Text("recargar", color = Hg.Cyan, fontSize = 12.sp, modifier = Modifier.clickableNoRipple { load() })
            }
            error?.let { Text("✖ $it", color = Hg.Red, fontSize = 13.sp) }
        }
        items(shown, key = { it.fullName }) { r ->
            GlassCard(Modifier.fillMaxWidth(), accent = guessType(r).accent(), corner = 22.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (r.isPrivate) { Icon(Icons.Rounded.Lock, null, tint = Hg.Amber, modifier = Modifier.size(14.dp)); Spacer(Modifier.width(4.dp)) }
                            Text(r.name, style = androidx.compose.material3.MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        if (r.description.isNotBlank()) Text(r.description, color = Hg.Muted, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    if (r.stars > 0) Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Star, null, tint = Hg.Amber, modifier = Modifier.size(14.dp))
                        Text("${r.stars}", color = Hg.Amber, fontSize = 12.sp)
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    r.language?.let { Pill(it, Hg.Violet) }
                    Pill(r.defaultBranch, Hg.Muted)
                    Spacer(Modifier.weight(1f))
                    ActionChip("Desplegar", Icons.Rounded.RocketLaunch, guessType(r).accent()) {
                        val t = guessType(r)
                        onDeploy(Project(name = r.name, repoFullName = r.fullName, branch = r.defaultBranch, type = t, isPrivate = r.isPrivate))
                    }
                }
            }
        }
    }
}

@Composable
fun Modifier.clickableNoRipple(onClick: () -> Unit): Modifier =
    this.then(
        Modifier.clickable(
            interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
            indication = null, onClick = onClick,
        )
    )
