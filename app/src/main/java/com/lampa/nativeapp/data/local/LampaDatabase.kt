package com.lampa.nativeapp.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "bookmarks", primaryKeys = ["cardId", "bookmarkType"])
data class BookmarkEntity(
    val cardId: Int,
    val bookmarkType: String, // book, like, wath, look, viewed, scheduled, continued, thrown, history
    val mediaType: String,    // movie | tv
    val title: String,
    val originalTitle: String,
    val overview: String,
    val posterPath: String?,
    val backdropPath: String?,
    val releaseDate: String,
    val voteAverage: Double,
    val source: String,
    val imdbId: String?,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "timelines")
data class TimelineEntity(
    @PrimaryKey val timelineKey: String, // e.g., "movie_123" or "tv_456_s1_e2"
    val cardId: Int,
    val mediaType: String,
    val season: Int = 0,
    val episode: Int = 0,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val percent: Int = 0,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "search_history")
data class SearchHistoryEntity(
    @PrimaryKey val query: String,
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "plugins")
data class PluginEntity(
    @PrimaryKey val url: String,
    val name: String = "",
    val enabled: Boolean = true,
    val isFromCub: Boolean = false,
    val addedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "timetable")
data class TimetableEntity(
    @PrimaryKey val uniqueKey: String, // "${cardId}_s${season}_e${episode}"
    val cardId: Int,
    val seriesName: String,
    val posterPath: String?,
    val seasonNumber: Int,
    val episodeNumber: Int,
    val episodeName: String,
    val airDate: String, // YYYY-MM-DD
    val stillPath: String?
)

@Entity(tableName = "viewed_torrents")
data class ViewedTorrentEntity(
    @PrimaryKey val hash: String,
    val viewedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "downloads")
data class DownloadEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val url: String,
    val headersJson: String = "{}",
    val sourceType: String = "DIRECT", // TORRENT | ONLINE | DIRECT
    val cardId: Int = 0,
    val mediaType: String = "movie",
    val season: Int = 0,
    val episode: Int = 0,
    val posterPath: String? = null,
    val torrHash: String = "",
    val torrFileId: Int = -1,
    val filePath: String = "",
    val fileName: String = "",
    val status: String = "QUEUED", // QUEUED | DOWNLOADING | PAUSED | COMPLETED | FAILED | CANCELLED
    val bytesDownloaded: Long = 0L,
    val totalBytes: Long = -1L,
    val speedBytesPerSec: Long = 0L,
    val isHls: Boolean = false,
    val hlsSegmentsDone: Int = 0,
    val hlsSegmentsTotal: Int = 0,
    val errorMessage: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Dao
interface BookmarkDao {
    @Query("SELECT * FROM bookmarks ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<BookmarkEntity>>

    @Query("SELECT * FROM bookmarks WHERE bookmarkType = :type ORDER BY updatedAt DESC")
    fun observeByType(type: String): Flow<List<BookmarkEntity>>

    @Query("SELECT * FROM bookmarks WHERE cardId = :cardId")
    fun observeForCard(cardId: Int): Flow<List<BookmarkEntity>>

    @Query("SELECT * FROM bookmarks WHERE cardId = :cardId")
    suspend fun getForCard(cardId: Int): List<BookmarkEntity>

    @Query("SELECT * FROM bookmarks ORDER BY updatedAt DESC")
    suspend fun getAll(): List<BookmarkEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: BookmarkEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<BookmarkEntity>)

    @Query("DELETE FROM bookmarks WHERE cardId = :cardId AND bookmarkType = :type")
    suspend fun delete(cardId: Int, type: String)

    @Query("DELETE FROM bookmarks WHERE bookmarkType = :type")
    suspend fun clearType(type: String)

    @Query("DELETE FROM bookmarks")
    suspend fun clearAll()
}

@Dao
interface TimelineDao {
    @Query("SELECT * FROM timelines ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<TimelineEntity>>

    @Query("SELECT * FROM timelines WHERE cardId = :cardId")
    fun observeForCard(cardId: Int): Flow<List<TimelineEntity>>

    @Query("SELECT * FROM timelines WHERE timelineKey = :key LIMIT 1")
    suspend fun getByKey(key: String): TimelineEntity?

    @Query("SELECT * FROM timelines")
    suspend fun getAll(): List<TimelineEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: TimelineEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<TimelineEntity>)

    @Query("DELETE FROM timelines")
    suspend fun clearAll()
}

