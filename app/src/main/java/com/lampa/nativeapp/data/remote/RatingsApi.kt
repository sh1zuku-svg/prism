package com.lampa.nativeapp.data.remote

import androidx.compose.runtime.Immutable
import com.lampa.nativeapp.data.model.MediaType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

@Immutable
data class ExternalRatings(
    val kpId: String? = null,
    val kpRating: String? = null,
    val imdbRating: String? = null,
    val imdbId: String? = null
)

class RatingsApi(
    httpClient: OkHttpClient,
    private val json: Json
) {
    private val fastClient: OkHttpClient = httpClient.newBuilder()
        .connectTimeout(2000, TimeUnit.MILLISECONDS)
        .readTimeout(2500, TimeUnit.MILLISECONDS)
        .callTimeout(3500, TimeUnit.MILLISECONDS)
        .build()

    private val cache = ConcurrentHashMap<String, ExternalRatings>()

    @Volatile
    private var kpBlockedUntilMs: Long = 0L

    suspend fun fetchRatings(
        cardId: Int,
        mediaType: MediaType,
        imdbId: String?,
        initialImdbRating: String?,
        initialKpRating: String?
    ): ExternalRatings = withContext(Dispatchers.IO) {
        val cacheKey = "${mediaType.apiValue}_$cardId"
        cache[cacheKey]?.let { return@withContext it }

        val cleanInitialImdb = normalizeScore(initialImdbRating)
        val cleanInitialKp = normalizeScore(initialKpRating)
        if (cleanInitialImdb != null && cleanInitialKp != null) {
            return@withContext ExternalRatings(
                kpRating = cleanInitialKp,
                imdbRating = cleanInitialImdb,
                imdbId = imdbId
            ).also { cache[cacheKey] = it }
        }

        if (System.currentTimeMillis() < kpBlockedUntilMs) {
            return@withContext ExternalRatings(
                kpRating = cleanInitialKp,
                imdbRating = cleanInitialImdb,
                imdbId = imdbId
            )
        }

        val statement = when {
            !imdbId.isNullOrBlank() -> "haswbstatement:P345=$imdbId"
            mediaType == MediaType.TV -> "haswbstatement:P4983=$cardId"
            else -> "haswbstatement:P4947=$cardId"
        }

        var foundKpId: String? = null
        var resolvedImdbId: String? = imdbId?.takeIf { it.isNotBlank() }

        runCatching {
            val searchUrl =
                "https://www.wikidata.org/w/api.php?action=query&list=search&srsearch=$statement&srlimit=1&format=json"
            val searchBody = executeGet(searchUrl, wikidataHeaders = true)
            if (!searchBody.isNullOrBlank()) {
                val qId = json.parseToJsonElement(searchBody)
                    .jsonObject["query"]?.jsonObject
                    ?.get("search")?.jsonArray
                    ?.firstOrNull()?.jsonObject
                    ?.get("title")?.jsonPrimitive?.contentOrNull()

                if (!qId.isNullOrBlank()) {
                    val entityUrl =
                        "https://www.wikidata.org/w/api.php?action=wbgetentities&ids=$qId&props=claims&format=json"
                    val entityBody = executeGet(entityUrl, wikidataHeaders = true)
                    if (!entityBody.isNullOrBlank()) {
                        val (kp, imdb) = extractWikidataIds(entityBody, qId, json)
                        if (!kp.isNullOrBlank()) foundKpId = kp
                        if (resolvedImdbId.isNullOrBlank() && !imdb.isNullOrBlank()) {
                            resolvedImdbId = imdb
                        }
                    }
                }
            }
        }

        var kpRating = cleanInitialKp
        var imdbRating = cleanInitialImdb

        if (!foundKpId.isNullOrBlank() && System.currentTimeMillis() >= kpBlockedUntilMs) {
            runCatching {
                val xml = executeGet("https://rating.kinopoisk.ru/$foundKpId.xml", wikidataHeaders = false)
                if (!xml.isNullOrBlank()) {
                    val (parsedKp, parsedImdb) = parseKinopoiskRatingXml(xml)
                    if (kpRating == null && parsedKp != null) kpRating = parsedKp
                    if (imdbRating == null && parsedImdb != null) imdbRating = parsedImdb
                }
            }.onFailure {
                // Back off for 5 minutes if Kinopoisk rating endpoint is unreachable/geo-blocked
                kpBlockedUntilMs = System.currentTimeMillis() + 5 * 60_000L
            }
        }

        ExternalRatings(
            kpId = foundKpId,
            kpRating = kpRating,
            imdbRating = imdbRating,
            imdbId = resolvedImdbId
        ).also { result ->
            if (result.kpRating != null || result.imdbRating != null || result.kpId != null) {
                cache[cacheKey] = result
            }
        }
    }

    private fun executeGet(url: String, wikidataHeaders: Boolean): String? {
        val req = Request.Builder().url(url).apply {
            if (wikidataHeaders) {
                header("User-Agent", "Prism/1.2.1 (https://github.com/sh1zuku-svg/prism)")
            }
        }.build()
        return fastClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@use null
            resp.body?.string()
        }
    }

    companion object {
        private val kpRegex = Regex("""<kp_rating[^>]*>([0-9]+(?:\.[0-9]+)?)</kp_rating>""")
        private val imdbRegex = Regex("""<imdb_rating[^>]*>([0-9]+(?:\.[0-9]+)?)</imdb_rating>""")

        fun parseKinopoiskRatingXml(xml: String): Pair<String?, String?> {
            val kp = normalizeScore(kpRegex.find(xml)?.groupValues?.getOrNull(1))
            val imdb = normalizeScore(imdbRegex.find(xml)?.groupValues?.getOrNull(1))
            return kp to imdb
        }

        fun extractWikidataIds(entityJson: String, qId: String, json: Json): Pair<String?, String?> {
            return runCatching {
                val claims = json.parseToJsonElement(entityJson)
                    .jsonObject["entities"]?.jsonObject
                    ?.get(qId)?.jsonObject
                    ?.get("claims")?.jsonObject ?: return@runCatching null to null

                val kp = claims["P2603"]?.jsonArray?.firstOrNull()?.jsonObject
                    ?.get("mainsnak")?.jsonObject
                    ?.get("datavalue")?.jsonObject
                    ?.get("value")?.jsonPrimitive?.contentOrNull()

                val imdb = claims["P345"]?.jsonArray?.firstOrNull()?.jsonObject
                    ?.get("mainsnak")?.jsonObject
                    ?.get("datavalue")?.jsonObject
                    ?.get("value")?.jsonPrimitive?.contentOrNull()

                kp to imdb
            }.getOrDefault(null to null)
        }

        private fun normalizeScore(raw: String?): String? {
            val trimmed = raw?.trim().orEmpty()
            val num = trimmed.toDoubleOrNull() ?: return null
            if (num <= 0.0) return null
            return String.format(java.util.Locale.US, "%.1f", num)
        }
    }
}

private fun kotlinx.serialization.json.JsonPrimitive.contentOrNull(): String? {
    return runCatching { if (isString) content else toString() }.getOrNull()?.takeIf { it != "null" }
}
