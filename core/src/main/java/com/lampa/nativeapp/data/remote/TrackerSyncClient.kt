package com.lampa.nativeapp.data.remote

import com.lampa.nativeapp.data.local.BookmarkEntity
import com.lampa.nativeapp.data.model.BookmarkType
import com.lampa.nativeapp.data.model.MediaType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class TraktDeviceCodeSession(
    val deviceCode: String,
    val userCode: String,
    val verificationUrl: String,
    val expiresInSec: Int,
    val intervalSec: Int
)

data class TraktTokenResult(
    val accessToken: String,
    val refreshToken: String,
    val username: String = ""
)

data class ShikimoriAnimeMatch(
    val malId: Int,
    val name: String,
    val russian: String = "",
    val score: String = "",
    val episodes: Int = 0
)

data class AniSkipInterval(
    val skipType: String, // "op", "ed", "recap"
    val startMs: Long,
    val endMs: Long
) {
    val labelKey: String
        get() = when (skipType) {
            "op" -> "OP"
            "ed" -> "ED"
            else -> skipType.uppercase()
        }
}

/**
 * Handles optional Trakt.tv scrobbling & watchlist import, Shikimori anime lookup/scrobbling,
 * and AniSkip intro/outro timestamp detection during playback.
 */
class TrackerSyncClient(
    baseClient: OkHttpClient,
    private val json: Json
) {
    private val client: OkHttpClient = baseClient.newBuilder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    // --- Trakt.tv ---

    suspend fun requestTraktDeviceCode(clientId: String): Result<TraktDeviceCodeSession> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanId = clientId.trim()
            require(cleanId.isNotBlank()) { "Укажите Trakt Client ID" }
            val body = JSONObject().put("client_id", cleanId).toString()
            val req = Request.Builder()
                .url("https://api.trakt.tv/oauth/device/code")
                .header("Content-Type", "application/json")
                .post(body.toRequestBody(JSON_MEDIA))
                .build()
            client.newCall(req).execute().use { resp ->
                val text = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error("Trakt HTTP ${resp.code}")
                val obj = json.parseToJsonElement(text) as JsonObject
                TraktDeviceCodeSession(
                    deviceCode = obj["device_code"].asStr().orEmpty(),
                    userCode = obj["user_code"].asStr().orEmpty(),
                    verificationUrl = obj["verification_url"].asStr() ?: "https://trakt.tv/activate",
                    expiresInSec = obj["expires_in"].asInt() ?: 600,
                    intervalSec = obj["interval"].asInt() ?: 5
                )
            }
        }
    }

    suspend fun pollTraktDeviceToken(
        clientId: String,
        clientSecret: String,
        deviceCode: String
    ): TraktTokenResult? = withContext(Dispatchers.IO) {
        runCatching {
            val payload = JSONObject().apply {
                put("code", deviceCode)
                put("client_id", clientId.trim())
                put("client_secret", clientSecret.trim())
            }.toString()
            val req = Request.Builder()
                .url("https://api.trakt.tv/oauth/device/token")
                .header("Content-Type", "application/json")
                .post(payload.toRequestBody(JSON_MEDIA))
                .build()
            client.newCall(req).execute().use { resp ->
                if (resp.code == 400) return@use null // pending authorization
                if (!resp.isSuccessful) return@use null
                val obj = json.parseToJsonElement(resp.body?.string().orEmpty()) as? JsonObject ?: return@use null
                val access = obj["access_token"].asStr().orEmpty()
                val refresh = obj["refresh_token"].asStr().orEmpty()
                if (access.isBlank()) return@use null
                val user = fetchTraktUsername(clientId, access).orEmpty()
                TraktTokenResult(access, refresh, user)
            }
        }.getOrNull()
    }

    suspend fun fetchTraktUsername(clientId: String, accessToken: String): String? = withContext(Dispatchers.IO) {
        runCatching {
            val req = traktRequest("https://api.trakt.tv/users/settings", clientId, accessToken).get().build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val obj = json.parseToJsonElement(resp.body?.string().orEmpty()) as? JsonObject ?: return@use null
                (obj["user"] as? JsonObject)?.get("username").asStr()
            }
        }.getOrNull()
    }

    suspend fun scrobbleTrakt(
        clientId: String,
        accessToken: String,
        action: String, // "start" | "pause" | "stop"
        tmdbId: Int,
        mediaType: MediaType,
        season: Int,
        episode: Int,
        progressPercent: Float
    ): Boolean = withContext(Dispatchers.IO) {
        if (clientId.isBlank() || accessToken.isBlank() || tmdbId <= 0) return@withContext false
        runCatching {
            val body = JSONObject().apply {
                put("progress", progressPercent.coerceIn(0f, 100f).toDouble())
                if (mediaType == MediaType.MOVIE) {
                    put("movie", JSONObject().put("ids", JSONObject().put("tmdb", tmdbId)))
                } else {
                    put("show", JSONObject().put("ids", JSONObject().put("tmdb", tmdbId)))
                    if (season > 0 && episode > 0) {
                        put(
                            "episode",
                            JSONObject().put("season", season).put("number", episode)
                        )
                    }
                }
            }.toString()
            val req = traktRequest("https://api.trakt.tv/scrobble/$action", clientId, accessToken)
                .post(body.toRequestBody(JSON_MEDIA))
                .build()
            client.newCall(req).execute().use { it.isSuccessful }
        }.getOrDefault(false)
    }

    suspend fun fetchTraktWatchlist(clientId: String, accessToken: String): Result<List<BookmarkEntity>> = withContext(Dispatchers.IO) {
        runCatching {
            require(clientId.isNotBlank() && accessToken.isNotBlank()) { "Trakt не подключён" }
            val result = mutableListOf<BookmarkEntity>()
            val req = traktRequest("https://api.trakt.tv/sync/watchlist", clientId, accessToken).get().build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("Trakt HTTP ${resp.code}")
                val arr = json.parseToJsonElement(resp.body?.string().orEmpty()) as? JsonArray ?: return@use
                arr.forEach { el ->
                    val obj = el as? JsonObject ?: return@forEach
                    val type = obj["type"].asStr() ?: return@forEach
                    val mediaObj = obj[type] as? JsonObject ?: return@forEach
                    val ids = mediaObj["ids"] as? JsonObject ?: return@forEach
                    val tmdbId = ids["tmdb"].asInt() ?: return@forEach
                    val title = mediaObj["title"].asStr() ?: return@forEach
                    val year = mediaObj["year"].asInt()?.toString().orEmpty()
                    val imdbId = ids["imdb"].asStr()
                    result += BookmarkEntity(
                        cardId = tmdbId,
                        bookmarkType = BookmarkType.BOOK.key,
                        mediaType = if (type == "show") MediaType.TV.apiValue else MediaType.MOVIE.apiValue,
                        title = title,
                        originalTitle = title,
                        overview = "",
                        posterPath = null,
                        backdropPath = null,
                        releaseDate = if (year.isNotBlank()) "$year-01-01" else "",
                        voteAverage = 0.0,
                        source = "tmdb",
                        imdbId = imdbId
                    )
                }
            }
            result
        }
    }

    // --- Shikimori & AniSkip ---

    suspend fun lookupShikimoriAnime(title: String, originalTitle: String = ""): ShikimoriAnimeMatch? = withContext(Dispatchers.IO) {
        val queries = listOf(originalTitle.trim(), title.trim()).filter { it.isNotBlank() }.distinct()
        for (q in queries) {
            val match = runCatching {
                val enc = URLEncoder.encode(q, "UTF-8")
                val req = Request.Builder()
                    .url("https://shikimori.one/api/animes?search=$enc&limit=3")
                    .header("User-Agent", USER_AGENT)
                    .get()
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use null
                    val arr = json.parseToJsonElement(resp.body?.string().orEmpty()) as? JsonArray ?: return@use null
                    val first = arr.firstOrNull() as? JsonObject ?: return@use null
                    val malId = first["id"].asInt() ?: return@use null
                    ShikimoriAnimeMatch(
                        malId = malId,
                        name = first["name"].asStr().orEmpty(),
                        russian = first["russian"].asStr().orEmpty(),
                        score = first["score"].asStr().orEmpty(),
                        episodes = first["episodes"].asInt() ?: 0
                    )
                }
            }.getOrNull()
            if (match != null) return@withContext match
        }
        null
    }

    suspend fun scrobbleShikimoriEpisode(
        accessToken: String,
        malId: Int,
        episode: Int
    ): Boolean = withContext(Dispatchers.IO) {
        if (accessToken.isBlank() || malId <= 0 || episode <= 0) return@withContext false
        runCatching {
            val meReq = Request.Builder()
                .url("https://shikimori.one/api/users/whoami")
                .header("User-Agent", USER_AGENT)
                .header("Authorization", "Bearer ${accessToken.trim()}")
                .get()
                .build()
            val userId = client.newCall(meReq).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                (json.parseToJsonElement(resp.body?.string().orEmpty()) as? JsonObject)?.get("id")?.asInt()
            } ?: return@withContext false

            val payload = JSONObject().put(
                "user_rate",
                JSONObject()
                    .put("user_id", userId)
                    .put("target_id", malId)
                    .put("target_type", "Anime")
                    .put("episodes", episode)
                    .put("status", "watching")
            ).toString()

            val postReq = Request.Builder()
                .url("https://shikimori.one/api/v2/user_rates")
                .header("User-Agent", USER_AGENT)
                .header("Authorization", "Bearer ${accessToken.trim()}")
                .header("Content-Type", "application/json")
                .post(payload.toRequestBody(JSON_MEDIA))
                .build()
            client.newCall(postReq).execute().use { it.isSuccessful }
        }.getOrDefault(false)
    }

    suspend fun fetchAniSkipIntervals(malId: Int, episodeNumber: Int): List<AniSkipInterval> = withContext(Dispatchers.IO) {
        if (malId <= 0 || episodeNumber <= 0) return@withContext emptyList()
        runCatching {
            val url = "https://api.aniskip.com/v2/skip-times/$malId/$episodeNumber?types[]=op&types[]=ed&episodeLength=0"
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use emptyList()
                parseAniSkipJson(resp.body?.string().orEmpty(), json)
            }
        }.getOrDefault(emptyList())
    }

    private fun traktRequest(url: String, clientId: String, accessToken: String): Request.Builder {
        return Request.Builder()
            .url(url)
            .header("Content-Type", "application/json")
            .header("trakt-api-version", "2")
            .header("trakt-api-key", clientId.trim())
            .header("Authorization", "Bearer ${accessToken.trim()}")
    }

    companion object {
        private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
        private const val USER_AGENT = "PrismAndroid/1.6.0 (https://github.com/sh1zuku-svg/prism)"

        fun parseAniSkipJson(rawJson: String, json: Json): List<AniSkipInterval> {
            val obj = runCatching { json.parseToJsonElement(rawJson) as? JsonObject }.getOrNull() ?: return emptyList()
            val found = (obj["found"] as? JsonPrimitive)?.content == "true"
            if (!found) return emptyList()
            val results = obj["results"] as? JsonArray ?: return emptyList()
            return results.mapNotNull { el ->
                val item = el as? JsonObject ?: return@mapNotNull null
                val skipType = (item["skipType"] as? JsonPrimitive)?.content ?: return@mapNotNull null
                val interval = item["interval"] as? JsonObject ?: return@mapNotNull null
                val startSec = (interval["startTime"] as? JsonPrimitive)?.doubleOrNull ?: return@mapNotNull null
                val endSec = (interval["endTime"] as? JsonPrimitive)?.doubleOrNull ?: return@mapNotNull null
                if (endSec <= startSec) return@mapNotNull null
                AniSkipInterval(
                    skipType = skipType,
                    startMs = (startSec * 1000.0).toLong(),
                    endMs = (endSec * 1000.0).toLong()
                )
            }
        }
    }
}

private fun kotlinx.serialization.json.JsonElement?.asStr(): String? {
    val p = this as? JsonPrimitive ?: return null
    if (!p.isString && p.content == "null") return null
    return p.content
}

private fun kotlinx.serialization.json.JsonElement?.asInt(): Int? =
    (this as? JsonPrimitive)?.intOrNull
