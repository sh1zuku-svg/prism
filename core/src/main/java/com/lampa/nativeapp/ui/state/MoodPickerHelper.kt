package com.lampa.nativeapp.ui.state

import com.lampa.nativeapp.AppContainer
import com.lampa.nativeapp.data.model.BookmarkType
import com.lampa.nativeapp.data.model.DiscoverFilter
import com.lampa.nativeapp.data.model.MediaItem
import com.lampa.nativeapp.data.model.MediaType
import kotlinx.coroutines.flow.first
import kotlin.random.Random

enum class MoodPreset(
    val id: String,
    val labelRu: String,
    val labelUk: String,
    val labelEn: String,
    val genreIds: List<Int>,
    val forceAnime: Boolean = false
) {
    ADRENALINE("adrenaline", "Драйв и экшн", "Драйв і екшн", "Action & Adrenaline", genreIds = listOf(28, 12)),
    COMEDY("comedy", "Комедия / Легко", "Комедія / Легко", "Comedy & Chill", genreIds = listOf(35)),
    MYSTERY("mystery", "Триллер / Загадка", "Трилер / Загадка", "Mystery & Thriller", genreIds = listOf(53, 9648, 80)),
    SCIFI("scifi", "Фантастика / Космос", "Фантастика / Космос", "Sci-Fi & Worlds", genreIds = listOf(878, 14)),
    DRAMA("drama", "Драма / Глубокое", "Драма / Глибоке", "Drama & Deep", genreIds = listOf(18)),
    ANIME("anime", "Аниме", "Аніме", "Anime", genreIds = listOf(16), forceAnime = true),
    FAMILY("family", "Семейное", "Сімейне", "Family", genreIds = listOf(10751, 16));

    fun label(lang: String): String = when (lang.lowercase()) {
        "uk", "ua" -> labelUk
        "en" -> labelEn
        else -> labelRu
    }
}

enum class MoodMediaTarget { ANY, MOVIE, TV }

enum class MoodEra { ANY, FRESH, MODERN, CLASSIC }

object MoodPickerHelper {

    fun buildDiscoverFilter(
        preset: MoodPreset,
        target: MoodMediaTarget,
        minRating: Double,
        era: MoodEra,
        randomPage: Int
    ): DiscoverFilter {
        val category = when {
            preset.forceAnime -> "anime"
            target == MoodMediaTarget.TV -> "tv"
            target == MoodMediaTarget.MOVIE -> "movie"
            else -> if (randomPage % 2 == 0) "tv" else "movie"
        }
        val (yearFrom, yearTo) = when (era) {
            MoodEra.ANY -> null to null
            MoodEra.FRESH -> 2023 to null
            MoodEra.MODERN -> 2015 to 2022
            MoodEra.CLASSIC -> null to 2014
        }
        val sortBy = if (randomPage % 2 == 0) "vote_average.desc" else "popularity.desc"
        return DiscoverFilter(
            category = category,
            genreIds = preset.genreIds,
            sortBy = sortBy,
            yearFrom = yearFrom,
            yearTo = yearTo,
            ratingFrom = minRating.takeIf { it > 0.0 }
        )
    }

    suspend fun pickRandomFromTmdb(
        container: AppContainer,
        preset: MoodPreset,
        target: MoodMediaTarget,
        minRating: Double,
        era: MoodEra,
        excludeIds: Set<Int> = emptySet()
    ): Result<MediaItem?> = runCatching {
        val randomPage = Random.nextInt(1, 6)
        val filter = buildDiscoverFilter(preset, target, minRating, era, randomPage)
        var results = container.tmdbApi.discover(filter, randomPage).results
        if (results.isEmpty() && randomPage != 1) {
            results = container.tmdbApi.discover(filter, 1).results
        }
        var candidates = results.filter { it.id !in excludeIds }
        if (candidates.isEmpty() && randomPage != 1) {
            val page1 = container.tmdbApi.discover(filter, 1).results
            candidates = page1.filter { it.id !in excludeIds }
        }
        if (candidates.isEmpty() && filter.category == "tv" && !preset.forceAnime) {
            val tvGenres = filter.genreIds.map { gid ->
                when (gid) {
                    28, 12 -> 10759
                    878, 14 -> 10765
                    53 -> 9648
                    else -> gid
                }
            }.distinct()
            if (tvGenres != filter.genreIds) {
                val tvFilter = filter.copy(genreIds = tvGenres)
                val tvResults = container.tmdbApi.discover(tvFilter, 1).results
                candidates = tvResults.filter { it.id !in excludeIds }
            }
        }
        candidates.randomOrNull()
    }

    suspend fun pickRandomFromWatchlist(
        container: AppContainer,
        target: MoodMediaTarget,
        excludeIds: Set<Int> = emptySet()
    ): MediaItem? {
        val combined = buildList {
            addAll(container.repository.observeBookmarksByType(BookmarkType.WATCH_LATER).first())
            addAll(container.repository.observeBookmarksByType(BookmarkType.LOOK).first())
            addAll(container.repository.observeBookmarksByType(BookmarkType.SCHEDULED).first())
        }.distinctBy { it.uniqueKey }

        val candidates = combined.filter { item ->
            val matchesTarget = when (target) {
                MoodMediaTarget.ANY -> true
                MoodMediaTarget.MOVIE -> item.mediaType == MediaType.MOVIE
                MoodMediaTarget.TV -> item.mediaType == MediaType.TV
            }
            matchesTarget && item.id !in excludeIds
        }
        return candidates.randomOrNull()
    }
}
