package com.lampa.nativeapp

import android.app.Application
import com.lampa.nativeapp.data.local.LampaDatabase
import com.lampa.nativeapp.data.local.SettingsRepository
import com.lampa.nativeapp.data.remote.AppUpdater
import com.lampa.nativeapp.data.remote.CubApi
import com.lampa.nativeapp.data.remote.DlnaCastClient
import com.lampa.nativeapp.data.remote.LampaMirrors
import com.lampa.nativeapp.data.remote.PrismDownloadManager
import com.lampa.nativeapp.data.remote.RatingsApi
import com.lampa.nativeapp.data.remote.TmdbApi
import com.lampa.nativeapp.data.remote.TorrServerClient
import com.lampa.nativeapp.data.remote.TorrentParserClient
import com.lampa.nativeapp.data.remote.TrackerSyncClient
import com.lampa.nativeapp.data.repository.LampaRepository
import com.lampa.nativeapp.plugin.PluginBridge
import com.lampa.nativeapp.plugin.PluginPlayRequest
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

class AppContainer(
    application: Application,
    currentVersionName: String = "1.6.0",
    assetPrefix: String = "prism-",
    notificationSmallIconRes: Int = android.R.drawable.stat_sys_download_done,
    onHistoryUpdated: () -> Unit = {},
    onEnsureDownloadService: () -> Unit = {}
) {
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
    val ratingsApi = RatingsApi(okHttpClient, json)
    val repository = LampaRepository(database, settingsRepository, tmdbApi, cubApi, json, onHistoryUpdated)
    val torrentParser = TorrentParserClient(okHttpClient, json, settingsRepository, database.viewedTorrentDao())
    val torrServer = TorrServerClient(okHttpClient, json, settingsRepository)
    val pluginBridge = PluginBridge(application, okHttpClient, json)
    val appUpdater = AppUpdater(application, okHttpClient, json, currentVersionName, assetPrefix)
    val trackerSync = TrackerSyncClient(okHttpClient, json)
    val dlnaCast = DlnaCastClient(okHttpClient)
    val downloadManager = PrismDownloadManager(
        context = application,
        okHttpClient = okHttpClient,
        downloadDao = database.downloadDao(),
        settingsRepository = settingsRepository,
        json = json,
        notificationSmallIconRes = notificationSmallIconRes,
        onEnsureForegroundService = onEnsureDownloadService
    )

    @Volatile
    var activePlaybackQueue: PlaybackQueueContext? = null

    @Volatile
    var isInPlayerScreen: Boolean = false

    @Volatile
    var suppressAutoPipOnce: Boolean = false

    @Volatile
    var pendingDownloadPluginRequest: ((PluginPlayRequest) -> Unit)? = null
}
