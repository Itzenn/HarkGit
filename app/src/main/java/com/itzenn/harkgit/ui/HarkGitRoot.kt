package com.itzenn.harkgit.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.FolderCopy
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.itzenn.harkgit.data.Project
import com.itzenn.harkgit.data.ProjectStore
import com.itzenn.harkgit.host.Runtime
import com.itzenn.harkgit.termux.TermuxBridge
import com.itzenn.harkgit.ui.components.AuroraBackground
import com.itzenn.harkgit.host.LiveTasks
import com.itzenn.harkgit.host.TermuxSetup
import com.itzenn.harkgit.host.Updater
import com.itzenn.harkgit.ui.screens.LiveTaskMini
import com.itzenn.harkgit.ui.screens.LiveTaskSheet
import com.itzenn.harkgit.ui.screens.TermuxSetupSheet
import com.itzenn.harkgit.ui.screens.UpdateDialog
import com.itzenn.harkgit.ui.screens.ConsoleScreen
import com.itzenn.harkgit.ui.screens.NewProjectSheet
import com.itzenn.harkgit.ui.screens.ProjectDetailScreen
import com.itzenn.harkgit.ui.screens.ProjectsScreen
import com.itzenn.harkgit.ui.screens.ReposScreen
import com.itzenn.harkgit.ui.screens.SettingsScreen
import com.itzenn.harkgit.ui.theme.Hg

enum class Tab(val label: String, val icon: ImageVector) {
    PROJECTS("Hosting", Icons.Rounded.Dashboard),
    REPOS("Repos", Icons.Rounded.FolderCopy),
    CONSOLE("Consola", Icons.Rounded.Terminal),
    SETTINGS("Ajustes", Icons.Rounded.Tune),
}

@Composable
fun HarkGitRoot() {
    val ctx = LocalContext.current
    var tab by rememberSaveable { mutableStateOf(Tab.PROJECTS) }
    var detailId by rememberSaveable { mutableStateOf<String?>(null) }
    var draft by remember { mutableStateOf<Project?>(null) }
    var showNew by remember { mutableStateOf(false) }

    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { }
    LaunchedEffect(Unit) {
        val perms = buildList {
            if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
            if (TermuxBridge.isInstalled(ctx) && !TermuxBridge.hasPermission(ctx)) add(TermuxBridge.PERMISSION)
        }
        if (perms.isNotEmpty()) permLauncher.launch(perms.toTypedArray())
        ProjectStore.projects.value.forEach { Runtime.probe(it) }
        TermuxSetup.recheck(ctx)
        Updater.check(manual = false)
    }
    val liveTask by LiveTasks.task.collectAsStateWithLifecycle()
    val liveVisible by LiveTasks.visible.collectAsStateWithLifecycle()
    val setupOpen by TermuxSetup.sheet.collectAsStateWithLifecycle()
    val updateOpen by Updater.dialog.collectAsStateWithLifecycle()

    BackHandler(enabled = detailId != null || tab != Tab.PROJECTS) {
        if (detailId != null) detailId = null else tab = Tab.PROJECTS
    }

    AuroraBackground {
        Box(Modifier.fillMaxSize().statusBarsPadding()) {
            AnimatedContent(
                targetState = detailId to tab,
                transitionSpec = {
                    (fadeIn() + slideInHorizontally { it / 8 }) togetherWith (fadeOut() + slideOutHorizontally { -it / 8 })
                },
                label = "screen",
            ) { (id, t) ->
                if (id != null) {
                    ProjectDetailScreen(projectId = id, onBack = { detailId = null }, onEdit = { draft = it; showNew = true })
                } else when (t) {
                    Tab.PROJECTS -> ProjectsScreen(
                        onOpen = { detailId = it.id },
                        onNew = { draft = null; showNew = true },
                    )
                    Tab.REPOS -> ReposScreen(onDeploy = { draft = it; showNew = true })
                    Tab.CONSOLE -> ConsoleScreen()
                    Tab.SETTINGS -> SettingsScreen()
                }
            }

            Column(
                Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val t = liveTask
                if (t != null && !liveVisible) {
                    LiveTaskMini(t)
                    Spacer(Modifier.height(10.dp))
                }
                if (detailId == null) FloatingNav(current = tab, onSelect = { tab = it })
            }
        }
    }

    liveTask?.let { if (liveVisible) LiveTaskSheet(it) }
    if (setupOpen) TermuxSetupSheet()
    if (updateOpen) UpdateDialog()

    if (showNew) {
        NewProjectSheet(
            initial = draft,
            onDismiss = { showNew = false },
            onSaved = { p, startNow ->
                showNew = false
                ProjectStore.upsert(p)
                if (startNow) Runtime.start(p)
                tab = Tab.PROJECTS
            },
        )
    }
}

@Composable
private fun FloatingNav(current: Tab, onSelect: (Tab) -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(32.dp)
    Row(
        modifier
            .clip(shape)
            .background(Hg.Deep.copy(alpha = 0.88f))
            .border(1.dp, Brush.horizontalGradient(listOf(Hg.Cyan.copy(alpha = .5f), Hg.Violet.copy(alpha = .5f), Hg.Magenta.copy(alpha = .4f))), shape)
            .padding(6.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Tab.entries.forEach { t ->
            val selected = t == current
            val w by animateDpAsState(if (selected) 118.dp else 52.dp, spring(dampingRatio = 0.7f), label = "w")
            Row(
                Modifier
                    .width(w).height(48.dp)
                    .clip(RoundedCornerShape(26.dp))
                    .background(
                        if (selected) Brush.linearGradient(listOf(Hg.Cyan, Hg.Violet))
                        else Brush.linearGradient(listOf(Hg.Deep.copy(alpha = 0f), Hg.Deep.copy(alpha = 0f)))
                    )
                    .clickable(remember { MutableInteractionSource() }, null) { onSelect(t) },
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(t.icon, t.label, tint = if (selected) Hg.Void else Hg.Muted, modifier = Modifier.size(22.dp))
                if (selected) {
                    Spacer(Modifier.width(6.dp))
                    AnimatedContent(t, transitionSpec = { scaleIn() togetherWith fadeOut() }, label = "lbl") {
                        Text(it.label, color = Hg.Void, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1)
                    }
                }
            }
        }
    }
}
