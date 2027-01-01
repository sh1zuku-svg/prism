package com.lampa.nativeapp.data.remote

import android.util.Base64
import com.lampa.nativeapp.data.local.SettingsRepository
import com.lampa.nativeapp.data.model.AppSettings
import com.lampa.nativeapp.data.model.MediaItem
import com.lampa.nativeapp.data.model.MediaType
import com.lampa.nativeapp.data.model.TorrServerFileStat
import com.lampa.nativeapp.data.model.TorrServerStatus
import com.lampa.nativeapp.data.model.TorrServerTorrent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

class TorrServerClient(
    private val baseClient: OkHttpClient,
    private val json: Json,
    private val settingsRepository: SettingsRepository
) {
    companion object {
        private val VIDEO_EXTENSIONS = setOf(
            "asf", "wmv", "divx", "avi", "mp4", "m4v", "mov", "3gp", "3g2",
            "mkv", "trp", "tp", "mts", "mpg", "mpeg", "dat", "vob", "rm",
            "rmvb", "m2ts", "ts"
        )
        private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()

        fun applyAuthHeader(builder: Request.Builder, settings: AppSettings) {
            if (settings.torrserverAuthEnabled && settings.torrserverLogin.isNotBlank()) {
                val raw = "${settings.torrserverLogin}:${settings.torrserverPassword}"
                val encoded = Base64.encodeToString(raw.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
                builder.header("Authorization", "Basic $encoded")
            }
        }

        fun parseLiveStats(obj: JsonObject): TorrServerLiveStats {
            return TorrServerLiveStats(
                downloadSpeedBytesPerSec = obj["download_speed"].asDoubleOrNull()?.toLong()
                    ?: obj["download_speed"].asLongOrNull() ?: 0L,
                activePeers = obj["active_peers"].asIntOrNull() ?: 0,
                totalPeers = obj["total_peers"].asIntOrNull() ?: 0,
                connectedSeeders = obj["connected_seeders"].asIntOrNull() ?: 0,
                preloadedBytes = obj["preloaded_bytes"].asLongOrNull() ?: 0L,
                preloadSize = obj["preload_size"].asLongOrNull() ?: 0L,
                statString = obj["stat_string"].asStringOrNull().orEmpty(),
                statCode = obj["stat"].asIntOrNull() ?: 0
            )
        }
    }

    private val shortClient: OkHttpClient by lazy {
        baseClient.newBuilder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .build()
    }

    private val preloadClient: OkHttpClient by lazy {
        baseClient.newBuilder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .build()
    }

    private suspend fun postJson(path: String, bodyJson: String): String? = withContext(Dispatchers.IO) {
        val settings = settingsRepository.currentSettings()
        val base = normalizeBaseUrl(settings.activeTorrServerUrl)
        if (base.isBlank()) return@withContext null
        val builder = Request.Builder()
            .url("$base$path")
            .post(bodyJson.toRequestBody(JSON_MEDIA))
        applyAuthHeader(builder, settings)
        runCatching {
            shortClient.newCall(builder.build()).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                resp.body?.string()
            }
        }.getOrNull()
    }

    suspend fun checkStatus(): TorrServerStatus = withContext(Dispatchers.IO) {
        val settings = settingsRepository.currentSettings()
        val base = normalizeBaseUrl(settings.activeTorrServerUrl)
        if (base.isBlank()) {
            return@withContext TorrServerStatus(false, errorMessage = "Адрес TorrServer не указан")
        }
        val settingsResp = postJson("/settings", """{"action":"get"}""")
            ?: return@withContext TorrServerStatus(false, errorMessage = "Нет подключения к $base")

        val obj = runCatching { json.parseToJsonElement(settingsResp).asObjectOrNull() }.getOrNull()
        val cacheSize = obj?.get("CacheSize").asLongOrNull()
            ?: return@withContext TorrServerStatus(false, errorMessage = "Требуется TorrServer MatriX")

        val gstOk = runCatching {
            val req = Request.Builder().url("$base/gst/echo").get().apply {
                applyAuthHeader(this, settings)
            }.build()
            shortClient.newCall(req).execute().use { it.isSuccessful }
        }.getOrDefault(false)

        TorrServerStatus(
            connected = true,
            cacheSizeBytes = cacheSize,
            gstreamerAvailable = gstOk
        )
    }

    suspend fun listTorrents(): List<TorrServerTorrent> {
        val raw = postJson("/torrents", """{"action":"list"}""") ?: return emptyList()
        val arr = runCatching { json.parseToJsonElement(raw).asArrayOrNull() }.getOrNull() ?: return emptyList()
        return arr.mapNotNull { el ->
            el.asObjectOrNull()?.let { parseTorrentObject(it, emptySet()) }
        }
    }

    suspend fun addAndWaitForFiles(
        title: String,
        magnetOrLink: String,
        posterUrl: String,
        movie: MediaItem?,
        onProgress: ((TorrServerLiveStats?) -> Unit)? = null
    ): Result<TorrServerTorrent> {
        val settings = settingsRepository.currentSettings()
        val category = if (movie?.mediaType == MediaType.TV) "tv" else "movie"
        val cleanTitle = "[LAMPA] ${title.replace("??", "?")}"
        val payload = buildString {
            append("{")
            append("\"action\":\"add\",")
            append("\"link\":\"${magnetOrLink.escapeJson()}\",")
            append("\"title\":\"${cleanTitle.escapeJson()}\",")
            append("\"poster\":\"${posterUrl.escapeJson()}\",")
            append("\"save_to_db\":${settings.torrserverSaveToDb},")
            append("\"category\":\"$category\"")
            append("}")
        }
        val addRaw = postJson("/torrents", payload)
            ?: return Result.failure(IllegalStateException("Не удалось добавить торрент в TorrServer"))
        val addObj = runCatching { json.parseToJsonElement(addRaw).asObjectOrNull() }.getOrNull()
        val hash = addObj?.get("hash").asStringOrNull()
            ?: return Result.failure(IllegalStateException("TorrServer не вернул hash торрента"))

        if (addObj != null) {
            onProgress?.invoke(parseLiveStats(addObj))
        }
        return waitForFiles(hash, onProgress = onProgress)
    }

    suspend fun waitForFiles(
        hash: String,
        maxAttempts: Int = 55,
        onProgress: ((TorrServerLiveStats?) -> Unit)? = null
    ): Result<TorrServerTorrent> {
        val settings = settingsRepository.currentSettings()
        val viewedIds = if (settings.torrserverTrackTimecode) fetchViewedIds(hash) else emptySet()

        repeat(maxAttempts) {
            val raw = postJson("/torrents", """{"action":"get","hash":"${hash.escapeJson()}"}""")
            if (raw != null) {
                val obj = runCatching { json.parseToJsonElement(raw).asObjectOrNull() }.getOrNull()
                if (obj != null) {
                    onProgress?.invoke(parseLiveStats(obj))
                    if (obj["file_stats"].asArrayOrNull() != null) {
                        val parsed = parseTorrentObject(obj, viewedIds)
                        if (parsed != null && parsed.files.isNotEmpty()) {
                            return Result.success(parsed)
                        }
                    }
                }
            }
            delay(750L)
        }
        return Result.failure(IllegalStateException("Превышено время ожидания метаданных торрента"))
    }

    suspend fun dropTorrent(hash: String) {
        postJson("/torrents", """{"action":"rem","hash":"${hash.escapeJson()}"}""")
    }

    suspend fun markViewed(hash: String, fileIndex: Int) {
        postJson(
            "/viewed",
            """{"action":"set","hash":"${hash.escapeJson()}","file_index":$fileIndex}"""
        )
    }

    suspend fun preload(hash: String, fileId: Int) {
        val settings = settingsRepository.currentSettings()
        if (!settings.torrserverPreload) return
        val base = normalizeBaseUrl(settings.activeTorrServerUrl)
        if (base.isBlank()) return
        val req = Request.Builder()
            .url("$base/stream?link=$hash&index=$fileId&preload")
            .get()
            .apply { applyAuthHeader(this, settings) }
            .build()
        val call = preloadClient.newCall(req)
        suspendCancellableCoroutine { cont ->
            cont.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (cont.isActive) cont.resumeWith(Result.success(Unit))
                }

                override fun onResponse(call: Call, response: Response) {
                    runCatching { response.close() }
                    if (cont.isActive) cont.resumeWith(Result.success(Unit))
                }
            })
        }
    }

    data class TorrServerLiveStats(
        val downloadSpeedBytesPerSec: Long = 0L,
        val activePeers: Int = 0,
        val totalPeers: Int = 0,
        val connectedSeeders: Int = 0,
        val preloadedBytes: Long = 0L,
        val preloadSize: Long = 0L,
        val statString: String = "",
        val statCode: Int = 0
    ) {
        val preloadFraction: Float
            get() = if (preloadSize > 0L) (preloadedBytes.toFloat() / preloadSize.toFloat()).coerceIn(0f, 1f) else 0f

        val preloadPercent: Int
            get() = (preloadFraction * 100f).toInt().coerceIn(0, 100)
    }

    suspend fun getTorrentLiveStats(hash: String): TorrServerLiveStats? {
        if (hash.isBlank()) return null
        val raw = postJson("/torrents", """{"action":"get","hash":"${hash.escapeJson()}"}""") ?: return null
        val obj = runCatching { json.parseToJsonElement(raw).asObjectOrNull() }.getOrNull() ?: return null
        return parseLiveStats(obj)
    }

    suspend fun buildStreamUrl(hash: String, file: TorrServerFileStat): String {
        val settings = settingsRepository.currentSettings()
        val base = normalizeBaseUrl(settings.activeTorrServerUrl)
        val fileName = file.path.substringAfterLast('/').substringAfterLast('\\')
        val encodedPath = withContext(Dispatchers.IO) {
            URLEncoder.encode(fileName, "UTF-8").replace("+", "%20")
        }
        return "$base/stream/$encodedPath?link=$hash&index=${file.id}&play"
    }

    private suspend fun fetchViewedIds(hash: String): Set<Int> {
        val raw = postJson("/viewed", """{"action":"list","hash":"${hash.escapeJson()}"}""") ?: return emptySet()
        val arr = runCatching { json.parseToJsonElement(raw).asArrayOrNull() }.getOrNull() ?: return emptySet()
        return arr.mapNotNull { it.asObjectOrNull()?.get("file_index").asIntOrNull() }.toSet()
    }

    private fun parseTorrentObject(obj: JsonObject, viewedIds: Set<Int>): TorrServerTorrent? {
        val hash = obj["hash"].asStringOrNull() ?: return null
        val stats = obj["file_stats"].asArrayOrNull()?.mapNotNull { el ->
            val f = el.asObjectOrNull() ?: return@mapNotNull null
            val id = f["id"].asIntOrNull() ?: return@mapNotNull null
            val path = f["path"].asStringOrNull() ?: return@mapNotNull null
            val ext = path.substringAfterLast('.', "").lowercase()
            if (ext !in VIDEO_EXTENSIONS) return@mapNotNull null
            val (s, e) = parseSeasonEpisode(path)
            val cleanName = path.substringAfterLast('/').substringAfterLast('\\')
            TorrServerFileStat(
                id = id,
                path = path,
                lengthBytes = f["length"].asLongOrNull() ?: 0L,
                viewed = id in viewedIds,
                season = s,
                episode = e,
                displayTitle = cleanName
            )
        }?.sortedWith(compareBy { naturalSortKey(it.path) }).orEmpty()

        return TorrServerTorrent(
            hash = hash,
            title = obj["title"].asStringOrNull()?.removePrefix("[LAMPA] ")?.trim() ?: hash,
            poster = obj["poster"].asStringOrNull().orEmpty(),
            category = obj["category"].asStringOrNull().orEmpty(),
            torrentSize = obj["torrent_size"].asLongOrNull() ?: stats.sumOf { it.lengthBytes },
            timestamp = obj["timestamp"].asLongOrNull() ?: 0L,
            files = stats
        )
    }

    private fun parseSeasonEpisode(path: String): Pair<Int?, Int?> {
        val m = Regex("""[Ss](\d{1,2})[Ee](\d{1,3})""").find(path)
        if (m != null) {
            return m.groupValues[1].toIntOrNull() to m.groupValues[2].toIntOrNull()
        }
        val m2 = Regex("""(\d{1,2})x(\d{1,3})""").find(path)
        if (m2 != null) {
            return m2.groupValues[1].toIntOrNull() to m2.groupValues[2].toIntOrNull()
        }
        return null to null
    }

    private fun naturalSortKey(input: String): String =
        Regex("""\d+""").replace(input) { it.value.padStart(5, '0') }
}
