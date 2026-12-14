package com.example.services

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.models.DownloadStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Keeps active movie & episode downloads alive while backgrounded and shows
 * a live progress notification. Automatically stops once the active queue finishes.
 */
class DownloadForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var observerStarted = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureNotificationChannel()
        val initialNotification = buildNotification(
            title = "CineVault Offline Downloads",
            content = "Preparing download...",
            progressPercent = 0,
            indeterminate = true
        )
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceCompat.startForeground(
                    this,
                    NOTIFICATION_ID,
                    initialNotification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                )
            } else {
                startForeground(NOTIFICATION_ID, initialNotification)
            }
        }

        if (!observerStarted) {
            observerStarted = true
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val engine = DownloadEngine.getInstance(applicationContext)
            serviceScope.launch {
                engine.downloads.collectLatest { items ->
                    val active = items.filter {
                        it.status == DownloadStatus.RESOLVING ||
                            it.status == DownloadStatus.QUEUED ||
                            it.status == DownloadStatus.DOWNLOADING
                    }
                    if (active.isEmpty()) {
                        ServiceCompat.stopForeground(this@DownloadForegroundService, ServiceCompat.STOP_FOREGROUND_REMOVE)
                        stopSelf()
                    } else {
                        val primary = active.first()
                        val title = if (active.size == 1) {
                            if (primary.isTv) "${primary.title} (${primary.displaySubtitle})" else primary.title
                        } else {
                            "Downloading ${active.size} videos"
                        }
                        val content = when {
                            !primary.statusNote.isNullOrBlank() && primary.progressPercent > 0 ->
                                "${primary.progressPercent}% • ${primary.statusNote}"
                            !primary.statusNote.isNullOrBlank() ->
                                primary.statusNote
                            primary.status == DownloadStatus.RESOLVING ->
                                "Resolving ${primary.resolvedQualityLabel} stream..."
                            else ->
                                "${primary.progressPercent}% • ${primary.formattedProgress}"
                        }
                        val notif = buildNotification(
                            title = title,
                            content = content,
                            progressPercent = primary.progressPercent,
                            indeterminate = primary.progressPercent <= 0
                        )
                        runCatching { manager.notify(NOTIFICATION_ID, notif) }
                    }
                }
            }
        }

        return START_NOT_STICKY
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val existing = manager.getNotificationChannel(CHANNEL_ID)
            if (existing == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "Offline Downloads",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Shows progress for downloaded movies and episodes"
                    setShowBadge(false)
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    private fun buildNotification(
        title: String,
        content: String,
        progressPercent: Int,
        indeterminate: Boolean
    ) = run {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingFlags = PendingIntent.FLAG_UPDATE_CURRENT or
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0
        val pendingIntent = PendingIntent.getActivity(this, 0, openIntent, pendingFlags)

        NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(title)
            .setContentText(content)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(pendingIntent)
            .setProgress(100, progressPercent.coerceIn(0, 100), indeterminate)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "cinevault_downloads"
        private const val NOTIFICATION_ID = 4102

        fun startIfPermitted(context: Context) {
            val appCtx = context.applicationContext
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val granted = ContextCompat.checkSelfPermission(
                    appCtx,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
                if (!granted) return
            }
            runCatching {
                ContextCompat.startForegroundService(
                    appCtx,
                    Intent(appCtx, DownloadForegroundService::class.java)
                )
            }
        }
    }
}
