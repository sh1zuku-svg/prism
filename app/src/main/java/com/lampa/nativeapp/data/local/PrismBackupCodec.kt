package com.lampa.nativeapp.data.local

import com.lampa.nativeapp.data.model.AppSettings
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

data class ParsedPluginEntry(
    val url: String,
    val name: String = url.substringAfterLast('/'),
    val enabled: Boolean = true
)

data class ParsedBackupData(
    val sourcePlatform: String,
    val settings: AppSettings?,
    val plugins: List<ParsedPluginEntry>,
    val bookmarks: List<BookmarkEntity>,
    val timelines: List<TimelineEntity>,
    val searchHistory: List<String>
)

data class WatchStatsSummary(
    val totalWatchedMs: Long = 0L,
    val completedMovies: Int = 0,
    val completedEpisodes: Int = 0,
    val activeInProgress: Int = 0,
    val bookmarksCount: Int = 0,
    val historyCount: Int = 0
)

/**
 * Bidirectional JSON backup codec compatible with both Prism Android (`LampaBackupPayload`)
 * and Prism Desktop (`PrismSyncBackup` PascalCase payloads).
 */
object PrismBackupCodec {

    fun encodeUnifiedJson(
        settings: AppSettings?,
        plugins: List<PluginEntity>,
        bookmarks: List<BookmarkEntity>,
        timelines: List<TimelineEntity>,
        searchHistory: List<String>,
        json: Json
    ): String {
        val root = buildJsonObject {
            put("version", 2)
            put("exportedAtMs", System.currentTimeMillis())
            put("sourcePlatform", "android")
            if (settings != null) {
                put("settings", json.encodeToJsonElement(settings))
            }
            put("plugins", buildJsonArray {
                plugins.forEach { add(JsonPrimitive(it.url)) }
            })
            put("pluginEntries", buildJsonArray {
                plugins.forEach { p ->
                    add(buildJsonObject {
                        put("url", p.url)
                        put("name", p.name)
                        put("enabled", p.enabled)
                    })
                }
            })
            put("bookmarks", buildJsonArray {
                bookmarks.forEach { b ->
                    add(buildJsonObject {
                        put("cardId", b.cardId)
                        put("bookmarkType", b.bookmarkType)
                        put("mediaType", b.mediaType)
                        put("title", b.title)
                        put("originalTitle", b.originalTitle)
                        put("overview", b.overview)
                        put("posterPath", b.posterPath)
                        put("backdropPath", b.backdropPath)
                        put("releaseDate", b.releaseDate)
                        put("voteAverage", b.voteAverage)
                        put("source", b.source)
                        put("imdbId", b.imdbId)
                        put("updatedAt", b.updatedAt)
                    })
                }
            })
            put("timelines", buildJsonArray {
                timelines.forEach { t ->
                    add(buildJsonObject {
                        put("timelineKey", t.timelineKey)
                        put("cardId", t.cardId)
                        put("mediaType", t.mediaType)
                        put("season", t.season)
                        put("episode", t.episode)
                        put("positionMs", t.positionMs)
                        put("durationMs", t.durationMs)
                        put("percent", t.percent)
                        put("updatedAt", t.updatedAt)
                    })
                }
            })
            put("searchHistory", buildJsonArray {
                searchHistory.forEach { add(JsonPrimitive(it)) }
            })
        }
        return json.encodeToString(JsonObject.serializer(), root)
    }

