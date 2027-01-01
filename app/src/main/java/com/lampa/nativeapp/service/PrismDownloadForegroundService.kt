package com.lampa.nativeapp.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.lampa.nativeapp.LampaApplication
import com.lampa.nativeapp.MainActivity
import com.lampa.nativeapp.R
import com.lampa.nativeapp.data.remote.DownloadStatus
import com.lampa.nativeapp.data.remote.TorrentTitleParser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Foreground Service keeping background downloads alive on aggressive OEM ROMs (MIUI, HyperOS, OneUI)
 * while showing a persistent summary notification with Pause All control.
 */
class PrismDownloadForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var monitorJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val app = application as? LampaApplication
        if (app == null) {
            stopSelf()
            return START_NOT_STICKY
        }

        if (intent?.action == ACTION_PAUSE_ALL) {
            serviceScope.launch {
                app.container.downloadManager.pauseAll()
                stopSelfSafe()
            }
            return START_NOT_STICKY
        }

        ensureChannel()
        startAsForeground(activeCount = 1, queuedCount = 0, speedBytesPerSec = 0L, title = "Prism")

        if (monitorJob == null) {
            monitorJob = serviceScope.launch {
                app.container.downloadManager.observeDownloads().collectLatest { list ->
                    val downloading = list.filter { it.status == DownloadStatus.DOWNLOADING }
                    val queued = list.filter { it.status == DownloadStatus.QUEUED }
                    if (downloading.isEmpty() && queued.isEmpty()) {
                        stopSelfSafe()
                    } else {
                        val totalSpeed = downloading.sumOf { it.speedBytesPerSec }
                        val firstTitle = downloading.firstOrNull()?.title ?: queued.firstOrNull()?.title.orEmpty()
                        startAsForeground(
                            activeCount = downloading.size,
                            queuedCount = queued.size,
                            speedBytesPerSec = totalSpeed,
                            title = firstTitle
                        )
                    }
                }
            }
        }
        return START_STICKY
    }

    private fun startAsForeground(activeCount: Int, queuedCount: Int, speedBytesPerSec: Long, title: String) {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPi = PendingIntent.getActivity(
            this,
            101,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val pauseIntent = Intent(this, PrismDownloadForegroundService::class.java).apply {
            action = ACTION_PAUSE_ALL
        }
        val pausePi = PendingIntent.getService(
            this,
            102,
            pauseIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val speedText = if (speedBytesPerSec > 0L) " • ${TorrentTitleParser.formatBytes(speedBytesPerSec)}/s" else ""
        val queueText = if (queuedCount > 0) " (+$queuedCount)" else ""
        val summary = "${activeCount.coerceAtLeast(1)} активн.$queueText$speedText"

        val notif = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_prism_logo)
            .setContentTitle(title.ifBlank { "Prism" })
            .setContentText(summary)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(openPi)
            .addAction(android.R.drawable.ic_media_pause, "Пауза", pausePi)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(NOTIF_ID, notif)
        }
    }

    private fun stopSelfSafe() {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                stopForeground(STOP_FOREGROUND_REMOVE)
            } else {
                @Suppress("DEPRECATION")
                stopForeground(true)
            }
        }
        stopSelf()
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                nm.createNotificationChannel(
                    NotificationChannel(
                        CHANNEL_ID,
                        "Фоновые загрузки Prism",
                        NotificationManager.IMPORTANCE_LOW
                    ).apply {
                        description = "Поддержание загрузок при свёрнутом приложении"
                    }
                )
            }
        }
    }

    override fun onDestroy() {
        monitorJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL_ID = "prism_downloads_fg"
        private const val NOTIF_ID = 41000
        private const val ACTION_PAUSE_ALL = "com.lampa.nativeapp.ACTION_PAUSE_ALL_DOWNLOADS"

        fun ensureRunning(context: Context) {
            runCatching {
                val intent = Intent(context, PrismDownloadForegroundService::class.java)
                ContextCompat.startForegroundService(context, intent)
            }
        }
    }
}
