package com.lampa.nativeapp.data.remote

import com.lampa.nativeapp.data.local.BookmarkEntity
import com.lampa.nativeapp.data.local.SettingsRepository
import com.lampa.nativeapp.data.model.CollectionCatalogItem
import com.lampa.nativeapp.data.model.CommentItem
import com.lampa.nativeapp.data.model.ContentRow
import com.lampa.nativeapp.data.model.CubAccount
import com.lampa.nativeapp.data.model.CubAchievement
import com.lampa.nativeapp.data.model.CubExtension
import com.lampa.nativeapp.data.model.CubNotice
import com.lampa.nativeapp.data.model.CubProfile
import com.lampa.nativeapp.data.model.DeviceCodeSession
import com.lampa.nativeapp.data.model.FeedItem
import com.lampa.nativeapp.data.model.MediaItem
import com.lampa.nativeapp.data.model.MediaType
import com.lampa.nativeapp.data.model.PagedResult
import com.lampa.nativeapp.data.model.ReactionItem
import com.lampa.nativeapp.data.model.RowIconType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder

class CubApi(
    private val client: OkHttpClient,
    private val json: Json,
    private val settingsRepository: SettingsRepository,
    private val mirrors: LampaMirrors,
    private val tmdbApi: TmdbApi
) {
    private suspend fun domain(): String = mirrors.activeDomain()

    private suspend fun getJson(
        url: String,
        withAuth: Boolean = false
    ): JsonObject? = withContext(Dispatchers.IO) {
        val builder = Request.Builder().url(url).get()
        if (withAuth) {
            val account = settingsRepository.currentAccount()
            if (account.isLoggedIn) {
                builder.header("token", account.token)
                builder.header("profile", account.profile.id.toString())
            }
        }
        runCatching {
            client.newCall(builder.build()).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val raw = resp.body?.string() ?: return@use null
                json.parseToJsonElement(raw).jsonObject
            }
        }.getOrNull()
    }

    private suspend fun postForm(
        url: String,
        params: Map<String, String>,
        withAuth: Boolean = false
    ): Pair<Int, JsonObject?> = withContext(Dispatchers.IO) {
        val form = FormBody.Builder().apply {
            params.forEach { (k, v) -> add(k, v) }
        }.build()
        val builder = Request.Builder().url(url).post(form)
        if (withAuth) {
            val account = settingsRepository.currentAccount()
            if (account.isLoggedIn) {
                builder.header("token", account.token)
                builder.header("profile", account.profile.id.toString())
            }
        }
        runCatching {
            client.newCall(builder.build()).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                val obj = runCatching { json.parseToJsonElement(raw).jsonObject }.getOrNull()
                resp.code to obj
            }
        }.getOrElse { 0 to null }
    }

    suspend fun loadCubHomeRows(): List<ContentRow> = coroutineScope {
        val dom = domain()
        val settings = settingsRepository.currentSettings()
        val emailEnc = withContext(Dispatchers.IO) {
            URLEncoder.encode(settingsRepository.currentAccount().email, "UTF-8")
        }

        val specs = listOf(
            Triple("cub_now_watch", "Сейчас смотрят (CUB)", "https://tmdb.$dom/?sort=now_playing&email=$emailEnc") to RowIconType.NONE,
            Triple("cub_latest", "Новинки (CUB)", "https://tmdb.$dom/?sort=latest&email=$emailEnc") to RowIconType.NONE,
            Triple("cub_fire", "Огонь (CUB)", "https://tmdb.$dom/top/fire/movie?email=$emailEnc") to RowIconType.FIRE,
            Triple("cub_uhd", "В высоком качестве 4K", "https://tmdb.$dom/?sort=latest&uhd=true&email=$emailEnc") to RowIconType.NONE,
            Triple("cub_top100_movie", "Топ 100 — Фильмы", "https://tmdb.$dom/top/hundred/movie?email=$emailEnc") to RowIconType.TOP,
            Triple("cub_top100_tv", "Топ 100 — Сериалы", "https://tmdb.$dom/top/hundred/tv?email=$emailEnc") to RowIconType.TOP
        )

        specs.map { (triple, iconType) ->
            async {
                val (id, title, url) = triple
                val obj = getJson(url)
                val defaultType = if ("tv" in id) MediaType.TV else MediaType.MOVIE
                val items = obj?.let { tmdbApi.parseResults(it, defaultType, settings, isWide = id == "cub_uhd") }
                    ?.map { it.copy(source = "cub") }.orEmpty()
                if (items.isEmpty()) null else ContentRow(
                    id = id,
                    title = title,
                    items = items,
                    source = "cub",
                    categoryUrl = url,
                    isWide = id == "cub_uhd",
                    iconType = iconType
                )
            }
        }.mapNotNull { it.await() }
    }

    suspend fun loadReleases(page: Int = 1): PagedResult<MediaItem> = coroutineScope {
        val dom = domain()
        val settings = settingsRepository.currentSettings()
        val obj = getJson("https://tmdb.$dom/?sort=releases&results=20&page=$page")
            ?: return@coroutineScope PagedResult(page, page, 0, emptyList())
        val rawItems = tmdbApi.parseResults(obj, MediaType.MOVIE, settings).map { it.copy(source = "cub") }
        val enriched = rawItems.map { item ->
            async {
                val imdb = item.imdbId
                if (!imdb.isNullOrBlank()) {
                    tmdbApi.findByImdbId(imdb, item.mediaType)?.copy(
                        imdbId = imdb,
                        imdbRating = item.imdbRating,
                        kpRating = item.kpRating,
                        releaseQuality = item.releaseQuality
                    ) ?: item
                } else item
            }
        }.map { it.await() }

        PagedResult(
            page = obj["page"]?.jsonPrimitive?.intOrNull ?: page,
            totalPages = obj["total_pages"]?.jsonPrimitive?.intOrNull ?: 1,
            totalResults = obj["total_results"]?.jsonPrimitive?.intOrNull ?: enriched.size,
            results = enriched
        )
    }

    suspend fun loadCollections(category: String = "new"): List<CollectionCatalogItem> {
        val dom = domain()
        val obj = getJson("https://$dom/api/collections/list?category=$category") ?: return emptyList()
        return obj["results"]?.jsonArray?.mapNotNull { el ->
            val c = el.jsonObject
            val id = c["id"]?.jsonPrimitive?.content ?: return@mapNotNull null
            CollectionCatalogItem(
                id = id,
                title = c["title"]?.jsonPrimitive?.content ?: "Подборка",
                posterPath = c["poster_path"]?.jsonPrimitive?.content?.takeIf { it != "null" },
                backdropPath = c["backdrop_path"]?.jsonPrimitive?.content?.takeIf { it != "null" }
            )
        }.orEmpty()
    }

    suspend fun loadCollectionItems(collectionId: String, page: Int = 1): PagedResult<MediaItem> {
        val dom = domain()
        val settings = settingsRepository.currentSettings()
        val obj = getJson("https://tmdb.$dom/collections/$collectionId?page=$page")
            ?: return PagedResult(page, page, 0, emptyList())
        val items = tmdbApi.parseResults(obj, MediaType.MOVIE, settings)
        return PagedResult(
            page = obj["page"]?.jsonPrimitive?.intOrNull ?: page,
            totalPages = obj["total_pages"]?.jsonPrimitive?.intOrNull ?: 1,
            totalResults = obj["total_results"]?.jsonPrimitive?.intOrNull ?: items.size,
            results = items
        )
    }

    suspend fun loadFeed(): List<FeedItem> {
        val dom = domain()
        val settings = settingsRepository.currentSettings()
        val obj = getJson("https://$dom/api/feed/all") ?: return emptyList()
        val arr = obj["results"]?.jsonArray ?: obj["feed"]?.jsonArray ?: return emptyList()
        return arr.mapIndexedNotNull { idx, el ->
            val f = el.jsonObject
            val type = f["type"]?.jsonPrimitive?.content ?: "popular"
            val cardType = if (f["card_type"]?.jsonPrimitive?.content == "tv") MediaType.TV else MediaType.MOVIE
            val dataObj = f["data"]?.jsonObject ?: return@mapIndexedNotNull null
            val cardId = f["card_id"]?.jsonPrimitive?.intOrNull ?: dataObj["id"]?.jsonPrimitive?.intOrNull ?: idx
            val parsedCard = tmdbApi.parseMediaObject(
                JsonObject(dataObj + mapOf("id" to kotlinx.serialization.json.JsonPrimitive(cardId))),
                cardType,
                settings
            ) ?: return@mapIndexedNotNull null
            val still = dataObj["episode"]?.let {
                if (it is JsonObject) it["still_path"]?.jsonPrimitive?.content?.takeIf { s -> s != "null" } else null
            }
            FeedItem(
                id = "${type}_${cardId}_$idx",
                type = type,
                card = parsedCard,
                stillPath = still,
                tags = parsedCard.genreIds.mapNotNull { gid ->
                    (TmdbApi.MOVIE_GENRES + TmdbApi.TV_GENRES).firstOrNull { it.id == gid }?.name
                }
            )
        }
    }

    suspend fun loadReactions(mediaType: MediaType, id: Int): List<ReactionItem> {
        val dom = domain()
        val obj = getJson("https://$dom/api/reactions/get/${mediaType.apiValue}_$id") ?: return emptyList()
        return obj["result"]?.jsonArray?.mapNotNull { el ->
            val r = el.jsonObject
            val type = r["type"]?.jsonPrimitive?.content ?: return@mapNotNull null
            val counter = r["counter"]?.jsonPrimitive?.intOrNull ?: 0
            ReactionItem(type, counter)
        }.orEmpty().sortedByDescending { it.counter }
    }

    suspend fun addReaction(mediaType: MediaType, id: Int, reactionType: String): Boolean {
        val dom = domain()
        val uid = settingsRepository.getOrCreateUid()
        val obj = getJson("https://$dom/api/reactions/add/${mediaType.apiValue}_$id/$reactionType?uid=$uid")
        return obj != null && obj["error"] == null
    }

    suspend fun loadComments(mediaType: MediaType, id: Int, page: Int = 1): List<CommentItem> {
        val dom = domain()
        val lang = settingsRepository.currentSettings().appLanguage.ifBlank { "ru" }
        val obj = getJson("https://$dom/api/discuss/get/${mediaType.apiValue}_$id/$page/$lang") ?: return emptyList()
        return obj["result"]?.jsonArray?.mapNotNull { el ->
            val c = el.jsonObject
            CommentItem(
                id = c["id"]?.jsonPrimitive?.intOrNull?.toLong() ?: 0L,
                userName = c["user"]?.jsonObject?.get("name")?.jsonPrimitive?.content
                    ?: c["name"]?.jsonPrimitive?.content ?: "Пользователь",
                avatar = c["user"]?.jsonObject?.get("avatar")?.jsonPrimitive?.content.orEmpty(),
                text = c["comment"]?.jsonPrimitive?.content ?: c["text"]?.jsonPrimitive?.content ?: return@mapNotNull null,
                date = c["date"]?.jsonPrimitive?.content ?: "",
                likes = c["likes"]?.jsonPrimitive?.intOrNull ?: 0
            )
        }.orEmpty()
    }

    suspend fun addComment(mediaType: MediaType, id: Int, text: String): Boolean {
        val dom = domain()
        val (code, obj) = postForm(
            url = "https://$dom/api/discuss/add",
            params = mapOf(
                "card_id" to "${mediaType.apiValue}_$id",
                "comment" to text
            ),
            withAuth = true
        )
        return code in 200..299 && (obj?.get("secuses")?.jsonPrimitive?.booleanOrNull != false)
    }

    // --- CUB Account & Auth ---

    suspend fun requestDeviceCode(): DeviceCodeSession? {
        val dom = domain()
        val (code, obj) = postForm(
            url = "https://$dom/api/device/code",
            params = mapOf("client" to "lampa")
        )
        if (code !in 200..299 || obj == null) return null
        val userCode = obj["user_code"]?.jsonPrimitive?.content ?: return null
        val deviceCode = obj["device_code"]?.jsonPrimitive?.content ?: return null
        return DeviceCodeSession(
            deviceCode = deviceCode,
            userCode = userCode,
            expiresInSeconds = obj["expires_in"]?.jsonPrimitive?.intOrNull ?: 600,
            intervalSeconds = obj["interval"]?.jsonPrimitive?.intOrNull ?: 5,
            verificationUrl = "https://$dom/activate?code=$userCode"
        )
    }

    suspend fun pollDeviceToken(deviceCode: String): CubAccount? {
        val dom = domain()
        val (code, obj) = postForm(
            url = "https://$dom/api/device/token",
            params = mapOf("device_code" to deviceCode)
        )
        if (code !in 200..299 || obj == null) return null
        if (obj["status"]?.jsonPrimitive?.content != "approved") return null
        return parseAccountResponse(obj)?.also { settingsRepository.saveAccount(it) }
    }

    suspend fun signInWithCode(sixDigitCode: String): CubAccount? {
        val dom = domain()
        val (code, obj) = postForm(
            url = "https://$dom/api/device/add",
            params = mapOf("code" to sixDigitCode.trim())
        )
        if (code !in 200..299 || obj == null) return null
        return parseAccountResponse(obj)?.also { settingsRepository.saveAccount(it) }
    }

    suspend fun signInWithEmailPassword(email: String, password: String): Pair<CubAccount?, String?> {
        val dom = domain()
        val (code, obj) = postForm(
            url = "https://$dom/api/users/signin",
            params = mapOf("email" to email.trim(), "password" to password)
        )
        if (obj == null || code !in 200..299) {
            return null to "Ошибка соединения ($code)"
        }
        val account = parseAccountResponse(obj)
        return if (account != null) {
            settingsRepository.saveAccount(account)
            account to null
        } else {
            val msg = obj["text"]?.jsonPrimitive?.content ?: "Неверный логин или пароль"
            null to msg
        }
    }

    suspend fun logout() {
        val dom = domain()
        postForm("https://$dom/api/users/logout", emptyMap(), withAuth = true)
        settingsRepository.clearAccount()
    }

    suspend fun loadProfiles(): List<CubProfile> {
        val dom = domain()
        val obj = getJson("https://$dom/api/profiles/all", withAuth = true) ?: return emptyList()
        return obj["profiles"]?.jsonArray?.mapNotNull { el ->
            val p = el.jsonObject
            CubProfile(
                id = p["id"]?.jsonPrimitive?.intOrNull ?: return@mapNotNull null,
                name = p["name"]?.jsonPrimitive?.content ?: "Профиль",
                icon = p["icon"]?.jsonPrimitive?.content.orEmpty(),
                child = p["child"]?.jsonPrimitive?.booleanOrNull ?: false,
                age = p["age"]?.jsonPrimitive?.intOrNull ?: 18
            )
        }.orEmpty()
    }

    suspend fun selectProfile(profile: CubProfile) {
        val current = settingsRepository.currentAccount()
        settingsRepository.saveAccount(current.copy(profile = profile))
    }

    suspend fun loadNotices(): List<CubNotice> {
        val dom = domain()
        val obj = getJson("https://$dom/api/notice/all?with=friend_recommend,person_movie", withAuth = true)
            ?: return emptyList()
        return obj["notice"]?.jsonArray?.mapNotNull { el ->
            val n = el.jsonObject
            val data = n["data"]?.jsonObject
            CubNotice(
                id = n["id"]?.jsonPrimitive?.content ?: System.nanoTime().toString(),
                title = data?.get("title")?.jsonPrimitive?.content ?: n["title"]?.jsonPrimitive?.content ?: "Уведомление",
                description = data?.get("text")?.jsonPrimitive?.content ?: n["text"]?.jsonPrimitive?.content.orEmpty(),
                time = n["date"]?.jsonPrimitive?.content.orEmpty(),
                season = data?.get("season")?.jsonPrimitive?.intOrNull,
                episode = data?.get("episode")?.jsonPrimitive?.intOrNull,
                voice = data?.get("voice")?.jsonPrimitive?.content
            )
        }.orEmpty()
    }

    suspend fun loadSubscribes(): List<MediaItem> {
        val dom = domain()
        val settings = settingsRepository.currentSettings()
        val obj = getJson("https://$dom/api/notifications/all", withAuth = true) ?: return emptyList()
        return obj["notifications"]?.jsonArray?.mapNotNull { el ->
            val n = el.jsonObject
            val cardStr = n["card"]?.jsonPrimitive?.content ?: return@mapNotNull null
            val cardObj = runCatching { json.parseToJsonElement(cardStr).jsonObject }.getOrNull()
                ?: return@mapNotNull null
            tmdbApi.parseMediaObject(cardObj, MediaType.TV, settings)
        }.orEmpty()
    }

    suspend fun loadAchievements(): List<CubAchievement> {
        val dom = domain()
        val obj = getJson("https://$dom/api/achievements/all", withAuth = true) ?: return emptyList()
        return obj["achievements"]?.jsonArray?.mapNotNull { el ->
            val a = el.jsonObject
            CubAchievement(
                id = a["id"]?.jsonPrimitive?.content ?: return@mapNotNull null,
                title = a["name"]?.jsonPrimitive?.content ?: "Достижение",
                description = a["descr"]?.jsonPrimitive?.content.orEmpty(),
                iconUrl = a["icon"]?.jsonPrimitive?.content,
                unlocked = a["unlocked"]?.jsonPrimitive?.booleanOrNull ?: false,
                progress = a["progress"]?.jsonPrimitive?.intOrNull ?: 0,
                target = a["target"]?.jsonPrimitive?.intOrNull ?: 1
            )
        }.orEmpty()
    }

    suspend fun syncBookmarksFromServer(): List<BookmarkEntity> {
        val dom = domain()
        val settings = settingsRepository.currentSettings()
        val obj = getJson("https://$dom/api/bookmarks/all", withAuth = true) ?: return emptyList()
        return obj["bookmarks"]?.jsonArray?.mapNotNull { el ->
            val b = el.jsonObject
            val type = b["type"]?.jsonPrimitive?.content ?: return@mapNotNull null
            val dataStr = b["data"]?.jsonPrimitive?.content ?: return@mapNotNull null
            val cardObj = runCatching { json.parseToJsonElement(dataStr).jsonObject }.getOrNull()
                ?: return@mapNotNull null
            val item = tmdbApi.parseMediaObject(cardObj, MediaType.MOVIE, settings) ?: return@mapNotNull null
            BookmarkEntity(
                cardId = item.id,
                bookmarkType = type,
                mediaType = item.mediaType.apiValue,
                title = item.title,
                originalTitle = item.originalTitle,
                overview = item.overview,
                posterPath = item.posterPath,
                backdropPath = item.backdropPath,
                releaseDate = item.releaseDate,
                voteAverage = item.voteAverage,
                source = item.source,
                imdbId = item.imdbId
            )
        }.orEmpty()
    }

    suspend fun pushBookmark(method: String, type: String, item: MediaItem) {
        val account = settingsRepository.currentAccount()
        if (!account.isLoggedIn) return
        val dom = domain()
        val cardJson = """{"id":${item.id},"title":${jsonString(item.title)},"name":${if (item.mediaType == MediaType.TV) jsonString(item.title) else "null"},"poster_path":${jsonString(item.posterPath)},"backdrop_path":${jsonString(item.backdropPath)},"release_date":${jsonString(item.releaseDate)},"vote_average":${item.voteAverage}}"""
        postForm(
            url = "https://$dom/api/bookmarks/$method",
            params = mapOf(
                "type" to type,
                "card_id" to item.id.toString(),
                "data" to cardJson
            ),
            withAuth = true
        )
    }

    suspend fun loadExtensionsStore(): Map<String, List<CubExtension>> {
        val dom = domain()
        val obj = getJson("https://$dom/api/extensions/list", withAuth = true) ?: return emptyMap()
        val out = linkedMapOf<String, List<CubExtension>>()
        val results = obj["results"]?.jsonArray
        if (results != null) {
            results.forEach { catEl ->
                val cat = catEl.jsonObject
                val title = cat["title"]?.jsonPrimitive?.content ?: "Расширения"
                val items = cat["results"]?.jsonArray?.mapNotNull { parseExtension(it.jsonObject, dom, title) }.orEmpty()
                if (items.isNotEmpty()) out[title] = items
            }
        } else {
            val best = obj["best"]?.jsonArray?.mapNotNull { parseExtension(it.jsonObject, dom, "Популярные") }.orEmpty()
            val all = obj["plugins"]?.jsonArray?.mapNotNull { parseExtension(it.jsonObject, dom, "Библиотека") }.orEmpty()
            if (best.isNotEmpty()) out["Популярные"] = best
            if (all.isNotEmpty()) out["Библиотека"] = all
        }
        return out
    }

    private fun parseExtension(obj: JsonObject, dom: String, category: String): CubExtension? {
        val link = obj["link"]?.jsonPrimitive?.content ?: obj["url"]?.jsonPrimitive?.content ?: return null
        val icon = obj["icon"]?.jsonPrimitive?.content?.takeIf { it != "null" && it.isNotBlank() }
        return CubExtension(
            id = obj["id"]?.jsonPrimitive?.content ?: link,
            name = obj["name"]?.jsonPrimitive?.content ?: "Плагин",
            description = obj["descr"]?.jsonPrimitive?.content.orEmpty(),
            instruction = obj["instruction"]?.jsonPrimitive?.content.orEmpty(),
            author = obj["author"]?.jsonPrimitive?.content.orEmpty(),
            url = link,
            iconUrl = icon?.let { "https://$dom/img/extensions/icons/$it" },
            colorHex = obj["color"]?.jsonPrimitive?.content,
            installsCount = obj["installs"]?.jsonPrimitive?.intOrNull ?: 0,
            category = category,
            price = obj["price"]?.jsonPrimitive?.content.orEmpty()
        )
    }

    private fun parseAccountResponse(obj: JsonObject): CubAccount? {
        val token = obj["token"]?.jsonPrimitive?.content ?: return null
        val email = obj["email"]?.jsonPrimitive?.content.orEmpty()
        val pObj = obj["profile"]?.let { if (it is JsonObject) it else null }
        val profile = CubProfile(
            id = pObj?.get("id")?.jsonPrimitive?.intOrNull ?: 0,
            name = pObj?.get("name")?.jsonPrimitive?.content ?: email.substringBefore('@').ifBlank { "Профиль" },
            icon = pObj?.get("icon")?.jsonPrimitive?.content.orEmpty(),
            child = pObj?.get("child")?.jsonPrimitive?.booleanOrNull ?: false,
            age = pObj?.get("age")?.jsonPrimitive?.intOrNull ?: 18
        )
        return CubAccount(
            email = email,
            token = token,
            profile = profile,
            userId = obj["id"]?.jsonPrimitive?.intOrNull ?: 0
        )
    }

    private fun jsonString(value: String?): String =
        if (value == null) "null" else "\"${value.replace("\\", "\\\\").replace("\"", "\\\"")}\""
}