    fun parseFlexible(raw: String, json: Json): ParsedBackupData {
        val root = json.parseToJsonElement(raw) as? JsonObject
            ?: throw IllegalArgumentException("Invalid Prism backup JSON")

        val platform = root.str("sourcePlatform", "SourcePlatform") ?: "unknown"

        val parsedSettings = root.obj("settings", "Settings")?.let { settingsObj ->
            runCatching { json.decodeFromJsonElement<AppSettings>(settingsObj) }.getOrNull()
        }

        val pluginList = mutableListOf<ParsedPluginEntry>()
        val entriesArr = root.arr("pluginEntries", "Plugins", "plugins")
        entriesArr?.forEach { elem ->
            when (elem) {
                is JsonPrimitive -> {
                    val u = elem.content.trim()
                    if (u.isNotBlank()) pluginList += ParsedPluginEntry(url = u)
                }
                is JsonObject -> {
                    val u = elem.str("url", "Url")?.trim().orEmpty()
                    if (u.isNotBlank()) {
                        pluginList += ParsedPluginEntry(
                            url = u,
                            name = elem.str("name", "Name") ?: u.substringAfterLast('/'),
                            enabled = elem.bool("enabled", "Enabled") ?: true
                        )
                    }
                }
                else -> Unit
            }
        }

        val bookmarks = root.arr("bookmarks", "Bookmarks")?.mapNotNull { elem ->
            val obj = elem as? JsonObject ?: return@mapNotNull null
            val cardId = obj.int("cardId", "CardId") ?: return@mapNotNull null
            val bType = obj.str("bookmarkType", "BookmarkType") ?: return@mapNotNull null
            BookmarkEntity(
                cardId = cardId,
                bookmarkType = bType,
                mediaType = obj.str("mediaType", "MediaType") ?: "movie",
                title = obj.str("title", "Title") ?: "",
                originalTitle = obj.str("originalTitle", "OriginalTitle") ?: "",
                overview = obj.str("overview", "Overview") ?: "",
                posterPath = obj.str("posterPath", "PosterPath"),
                backdropPath = obj.str("backdropPath", "BackdropPath"),
                releaseDate = obj.str("releaseDate", "ReleaseDate") ?: "",
                voteAverage = obj.double("voteAverage", "VoteAverage") ?: 0.0,
                source = obj.str("source", "Source") ?: "tmdb",
                imdbId = obj.str("imdbId", "ImdbId"),
                updatedAt = obj.long("updatedAt", "UpdatedAt") ?: System.currentTimeMillis()
            )
        }.orEmpty()

        val timelines = root.arr("timelines", "Timelines")?.mapNotNull { elem ->
            val obj = elem as? JsonObject ?: return@mapNotNull null
            val key = obj.str("timelineKey", "TimelineKey") ?: return@mapNotNull null
            TimelineEntity(
                timelineKey = key,
                cardId = obj.int("cardId", "CardId") ?: 0,
                mediaType = obj.str("mediaType", "MediaType") ?: "movie",
                season = obj.int("season", "Season") ?: 0,
                episode = obj.int("episode", "Episode") ?: 0,
                positionMs = obj.long("positionMs", "PositionMs") ?: 0L,
                durationMs = obj.long("durationMs", "DurationMs") ?: 0L,
                percent = obj.int("percent", "Percent") ?: 0,
                updatedAt = obj.long("updatedAt", "UpdatedAt") ?: System.currentTimeMillis()
            )
        }.orEmpty()

        val searches = root.arr("searchHistory", "SearchHistory")?.mapNotNull { elem ->
            (elem as? JsonPrimitive)?.content?.trim()?.takeIf { it.isNotBlank() }
        }.orEmpty()

        return ParsedBackupData(
            sourcePlatform = platform,
            settings = parsedSettings,
            plugins = pluginList.distinctBy { it.url },
            bookmarks = bookmarks,
            timelines = timelines,
            searchHistory = searches
        )
    }

    fun computeStats(
        bookmarks: List<BookmarkEntity>,
        timelines: List<TimelineEntity>
    ): WatchStatsSummary {
        var totalMs = 0L
        var completedMovies = 0
        var completedEpisodes = 0
        var active = 0
        timelines.forEach { t ->
            val clampedPos = when {
                t.positionMs > 0L -> t.positionMs
                t.durationMs > 0L && t.percent > 0 -> (t.durationMs * t.percent) / 100L
                else -> 0L
            }
            totalMs += clampedPos
            if (t.percent >= 88) {
                if (t.mediaType == "tv" || t.season > 0 || t.episode > 0) completedEpisodes++
                else completedMovies++
            } else if (t.percent in 3..87) {
                active++
            }
        }
        val historyCount = bookmarks.count { it.bookmarkType == "history" }
        val nonHistoryCount = bookmarks.count { it.bookmarkType != "history" }
        return WatchStatsSummary(
            totalWatchedMs = totalMs,
            completedMovies = completedMovies,
            completedEpisodes = completedEpisodes,
            activeInProgress = active,
            bookmarksCount = nonHistoryCount,
            historyCount = historyCount
        )
    }

    private fun JsonObject.str(vararg keys: String): String? {
        for (k in keys) {
            val p = this[k] as? JsonPrimitive ?: continue
            if (!p.isString && p.content == "null") continue
            return p.content
        }
        return null
    }

    private fun JsonObject.int(vararg keys: String): Int? {
        for (k in keys) {
            val p = this[k] as? JsonPrimitive ?: continue
            p.intOrNull?.let { return it }
        }
        return null
    }

    private fun JsonObject.long(vararg keys: String): Long? {
        for (k in keys) {
            val p = this[k] as? JsonPrimitive ?: continue
            p.longOrNull?.let { return it }
        }
        return null
    }

    private fun JsonObject.double(vararg keys: String): Double? {
        for (k in keys) {
            val p = this[k] as? JsonPrimitive ?: continue
            p.doubleOrNull?.let { return it }
        }
        return null
    }

    private fun JsonObject.bool(vararg keys: String): Boolean? {
        for (k in keys) {
            val p = this[k] as? JsonPrimitive ?: continue
            p.booleanOrNull?.let { return it }
        }
        return null
    }

    private fun JsonObject.obj(vararg keys: String): JsonObject? {
        for (k in keys) {
            val o = this[k] as? JsonObject
            if (o != null) return o
        }
        return null
    }

    private fun JsonObject.arr(vararg keys: String): JsonArray? {
        for (k in keys) {
            val a = this[k] as? JsonArray
            if (a != null) return a
        }
        return null
    }
}
