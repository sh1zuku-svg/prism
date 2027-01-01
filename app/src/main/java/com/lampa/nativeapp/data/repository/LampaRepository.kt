package com.lampa.nativeapp.data.repository

import com.lampa.nativeapp.data.local.BackupBookmark
import com.lampa.nativeapp.data.local.BackupTimeline
import com.lampa.nativeapp.data.local.BookmarkEntity
import com.lampa.nativeapp.data.local.LampaBackupPayload
import com.lampa.nativeapp.data.local.LampaDatabase
import com.lampa.nativeapp.data.local.PluginEntity
import com.lampa.nativeapp.data.local.SearchHistoryEntity
import com.lampa.nativeapp.data.local.SettingsRepository
import com.lampa.nativeapp.data.local.TimelineEntity
import com.lampa.nativeapp.data.local.TimetableEntity
import com.lampa.nativeapp.data.local.ViewedTorrentEntity
import com.lampa.nativeapp.data.model.BookmarkType
import com.lampa.nativeapp.data.model.ContentRow
import com.lampa.nativeapp.data.model.MediaDetail
import com.lampa.nativeapp.data.model.MediaItem
import com.lampa.nativeapp.data.model.MediaType
import com.lampa.nativeapp.data.model.RowIconType
import com.lampa.nativeapp.data.model.TimetableEntry
import com.lampa.nativeapp.data.remote.CubApi
import com.lampa.nativeapp.data.remote.TmdbApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class LampaRepository(
    val db: LampaDatabase,
    val settings: SettingsRepository,
    val tmdb: TmdbApi,
    val cub: CubApi,
    private val json: Json,
    private val onHistoryUpdated: (() -> Unit)? = null
) {
    private val bookmarkDao = db.bookmarkDao()
    private val timelineDao = db.timelineDao()
    private val historyDao = db.searchHistoryDao()
    private val pluginDao = db.pluginDao()
    private val timetableDao = db.timetableDao()
    private val viewedTorrentDao = db.viewedTorrentDao()

    fun observeBookmarksByType(type: BookmarkType): Flow<List<MediaItem>> =
        bookmarkDao.observeByType(type.key).map { list -> list.map { it.toMediaItem() } }

    fun observeAllBookmarks(): Flow<List<BookmarkEntity>> = bookmarkDao.observeAll()

    fun observeCardBookmarkTypes(cardId: Int): Flow<Set<BookmarkType>> =
        bookmarkDao.observeForCard(cardId).map { entities ->
            entities.mapNotNull { ent -> BookmarkType.entries.firstOrNull { it.key == ent.bookmarkType } }.toSet()
        }

    fun observeContinueWatching(): Flow<List<MediaItem>> =
        combine(
            bookmarkDao.observeByType(BookmarkType.HISTORY.key),
            timelineDao.observeAll()
        ) { history, timelines ->
            val progressMap = timelines.groupBy { it.cardId }.mapValues { (_, list) ->
                list.maxByOrNull { it.updatedAt }?.percent ?: 0
            }
            history.take(20).map { entity ->
                entity.toMediaItem().copy(progressPercent = progressMap[entity.cardId])
            }
        }

    suspend fun toggleBookmark(type: BookmarkType, item: MediaItem): Boolean {
        val existing = bookmarkDao.getForCard(item.id).any { it.bookmarkType == type.key }
        val statusMarks = setOf(
            BookmarkType.LOOK, BookmarkType.VIEWED, BookmarkType.SCHEDULED,
            BookmarkType.CONTINUED, BookmarkType.THROWN
        )

        if (existing) {
            bookmarkDao.delete(item.id, type.key)
            cub.pushBookmark("remove", type.key, item)
            return false
        } else {
            if (type in statusMarks) {
                statusMarks.forEach { other ->
                    if (other != type) bookmarkDao.delete(item.id, other.key)
                }
            }
            bookmarkDao.upsert(item.toEntity(type.key))
            cub.pushBookmark("add", type.key, item)
            return true
        }
    }

    suspend fun addToHistory(item: MediaItem) {
        bookmarkDao.upsert(item.toEntity(BookmarkType.HISTORY.key))
        cub.pushBookmark("add", BookmarkType.HISTORY.key, item)
        onHistoryUpdated?.invoke()
    }

    suspend fun removeHistoryItem(cardId: Int) {
        bookmarkDao.delete(cardId, BookmarkType.HISTORY.key)
        onHistoryUpdated?.invoke()
    }

    suspend fun clearBookmarks(type: BookmarkType) {
        bookmarkDao.clearType(type.key)
    }

    suspend fun syncBookmarksWithCub() {
        val account = settings.currentAccount()
        if (!account.isLoggedIn) return
        val remote = cub.syncBookmarksFromServer()
        if (remote.isNotEmpty()) {
            bookmarkDao.upsertAll(remote)
        }
    }

    // --- Timelines ---

    fun timelineKey(cardId: Int, mediaType: MediaType, season: Int = 0, episode: Int = 0): String =
        if (mediaType == MediaType.TV && season > 0 && episode > 0) {
            "tv_${cardId}_s${season}_e${episode}"
        } else {
            "${mediaType.apiValue}_$cardId"
        }

    fun observeTimelinesForCard(cardId: Int): Flow<List<TimelineEntity>> =
        timelineDao.observeForCard(cardId)

    suspend fun getTimeline(key: String): TimelineEntity? = timelineDao.getByKey(key)

    suspend fun saveTimeline(
        cardId: Int,
        mediaType: MediaType,
        season: Int,
        episode: Int,
        positionMs: Long,
        durationMs: Long
    ) {
        if (durationMs <= 0L) return
        val percent = ((positionMs.toDouble() / durationMs.toDouble()) * 100.0).toInt().coerceIn(0, 100)
        val key = timelineKey(cardId, mediaType, season, episode)
        timelineDao.upsert(
            TimelineEntity(
                timelineKey = key,
                cardId = cardId,
                mediaType = mediaType.apiValue,
                season = season,
                episode = episode,
                positionMs = positionMs,
                durationMs = durationMs,
                percent = percent
            )
        )
        onHistoryUpdated?.invoke()
    }

    suspend fun toggleEpisodeWatched(cardId: Int, season: Int, episode: Int) {
        val key = timelineKey(cardId, MediaType.TV, season, episode)
        val current = timelineDao.getByKey(key)
        val newPercent = if ((current?.percent ?: 0) >= 85) 0 else 100
        timelineDao.upsert(
            TimelineEntity(
                timelineKey = key,
                cardId = cardId,
                mediaType = MediaType.TV.apiValue,
                season = season,
                episode = episode,
                positionMs = 0L,
                durationMs = 1L,
                percent = newPercent
            )
        )
    }

    // --- Timetable ---

    suspend fun updateTimetableFromDetail(detail: MediaDetail) {
        if (detail.item.mediaType != MediaType.TV || detail.episodes.isEmpty()) return
        val entries = detail.episodes.filter { it.airDate.isNotBlank() }.map { ep ->
            TimetableEntity(
                uniqueKey = "${detail.item.id}_s${ep.seasonNumber}_e${ep.episodeNumber}",
                cardId = detail.item.id,
                seriesName = detail.item.title,
                posterPath = detail.item.posterPath,
                seasonNumber = ep.seasonNumber,
                episodeNumber = ep.episodeNumber,
                episodeName = ep.name,
                airDate = ep.airDate,
                stillPath = ep.stillPath
            )
        }
        if (entries.isNotEmpty()) {
            timetableDao.upsertAll(entries)
        }
    }

    fun observeUpcomingTimetable(): Flow<List<TimetableEntry>> {
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        return timetableDao.observeUpcoming(today).map { list ->
            list.map {
                TimetableEntry(
                    cardId = it.cardId,
                    seriesName = it.seriesName,
                    posterPath = it.posterPath,
                    seasonNumber = it.seasonNumber,
                    episodeNumber = it.episodeNumber,
                    episodeName = it.episodeName,
                    airDate = it.airDate,
                    stillPath = it.stillPath
                )
            }
        }
    }

    // --- Home rows ---

    suspend fun loadHomeScreenRows(): List<ContentRow> {
        val currentSettings = settings.currentSettings()
        val account = settings.currentAccount()
        val isChild = account.profile.child

        val rows = if (currentSettings.catalogSource == "cub") {
            cub.loadCubHomeRows().ifEmpty { tmdb.loadHomeRows(isChild) }
        } else {
            tmdb.loadHomeRows(isChild)
        }

        val order = currentSettings.homeRowOrder
        return if (order.isEmpty()) {
            rows
        } else {
            val rank = order.withIndex().associate { it.value to it.index }
            rows.sortedBy { rank[it.id] ?: Int.MAX_VALUE }
        }
    }

    // --- Search History ---

    fun observeSearchHistory(): Flow<List<String>> =
        historyDao.observeHistory().map { list -> list.map { it.query } }

    suspend fun recordSearchQuery(query: String) {
        val q = query.trim()
        if (q.isNotBlank()) historyDao.upsert(SearchHistoryEntity(q))
    }

    suspend fun deleteSearchQuery(query: String) {
        historyDao.delete(query)
    }

    suspend fun clearSearchHistory() {
        historyDao.clearAll()
    }

    // --- Plugins ---

    fun observePlugins(): Flow<List<PluginEntity>> = pluginDao.observeAll()

    suspend fun addPlugin(url: String, name: String = "", isFromCub: Boolean = false) {
        val clean = url.trim()
        if (clean.isBlank()) return
        pluginDao.upsert(
            PluginEntity(
                url = clean,
                name = name.ifBlank { clean.substringAfterLast('/').ifBlank { clean } },
                enabled = true,
                isFromCub = isFromCub
            )
        )
    }

    suspend fun setPluginEnabled(url: String, enabled: Boolean) {
        pluginDao.setEnabled(url, enabled)
    }

    suspend fun removePlugin(url: String) {
        pluginDao.delete(url)
    }

    suspend fun markTorrentViewed(hash: String) {
        viewedTorrentDao.markViewed(ViewedTorrentEntity(hash))
    }

    // --- Backup Export / Import ---

    suspend fun exportBackupJson(): String {
        val payload = LampaBackupPayload(
            settings = settings.currentSettings(),
            plugins = pluginDao.getAll().map { it.url },
            bookmarks = bookmarkDao.getAll().map {
                BackupBookmark(
                    cardId = it.cardId,
                    bookmarkType = it.bookmarkType,
                    mediaType = it.mediaType,
                    title = it.title,
                    originalTitle = it.originalTitle,
                    overview = it.overview,
                    posterPath = it.posterPath,
                    backdropPath = it.backdropPath,
                    releaseDate = it.releaseDate,
                    voteAverage = it.voteAverage,
                    source = it.source,
                    imdbId = it.imdbId
                )
            },
            timelines = timelineDao.getAll().map {
                BackupTimeline(
                    timelineKey = it.timelineKey,
                    cardId = it.cardId,
                    mediaType = it.mediaType,
                    season = it.season,
                    episode = it.episode,
                    positionMs = it.positionMs,
                    durationMs = it.durationMs,
                    percent = it.percent
                )
            }
        )
        return json.encodeToString(payload)
    }

    suspend fun importBackupJson(raw: String): Result<Unit> = runCatching {
        val payload = json.decodeFromString<LampaBackupPayload>(raw)
        settings.updateSettings { payload.settings }
        payload.plugins.forEach { url ->
            pluginDao.upsert(PluginEntity(url = url, name = url.substringAfterLast('/'), enabled = true))
        }
        bookmarkDao.upsertAll(payload.bookmarks.map {
            BookmarkEntity(
                cardId = it.cardId,
                bookmarkType = it.bookmarkType,
                mediaType = it.mediaType,
                title = it.title,
                originalTitle = it.originalTitle,
                overview = it.overview,
                posterPath = it.posterPath,
                backdropPath = it.backdropPath,
                releaseDate = it.releaseDate,
                voteAverage = it.voteAverage,
                source = it.source,
                imdbId = it.imdbId
            )
        })
        timelineDao.upsertAll(payload.timelines.map {
            TimelineEntity(
                timelineKey = it.timelineKey,
                cardId = it.cardId,
                mediaType = it.mediaType,
                season = it.season,
                episode = it.episode,
                positionMs = it.positionMs,
                durationMs = it.durationMs,
                percent = it.percent
            )
        })
    }

    private fun BookmarkEntity.toMediaItem(): MediaItem = MediaItem(
        id = cardId,
        title = title,
        originalTitle = originalTitle,
        overview = overview,
        posterPath = posterPath,
        backdropPath = backdropPath,
        releaseDate = releaseDate,
        voteAverage = voteAverage,
        mediaType = if (mediaType == MediaType.TV.apiValue) MediaType.TV else MediaType.MOVIE,
        source = source,
        imdbId = imdbId
    )

    private fun MediaItem.toEntity(typeKey: String): BookmarkEntity = BookmarkEntity(
        cardId = id,
        bookmarkType = typeKey,
        mediaType = mediaType.apiValue,
        title = title,
        originalTitle = originalTitle,
        overview = overview,
        posterPath = posterPath,
        backdropPath = backdropPath,
        releaseDate = releaseDate,
        voteAverage = voteAverage,
        source = source,
        imdbId = imdbId
    )
}
