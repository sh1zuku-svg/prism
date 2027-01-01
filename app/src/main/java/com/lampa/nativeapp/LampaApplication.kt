package com.lampa.nativeapp

import android.app.Application
import com.lampa.nativeapp.data.local.LampaDatabase
import com.lampa.nativeapp.data.local.SettingsRepository
import com.lampa.nativeapp.data.remote.AppUpdater
import com.lampa.nativeapp.data.remote.CubApi
import com.lampa.nativeapp.data.remote.LampaMirrors
import com.lampa.nativeapp.data.remote.TmdbApi
import com.lampa.nativeapp.data.remote.TorrServerClient
import com.lampa.nativeapp.data.remote.TorrentParserClient
import com.lampa.nativeapp.data.repository.LampaRepository
import com.lampa.nativeapp.plugin.PluginBridge
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

data class PlaybackEpisodeItem(
    val title: String,
    val streamUrl: String,
    val season: Int,
    val episode: Int,
    val fileIndex: Int = -1
)

data class PlaybackQueueContext(
    val torrHash: String = "",
    val items: List<PlaybackEpisodeItem> = emptyList(),
    val currentIndex: Int = 0
)

class AppContainer(application: Application) {
    val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .dispatcher(
            okhttp3.Dispatcher().apply {
                maxRequests = 64
                maxRequestsPerHost = 12
            }
        )
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(25, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    val database: LampaDatabase = LampaDatabase.create(application)
    val settingsRepository = SettingsRepository(application, json)
    val mirrors = LampaMirrors(okHttpClient, settingsRepository)
    val tmdbApi = TmdbApi(okHttpClient, json, settingsRepository)
    val cubApi = CubApi(okHttpClient, json, settingsRepository, mirrors, tmdbApi)
    val ratingsApi = com.lampa.nativeapp.data.remote.RatingsApi(okHttpClient, json)
    val repository = LampaRepository(database, settingsRepository, tmdbApi, cubApi, json) {
        com.lampa.nativeapp.widget.LampaContinueWidgetProvider.requestUpdate(application)
    }
    val torrentParser = TorrentParserClient(okHttpClient, json, settingsRepository, database.viewedTorrentDao())
    val torrServer = TorrServerClient(okHttpClient, json, settingsRepository)
    val pluginBridge = PluginBridge(application, okHttpClient, json)
    val appUpdater = AppUpdater(application, okHttpClient, json)
    val trackerSync = com.lampa.nativeapp.data.remote.TrackerSyncClient(okHttpClient, json)
    val dlnaCast = com.lampa.nativeapp.data.remote.DlnaCastClient(okHttpClient)
    val downloadManager = com.lampa.nativeapp.data.remote.PrismDownloadManager(
        context = application,
        okHttpClient = okHttpClient,
        downloadDao = database.downloadDao(),
        settingsRepository = settingsRepository,
        json = json
    )

    @Volatile
    var activePlaybackQueue: PlaybackQueueContext? = null

    @Volatile
    var isInPlayerScreen: Boolean = false

    @Volatile
    var suppressAutoPipOnce: Boolean = false

    @Volatile
    var pendingDownloadPluginRequest: ((com.lampa.nativeapp.plugin.PluginPlayRequest) -> Unit)? = null
}

class LampaApplication : Application(), coil.ImageLoaderFactory {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
            val enabled = container.settingsRepository.currentSettings().episodeNotificationsEnabled
            com.lampa.nativeapp.worker.EpisodeCheckWorker.schedule(this@LampaApplication, enabled)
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
