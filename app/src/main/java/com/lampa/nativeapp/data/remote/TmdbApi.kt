package com.lampa.nativeapp.data.remote

import com.lampa.nativeapp.data.local.SettingsRepository
import com.lampa.nativeapp.data.model.AppSettings
import com.lampa.nativeapp.data.model.CastMember
import com.lampa.nativeapp.data.model.CompanyInfo
import com.lampa.nativeapp.data.model.ContentRow
import com.lampa.nativeapp.data.model.DiscoverFilter
import com.lampa.nativeapp.data.model.EpisodeInfo
import com.lampa.nativeapp.data.model.GenreItem
import com.lampa.nativeapp.data.model.MediaDetail
import com.lampa.nativeapp.data.model.MediaItem
import com.lampa.nativeapp.data.model.MediaType
import com.lampa.nativeapp.data.model.PagedResult
import com.lampa.nativeapp.data.model.PersonDetail
import com.lampa.nativeapp.data.model.RowIconType
import com.lampa.nativeapp.data.model.SeasonSummary
import com.lampa.nativeapp.data.model.VideoTrailer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class TmdbApi(
    private val client: OkHttpClient,
    private val json: Json,
    private val settingsRepository: SettingsRepository
) {
    companion object {
        const val API_KEY = "4ef0d7355d9ffb5151e987764708ce96"

        val MOVIE_GENRES = listOf(
            GenreItem(28, "Боевик"),
            GenreItem(12, "Приключения"),
            GenreItem(16, "Мультфильм"),
            GenreItem(35, "Комедия"),
            GenreItem(80, "Криминал"),
            GenreItem(99, "Документальный"),
            GenreItem(18, "Драма"),
            GenreItem(10751, "Семейный"),
            GenreItem(14, "Фэнтези"),
            GenreItem(36, "История"),
            GenreItem(27, "Ужасы"),
            GenreItem(10402, "Музыка"),
            GenreItem(9648, "Детектив"),
            GenreItem(10749, "Мелодрама"),
            GenreItem(878, "Фантастика"),
            GenreItem(10770, "Телевизионный фильм"),
            GenreItem(53, "Триллер"),
            GenreItem(10752, "Военный"),
            GenreItem(37, "Вестерн")
        )

        val TV_GENRES = listOf(
            GenreItem(10759, "Боевик и Приключения"),
            GenreItem(16, "Мультфильм"),
            GenreItem(35, "Комедия"),
            GenreItem(80, "Криминал"),
            GenreItem(99, "Документальный"),
            GenreItem(18, "Драма"),
            GenreItem(10751, "Семейный"),
            GenreItem(10762, "Детский"),
            GenreItem(9648, "Детектив"),
            GenreItem(10763, "Новости"),
            GenreItem(10764, "Реалити-шоу"),
            GenreItem(10765, "Фантастика и Фэнтези"),
            GenreItem(10766, "Мыльная опера"),
            GenreItem(10767, "Ток-шоу"),
            GenreItem(10768, "Война и Политика"),
            GenreItem(37, "Вестерн")
        )

        val KEYWORDS_MOVIE = listOf(
            9663 to "Сиквелы",
            9717 to "По комиксам",
            9882 to "Космос",
            10349 to "Выживание",
            12377 to "Зомби",
            10873 to "Школа",
            9748 to "Месть",
            703 to "Детектив",
            14544 to "Роботы",
            3133 to "Вампиры",
            9951 to "Пришельцы",
            6149 to "Полиция",
            470 to "Шпионы",
            10617 to "Катастрофы"
        )

        private val TITLE_FILTER_WORDS = listOf(
            "путин", "россия", "putin", "russia", "лукашенко", "lukashenko",
            "навальный", "navalny", "буча", "мариуполь", "гомосекс", "homosex", "кремль"
        )

        private val ADULT_KEYWORDS_REGEX = Regex(
            """\b(porn\w*|sex|sexploitation|xxx|erotic\w*|fetish\w*|bdsm|bondage|sado\w*|masochism|voyeurism|exhibitionism|incest\w*|softcore|nude|nudity|nudism|naked|pink film)\b""",
            RegexOption.IGNORE_CASE
        )

        private val LGBT_KEYWORDS = setOf(
            "lgbt", "queer", "gay", "lesbian", "bisexual", "bisexuality", "homosexual",
            "homosexuality", "transgender", "boys' love", "boys love", "gay romance",
            "gay love", "lesbian romance", "lesbian love", "queer romance"
        )

        fun imageUrl(path: String?, size: String = "w300", settings: AppSettings? = null): String {
            if (path.isNullOrBlank()) return ""
            val clean = if (path.startsWith("/")) path else "/$path"
            val raw = "https://image.tmdb.org/t/p/$size$clean"
            return if (settings?.useTmdbProxy == true && settings.tmdbProxyImage.isNotBlank()) {
                "${settings.tmdbProxyImage.trim().trimEnd('/')}/$raw"
            } else {
                raw
            }
        }

        fun todayDateString(): String =
            SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

        fun parseResultsStatic(
            obj: JsonObject,
            defaultType: MediaType,
            settings: AppSettings,
            isWide: Boolean = false
        ): List<MediaItem> {
            val arr = obj["results"]?.jsonArray ?: return emptyList()
            return parseJsonArrayStatic(arr, defaultType, settings, isWide)
        }

        fun parseJsonArrayStatic(
            arr: JsonArray,
            defaultType: MediaType,
            settings: AppSettings,
            isWide: Boolean = false
        ): List<MediaItem> {
            val today = todayDateString()
            return arr.mapNotNull { el ->
                val item = parseMediaObjectStatic(el.jsonObject, defaultType, settings, isWide) ?: return@mapNotNull null
                if (!settings.showAdultContent && item.adult) return@mapNotNull null
                if (settings.onlyReleased && item.releaseDate.isNotBlank() && item.releaseDate > today) return@mapNotNull null
                val titleLower = item.title.lowercase()
                if (TITLE_FILTER_WORDS.any { it in titleLower }) return@mapNotNull null
                item
            }
        }

        fun parseMediaObjectStatic(
            obj: JsonObject,
            defaultType: MediaType,
            settings: AppSettings,
            isWide: Boolean = false
        ): MediaItem? {
            val id = obj["id"]?.jsonPrimitive?.intOrNull ?: return null
            val mediaTypeStr = obj["media_type"]?.jsonPrimitive?.content
            val hasName = obj.containsKey("name") || obj.containsKey("first_air_date")
            val type = when {
                mediaTypeStr == "tv" -> MediaType.TV
                mediaTypeStr == "movie" -> MediaType.MOVIE
                hasName -> MediaType.TV
                else -> defaultType
            }
            val title = (obj["title"] ?: obj["name"])?.jsonPrimitive?.content?.takeIf { it != "null" } ?: return null
            val originalTitle = (obj["original_title"] ?: obj["original_name"])?.jsonPrimitive?.content?.takeIf { it != "null" }.orEmpty()
            val releaseDate = (obj["release_date"] ?: obj["first_air_date"])?.jsonPrimitive?.content?.takeIf { it != "null" }.orEmpty()

            val genreIds = obj["genre_ids"]?.jsonArray?.mapNotNull { it.jsonPrimitive.intOrNull }
                ?: obj["genres"]?.jsonArray?.mapNotNull { it.jsonObject["id"]?.jsonPrimitive?.intOrNull }
                ?: emptyList()

            return MediaItem(
                id = id,
                title = title,
                originalTitle = originalTitle,
                overview = obj["overview"]?.jsonPrimitive?.content?.takeIf { it != "null" }.orEmpty(),
                posterPath = obj["poster_path"]?.jsonPrimitive?.content?.takeIf { it != "null" },
                backdropPath = obj["backdrop_path"]?.jsonPrimitive?.content?.takeIf { it != "null" },
                releaseDate = releaseDate,
                voteAverage = obj["vote_average"]?.jsonPrimitive?.doubleOrNull ?: 0.0,
                voteCount = obj["vote_count"]?.jsonPrimitive?.intOrNull ?: 0,
                mediaType = type,
                genreIds = genreIds,
                originalLanguage = obj["original_language"]?.jsonPrimitive?.content?.takeIf { it != "null" }.orEmpty(),
                popularity = obj["popularity"]?.jsonPrimitive?.doubleOrNull ?: 0.0,
                adult = obj["adult"]?.jsonPrimitive?.booleanOrNull ?: false,
                source = obj["source"]?.jsonPrimitive?.content?.takeIf { it != "null" } ?: "tmdb",
                imdbId = obj["imdb_id"]?.jsonPrimitive?.content?.takeIf { it != "null" },
                imdbRating = obj["imdb_rating"]?.jsonPrimitive?.content?.takeIf { it != "null" },
                kpRating = obj["kp_rating"]?.jsonPrimitive?.content?.takeIf { it != "null" },
                releaseQuality = obj["release_quality"]?.jsonPrimitive?.content?.takeIf { it != "null" },
                isWide = isWide
            )
        }
    }

    private fun buildApiUrl(path: String, settings: AppSettings, overrideLang: String? = null): String {
        val separator = if ('?' in path) '&' else '?'
        val lang = overrideLang ?: settings.tmdbLanguage.ifBlank { "ru" }
        val base = "https://api.themoviedb.org/3/$path${separator}api_key=$API_KEY&language=$lang"
        return if (settings.useTmdbProxy && settings.tmdbProxyApi.isNotBlank()) {
            "${settings.tmdbProxyApi.trim().trimEnd('/')}/$base"
        } else {
            base
        }
    }

    private suspend fun getJson(path: String, overrideLang: String? = null): JsonObject? =
        withContext(Dispatchers.IO) {
            val settings = settingsRepository.currentSettings()
            val url = buildApiUrl(path, settings, overrideLang)
            val req = Request.Builder().url(url).get().build()
            runCatching {
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use null
                    val body = resp.body?.string() ?: return@use null
                    json.parseToJsonElement(body).jsonObject
                }
            }.getOrNull()
        }

    private fun todayString(): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    private fun daysAgoString(days: Int): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(System.currentTimeMillis() - days * 86_400_000L))

    suspend fun loadHomeRows(isChildProfile: Boolean = false): List<ContentRow> = coroutineScope {
        val settings = settingsRepository.currentSettings()
        val nowPlayingPath = if (settings.onlyReleased) {
            "discover/movie?with_release_type=4|5|6&release_date.lte=${todayString()}&release_date.gte=${daysAgoString(90)}&sort_by=popularity.desc"
        } else {
            "movie/now_playing"
        }

        val specs = mutableListOf(
            RowSpec("tmdb_now_watch", "Сейчас смотрят", nowPlayingPath, MediaType.MOVIE, RowIconType.NONE),
            RowSpec("tmdb_trend_day", "В тренде за день", "trending/movie/day", MediaType.MOVIE, RowIconType.NONE),
            RowSpec("tmdb_trend_week", "В тренде за неделю", "trending/movie/week", MediaType.MOVIE, RowIconType.NONE),
            RowSpec("tmdb_upcoming", "Скоро в кино", "movie/upcoming", MediaType.MOVIE, RowIconType.NONE, isWide = true),
            RowSpec("tmdb_popular_movie", "Популярные фильмы", "movie/popular", MediaType.MOVIE, RowIconType.FIRE),
            RowSpec("tmdb_popular_tv", "Популярные сериалы", "trending/tv/week", MediaType.TV, RowIconType.FIRE),
            RowSpec("tmdb_top_movie", "Топ фильмов", "movie/top_rated", MediaType.MOVIE, RowIconType.TOP),
            RowSpec("tmdb_top_tv", "Топ сериалов", "tv/top_rated", MediaType.TV, RowIconType.TOP)
        )

        if (!isChildProfile) {
            specs += RowSpec("tmdb_genre_28", "Боевики", "discover/movie?with_genres=28", MediaType.MOVIE, RowIconType.NONE)
            specs += RowSpec("tmdb_genre_35", "Комедии", "discover/movie?with_genres=35", MediaType.MOVIE, RowIconType.NONE)
            specs += RowSpec("tmdb_genre_878", "Фантастика", "discover/movie?with_genres=878", MediaType.MOVIE, RowIconType.NONE)
            specs += RowSpec("tmdb_kw_9882", "Космос", "discover/movie?with_keywords=9882", MediaType.MOVIE, RowIconType.NONE)
        } else {
            specs.replaceAll { spec ->
                if ("discover/" in spec.path) spec.copy(path = "${spec.path}&with_genres=16") else spec
            }
        }

        specs.map { spec ->
            async {
                val obj = getJson(spec.path)
                val items = obj?.let { parseResults(it, spec.defaultType, settings, spec.isWide) }.orEmpty()
                if (items.isEmpty()) null else ContentRow(
                    id = spec.id,
                    title = spec.title,
                    items = items,
                    source = "tmdb",
                    categoryUrl = spec.path,
                    isWide = spec.isWide,
                    iconType = spec.iconType
                )
            }
        }.mapNotNull { it.await() }
    }

    suspend fun loadCategoryRows(category: String, genreId: Int? = null): List<ContentRow> = coroutineScope {
        val settings = settingsRepository.currentSettings()
        val mediaType = when (category) {
            "tv", "multtv", "anime" -> MediaType.TV
            else -> MediaType.MOVIE
        }
        val baseType = mediaType.apiValue
        val extra = buildString {
            when (category) {
                "cartoon", "multtv" -> append("&with_genres=16")
                "anime" -> append("&with_genres=16&with_original_language=ja")
            }
            if (genreId != null) append("&with_genres=$genreId")
        }

        val currentYear = SimpleDateFormat("yyyy", Locale.US).format(Date()).toIntOrNull() ?: 2026
        val dateField = if (mediaType == MediaType.MOVIE) "primary_release_date" else "first_air_date"
        val yearField = if (mediaType == MediaType.MOVIE) "primary_release_year" else "first_air_date_year"

        val specs = listOf(
            RowSpec("cat_popular", "Популярное", "discover/$baseType?sort_by=popularity.desc$extra", mediaType, RowIconType.FIRE),
            RowSpec("cat_now", "Новинки $currentYear", "discover/$baseType?$yearField=$currentYear&sort_by=popularity.desc$extra", mediaType, RowIconType.NONE),
            RowSpec("cat_last_year", "Прошлый год", "discover/$baseType?$yearField=${currentYear - 1}&sort_by=popularity.desc$extra", mediaType, RowIconType.NONE),
            RowSpec("cat_high", "Высокий рейтинг", "discover/$baseType?$dateField.lte=${currentYear - 2}-12-31&$dateField.gte=${currentYear - 7}-01-01&vote_average.gte=8&vote_average.lte=9&vote_count.gte=100$extra", mediaType, RowIconType.STAR),
            RowSpec("cat_rewatch", "Стоит пересмотреть", "discover/$baseType?$dateField.lte=${currentYear - 2}-12-31&$dateField.gte=${currentYear - 7}-01-01&sort_by=vote_count.desc$extra", mediaType, RowIconType.NONE)
        )

        specs.map { spec ->
            async {
                val obj = getJson(spec.path)
                val items = obj?.let { parseResults(it, spec.defaultType, settings) }.orEmpty()
                if (items.isEmpty()) null else ContentRow(
                    id = spec.id,
                    title = spec.title,
                    items = items,
                    source = "tmdb",
                    categoryUrl = spec.path,
                    iconType = spec.iconType
                )
            }
        }.mapNotNull { it.await() }
    }

    suspend fun loadListPage(path: String, page: Int, defaultType: MediaType = MediaType.MOVIE): PagedResult<MediaItem> {
        val settings = settingsRepository.currentSettings()
        val sep = if ('?' in path) '&' else '?'
        val obj = getJson("$path${sep}page=$page") ?: return PagedResult(page, page, 0, emptyList())
        return PagedResult(
            page = obj["page"]?.jsonPrimitive?.intOrNull ?: page,
            totalPages = obj["total_pages"]?.jsonPrimitive?.intOrNull ?: 1,
            totalResults = obj["total_results"]?.jsonPrimitive?.intOrNull ?: 0,
            results = parseResults(obj, defaultType, settings)
        )
    }

    suspend fun discover(filter: DiscoverFilter, page: Int): PagedResult<MediaItem> {
        val settings = settingsRepository.currentSettings()
        val isTv = filter.category in listOf("tv", "multtv", "anime")
        val mediaType = if (isTv) MediaType.TV else MediaType.MOVIE
        val endpoint = if (isTv) "discover/tv" else "discover/movie"
        val dateField = if (isTv) "first_air_date" else "primary_release_date"

        val genres = filter.genreIds.toMutableList()
        if (filter.category in listOf("multmovie", "multtv", "anime") && 16 !in genres) {
            genres.add(0, 16)
        }

        val query = buildString {
            append("$endpoint?sort_by=${filter.sortBy}&page=$page")
            if (genres.isNotEmpty()) append("&with_genres=${genres.joinToString(",")}")
            if (filter.category == "anime") append("&with_original_language=ja")
            else if (!filter.language.isNullOrBlank()) append("&with_original_language=${filter.language}")
            if (filter.yearFrom != null) append("&$dateField.gte=${filter.yearFrom}-01-01")
            if (filter.yearTo != null) append("&$dateField.lte=${filter.yearTo}-12-31")
            if (filter.ratingFrom != null) append("&vote_average.gte=${filter.ratingFrom}")
            if (filter.ratingTo != null) append("&vote_average.lte=${filter.ratingTo}")
            if (!filter.country.isNullOrBlank()) append("&with_origin_country=${filter.country}")
            if (!filter.pgRating.isNullOrBlank()) append("&certification_country=US&certification=${filter.pgRating}")
            if (settings.onlyReleased) append("&$dateField.lte=${todayString()}")
        }

        val obj = getJson(query) ?: return PagedResult(page, page, 0, emptyList())
        return PagedResult(
            page = obj["page"]?.jsonPrimitive?.intOrNull ?: page,
            totalPages = obj["total_pages"]?.jsonPrimitive?.intOrNull ?: 1,
            totalResults = obj["total_results"]?.jsonPrimitive?.intOrNull ?: 0,
            results = parseResults(obj, mediaType, settings)
        )
    }

    suspend fun searchMulti(query: String, page: Int = 1): Triple<PagedResult<MediaItem>, PagedResult<MediaItem>, PagedResult<CastMember>> = coroutineScope {
        val settings = settingsRepository.currentSettings()
        val encoded = withContext(Dispatchers.IO) { URLEncoder.encode(query.trim(), "UTF-8") }
        val movieDeferred = async { loadListPage("search/movie?query=$encoded", page, MediaType.MOVIE) }
        val tvDeferred = async { loadListPage("search/tv?query=$encoded", page, MediaType.TV) }
        val personDeferred = async {
            val obj = getJson("search/person?query=$encoded&page=$page")
            val people = obj?.get("results")?.jsonArray?.mapNotNull { el ->
                val p = el.jsonObject
                val id = p["id"]?.jsonPrimitive?.intOrNull ?: return@mapNotNull null
                val name = p["name"]?.jsonPrimitive?.content ?: return@mapNotNull null
                CastMember(
                    id = id,
                    name = name,
                    character = p["known_for_department"]?.jsonPrimitive?.content ?: "",
                    profilePath = p["profile_path"]?.jsonPrimitive?.content?.takeIf { it != "null" }
                )
            }.orEmpty()
            PagedResult(page, obj?.get("total_pages")?.jsonPrimitive?.intOrNull ?: 1, people.size, people)
        }
        Triple(movieDeferred.await(), tvDeferred.await(), personDeferred.await())
    }

    suspend fun loadPopularPersons(page: Int = 1): PagedResult<CastMember> {
        val obj = getJson("person/popular?page=$page") ?: return PagedResult(page, page, 0, emptyList())
        val people = obj["results"]?.jsonArray?.mapNotNull { el ->
            val p = el.jsonObject
            val id = p["id"]?.jsonPrimitive?.intOrNull ?: return@mapNotNull null
            val name = p["name"]?.jsonPrimitive?.content ?: return@mapNotNull null
            CastMember(
                id = id,
                name = name,
                character = p["known_for_department"]?.jsonPrimitive?.content ?: "",
                profilePath = p["profile_path"]?.jsonPrimitive?.content?.takeIf { it != "null" }
            )
        }.orEmpty()
        return PagedResult(
            page = obj["page"]?.jsonPrimitive?.intOrNull ?: page,
            totalPages = obj["total_pages"]?.jsonPrimitive?.intOrNull ?: 1,
            totalResults = obj["total_results"]?.jsonPrimitive?.intOrNull ?: people.size,
            results = people
        )
    }

    suspend fun loadMediaDetail(id: Int, mediaType: MediaType): MediaDetail? = coroutineScope {
        val settings = settingsRepository.currentSettings()
        val type = mediaType.apiValue
        val imageLang = settings.tmdbLanguage.substringBefore('-').ifBlank { "en" }
        val imgLangs = listOf(imageLang, "en", "null").distinct().joinToString(",")

        val mainDeferred = async {
            getJson("$type/$id?append_to_response=content_ratings,release_dates,external_ids,keywords,alternative_titles,images&include_image_language=$imgLangs")
        }
        val creditsDeferred = async { getJson("$type/$id/credits") }
        val videosDeferred = async { getJson("$type/$id/videos") }
        val recDeferred = async { getJson("$type/$id/recommendations") }
        val simDeferred = async { getJson("$type/$id/similar") }

        val main = mainDeferred.await() ?: return@coroutineScope null
        var overview = main["overview"]?.jsonPrimitive?.content.orEmpty().trim()
        if (overview.isBlank() && settings.tmdbLanguage != "en") {
            overview = getJson("$type/$id", overrideLang = "en")
                ?.get("overview")?.jsonPrimitive?.content.orEmpty().trim()
        }

        val item = parseMediaObject(main, mediaType, settings)?.copy(overview = overview) ?: return@coroutineScope null

        val keywordsObj = main["keywords"]?.jsonObject
        val kwArray = keywordsObj?.get("results")?.jsonArray ?: keywordsObj?.get("keywords")?.jsonArray
        val keywordNames = kwArray?.mapNotNull { it.jsonObject["name"]?.jsonPrimitive?.content }.orEmpty()

        val adultByKw = keywordNames.any { ADULT_KEYWORDS_REGEX.containsMatchIn(it) }
        val isAdultBlocked = (item.adult || adultByKw) && !settings.showAdultContent
        val isLgbtBlocked = settings.blockLgbtContent && keywordNames.any { it.lowercase() in LGBT_KEYWORDS }

        val genres = main["genres"]?.jsonArray?.mapNotNull { el ->
            val g = el.jsonObject
            val gid = g["id"]?.jsonPrimitive?.intOrNull ?: return@mapNotNull null
            val gname = g["name"]?.jsonPrimitive?.content ?: return@mapNotNull null
            GenreItem(gid, gname)
        }.orEmpty()

        val countries = main["production_countries"]?.jsonArray?.mapNotNull {
            it.jsonObject["name"]?.jsonPrimitive?.content
        }.orEmpty()

        val companies = main["production_companies"]?.jsonArray?.mapNotNull { el ->
            val c = el.jsonObject
            CompanyInfo(
                id = c["id"]?.jsonPrimitive?.intOrNull ?: return@mapNotNull null,
                name = c["name"]?.jsonPrimitive?.content ?: return@mapNotNull null,
                logoPath = c["logo_path"]?.jsonPrimitive?.content?.takeIf { it != "null" },
                originCountry = c["origin_country"]?.jsonPrimitive?.content?.takeIf { it != "null" }
            )
        }.orEmpty()

        val pgRating = parsePgRating(main, mediaType)

        val seasons = main["seasons"]?.jsonArray?.mapNotNull { el ->
            val s = el.jsonObject
            val sNum = s["season_number"]?.jsonPrimitive?.intOrNull ?: return@mapNotNull null
            if (sNum <= 0) return@mapNotNull null
            SeasonSummary(
                id = s["id"]?.jsonPrimitive?.intOrNull ?: sNum,
                seasonNumber = sNum,
                name = s["name"]?.jsonPrimitive?.content ?: "Сезон $sNum",
                episodeCount = s["episode_count"]?.jsonPrimitive?.intOrNull ?: 0,
                airDate = s["air_date"]?.jsonPrimitive?.content?.takeIf { it != "null" }.orEmpty(),
                posterPath = s["poster_path"]?.jsonPrimitive?.content?.takeIf { it != "null" }
            )
        }.orEmpty()

        val firstSeasonNumber = seasons.firstOrNull()?.seasonNumber ?: 1
        val episodesDeferred = if (mediaType == MediaType.TV && seasons.isNotEmpty()) {
            async { loadSeasonEpisodes(id, firstSeasonNumber) }
        } else null

        val collectionId = main["belongs_to_collection"]?.let {
            if (it is JsonObject) it["id"]?.jsonPrimitive?.intOrNull else null
        }
        val collectionDeferred = collectionId?.let { cid ->
            async { getJson("collection/$cid") }
        }

        val credits = creditsDeferred.await()
        val directors = credits?.get("crew")?.jsonArray?.mapNotNull { el ->
            val c = el.jsonObject
            if (c["job"]?.jsonPrimitive?.content != "Director") return@mapNotNull null
            CastMember(
                id = c["id"]?.jsonPrimitive?.intOrNull ?: return@mapNotNull null,
                name = c["name"]?.jsonPrimitive?.content ?: return@mapNotNull null,
                job = "Режиссёр",
                profilePath = c["profile_path"]?.jsonPrimitive?.content?.takeIf { it != "null" }
            )
        }.orEmpty()

        val cast = credits?.get("cast")?.jsonArray?.take(30)?.mapNotNull { el ->
            val c = el.jsonObject
            CastMember(
                id = c["id"]?.jsonPrimitive?.intOrNull ?: return@mapNotNull null,
                name = c["name"]?.jsonPrimitive?.content ?: return@mapNotNull null,
                character = c["character"]?.jsonPrimitive?.content?.takeIf { it != "null" }.orEmpty(),
                profilePath = c["profile_path"]?.jsonPrimitive?.content?.takeIf { it != "null" }
            )
        }.orEmpty()

        var trailers = parseVideos(videosDeferred.await())
        if (trailers.isEmpty() && settings.tmdbLanguage != "en") {
            trailers = parseVideos(getJson("$type/$id/videos", overrideLang = "en"))
        }

        val collectionObj = collectionDeferred?.await()
        val collectionTitle = collectionObj?.get("name")?.jsonPrimitive?.content.orEmpty()
        val collectionItems = collectionObj?.get("parts")?.jsonArray
            ?.let { parseJsonArray(it, MediaType.MOVIE, settings) }
            ?.sortedBy { it.releaseDate }
            .orEmpty()

        val recommendations = recDeferred.await()?.let { parseResults(it, mediaType, settings) }.orEmpty()
        val similar = simDeferred.await()?.let { parseResults(it, mediaType, settings) }.orEmpty()
        val episodes = episodesDeferred?.await().orEmpty()

        val runtime = main["runtime"]?.jsonPrimitive?.intOrNull
            ?: main["episode_run_time"]?.jsonArray?.firstOrNull()?.jsonPrimitive?.intOrNull
            ?: 0

        MediaDetail(
            item = item.copy(imdbId = main["external_ids"]?.jsonObject?.get("imdb_id")?.jsonPrimitive?.content?.takeIf { it != "null" }),
            tagline = main["tagline"]?.jsonPrimitive?.content?.takeIf { it != "null" }.orEmpty(),
            runtime = runtime,
            status = main["status"]?.jsonPrimitive?.content?.takeIf { it != "null" }.orEmpty(),
            genres = genres,
            productionCountries = countries,
            productionCompanies = companies,
            pgRating = pgRating,
            budget = main["budget"]?.jsonPrimitive?.longOrNull ?: 0L,
            revenue = main["revenue"]?.jsonPrimitive?.longOrNull ?: 0L,
            numberOfSeasons = main["number_of_seasons"]?.jsonPrimitive?.intOrNull ?: seasons.size,
            numberOfEpisodes = main["number_of_episodes"]?.jsonPrimitive?.intOrNull ?: 0,
            seasons = seasons,
            episodes = episodes,
            directors = directors,
            cast = cast,
            trailers = trailers,
            collectionTitle = collectionTitle,
            collectionItems = collectionItems,
            recommendations = recommendations,
            similar = similar,
            isAdultBlocked = isAdultBlocked,
            isLgbtBlocked = isLgbtBlocked
        )
    }

    suspend fun loadSeasonEpisodes(tvId: Int, seasonNumber: Int): List<EpisodeInfo> {
        val obj = getJson("tv/$tvId/season/$seasonNumber") ?: return emptyList()
        val today = todayString()
        return obj["episodes"]?.jsonArray?.mapNotNull { el ->
            val e = el.jsonObject
            val epNum = e["episode_number"]?.jsonPrimitive?.intOrNull ?: return@mapNotNull null
            val airDate = e["air_date"]?.jsonPrimitive?.content?.takeIf { it != "null" }.orEmpty()
            EpisodeInfo(
                id = e["id"]?.jsonPrimitive?.intOrNull ?: epNum,
                seasonNumber = e["season_number"]?.jsonPrimitive?.intOrNull ?: seasonNumber,
                episodeNumber = epNum,
                name = e["name"]?.jsonPrimitive?.content?.takeIf { it != "null" } ?: "Серия $epNum",
                overview = e["overview"]?.jsonPrimitive?.content?.takeIf { it != "null" }.orEmpty(),
                airDate = airDate,
                stillPath = e["still_path"]?.jsonPrimitive?.content?.takeIf { it != "null" },
                runtime = e["runtime"]?.jsonPrimitive?.intOrNull ?: 0,
                voteAverage = e["vote_average"]?.jsonPrimitive?.doubleOrNull ?: 0.0,
                isUpcoming = airDate.isNotBlank() && airDate > today
            )
        }.orEmpty()
    }

    suspend fun loadPersonDetail(personId: Int): PersonDetail? = coroutineScope {
        val settings = settingsRepository.currentSettings()
        val personDeferred = async { getJson("person/$personId") }
        val movieCreditsDeferred = async { getJson("person/$personId/movie_credits") }
        val tvCreditsDeferred = async { getJson("person/$personId/tv_credits") }

        val p = personDeferred.await() ?: return@coroutineScope null
        var bio = p["biography"]?.jsonPrimitive?.content?.takeIf { it != "null" }.orEmpty()
        if (bio.isBlank() && settings.tmdbLanguage != "en") {
            bio = getJson("person/$personId", overrideLang = "en")
                ?.get("biography")?.jsonPrimitive?.content?.takeIf { it != "null" }.orEmpty()
        }

        val movies = movieCreditsDeferred.await()?.get("cast")?.jsonArray
            ?.let { parseJsonArray(it, MediaType.MOVIE, settings) }
            ?.distinctBy { it.id }
            ?.sortedByDescending { it.releaseDate }
            .orEmpty()

        val tvs = tvCreditsDeferred.await()?.get("cast")?.jsonArray
            ?.let { parseJsonArray(it, MediaType.TV, settings) }
            ?.distinctBy { it.id }
            ?.sortedByDescending { it.releaseDate }
            .orEmpty()

        PersonDetail(
            id = personId,
            name = p["name"]?.jsonPrimitive?.content ?: "",
            biography = bio,
            birthday = p["birthday"]?.jsonPrimitive?.content?.takeIf { it != "null" }.orEmpty(),
            deathday = p["deathday"]?.jsonPrimitive?.content?.takeIf { it != "null" }.orEmpty(),
            placeOfBirth = p["place_of_birth"]?.jsonPrimitive?.content?.takeIf { it != "null" }.orEmpty(),
            knownForDepartment = p["known_for_department"]?.jsonPrimitive?.content?.takeIf { it != "null" }.orEmpty(),
            profilePath = p["profile_path"]?.jsonPrimitive?.content?.takeIf { it != "null" },
            movieCredits = movies,
            tvCredits = tvs
        )
    }

    suspend fun findByImdbId(imdbId: String, preferType: MediaType = MediaType.MOVIE): MediaItem? {
        val settings = settingsRepository.currentSettings()
        val obj = getJson("find/$imdbId?external_source=imdb_id") ?: return null
        val movie = obj["movie_results"]?.jsonArray?.firstOrNull()?.jsonObject?.let {
            parseMediaObject(it, MediaType.MOVIE, settings)
        }
        val tv = obj["tv_results"]?.jsonArray?.firstOrNull()?.jsonObject?.let {
            parseMediaObject(it, MediaType.TV, settings)
        }
        return if (preferType == MediaType.TV) (tv ?: movie) else (movie ?: tv)
    }

    private fun parseVideos(obj: JsonObject?): List<VideoTrailer> {
        return obj?.get("results")?.jsonArray?.mapNotNull { el ->
            val v = el.jsonObject
            val site = v["site"]?.jsonPrimitive?.content ?: return@mapNotNull null
            if (!site.equals("YouTube", ignoreCase = true)) return@mapNotNull null
            VideoTrailer(
                id = v["id"]?.jsonPrimitive?.content ?: "",
                key = v["key"]?.jsonPrimitive?.content ?: return@mapNotNull null,
                name = v["name"]?.jsonPrimitive?.content ?: "Трейлер",
                site = site,
                type = v["type"]?.jsonPrimitive?.content ?: "Trailer",
                official = v["official"]?.jsonPrimitive?.booleanOrNull ?: false
            )
        }.orEmpty()
    }

    private fun parsePgRating(obj: JsonObject, mediaType: MediaType): String {
        if (mediaType == MediaType.TV) {
            val results = obj["content_ratings"]?.jsonObject?.get("results")?.jsonArray ?: return ""
            val preferred = results.firstOrNull {
                it.jsonObject["iso_3166_1"]?.jsonPrimitive?.content in listOf("RU", "UA", "US")
            } ?: results.firstOrNull()
            return preferred?.jsonObject?.get("rating")?.jsonPrimitive?.content.orEmpty()
        } else {
            val results = obj["release_dates"]?.jsonObject?.get("results")?.jsonArray ?: return ""
            val preferred = results.firstOrNull {
                it.jsonObject["iso_3166_1"]?.jsonPrimitive?.content in listOf("RU", "UA", "US")
            } ?: results.firstOrNull()
            return preferred?.jsonObject?.get("release_dates")?.jsonArray
                ?.firstOrNull { !it.jsonObject["certification"]?.jsonPrimitive?.content.isNullOrBlank() }
                ?.jsonObject?.get("certification")?.jsonPrimitive?.content.orEmpty()
        }
    }

    fun parseResults(
        obj: JsonObject,
        defaultType: MediaType,
        settings: AppSettings,
        isWide: Boolean = false
    ): List<MediaItem> {
        val arr = obj["results"]?.jsonArray ?: return emptyList()
        return parseJsonArray(arr, defaultType, settings, isWide)
    }

    fun parseJsonArray(
        arr: JsonArray,
        defaultType: MediaType,
        settings: AppSettings,
        isWide: Boolean = false
    ): List<MediaItem> {
        val today = todayString()
        return arr.mapNotNull { el ->
            val item = parseMediaObject(el.jsonObject, defaultType, settings, isWide) ?: return@mapNotNull null
            if (!settings.showAdultContent && item.adult) return@mapNotNull null
            if (settings.onlyReleased && item.releaseDate.isNotBlank() && item.releaseDate > today) return@mapNotNull null
            val titleLower = item.title.lowercase()
            if (TITLE_FILTER_WORDS.any { it in titleLower }) return@mapNotNull null
            item
        }
    }

    fun parseMediaObject(
        obj: JsonObject,
        defaultType: MediaType,
        settings: AppSettings,
        isWide: Boolean = false
    ): MediaItem? {
        val id = obj["id"]?.jsonPrimitive?.intOrNull ?: return null
        val mediaTypeStr = obj["media_type"]?.jsonPrimitive?.content
        val hasName = obj.containsKey("name") || obj.containsKey("first_air_date")
        val type = when {
            mediaTypeStr == "tv" -> MediaType.TV
            mediaTypeStr == "movie" -> MediaType.MOVIE
            hasName -> MediaType.TV
            else -> defaultType
        }
        val title = (obj["title"] ?: obj["name"])?.jsonPrimitive?.content?.takeIf { it != "null" } ?: return null
        val originalTitle = (obj["original_title"] ?: obj["original_name"])?.jsonPrimitive?.content?.takeIf { it != "null" }.orEmpty()
        val releaseDate = (obj["release_date"] ?: obj["first_air_date"])?.jsonPrimitive?.content?.takeIf { it != "null" }.orEmpty()

        val genreIds = obj["genre_ids"]?.jsonArray?.mapNotNull { it.jsonPrimitive.intOrNull }
            ?: obj["genres"]?.jsonArray?.mapNotNull { it.jsonObject["id"]?.jsonPrimitive?.intOrNull }
            ?: emptyList()

        return MediaItem(
            id = id,
            title = title,
            originalTitle = originalTitle,
            overview = obj["overview"]?.jsonPrimitive?.content?.takeIf { it != "null" }.orEmpty(),
            posterPath = obj["poster_path"]?.jsonPrimitive?.content?.takeIf { it != "null" },
            backdropPath = obj["backdrop_path"]?.jsonPrimitive?.content?.takeIf { it != "null" },
            releaseDate = releaseDate,
            voteAverage = obj["vote_average"]?.jsonPrimitive?.doubleOrNull ?: 0.0,
            voteCount = obj["vote_count"]?.jsonPrimitive?.intOrNull ?: 0,
            mediaType = type,
            genreIds = genreIds,
            originalLanguage = obj["original_language"]?.jsonPrimitive?.content?.takeIf { it != "null" }.orEmpty(),
            popularity = obj["popularity"]?.jsonPrimitive?.doubleOrNull ?: 0.0,
            adult = obj["adult"]?.jsonPrimitive?.booleanOrNull ?: false,
            source = obj["source"]?.jsonPrimitive?.content?.takeIf { it != "null" } ?: "tmdb",
            imdbId = obj["imdb_id"]?.jsonPrimitive?.content?.takeIf { it != "null" },
            imdbRating = obj["imdb_rating"]?.jsonPrimitive?.content?.takeIf { it != "null" },
            kpRating = obj["kp_rating"]?.jsonPrimitive?.content?.takeIf { it != "null" },
            releaseQuality = obj["release_quality"]?.jsonPrimitive?.content?.takeIf { it != "null" },
            isWide = isWide
        )
    }

    private data class RowSpec(
        val id: String,
        val title: String,
        val path: String,
        val defaultType: MediaType,
        val iconType: RowIconType,
        val isWide: Boolean = false
    )
}
