package com.lampa.nativeapp.worker

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.lampa.nativeapp.LampaApplication
import com.lampa.nativeapp.MainActivity
import com.lampa.nativeapp.R
import com.lampa.nativeapp.data.model.MediaType
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

class EpisodeCheckWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? LampaApplication ?: return Result.success()
        val container = app.container
        val settings = container.settingsRepository.currentSettings()
        if (!settings.episodeNotificationsEnabled) return Result.success()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                applicationContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return Result.success()
        }

        ensureChannel()
        val prefs = applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val notified = prefs.getStringSet(KEY_NOTIFIED, emptySet()).orEmpty().toMutableSet()

        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val today = fmt.format(Date())
        val weekAgo = fmt.format(Date(System.currentTimeMillis() - 7L * 86_400_000L))

        // 1. Refresh tracked TV bookmarks' latest season into timetable silently (max 6 shows per run)
        val tvBookmarks = container.database.bookmarkDao().getAll()
            .filter { it.mediaType == MediaType.TV.apiValue }
            .distinctBy { it.cardId }
            .take(6)

        tvBookmarks.forEach { bm ->
            runCatching {
                val detail = container.tmdbApi.loadMediaDetail(bm.cardId, MediaType.TV)
                if (detail != null) {
                    val lastSeason = detail.seasons.maxByOrNull { it.seasonNumber }?.seasonNumber ?: 1
                    val eps = if (lastSeason > 1) {
                        container.tmdbApi.loadSeasonEpisodes(bm.cardId, lastSeason)
                    } else {
                        detail.episodes
                    }
                    container.repository.updateTimetableFromDetail(detail.copy(episodes = eps))
                }
            }
        }

        // 2. Check recently aired episodes in the last 7 days
        val recent = container.database.timetableDao().getReleasedInRange(weekAgo, today)
        var sentCount = 0
        recent.forEach { ep ->
            if (sentCount >= 3) return@forEach
            if (ep.uniqueKey !in notified) {
                postEpisodeNotification(
                    cardId = ep.cardId,
                    seriesName = ep.seriesName,
                    season = ep.seasonNumber,
                    episode = ep.episodeNumber,
                    epTitle = ep.episodeName
                )
                notified += ep.uniqueKey
                sentCount++
            }
        }

        if (sentCount > 0) {
            prefs.edit().putStringSet(KEY_NOTIFIED, notified.toList().takeLast(200).toSet()).apply()
        }
        return Result.success()
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val ch = NotificationChannel(
                CHANNEL_ID,
                "Новые серии",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Уведомления о выходе новых эпизодов отслеживаемых сериалов"
            }
            nm.createNotificationChannel(ch)
        }
    }

    private fun postEpisodeNotification(
        cardId: Int,
        seriesName: String,
        season: Int,
        episode: Int,
        epTitle: String
    ) {
        val intent = Intent(applicationContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("extra_media_type", "tv")
            putExtra("extra_card_id", cardId)
        }
        val pi = PendingIntent.getActivity(
            applicationContext,
            cardId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val text = if (epTitle.isNotBlank()) "S${season}E${episode} • $epTitle" else "Вышла серия S${season}E${episode}"
        val notif = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_prism_logo)
            .setContentTitle(seriesName)
            .setContentText(text)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()

        runCatching {
            NotificationManagerCompat.from(applicationContext).notify(cardId, notif)
        }
    }

    companion object {
        private const val WORK_NAME = "prism_episode_check"
        private const val CHANNEL_ID = "prism_episodes"
        private const val PREFS_NAME = "prism_episode_notifications"
        private const val KEY_NOTIFIED = "notified_keys"

        fun schedule(context: Context, enabled: Boolean) {
            val wm = WorkManager.getInstance(context)
            if (!enabled) {
                wm.cancelUniqueWork(WORK_NAME)
                return
            }
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val req = PeriodicWorkRequestBuilder<EpisodeCheckWorker>(6, TimeUnit.HOURS)
                .setConstraints(constraints)
                .build()
            wm.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, req)
        }

        fun runOnceNow(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val req = OneTimeWorkRequestBuilder<EpisodeCheckWorker>()
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context).enqueue(req)
        }
    }
}
