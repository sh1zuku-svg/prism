package com.lampa.nativeapp.data.remote

import android.content.Context
import android.net.Uri
import com.lampa.nativeapp.data.model.MediaType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit

data class OnlineSubtitleItem(
    val id: String,
    val displayName: String,
    val language: String,
    val format: String,
    val downloadUrl: String,
    val isHearingImpaired: Boolean
)

object OnlineSubtitleClient {
    private val http = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    suspend fun search(
        tmdbId: Int,
        mediaType: MediaType,
        season: Int = 0,
        episode: Int = 0
    ): List<OnlineSubtitleItem> = withContext(Dispatchers.IO) {
        if (tmdbId <= 0) return@withContext emptyList()
        val url = if (mediaType == MediaType.TV && season > 0 && episode > 0) {
            "https://sub.wyzie.ru/search?id=$tmdbId&season=$season&episode=$episode"
        } else {
            "https://sub.wyzie.ru/search?id=$tmdbId"
        }

        runCatching {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "Prism/1.5")
                .build()
            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext emptyList()
                val raw = resp.body?.string().orEmpty()
                val arr = Json.parseToJsonElement(raw).jsonArray
                arr.mapNotNull { elem ->
                    val obj = elem.jsonObject
                    val subUrl = obj["url"]?.jsonPrimitive?.content ?: return@mapNotNull null
                    val lang = obj["language"]?.jsonPrimitive?.content.orEmpty()
                    val display = obj["display"]?.jsonPrimitive?.content ?: lang
                    val format = obj["format"]?.jsonPrimitive?.content ?: "srt"
                    val id = obj["id"]?.jsonPrimitive?.content ?: subUrl.hashCode().toString()
                    val hi = obj["isHearingImpaired"]?.jsonPrimitive?.booleanOrNull ?: false
                    OnlineSubtitleItem(id, display, lang, format, subUrl, hi)
                }.sortedWith(
                    compareBy<OnlineSubtitleItem> {
                        when (it.language.lowercase()) {
                            "ru", "rus" -> 0
                            "uk", "ukr" -> 1
                            "en", "eng" -> 2
                            else -> 3
                        }
                    }.thenBy { if (it.isHearingImpaired) 1 else 0 }
                )
            }
        }.getOrDefault(emptyList())
    }

    suspend fun downloadToCache(context: Context, sub: OnlineSubtitleItem): Uri? = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(context.cacheDir, "subs").apply { mkdirs() }
            val ext = sub.format.trimStart('.').ifBlank { "srt" }
            val safeId = sub.id.filter { it.isLetterOrDigit() }.ifBlank { "sub_${System.currentTimeMillis()}" }
            val out = File(dir, "sub_$safeId.$ext")
            val req = Request.Builder().url(sub.downloadUrl).build()
            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext null
                val bytes = resp.body?.bytes() ?: return@withContext null
                out.writeBytes(bytes)
            }
            Uri.fromFile(out)
        }.getOrNull()
    }
}
