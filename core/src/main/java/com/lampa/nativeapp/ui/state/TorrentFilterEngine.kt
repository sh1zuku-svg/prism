package com.lampa.nativeapp.ui.state

import com.lampa.nativeapp.data.model.TorrentFilterState
import com.lampa.nativeapp.data.model.TorrentResult
import com.lampa.nativeapp.data.model.TorrentSort

/**
 * Shared torrent filtering & ranking engine for both Mobile TorrentsScreen and TV TorrentsScreen.
 */
object TorrentFilterEngine {

    fun normalizePreferredVoices(preferredVoices: List<String>): Set<String> =
        preferredVoices.map { it.trim().lowercase() }.filter { it.isNotBlank() }.toSet()

    fun isPreferredVoice(torrent: TorrentResult, preferredVoicesLower: Set<String>): Boolean =
        preferredVoicesLower.isNotEmpty() &&
            torrent.parsed.voices.any { it.lowercase() in preferredVoicesLower }

    fun filterAndSort(
        results: List<TorrentResult>,
        filterState: TorrentFilterState,
        preferredTorrentVoices: List<String> = emptyList()
    ): List<TorrentResult> {
        val preferredVoicesLower = normalizePreferredVoices(preferredTorrentVoices)
        return results.filter { t ->
            if (filterState.hideCamRip && t.parsed.isCamRip) return@filter false
            if (filterState.quality.isNotEmpty() && t.parsed.quality !in filterState.quality) return@filter false
            if (filterState.hdr == true && !t.parsed.hdr) return@filter false
            if (filterState.dolbyVision != null && t.parsed.dolbyVision.isBlank()) return@filter false
            if (filterState.subtitles == true && !t.parsed.hasSubtitles) return@filter false
            if (filterState.is3d == true && !t.parsed.is3d) return@filter false
            if (filterState.voices.isNotEmpty() && filterState.voices.none { it in t.parsed.voices }) return@filter false
            if (filterState.languages.isNotEmpty() && filterState.languages.none { it in t.parsed.languages }) return@filter false
            if (filterState.trackers.isNotEmpty() && t.tracker !in filterState.trackers) return@filter false
            true
        }.let { list ->
            when (filterState.sort) {
                TorrentSort.POPULAR -> list.sortedByDescending { t ->
                    val prefBonus = if (isPreferredVoice(t, preferredVoicesLower)) 500 else 0
                    val qualityBonus = if (t.parsed.quality == "4k") 15 else 0
                    val camPenalty = if (t.parsed.isCamRip) -200 else 0
                    t.seeders * 2 + qualityBonus + prefBonus + camPenalty
                }
                TorrentSort.SEEDERS -> list.sortedByDescending { it.seeders }
                TorrentSort.SIZE -> list.sortedByDescending { it.sizeBytes }
                TorrentSort.NAME -> list.sortedBy { it.title }
                TorrentSort.TRACKER -> list.sortedBy { it.tracker }
                TorrentSort.DATE -> list.sortedByDescending { it.publishDateText }
                TorrentSort.VIEWED -> list.sortedByDescending { it.viewed }
            }
        }
    }

    fun availableVoices(results: List<TorrentResult>, limit: Int = 12): List<String> =
        results.flatMap { it.parsed.voices }.distinct().take(limit)

    fun availableLanguages(results: List<TorrentResult>, limit: Int = 6): List<String> =
        results.flatMap { it.parsed.languages }.distinct().take(limit)
}
