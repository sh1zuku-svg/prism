package com.lampa.nativeapp.ui.state

import com.lampa.nativeapp.AppContainer
import com.lampa.nativeapp.data.model.CommentItem
import com.lampa.nativeapp.data.model.EpisodeInfo
import com.lampa.nativeapp.data.model.MediaDetail
import com.lampa.nativeapp.data.model.MediaType
import com.lampa.nativeapp.data.model.ReactionItem
import com.lampa.nativeapp.data.remote.ExternalRatings
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class MediaDetailState(
    val detail: MediaDetail? = null,
    val externalRatings: ExternalRatings? = null,
    val shikimoriScore: String? = null,
    val reactions: List<ReactionItem> = emptyList(),
    val comments: List<CommentItem> = emptyList(),
    val initialEpisodes: List<EpisodeInfo> = emptyList(),
    val initialSeason: Int = 1,
    val isLoading: Boolean = true
)

class MediaDetailLoader(private val container: AppContainer) {
    private val _state = MutableStateFlow(MediaDetailState())
    val state: StateFlow<MediaDetailState> = _state.asStateFlow()

    suspend fun load(mediaType: MediaType, id: Int) {
        _state.value = MediaDetailState(isLoading = true)
        val loaded = try {
            container.tmdbApi.loadMediaDetail(id, mediaType)
        } catch (_: Exception) {
            null
        }
        if (loaded == null) {
            _state.value = MediaDetailState(isLoading = false)
            return
        }

        _state.value = MediaDetailState(
            detail = loaded,
            initialEpisodes = loaded.episodes,
            initialSeason = loaded.seasons.firstOrNull()?.seasonNumber ?: 1,
            isLoading = false
        )

        coroutineScope {
            launch {
                val react = runCatching { container.cubApi.loadReactions(mediaType, id) }.getOrDefault(emptyList())
                _state.update { it.copy(reactions = react) }
            }
            launch {
                val comm = runCatching { container.cubApi.loadComments(mediaType, id) }.getOrDefault(emptyList())
                _state.update { it.copy(comments = comm) }
            }
            launch {
                runCatching { container.repository.updateTimetableFromDetail(loaded) }
            }
            launch {
                container.pluginBridge.dispatchCardOpened(loaded.item)
            }
            launch {
                val ratings = runCatching {
                    container.ratingsApi.fetchRatings(
                        cardId = id,
                        mediaType = mediaType,
                        imdbId = loaded.item.imdbId,
                        initialImdbRating = loaded.item.imdbRating,
                        initialKpRating = loaded.item.kpRating
                    )
                }.getOrNull()
                _state.update { it.copy(externalRatings = ratings) }
            }
            val looksAnime = loaded.genres.any { it.id == 16 } ||
                loaded.item.originalLanguage.equals("ja", ignoreCase = true)
            if (looksAnime) {
                launch {
                    val shiki = runCatching {
                        container.trackerSync.lookupShikimoriAnime(
                            loaded.item.title,
                            loaded.item.originalTitle
                        )?.score?.takeIf { it.isNotBlank() && it != "0.0" }
                    }.getOrNull()
                    _state.update { it.copy(shikimoriScore = shiki) }
                }
            }
        }
    }

    fun updateComments(comments: List<CommentItem>) {
        _state.update { it.copy(comments = comments) }
    }

    fun updateReactions(reactions: List<ReactionItem>) {
        _state.update { it.copy(reactions = reactions) }
    }
}
