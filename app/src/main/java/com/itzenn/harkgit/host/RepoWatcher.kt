package com.itzenn.harkgit.host

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.itzenn.harkgit.MainActivity
import com.itzenn.harkgit.R
import com.itzenn.harkgit.data.ProjectStore
import com.itzenn.harkgit.data.SecureStore
import com.itzenn.harkgit.github.GitHubApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class RepoUpdate(val sha: String, val message: String, val date: String)

/** Revisa periódicamente si las ramas desplegadas tienen commits nuevos. */
object RepoWatcher {
    private const val CHANNEL = "harkgit_updates"
    private const val INTERVAL_MS = 20 * 60_000L

    private lateinit var app: Context
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _updates = MutableStateFlow<Map<String, RepoUpdate>>(emptyMap())
    val updates: StateFlow<Map<String, RepoUpdate>> = _updates.asStateFlow()
    private val _checking = MutableStateFlow(false)
    val checking: StateFlow<Boolean> = _checking.asStateFlow()
    private val notified = mutableSetOf<String>()

    fun init(ctx: Context) {
        app = ctx.applicationContext
        app.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, "Actualizaciones de repos", NotificationManager.IMPORTANCE_DEFAULT)
        )
        scope.launch {
            delay(4_000)
            while (true) { checkNow(); delay(INTERVAL_MS) }
        }
    }

    fun clear(id: String) = _updates.update { it - id }

    fun refresh() { scope.launch { checkNow() } }

    private suspend fun checkNow() {
        if (_checking.value) return
        _checking.value = true
        try {
            val token = SecureStore.token.value
            for (p in ProjectStore.projects.value) {
                val deployed = p.deployedSha ?: continue
                val c = runCatching { GitHubApi.latestCommit(p.repoFullName, p.branch, token) }.getOrNull() ?: continue
                if (c.sha.startsWith(deployed) || deployed.startsWith(c.sha.take(deployed.length))) {
                    clear(p.id)
                } else {
                    val u = RepoUpdate(c.sha.take(7), c.message, c.date)
                    _updates.update { it + (p.id to u) }
                    if (notified.add("${p.id}:${u.sha}")) notify(p.name, u, p.id.hashCode())
                }
            }
        } finally {
            _checking.value = false
        }
    }

    private fun notify(name: String, u: RepoUpdate, id: Int) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(app, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val open = PendingIntent.getActivity(
            app, id, Intent(app, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = NotificationCompat.Builder(app, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_harkgit)
            .setContentTitle("$name tiene una actualización")
            .setContentText("${u.sha} · ${u.message.lineSequence().firstOrNull().orEmpty()}  — redespliega para aplicarla")
            .setColor(0xFFB388FF.toInt())
            .setAutoCancel(true)
            .setContentIntent(open)
            .build()
        app.getSystemService(NotificationManager::class.java).notify(1000 + (id and 0xFFFF), n)
    }
}