@Dao
interface SearchHistoryDao {
    @Query("SELECT * FROM search_history ORDER BY timestamp DESC LIMIT 30")
    fun observeHistory(): Flow<List<SearchHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: SearchHistoryEntity)

    @Query("DELETE FROM search_history WHERE `query` = :query")
    suspend fun delete(query: String)

    @Query("DELETE FROM search_history")
    suspend fun clearAll()
}

@Dao
interface PluginDao {
    @Query("SELECT * FROM plugins ORDER BY addedAt DESC")
    fun observeAll(): Flow<List<PluginEntity>>

    @Query("SELECT * FROM plugins ORDER BY addedAt DESC")
    suspend fun getAll(): List<PluginEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: PluginEntity)

    @Query("UPDATE plugins SET enabled = :enabled WHERE url = :url")
    suspend fun setEnabled(url: String, enabled: Boolean)

    @Query("DELETE FROM plugins WHERE url = :url")
    suspend fun delete(url: String)
}

@Dao
interface TimetableDao {
    @Query("SELECT * FROM timetable WHERE airDate >= :fromDate ORDER BY airDate ASC, seasonNumber ASC, episodeNumber ASC")
    fun observeUpcoming(fromDate: String): Flow<List<TimetableEntity>>

    @Query("SELECT * FROM timetable WHERE airDate >= :fromDate AND airDate <= :toDate ORDER BY airDate DESC")
    suspend fun getReleasedInRange(fromDate: String, toDate: String): List<TimetableEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entries: List<TimetableEntity>)

    @Query("DELETE FROM timetable WHERE cardId = :cardId")
    suspend fun deleteForCard(cardId: Int)
}

@Dao
interface ViewedTorrentDao {
    @Query("SELECT hash FROM viewed_torrents")
    fun observeHashes(): Flow<List<String>>

    @Query("SELECT EXISTS(SELECT 1 FROM viewed_torrents WHERE hash = :hash)")
    suspend fun isViewed(hash: String): Boolean

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun markViewed(entity: ViewedTorrentEntity)
}

@Dao
interface DownloadDao {
    @Query("SELECT * FROM downloads ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<DownloadEntity>>

    @Query("SELECT * FROM downloads WHERE cardId = :cardId ORDER BY season ASC, episode ASC, createdAt DESC")
    fun observeForCard(cardId: Int): Flow<List<DownloadEntity>>

    @Query("SELECT * FROM downloads ORDER BY createdAt DESC")
    suspend fun getAll(): List<DownloadEntity>

    @Query("SELECT * FROM downloads WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): DownloadEntity?

    @Query("SELECT * FROM downloads WHERE url = :url AND status != 'CANCELLED' LIMIT 1")
    suspend fun findByUrl(url: String): DownloadEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: DownloadEntity): Long

    @Query("UPDATE downloads SET status = :status, speedBytesPerSec = 0, errorMessage = :errorMessage, updatedAt = :updatedAt WHERE id = :id")
    suspend fun updateStatus(id: Long, status: String, errorMessage: String?, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE downloads SET bytesDownloaded = :bytes, totalBytes = :total, speedBytesPerSec = :speed, updatedAt = :updatedAt WHERE id = :id")
    suspend fun updateProgress(id: Long, bytes: Long, total: Long, speed: Long, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE downloads SET bytesDownloaded = :bytes, totalBytes = :total, speedBytesPerSec = :speed, hlsSegmentsDone = :segDone, hlsSegmentsTotal = :segTotal, updatedAt = :updatedAt WHERE id = :id")
    suspend fun updateHlsProgress(
        id: Long,
        bytes: Long,
        total: Long,
        speed: Long,
        segDone: Int,
        segTotal: Int,
        updatedAt: Long = System.currentTimeMillis()
    )

    @Query("DELETE FROM downloads WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM downloads WHERE status IN ('COMPLETED', 'FAILED', 'CANCELLED')")
    suspend fun deleteFinishedAndFailed()
}

@Database(
    entities = [
        BookmarkEntity::class,
        TimelineEntity::class,
        SearchHistoryEntity::class,
        PluginEntity::class,
        TimetableEntity::class,
        ViewedTorrentEntity::class,
        DownloadEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class LampaDatabase : RoomDatabase() {
    abstract fun bookmarkDao(): BookmarkDao
    abstract fun timelineDao(): TimelineDao
    abstract fun searchHistoryDao(): SearchHistoryDao
    abstract fun pluginDao(): PluginDao
    abstract fun timetableDao(): TimetableDao
    abstract fun viewedTorrentDao(): ViewedTorrentDao
    abstract fun downloadDao(): DownloadDao

    companion object {
        fun create(context: Context): LampaDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                LampaDatabase::class.java,
                "lampa_native.db"
            ).fallbackToDestructiveMigration().build()
    }
}
