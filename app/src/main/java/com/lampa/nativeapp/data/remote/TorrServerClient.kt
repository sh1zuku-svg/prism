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
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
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
    }

    private val shortClient: OkHttpClient by lazy {
        baseClient.newBuilder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .build()
    }

    private fun normalizeBaseUrl(raw: String): String {
        val trimmed = raw.trim().trimEnd('/')
        if (trimmed.isBlank()) return ""
        return if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) trimmed else "http://$trimmed"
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

        val obj = runCatching { json.parseToJsonElement(settingsResp).jsonObject }.getOrNull()
        val cacheSize = obj?.get("CacheSize")?.jsonPrimitive?.longOrNull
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
        val arr = runCatching { json.parseToJsonElement(raw).jsonArray }.getOrNull() ?: return emptyList()
        return arr.mapNotNull { el ->
            parseTorrentObject(el.jsonObject, emptySet())
        }
    }

    suspend fun addAndWaitForFiles(
        title: String,
        magnetOrLink: String,
        posterUrl: String,
        movie: MediaItem?
    ): Result<TorrServerTorrent> {
        val settings = settingsRepository.currentSettings()
        val category = if (movie?.mediaType == MediaType.TV) "tv" else "movie"
        val cleanTitle = "[LAMPA] ${title.replace("??", "?")}"
        val payload = buildString {
            append("{")
            append("\"action\":\"add\",")
            append("\"link\":${jsonStr(magnetOrLink)},")
            append("\"title\":${jsonStr(cleanTitle)},")
            append("\"poster\":${jsonStr(posterUrl)},")
            append("\"save_to_db\":${settings.torrserverSaveToDb},")
            append("\"category\":${jsonStr(category)}")
            append("}")
        }
        val addRaw = postJson("/torrents", payload)
            ?: return Result.failure(IllegalStateException("Не удалось добавить торрент в TorrServer"))
        val addObj = runCatching { json.parseToJsonElement(addRaw).jsonObject }.getOrNull()
        val hash = addObj?.get("hash")?.jsonPrimitive?.content
            ?: return Result.failure(IllegalStateException("TorrServer не вернул hash торрента"))

        return waitForFiles(hash)
    }

    suspend fun waitForFiles(hash: String, maxAttempts: Int = 30): Result<TorrServerTorrent> {
        val settings = settingsRepository.currentSettings()
        val viewedIds = if (settings.torrserverTrackTimecode) fetchViewedIds(hash) else emptySet()

        repeat(maxAttempts) {
            val raw = postJson("/torrents", """{"action":"get","hash":${jsonStr(hash)}}""")
            if (raw != null) {
                val obj = runCatching { json.parseToJsonElement(raw).jsonObject }.getOrNull()
                if (obj != null && obj["file_stats"] != null) {
                    val parsed = parseTorrentObject(obj, viewedIds)
                    if (parsed != null && parsed.files.isNotEmpty()) {
                        return Result.success(parsed)
                    }
                }
            }
            delay(1500L)
        }
        return Result.failure(IllegalStateException("Превышено время ожидания метаданных торрента"))
    }

    suspend fun dropTorrent(hash: String) {
        postJson("/torrents", """{"action":"rem","hash":${jsonStr(hash)}}""")
    }

    suspend fun markViewed(hash: String, fileIndex: Int) {
        postJson(
            "/viewed",
            """{"action":"set","hash":${jsonStr(hash)},"file_index":$fileIndex}"""
        )
    }

    suspend fun preload(hash: String, fileId: Int) {
        val settings = settingsRepository.currentSettings()
        if (!settings.torrserverPreload) return
        val base = normalizeBaseUrl(settings.activeTorrServerUrl)
        if (base.isBlank()) return
        withContext(Dispatchers.IO) {
            val req = Request.Builder()
                .url("$base/stream?link=$hash&index=$fileId&preload")
                .get()
                .apply { applyAuthHeader(this, settings) }
                .build()
            runCatching { shortClient.newCall(req).execute().close() }
        }
    }

    suspend fun buildStreamUrl(hash: String, file: TorrServerFileStat): String {
        val settings = settingsRepository.currentSettings()
        val base = normalizeBaseUrl(settings.activeTorrServerUrl)
        val encodedPath = withContext(Dispatchers.IO) {
            URLEncoder.encode(file.path.substringAfterLast('/'), "UTF-8").replace("+", "%20")
        }
        return "$base/stream/$encodedPath?link=$hash&index=${file.id}&play"
    }

    private suspend fun fetchViewedIds(hash: String): Set<Int> {
        val raw = postJson("/viewed", """{"action":"list","hash":${jsonStr(hash)}}""") ?: return emptySet()
        val arr = runCatching { json.parseToJsonElement(raw).jsonArray }.getOrNull() ?: return emptySet()
        return arr.mapNotNull { it.jsonObject["file_index"]?.jsonPrimitive?.intOrNull }.toSet()
    }

    private fun parseTorrentObject(obj: JsonObject, viewedIds: Set<Int>): TorrServerTorrent? {
        val hash = obj["hash"]?.jsonPrimitive?.content ?: return null
        val stats = obj["file_stats"]?.jsonArray?.mapNotNull { el ->
            val f = el.jsonObject
            val id = f["id"]?.jsonPrimitive?.intOrNull ?: return@mapNotNull null
            val path = f["path"]?.jsonPrimitive?.content ?: return@mapNotNull null
            val ext = path.substringAfterLast('.', "").lowercase()
            if (ext !in VIDEO_EXTENSIONS) return@mapNotNull null
            val (s, e) = parseSeasonEpisode(path)
            TorrServerFileStat(
                id = id,
                path = path,
                lengthBytes = f["length"]?.jsonPrimitive?.longOrNull ?: 0L,
                viewed = id in viewedIds,
                season = s,
                episode = e,
                displayTitle = path.substringAfterLast('/')
            )
        }?.sortedWith(compareBy { naturalSortKey(it.path) }).orEmpty()

        return TorrServerTorrent(
            hash = hash,
            title = obj["title"]?.jsonPrimitive?.content?.removePrefix("[LAMPA] ")?.trim() ?: hash,
            poster = obj["poster"]?.jsonPrimitive?.content.orEmpty(),
            category = obj["category"]?.jsonPrimitive?.content.orEmpty(),
            torrentSize = obj["torrent_size"]?.jsonPrimitive?.longOrNull ?: stats.sumOf { it.lengthBytes },
            timestamp = obj["timestamp"]?.jsonPrimitive?.longOrNull ?: 0L,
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

    private fun jsonStr(value: String): String =
        "\"${value.replace("\\", "\\\\").replace("\"", "\\\"")}\""
}
