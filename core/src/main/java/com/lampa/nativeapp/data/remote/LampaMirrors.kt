package com.lampa.nativeapp.data.remote

import com.lampa.nativeapp.data.local.SettingsRepository
import com.lampa.nativeapp.data.model.MirrorStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit
import kotlin.random.Random

class LampaMirrors(
    private val baseClient: OkHttpClient,
    private val settingsRepository: SettingsRepository
) {
    private val defaultMirrors = listOf("cub.best", "cub.black", "durex.monster", "cubnotrip.top")

    private val checkClient: OkHttpClient by lazy {
        baseClient.newBuilder()
            .connectTimeout(7, TimeUnit.SECONDS)
            .readTimeout(7, TimeUnit.SECONDS)
            .writeTimeout(7, TimeUnit.SECONDS)
            .build()
    }

    suspend fun allMirrors(): List<String> {
        val custom = settingsRepository.currentSettings().customCubMirrors
            .map { it.trim().removePrefix("https://").removePrefix("http://").trimEnd('/') }
            .filter { it.isNotBlank() }
        return (defaultMirrors + custom).distinct()
    }

    suspend fun activeDomain(): String {
        val configured = settingsRepository.currentSettings().cubDomain
        val mirrors = allMirrors()
        return if (configured in mirrors) configured else mirrors.first()
    }

    suspend fun checkAllMirrors(): List<MirrorStatus> = coroutineScope {
        val mirrors = allMirrors()
        mirrors.map { domain ->
            async(Dispatchers.IO) {
                val score = scoreMirror("https://$domain")
                MirrorStatus(
                    domain = domain,
                    url = "https://$domain",
                    score = score,
                    isAlive = score > 0
                )
            }
        }.awaitAll().sortedByDescending { it.score }
    }

    suspend fun findBestMirrorAndSave(): MirrorStatus? {
        val results = checkAllMirrors()
        val best = results.firstOrNull { it.isAlive }
        if (best != null) {
            settingsRepository.updateSettings { it.copy(cubDomain = best.domain) }
        }
        return best
    }

    private suspend fun scoreMirror(baseUrl: String): Int = withContext(Dispatchers.IO) {
        if (!checkEcho(baseUrl, 16)) return@withContext 0
        var score = 1
        if (checkEcho(baseUrl, 32_000)) score += 2
        if (checkCatalogSubdomain(baseUrl)) score += 1
        score
    }

    private fun checkEcho(baseUrl: String, size: Int): Boolean {
        val payload = buildString(size) {
            val chars = "abcdefghijklmnopqrstuvwxyz0123456789"
            repeat(size) { append(chars[Random.nextInt(chars.length)]) }
        }
        val body = FormBody.Builder().add("data", payload).build()
        val req = Request.Builder()
            .url("$baseUrl/api/checker")
            .post(body)
            .build()
        return runCatching {
            checkClient.newCall(req).execute().use { resp ->
                resp.isSuccessful && resp.body?.string() == payload
            }
        }.getOrDefault(false)
    }

    private fun checkCatalogSubdomain(baseUrl: String): Boolean {
        val catalogUrl = baseUrl.replace("://", "://tmdb.") + "/?sort=releases&results=5&page=1"
        val req = Request.Builder().url(catalogUrl).get().build()
        return runCatching {
            checkClient.newCall(req).execute().use { resp ->
                resp.isSuccessful && (resp.body?.string()?.contains("\"results\"") == true)
            }
        }.getOrDefault(false)
    }
}
