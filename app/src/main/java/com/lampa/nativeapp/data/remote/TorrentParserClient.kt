package com.lampa.nativeapp.data.remote

import com.lampa.nativeapp.data.local.SettingsRepository
import com.lampa.nativeapp.data.local.ViewedTorrentDao
import com.lampa.nativeapp.data.model.AppSettings
import com.lampa.nativeapp.data.model.LinkUseMode
import com.lampa.nativeapp.data.model.MediaItem
import com.lampa.nativeapp.data.model.MediaType
import com.lampa.nativeapp.data.model.ParserType
import com.lampa.nativeapp.data.model.TorrentResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

data class JackettPreset(
    val id: String,
    val title: String,
    val subtitle: String,
    val primaryUrl: String,
    val primaryKey: String = "",
    val secondaryUrl: String = "",
    val secondaryKey: String = "",
    val linkMode: LinkUseMode = LinkUseMode.ONE
)

class TorrentParserClient(
    private val baseClient: OkHttpClient,
    private val json: Json,
    private val settingsRepository: SettingsRepository,
    private val viewedTorrentDao: ViewedTorrentDao
) {
    sealed class SearchOutcome {
        data class Success(val results: List<TorrentResult>) : SearchOutcome()
        data class Error(val message: String) : SearchOutcome()
    }

    suspend fun search(
        query: String,
        movie: MediaItem? = null,
        clarification: Boolean = false
    ): SearchOutcome {
        val settings = settingsRepository.currentSettings()
        val viewedHashes = viewedTorrentDao.observeHashes().first().toSet()

        return when (settings.parserType) {
            ParserType.JACKETT -> searchJackett(query, movie, clarification, settings, viewedHashes)
            ParserType.PROWLARR -> searchProwlarr(query, movie, clarification, settings, viewedHashes)
            ParserType.TORRSERVER -> searchTorrServer(query, settings, viewedHashes)
        }
    }

    private fun clientWithTimeout(seconds: Int): OkHttpClient =
        baseClient.newBuilder()
            .connectTimeout(seconds.toLong().coerceAtLeast(5L), TimeUnit.SECONDS)
            .readTimeout(seconds.toLong().coerceAtLeast(10L), TimeUnit.SECONDS)
            .build()

    private fun browserGetRequest(url: String): Request =
        Request.Builder()
            .url(url)
            .header("User-Agent", BROWSER_USER_AGENT)
            .header("Accept", "application/json, text/plain, */*")
            .header("Accept-Language", "ru-RU,ru;q=0.9,en-US;q=0.8,en;q=0.7")
            .get()
            .build()

    private suspend fun searchJackett(
        query: String,
        movie: MediaItem?,
        clarification: Boolean,
        settings: AppSettings,
        viewedHashes: Set<String>
    ): SearchOutcome = coroutineScope {
        val links = selectLinks(
            settings.parserUseLink,
            settings.jackettUrl to settings.jackettKey,
            settings.jackettUrlTwo to settings.jackettKeyTwo
        )
        if (links.isEmpty()) {
            return@coroutineScope SearchOutcome.Error(
                "Парсер Jackett не настроен. Выберите готовую заготовку или укажите URL в настройках."
            )
        }

        val http = clientWithTimeout(settings.parserTimeoutSeconds)
        val outcomes = links.map { (rawBase, apiKey) ->
            async(Dispatchers.IO) {
                val primaryBase = normalizeBaseUrl(rawBase)
                val indexer = if (settings.jackettHealthyOnly) "status:healthy" else "all"
                val firstOutcome = executeJackettWithFallback(
                    http = http,
                    base = primaryBase,
                    indexer = indexer,
                    apiKey = apiKey,
                    query = query,
                    movie = movie,
                    clarification = clarification,
                    viewedHashes = viewedHashes
                )
                // Some JacRed mirrors return 0 results or 400 on status:healthy — automatically retry "all"
                if (indexer != "all" &&
                    (firstOutcome is SearchOutcome.Error ||
                        (firstOutcome is SearchOutcome.Success && firstOutcome.results.isEmpty()))
                ) {
                    val allOutcome = executeJackettWithFallback(
                        http = http,
                        base = primaryBase,
                        indexer = "all",
                        apiKey = apiKey,
                        query = query,
                        movie = movie,
                        clarification = clarification,
                        viewedHashes = viewedHashes
                    )
                    if (allOutcome is SearchOutcome.Success && allOutcome.results.isNotEmpty()) {
                        return@async allOutcome
                    }
                }
                firstOutcome
            }
        }.awaitAll()

        mergeOutcomes(outcomes)
    }

    private fun executeJackettWithFallback(
        http: OkHttpClient,
        base: String,
        indexer: String,
        apiKey: String,
        query: String,
        movie: MediaItem?,
        clarification: Boolean,
        viewedHashes: Set<String>
    ): SearchOutcome {
        val url = buildJackettUrl(base, indexer, apiKey, query, movie, clarification)
        val primary = executeJackettRequest(http, url, base, viewedHashes)
        if (primary is SearchOutcome.Success) return primary

        // Retry with alternate scheme if a public domain failed under http:// (e.g. HTTP 403 on http://jac.red)
        // or if https:// failed without explicit port
        val altBase = toggleSchemeFallback(base) ?: return primary
        val altUrl = buildJackettUrl(altBase, indexer, apiKey, query, movie, clarification)
        val altOutcome = executeJackettRequest(http, altUrl, altBase, viewedHashes)
        return if (altOutcome is SearchOutcome.Success) altOutcome else primary
    }

    private fun executeJackettRequest(
        http: OkHttpClient,
        url: String,
        base: String,
        viewedHashes: Set<String>
    ): SearchOutcome {
        return runCatching {
            val req = browserGetRequest(url)
            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    val hint = when (resp.code) {
                        401, 403 -> " (доступ отклонён / проверьте HTTPS или API-ключ)"
                        404 -> " (проверьте адрес сервера)"
                        else -> ""
                    }
                    return SearchOutcome.Error("Jackett ответил ошибкой HTTP ${resp.code} ($base)$hint")
                }
                val body = resp.body?.string() ?: return SearchOutcome.Error("Пустой ответ от $base")
                val root = json.parseToJsonElement(body).asObjectOrNull()
                    ?: return SearchOutcome.Error("Неверный формат ответа Jackett ($base)")
                val arr = root["Results"].asArrayOrNull()
                    ?: return SearchOutcome.Error("Нет поля Results от Jackett ($base)")
                val list = arr.mapNotNull { el ->
                    val o = el.asObjectOrNull() ?: return@mapNotNull null
                    val title = o["Title"].asStringOrNull() ?: return@mapNotNull null
                    val magnet = o["MagnetUri"].asStringOrNull().orEmpty()
                    val link = o["Link"].asStringOrNull().orEmpty()
                    if (magnet.isBlank() && link.isBlank()) return@mapNotNull null
                    val sizeBytes = o["Size"].asLongOrNull() ?: 0L
                    val tracker = o["Tracker"].asStringOrNull().orEmpty()
                    val hash = extractOrComputeHash(magnet, link, title, sizeBytes, tracker)
                    TorrentResult(
                        title = title,
                        tracker = tracker,
                        sizeBytes = sizeBytes,
                        sizeFormatted = TorrentTitleParser.formatBytes(sizeBytes),
                        seeders = o["Seeders"].asIntOrNull() ?: 0,
                        peers = o["Peers"].asIntOrNull() ?: 0,
                        magnetUri = magnet,
                        link = link,
                        publishDateText = o["PublishDate"].asStringOrNull()?.take(10).orEmpty(),
                        hash = hash,
                        viewed = hash in viewedHashes,
                        parsed = TorrentTitleParser.parse(title)
                    )
                }
                SearchOutcome.Success(list)
            }
        }.getOrElse { e ->
            SearchOutcome.Error("Нет ответа от Jackett ($base): ${e.localizedMessage ?: "таймаут"}")
        }
    }

    private suspend fun searchProwlarr(
        query: String,
        movie: MediaItem?,
        clarification: Boolean,
        settings: AppSettings,
        viewedHashes: Set<String>
    ): SearchOutcome = coroutineScope {
        val links = selectLinks(
            settings.parserUseLink,
            settings.prowlarrUrl to settings.prowlarrKey,
            settings.prowlarrUrlTwo to settings.prowlarrKeyTwo
        )
        if (links.isEmpty()) {
            return@coroutineScope SearchOutcome.Error("Укажите URL парсера Prowlarr в настройках")
        }

        val http = clientWithTimeout(settings.parserTimeoutSeconds)
        val outcomes = links.map { (rawBase, apiKey) ->
            async(Dispatchers.IO) {
                val base = normalizeBaseUrl(rawBase)
                val qEnc = URLEncoder.encode(query.trim(), "UTF-8")
                val type = if (!clarification && movie?.mediaType == MediaType.TV) "tvsearch" else "search"
                val url = buildString {
                    append("$base/api/v1/search?apikey=${URLEncoder.encode(apiKey, "UTF-8")}&query=$qEnc&type=$type")
                    if (!clarification && movie != null) {
                        append("&categories=${if (movie.mediaType == MediaType.TV) 5000 else 2000}")
                    }
                }
                runCatching {
                    val req = browserGetRequest(url)
                    http.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) {
                            return@async SearchOutcome.Error("Prowlarr ошибка HTTP ${resp.code} ($base)")
                        }
                        val body = resp.body?.string() ?: return@async SearchOutcome.Error("Пустой ответ от $base")
                        val arr = json.parseToJsonElement(body).asArrayOrNull()
                            ?: return@async SearchOutcome.Error("Неверный формат ответа Prowlarr ($base)")
                        val list = arr.mapNotNull { el ->
                            val o = el.asObjectOrNull() ?: return@mapNotNull null
                            if (o["protocol"].asStringOrNull() != "torrent") return@mapNotNull null
                            val title = o["title"].asStringOrNull() ?: return@mapNotNull null
                            val dl = o["downloadUrl"].asStringOrNull().orEmpty()
                            val magnet = o["magnetUrl"].asStringOrNull()?.takeIf { it.isNotBlank() } ?: dl
                            if (magnet.isBlank() && dl.isBlank()) return@mapNotNull null
                            val sizeBytes = o["size"].asLongOrNull() ?: 0L
                            val tracker = o["indexer"].asStringOrNull().orEmpty()
                            val hash = extractOrComputeHash(magnet, dl, title, sizeBytes, tracker)
                            TorrentResult(
                                title = title,
                                tracker = tracker,
                                sizeBytes = sizeBytes,
                                sizeFormatted = TorrentTitleParser.formatBytes(sizeBytes),
                                seeders = o["seeders"].asIntOrNull() ?: 0,
                                peers = o["leechers"].asIntOrNull() ?: 0,
                                magnetUri = magnet,
                                link = dl,
                                publishDateText = o["publishDate"].asStringOrNull()?.take(10).orEmpty(),
                                hash = hash,
                                viewed = hash in viewedHashes,
                                parsed = TorrentTitleParser.parse(title)
                            )
                        }
                        SearchOutcome.Success(list)
                    }
                }.getOrElse { e ->
                    SearchOutcome.Error("Нет ответа от Prowlarr ($base): ${e.localizedMessage ?: "таймаут"}")
                }
            }
        }.awaitAll()

        mergeOutcomes(outcomes)
    }

    private suspend fun searchTorrServer(
        query: String,
        settings: AppSettings,
        viewedHashes: Set<String>
    ): SearchOutcome = coroutineScope {
        val base = normalizeBaseUrl(settings.activeTorrServerUrl)
        if (base.isBlank()) {
            return@coroutineScope SearchOutcome.Error("Укажите URL TorrServer в настройках")
        }
        val http = clientWithTimeout(settings.parserTimeoutSeconds)
        val paths = when (settings.torrserverSearchType) {
            "rutor" -> listOf("/search/")
            "torznab" -> listOf("/torznab/search/")
            else -> listOf("/search/", "/torznab/search/")
        }

        val outcomes = paths.map { path ->
            async(Dispatchers.IO) {
                val qEnc = URLEncoder.encode(query.trim(), "UTF-8")
                val url = "$base$path?query=$qEnc"
                runCatching {
                    val builder = Request.Builder()
                        .url(url)
                        .header("User-Agent", BROWSER_USER_AGENT)
                        .get()
                    TorrServerClient.applyAuthHeader(builder, settings)
                    http.newCall(builder.build()).execute().use { resp ->
                        if (!resp.isSuccessful) {
                            return@async SearchOutcome.Error("TorrServer ошибка HTTP ${resp.code}")
                        }
                        val body = resp.body?.string() ?: return@async SearchOutcome.Error("Пустой ответ")
                        val arr = json.parseToJsonElement(body).asArrayOrNull()
                            ?: return@async SearchOutcome.Error("Неверный формат ответа TorrServer")
                        val list = arr.mapNotNull { el ->
                            val o = el.asObjectOrNull() ?: return@mapNotNull null
                            val title = o["Title"].asStringOrNull() ?: return@mapNotNull null
                            val sizeStr = o["Size"].asStringOrNull().orEmpty()
                            val sizeBytes = TorrentTitleParser.parseSizeToBytes(sizeStr)
                            val link = o["Link"].asStringOrNull().orEmpty()
                            val magnet = o["Magnet"].asStringOrNull()?.takeIf { it.isNotBlank() }
                                ?: if (link.startsWith("magnet:", ignoreCase = true)) link else ""
                            if (magnet.isBlank() && link.isBlank()) return@mapNotNull null
                            val tracker = o["Tracker"].asStringOrNull().orEmpty()
                            val hash = extractOrComputeHash(magnet, link, title, sizeBytes, tracker)
                            TorrentResult(
                                title = title,
                                tracker = tracker,
                                sizeBytes = sizeBytes,
                                sizeFormatted = sizeStr.ifBlank { TorrentTitleParser.formatBytes(sizeBytes) },
                                seeders = o["Seed"].asIntOrNull() ?: 0,
                                peers = o["Peer"].asIntOrNull() ?: 0,
                                magnetUri = magnet,
                                link = link,
                                publishDateText = o["CreateDate"].asStringOrNull()?.take(10).orEmpty(),
                                hash = hash,
                                viewed = hash in viewedHashes,
                                parsed = TorrentTitleParser.parse(title)
                            )
                        }
                        SearchOutcome.Success(list)
                    }
                }.getOrElse { e ->
                    SearchOutcome.Error("Нет ответа от TorrServer ($path): ${e.localizedMessage ?: "ошибка"}")
                }
            }
        }.awaitAll()

        mergeOutcomes(outcomes)
    }

    private fun extractOrComputeHash(
        magnet: String,
        link: String,
        title: String,
        sizeBytes: Long,
        tracker: String
    ): String {
        val btih = Regex("""btih:([a-fA-F0-9]{40}|[A-Za-z2-7]{32})""").find(magnet)?.groupValues?.get(1)
        if (!btih.isNullOrBlank()) return btih.lowercase()
        val raw = "$title|$sizeBytes|$tracker|${link.ifBlank { magnet }}"
        val digest = MessageDigest.getInstance("SHA-1").digest(raw.toByteArray(Charsets.UTF_8))
        return digest.take(10).joinToString("") { "%02x".format(it) }
    }

    private fun mergeOutcomes(outcomes: List<SearchOutcome>): SearchOutcome {
        val successes = outcomes.filterIsInstance<SearchOutcome.Success>()
        val nonEmpty = successes.filter { it.results.isNotEmpty() }
        if (nonEmpty.isEmpty() && successes.isEmpty()) {
            val firstErr = outcomes.filterIsInstance<SearchOutcome.Error>().firstOrNull()?.message
                ?: "Не удалось выполнить поиск"
            return SearchOutcome.Error(firstErr)
        }
        val merged = successes.flatMap { it.results }
            .distinctBy { it.hash }
        return SearchOutcome.Success(merged)
    }

    private fun selectLinks(
        mode: LinkUseMode,
        one: Pair<String, String>,
        two: Pair<String, String>
    ): List<Pair<String, String>> = when (mode) {
        LinkUseMode.ONE -> listOfNotNull(one.takeIf { it.first.isNotBlank() })
        LinkUseMode.TWO -> listOfNotNull(two.takeIf { it.first.isNotBlank() })
        LinkUseMode.BOTH -> listOfNotNull(
            one.takeIf { it.first.isNotBlank() },
            two.takeIf { it.first.isNotBlank() }
        )
    }

    companion object {
        const val BROWSER_USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

        val JACKETT_PRESETS = listOf(
            JackettPreset(
                id = "jacred_combo",
                title = "JacRed RU + Jac.Red (Рекомендуемый)",
                subtitle = "Оба публичных парсера без API-ключа",
                primaryUrl = "https://jac-red.ru",
                primaryKey = "",
                secondaryUrl = "https://jac.red",
                secondaryKey = "",
                linkMode = LinkUseMode.BOTH
            ),
            JackettPreset(
                id = "jac_red_ru",
                title = "Jac-Red.ru",
                subtitle = "Быстрый публичный агрегатор (без ключа)",
                primaryUrl = "https://jac-red.ru",
                primaryKey = ""
            ),
            JackettPreset(
                id = "jac_red",
                title = "Jac.Red",
                subtitle = "Классический парсер Lampa (без ключа)",
                primaryUrl = "https://jac.red",
                primaryKey = ""
            ),
            JackettPreset(
                id = "viewbox",
                title = "Viewbox JacRed",
                subtitle = "Зеркало jacred.viewbox.dev (ключ: viewbox)",
                primaryUrl = "https://jacred.viewbox.dev",
                primaryKey = "viewbox"
            ),
            JackettPreset(
                id = "jacred_pro",
                title = "JacRed Pro",
                subtitle = "Публичное зеркало jacred.pro",
                primaryUrl = "https://jacred.pro",
                primaryKey = ""
            ),
            JackettPreset(
                id = "local_jackett",
                title = "Свой локальный Jackett",
                subtitle = "Шаблон http://192.168.1.100:9117",
                primaryUrl = "http://192.168.1.100:9117",
                primaryKey = ""
            )
        )

        fun buildJackettUrl(
            base: String,
            indexer: String,
            apiKey: String,
            query: String,
            movie: MediaItem?,
            clarification: Boolean = false
        ): String = buildString {
            val qEnc = URLEncoder.encode(query.trim(), "UTF-8")
            append("$base/api/v2.0/indexers/$indexer/results?apikey=${URLEncoder.encode(apiKey, "UTF-8")}&Query=$qEnc")
            if (movie != null) {
                if (!clarification) {
                    append("&title=${URLEncoder.encode(movie.title, "UTF-8")}")
                    if (movie.originalTitle.isNotBlank()) {
                        append("&title_original=${URLEncoder.encode(movie.originalTitle, "UTF-8")}")
                    }
                }
                val yr = movie.year.take(4)
                if (yr.length == 4) append("&year=$yr")
                append("&is_serial=${if (movie.mediaType == MediaType.TV) 2 else 1}")
                if (!clarification) {
                    append("&Category[]=${if (movie.mediaType == MediaType.TV) 5000 else 2000}")
                }
            }
        }

        internal fun toggleSchemeFallback(base: String): String? {
            val hostPart = base.removePrefix("https://").removePrefix("http://").substringBefore('/')
            val isIpOrLocal = hostPart.startsWith("localhost", ignoreCase = true) ||
                hostPart.startsWith("127.") ||
                hostPart.startsWith("192.168.") ||
                hostPart.startsWith("10.")
            if (isIpOrLocal) return null
            return when {
                base.startsWith("http://", ignoreCase = true) -> "https://" + base.substring(7)
                base.startsWith("https://", ignoreCase = true) -> "http://" + base.substring(8)
                else -> null
            }
        }
    }
}
