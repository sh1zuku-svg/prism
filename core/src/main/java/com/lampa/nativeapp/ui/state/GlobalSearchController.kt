package com.lampa.nativeapp.ui.state

import com.lampa.nativeapp.AppContainer
import com.lampa.nativeapp.data.model.CastMember
import com.lampa.nativeapp.data.model.MediaItem
import com.lampa.nativeapp.data.model.TorrentResult
import com.lampa.nativeapp.data.remote.TorrentParserClient
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class GlobalSearchState(
    val movieResults: List<MediaItem> = emptyList(),
    val tvResults: List<MediaItem> = emptyList(),
    val personResults: List<CastMember> = emptyList(),
    val torrentResults: List<TorrentResult> = emptyList(),
    val isSearching: Boolean = false
)

class GlobalSearchController(private val container: AppContainer) {
    private val _state = MutableStateFlow(GlobalSearchState())
    val state: StateFlow<GlobalSearchState> = _state.asStateFlow()

    suspend fun search(query: String, parseTorrents: Boolean) {
        val trimmed = query.trim()
        if (trimmed.length < 2) {
            _state.value = GlobalSearchState()
            return
        }
        _state.update { it.copy(isSearching = true) }
        try {
            delay(480L)
            val (movies, tvs, persons) = container.tmdbApi.searchMulti(trimmed)
            val torrents = if (parseTorrents) {
                val outcome = container.torrentParser.search(trimmed, null)
                (outcome as? TorrentParserClient.SearchOutcome.Success)
                    ?.results?.sortedByDescending { it.seeders }?.take(8).orEmpty()
            } else {
                emptyList()
            }
            _state.value = GlobalSearchState(
                movieResults = movies.results,
                tvResults = tvs.results,
                personResults = persons.results,
                torrentResults = torrents,
                isSearching = false
            )
        } catch (_: Exception) {
            _state.update { it.copy(isSearching = false) }
        }
    }
}
