package com.lampa.nativeapp.tv

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.lampa.nativeapp.AppContainer
import com.lampa.nativeapp.tv.channels.TvHomeChannelSync
import com.lampa.nativeapp.tv.remote.TvRemoteBus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class TvApplication : Application(), ImageLoaderFactory {
    lateinit var container: AppContainer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var channelSyncJob: Job? = null

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(
            application = this,
            currentVersionName = BuildConfig.VERSION_NAME,
            assetPrefix = "prism-tv-",
            notificationSmallIconRes = R.mipmap.ic_launcher,
            onHistoryUpdated = { scheduleChannelSync() }
        )

        appScope.launch {
            container.settingsRepository.settingsFlow
                .map { it.tvLanReceiverEnabled }
                .distinctUntilChanged()
                .collect { enabled ->
                    if (enabled) TvRemoteBus.ensureStarted(container)
                    else TvRemoteBus.stop()
                }
        }

        appScope.launch {
            container.settingsRepository.settingsFlow
                .map { it.tvChannelSyncEnabled }
                .distinctUntilChanged()
                .collect { enabled ->
                    if (enabled) TvHomeChannelSync.sync(this@TvApplication, container)
                    else TvHomeChannelSync.clear(this@TvApplication)
                }
        }
    }

    fun scheduleChannelSync() {
        channelSyncJob?.cancel()
        channelSyncJob = appScope.launch {
            delay(800L)
            TvHomeChannelSync.sync(this@TvApplication, container)
        }
    }

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .okHttpClient(container.okHttpClient)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.25)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("coil_image_cache"))
                    .maxSizeBytes(128L * 1024 * 1024)
                    .build()
            }
            .crossfade(120)
            .respectCacheHeaders(false)
            .build()
    }
}
