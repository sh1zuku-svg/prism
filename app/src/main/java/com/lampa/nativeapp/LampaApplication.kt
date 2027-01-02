package com.lampa.nativeapp

import android.app.Application
import com.lampa.nativeapp.service.PrismDownloadForegroundService
import com.lampa.nativeapp.widget.LampaContinueWidgetProvider
import com.lampa.nativeapp.worker.EpisodeCheckWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class LampaApplication : Application(), coil.ImageLoaderFactory {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(
            application = this,
            currentVersionName = BuildConfig.VERSION_NAME,
            assetPrefix = "prism-",
            notificationSmallIconRes = R.mipmap.ic_launcher,
            onHistoryUpdated = { LampaContinueWidgetProvider.requestUpdate(this) },
            onEnsureDownloadService = { PrismDownloadForegroundService.ensureRunning(this) }
        )
        CoroutineScope(Dispatchers.IO).launch {
            val enabled = container.settingsRepository.currentSettings().episodeNotificationsEnabled
            EpisodeCheckWorker.schedule(this@LampaApplication, enabled)
        }
    }

    override fun newImageLoader(): coil.ImageLoader {
        return coil.ImageLoader.Builder(this)
            .okHttpClient(container.okHttpClient)
            .memoryCache {
                coil.memory.MemoryCache.Builder(this)
                    .maxSizePercent(0.25)
                    .build()
            }
            .diskCache {
                coil.disk.DiskCache.Builder()
                    .directory(cacheDir.resolve("coil_image_cache"))
                    .maxSizeBytes(128L * 1024 * 1024)
                    .build()
            }
            .crossfade(120)
            .respectCacheHeaders(false)
            .build()
    }
}
