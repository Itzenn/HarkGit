package com.itzenn.harkgit

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import com.itzenn.harkgit.data.ProjectStore
import com.itzenn.harkgit.data.SecureStore
import com.itzenn.harkgit.host.RepoWatcher
import com.itzenn.harkgit.host.Runtime

class HarkGitApp : Application() {
    override fun onCreate() {
        super.onCreate()
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_HOST, "Hosting activo", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Mantiene vivos tus sitios y bots"
            }
        )
        SecureStore.init(this)
        ProjectStore.init(this)
        Runtime.init(this)
        RepoWatcher.init(this)
    }

    companion object {
        const val CHANNEL_HOST = "harkgit_host"
    }
}
