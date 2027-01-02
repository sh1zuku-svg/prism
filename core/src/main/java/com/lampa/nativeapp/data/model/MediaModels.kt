package com.lampa.nativeapp.data.model

import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable

enum class MediaType(val apiValue: String) {
    MOVIE("movie"),
    TV("tv")
}

enum class CatalogSource(val id: String, val label: String) {
    TMDB("tmdb", "TMDB"),
    CUB("cub", "CUB")
}

@Immutable
@Serializable
data class GenreItem(
    val id: Int,
    val name: String
)

@Immutable
@Serializable
data class CompanyInfo(
    val id: Int,
    val name: String,
    val logoPath: String? = null,
    val originCountry: String? = null
)

@Immutable
@Serializable
data class MediaItem(
    val id: Int,
    val title: String,
    val originalTitle: String = "",
    val overview: String = "",
    val posterPath: String? = null,
    val backdropPath: String? = null,
    val releaseDate: String = "",
    val voteAverage: Double = 0.0,
    val voteCount: Int = 0,
    val mediaType: MediaType = MediaType.MOVIE,
    val genreIds: List<Int> = emptyList(),
    val originalLanguage: String = "",
    val popularity: Double = 0.0,
    val adult: Boolean = false,
    val source: String = "tmdb",
    val imdbId: String? = null,
    val imdbRating: String? = null,
    val kpRating: String? = null,
    val releaseQuality: String? = null,
    val countries: List<String> = emptyList(),
    val isWide: Boolean = false,
    val subscribeInfo: SubscribeBadge? = null,
    val progressPercent: Int? = null
) {
    val year: String
        get() = releaseDate.take(4)

    val uniqueKey: String
        get() = "${mediaType.apiValue}_$id"
}

@Immutable
@Serializable
data class SubscribeBadge(
    val season: Int = 0,
    val episode: Int = 0,
    val voice: String = ""
)

@Immutable
data class ContentRow(
    val id: String,
    val title: String,
    val items: List<MediaItem>,
    val source: String = "tmdb",
    val categoryUrl: String = "",
    val isWide: Boolean = false,
    val iconType: RowIconType = RowIconType.NONE,
    val iconImageUrl: String? = null,
    val personId: Int? = null,
    val hasMore: Boolean = true
)

enum class RowIconType {
    NONE, FIRE, TOP, STAR, COLLECTION, PERSON, CONTINUE
}

@Immutable
data class PagedResult<T>(
    val page: Int,
    val totalPages: Int,
    val totalResults: Int,
    val results: List<T>
)

@Immutable
@Serializable
data class ReactionItem(
    val type: String,
    val counter: Int
)

@Immutable
@Serializable
data class VideoTrailer(
    val id: String,
    val key: String,
    val name: String,
    val site: String,
    val type: String,
    val official: Boolean = false
) {
    val youtubeUrl: String
        get() = "https://www.youtube.com/watch?v=$key"
}

@Immutable
@Serializable
data class CastMember(
    val id: Int,
    val name: String,
    val character: String = "",
    val profilePath: String? = null,
    val job: String = ""
)

@Immutable
@Serializable
data class SeasonSummary(
    val id: Int = 0,
    val seasonNumber: Int,
    val name: String,
    val episodeCount: Int = 0,
    val airDate: String = "",
    val posterPath: String? = null
)

@Immutable
@Serializable
data class EpisodeInfo(
    val id: Int = 0,
    val seasonNumber: Int,
    val episodeNumber: Int,
    val name: String,
    val overview: String = "",
    val airDate: String = "",
    val stillPath: String? = null,
    val runtime: Int = 0,
    val voteAverage: Double = 0.0,
    val isUpcoming: Boolean = false
)

@Immutable
@Serializable
data class CommentItem(
    val id: Long = 0,
    val userName: String = "",
    val avatar: String = "",
    val text: String = "",
    val date: String = "",
    val likes: Int = 0
)

@Immutable
data class MediaDetail(
    val item: MediaItem,
    val tagline: String = "",
    val runtime: Int = 0,
    val status: String = "",
    val genres: List<GenreItem> = emptyList(),
    val productionCountries: List<String> = emptyList(),
    val productionCompanies: List<CompanyInfo> = emptyList(),
    val pgRating: String = "",
    val budget: Long = 0,
    val revenue: Long = 0,
    val numberOfSeasons: Int = 0,
    val numberOfEpisodes: Int = 0,
    val seasons: List<SeasonSummary> = emptyList(),
    val episodes: List<EpisodeInfo> = emptyList(),
    val directors: List<CastMember> = emptyList(),
    val cast: List<CastMember> = emptyList(),
    val trailers: List<VideoTrailer> = emptyList(),
    val collectionTitle: String = "",
    val collectionItems: List<MediaItem> = emptyList(),
    val recommendations: List<MediaItem> = emptyList(),
    val similar: List<MediaItem> = emptyList(),
    val reactions: List<ReactionItem> = emptyList(),
    val comments: List<CommentItem> = emptyList(),
    val isAdultBlocked: Boolean = false,
    val isLgbtBlocked: Boolean = false
)

data class PersonDetail(
    val id: Int,
    val name: String,
    val biography: String = "",
    val birthday: String = "",
    val deathday: String = "",
    val placeOfBirth: String = "",
    val knownForDepartment: String = "",
    val profilePath: String? = null,
    val movieCredits: List<MediaItem> = emptyList(),
    val tvCredits: List<MediaItem> = emptyList()
)

data class FeedItem(
    val id: String,
    val type: String, // top, now_playing, uhd, popular, trailer, episode, now
    val card: MediaItem,
    val stillPath: String? = null,
    val tags: List<String> = emptyList(),
    val season: Int? = null,
    val episode: Int? = null
)

data class TimetableEntry(
    val cardId: Int,
    val seriesName: String,
    val posterPath: String? = null,
    val seasonNumber: Int,
    val episodeNumber: Int,
    val episodeName: String,
    val airDate: String,
    val stillPath: String? = null
)

data class DiscoverFilter(
    val category: String = "movie", // movie, multmovie, tv, multtv, anime
    val genreIds: List<Int> = emptyList(),
    val sortBy: String = "popularity.desc",
    val yearFrom: Int? = null,
    val yearTo: Int? = null,
    val ratingFrom: Double? = null,
    val ratingTo: Double? = null,
    val language: String? = null,
    val country: String? = null,
    val pgRating: String? = null
)

data class CollectionCatalogItem(
    val id: String,
    val title: String,
    val posterPath: String? = null,
    val backdropPath: String? = null,
    val source: String = "cub"
)
