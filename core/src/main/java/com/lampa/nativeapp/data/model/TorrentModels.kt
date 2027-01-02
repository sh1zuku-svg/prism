package com.lampa.nativeapp.data.model

data class ParsedTorrentInfo(
    val quality: String = "",       // 4k, 1080p, 720p, etc.
    val hdr: Boolean = false,
    val dolbyVision: String = "",   // "", "Dolby Vision", "Dolby Vision TV"
    val is3d: Boolean = false,
    val hasSubtitles: Boolean = false,
    val voices: List<String> = emptyList(),
    val languages: List<String> = emptyList(),
    val seasons: List<Int> = emptyList(),
    val year: String = "",
    val isCamRip: Boolean = false
)

data class TorrentResult(
    val title: String,
    val tracker: String,
    val sizeBytes: Long,
    val sizeFormatted: String,
    val seeders: Int,
    val peers: Int,
    val magnetUri: String,
    val link: String = "",
    val publishTimeMillis: Long = 0L,
    val publishDateText: String = "",
    val hash: String,
    val viewed: Boolean = false,
    val parsed: ParsedTorrentInfo = ParsedTorrentInfo()
)

enum class TorrentSort(val label: String) {
    POPULAR("Популярные"),
    SEEDERS("По сидам"),
    SIZE("По размеру"),
    NAME("По названию"),
    TRACKER("По трекеру"),
    DATE("По дате"),
    VIEWED("Просмотренные")
}

data class TorrentFilterState(
    val quality: Set<String> = emptySet(),
    val hdr: Boolean? = null,
    val dolbyVision: String? = null,
    val subtitles: Boolean? = null,
    val voices: Set<String> = emptySet(),
    val trackers: Set<String> = emptySet(),
    val seasons: Set<Int> = emptySet(),
    val languages: Set<String> = emptySet(),
    val is3d: Boolean? = null,
    val hideCamRip: Boolean = false,
    val sort: TorrentSort = TorrentSort.POPULAR
)

data class TorrServerFileStat(
    val id: Int,
    val path: String,
    val lengthBytes: Long,
    val viewed: Boolean = false,
    val season: Int? = null,
    val episode: Int? = null,
    val displayTitle: String = path
)

data class TorrServerTorrent(
    val hash: String,
    val title: String,
    val poster: String = "",
    val category: String = "",
    val torrentSize: Long = 0L,
    val timestamp: Long = 0L,
    val files: List<TorrServerFileStat> = emptyList(),
    val movieId: Int? = null,
    val mediaType: String? = null
)

data class TorrServerStatus(
    val connected: Boolean,
    val version: String = "",
    val cacheSizeBytes: Long = 0L,
    val gstreamerAvailable: Boolean = false,
    val errorMessage: String = ""
)
