package com.itzenn.harkgit.host

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.itzenn.harkgit.HarkGitApp
import com.itzenn.harkgit.MainActivity
import com.itzenn.harkgit.R

/**
 * Servicio en primer plano: mantiene vivo el proceso de la app (y por ende los
 * servidores estáticos) mientras haya proyectos activos.
 */
class HostService : Service() {
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelfSafely(); return START_NOT_STICKY
        }
        val n = notification(intent?.getStringExtra(EXTRA_TEXT) ?: "Preparando…")
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIF_ID, n)
        }
        if (wakeLock == null) {
            wakeLock = getSystemService(PowerManager::class.java)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "HarkGit:host")
                .apply { setReferenceCounted(false); acquire() }
        }
        return START_STICKY
    }

    private fun stopSelfSafely() {
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        wakeLock?.let { if (it.isHeld) it.release() }
        super.onDestroy()
    }

    private fun notification(text: String): Notification {
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val stop = PendingIntent.getService(
            this, 1, Intent(this, HostService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, HarkGitApp.CHANNEL_HOST)
            .setSmallIcon(R.drawable.ic_stat_harkgit)
            .setContentTitle("HarkGit está sirviendo")
            .setContentText(text)
            .setColor(0xFF7CF7FF.toInt())
            .setOngoing(true)
            .setContentIntent(open)
            .addAction(0, "Ocultar", stop)
            .build()
    }

    companion object {
        private const val NOTIF_ID = 42
        private const val ACTION_STOP = "harkgit.stop"
        private const val EXTRA_TEXT = "text"

        fun update(ctx: Context, text: String) {
            val i = Intent(ctx, HostService::class.java).putExtra(EXTRA_TEXT, text)
            runCatching { ContextCompat.startForegroundService(ctx, i) }
        }

        fun stop(ctx: Context) {
            runCatching { ctx.startService(Intent(ctx, HostService::class.java).setAction(ACTION_STOP)) }
        }
    }
}
