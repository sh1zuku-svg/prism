package com.lampa.nativeapp.player

import com.lampa.nativeapp.AppContainer
import com.lampa.nativeapp.PlaybackEpisodeItem
import com.lampa.nativeapp.data.model.AppSettings
import com.lampa.nativeapp.data.model.MediaType
import com.lampa.nativeapp.data.remote.AniSkipInterval
import com.lampa.nativeapp.data.remote.DownloadRequest
import com.lampa.nativeapp.data.remote.TorrServerClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Shared playback session coordinator (used by Mobile PlayerScreen and future TV PlayerScreen)
 * handling TorrServer telemetry/preload, AniSkip lookup & auto-skip tracking, Smart Downloads,
 * Room timeline persistence, and Trakt/Shikimori scrobbling.
 */
class PrismPlaybackTracker(
    private val container: AppContainer,
    private val cardId: Int,
    private val mediaType: MediaType,
    private val mediaTitle: String
) {
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _aniSkipIntervals = MutableStateFlow<List<AniSkipInterval>>(emptyList())
    val aniSkipIntervals: StateFlow<List<AniSkipInterval>> = _aniSkipIntervals.asStateFlow()

    private val _liveStats = MutableStateFlow<TorrServerClient.TorrServerLiveStats?>(null)
    val liveStats: StateFlow<TorrServerClient.TorrServerLiveStats?> = _liveStats.asStateFlow()

    @Volatile
    var shikimoriMalId: Int = 0
        private set

    private val skippedAniKeys = mutableSetOf<String>()
    private var lastStreamUrl: String = ""
    private var smartDownloadedForStream: Boolean = false
    private var scrobbledCompleteForStream: Boolean = false

    fun resetForEpisode(streamUrl: String) {
        if (streamUrl != lastStreamUrl) {
            lastStreamUrl = streamUrl
            smartDownloadedForStream = false
            scrobbledCompleteForStream = false
            skippedAniKeys.clear()
        }
    }

    suspend fun loadAniSkipForEpisode(episodeNumber: Int, enabled: Boolean) {
        if (mediaType == MediaType.TV && episodeNumber > 0 && enabled) {
            val match = container.trackerSync.lookupShikimoriAnime(mediaTitle)
            if (match != null) {
                shikimoriMalId = match.malId
                _aniSkipIntervals.value = container.trackerSync.fetchAniSkipIntervals(match.malId, episodeNumber)
                return
            }
        }
        _aniSkipIntervals.value = emptyList()
    }

    fun activeIntervalAt(positionMs: Long): AniSkipInterval? =
        _aniSkipIntervals.value.firstOrNull { positionMs in it.startMs until (it.endMs - 1500L) }

    fun markAutoSkippedIfEligible(interval: AniSkipInterval): Boolean {
        val key = "${interval.skipType}_${interval.startMs}"
        return skippedAniKeys.add(key)
    }

    suspend fun notifyEpisodeLoaded(
        item: PlaybackEpisodeItem,
        torrHash: String,
        settings: AppSettings
    ) {
        resetForEpisode(item.streamUrl)
        if (torrHash.isNotBlank() && item.fileIndex >= 0) {
            container.torrServer.markViewed(torrHash, item.fileIndex)
            container.torrServer.preload(torrHash, item.fileIndex)
        }
        if (settings.traktAutoScrobble && settings.traktAccessToken.isNotBlank() && cardId > 0) {
            container.trackerSync.scrobbleTrakt(
                settings.traktClientId,
                settings.traktAccessToken,
                "start",
                cardId,
                mediaType,
                item.season,
                item.episode,
                0f
            )
        }
    }

    suspend fun onPlaybackTick(
        tick: Int,
        currentItem: PlaybackEpisodeItem,
        nextItem: PlaybackEpisodeItem?,
        positionMs: Long,
        durationMs: Long,
        torrHash: String,
        isBuffering: Boolean,
        settings: AppSettings
    ) {
        if (tick % 5 == 0 && cardId > 0 && durationMs > 0L) {
            container.repository.saveTimeline(
                cardId, mediaType, currentItem.season, currentItem.episode, positionMs, durationMs
            )
            val pct = ((positionMs * 100L) / durationMs).toInt()
            if (!smartDownloadedForStream && pct >= 35 && nextItem != null) {
                smartDownloadedForStream = true
                ioScope.launch {
                    container.downloadManager.enqueueSmartNextIfEligible(
                        DownloadRequest(
                            url = nextItem.streamUrl,
                            title = nextItem.title,
                            sourceType = if (torrHash.isNotBlank()) "TORRENT" else "ONLINE",
                            cardId = cardId,
                            mediaType = mediaType,
                            season = nextItem.season,
                            episode = nextItem.episode,
                            torrHash = torrHash,
                            torrFileId = nextItem.fileIndex
                        )
                    )
                }
            }
            if (!scrobbledCompleteForStream && pct >= 88) {
                scrobbledCompleteForStream = true
                ioScope.launch {
                    if (settings.traktAutoScrobble && settings.traktAccessToken.isNotBlank()) {
                        container.trackerSync.scrobbleTrakt(
                            settings.traktClientId, settings.traktAccessToken, "stop",
                            cardId, mediaType, currentItem.season, currentItem.episode, pct.toFloat()
                        )
                    }
                    if (shikimoriMalId > 0 && settings.shikimoriAutoScrobble &&
                        settings.shikimoriAccessToken.isNotBlank() && currentItem.episode > 0
                    ) {
                        container.trackerSync.scrobbleShikimoriEpisode(
                            settings.shikimoriAccessToken, shikimoriMalId, currentItem.episode
                        )
                    }
                }
            }
        }
        if (torrHash.isNotBlank() && (isBuffering || tick % 2 == 0)) {
            _liveStats.value = container.torrServer.getTorrentLiveStats(torrHash)
        }
    }

    fun saveOnEpisodeSwitchAsync(item: PlaybackEpisodeItem, positionMs: Long, durationMs: Long) {
        if (cardId <= 0 || durationMs <= 0L) return
        ioScope.launch {
            container.repository.saveTimeline(cardId, mediaType, item.season, item.episode, positionMs, durationMs)
        }
    }

    fun saveAndScrobbleOnDisposeAsync(
        item: PlaybackEpisodeItem,
        positionMs: Long,
        durationMs: Long,
        settings: AppSettings
    ) {
        if (cardId <= 0 || durationMs <= 0L) return
        val pct = ((positionMs.toFloat() / durationMs.toFloat()) * 100f).coerceIn(0f, 100f)
        ioScope.launch {
            container.repository.saveTimeline(
                cardId, mediaType, item.season, item.episode, positionMs, durationMs
            )
            if (settings.traktAutoScrobble && settings.traktAccessToken.isNotBlank()) {
                container.trackerSync.scrobbleTrakt(
                    settings.traktClientId,
                    settings.traktAccessToken,
                    if (pct >= 80f) "stop" else "pause",
                    cardId,
                    mediaType,
                    item.season,
                    item.episode,
                    pct
                )
            }
        }
    }
}
