package com.lampa.nativeapp.tv.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.Button
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.FilterChip
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.OutlinedButton
import androidx.tv.material3.Text
import com.lampa.nativeapp.AppContainer
import com.lampa.nativeapp.PlaybackEpisodeItem
import com.lampa.nativeapp.PlaybackQueueContext
import com.lampa.nativeapp.data.model.AppSettings
import com.lampa.nativeapp.data.model.MediaItem
import com.lampa.nativeapp.data.model.MediaType
import com.lampa.nativeapp.data.model.TorrServerFileStat
import com.lampa.nativeapp.data.model.TorrServerTorrent
import com.lampa.nativeapp.data.model.TorrentFilterState
import com.lampa.nativeapp.data.model.TorrentResult
import com.lampa.nativeapp.data.model.TorrentSort
import com.lampa.nativeapp.data.remote.TmdbApi
import com.lampa.nativeapp.data.remote.TorrServerClient
import com.lampa.nativeapp.data.remote.TorrentParserClient
import com.lampa.nativeapp.data.remote.TorrentTitleParser
import com.lampa.nativeapp.tv.ui.components.TvLoadingCenter
import com.lampa.nativeapp.ui.i18n.LocalStrings
import com.lampa.nativeapp.ui.state.TorrentFilterEngine
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TvTorrentsScreen(
    mediaType: MediaType,
    cardId: Int,
    title: String,
    originalTitle: String,
    year: String,
    container: AppContainer,
    onPlayStream: (streamUrl: String, playTitle: String, cardId: Int, mediaType: MediaType, season: Int, episode: Int) -> Unit
) {
    val settings by container.settingsRepository.settingsFlow.collectAsState(initial = AppSettings())
    val strings = LocalStrings.current
    val scope = rememberCoroutineScope()

    val searchQuery = remember(title, originalTitle) { title.trim().ifBlank { originalTitle.trim() } }
    val movieItem = remember(cardId, title, originalTitle, year, mediaType) {
        if (cardId > 0) MediaItem(
            id = cardId,
            title = title.trim(),
            originalTitle = originalTitle.trim(),
            releaseDate = year.trim(),
            mediaType = mediaType
        ) else null
    }

    var rawResults by remember { mutableStateOf<List<TorrentResult>>(emptyList()) }
    var filterState by remember { mutableStateOf(TorrentFilterState()) }
    var defaultsApplied by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    var addJob by remember { mutableStateOf<Job?>(null) }
    var addingTitle by remember { mutableStateOf<String?>(null) }
    var addingStats by remember { mutableStateOf<TorrServerClient.TorrServerLiveStats?>(null) }
    var addingElapsedSec by remember { mutableIntStateOf(0) }
    var activeTorrTorrent by remember { mutableStateOf<TorrServerTorrent?>(null) }
    var torrError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(settings.defaultTorrentSort, settings.hideCamRipTorrents) {
        if (!defaultsApplied) {
            filterState = filterState.copy(
                sort = settings.defaultTorrentSort,
                hideCamRip = settings.hideCamRipTorrents
            )
            defaultsApplied = true
        }
    }

    fun runSearch() {
        scope.launch {
            loading = true
            errorMessage = null
            when (val res = container.torrentParser.search(searchQuery, movieItem)) {
                is TorrentParserClient.SearchOutcome.Success -> rawResults = res.results
                is TorrentParserClient.SearchOutcome.Error -> {
                    rawResults = emptyList()
                    errorMessage = res.message
                }
            }
            loading = false
        }
    }

    LaunchedEffect(searchQuery) {
        runSearch()
    }

    val preferredVoicesLower = remember(settings.preferredTorrentVoices) {
        TorrentFilterEngine.normalizePreferredVoices(settings.preferredTorrentVoices)
    }
    val filtered = remember(rawResults, filterState, settings.preferredTorrentVoices) {
        TorrentFilterEngine.filterAndSort(rawResults, filterState, settings.preferredTorrentVoices)
    }

    suspend fun playResolvedFile(torr: TorrServerTorrent, file: TorrServerFileStat) {
        val streamUrl = container.torrServer.buildStreamUrl(torr.hash, file)
        val queueItems = torr.files.map { f ->
            PlaybackEpisodeItem(
                title = f.displayTitle,
                streamUrl = container.torrServer.buildStreamUrl(torr.hash, f),
                season = f.season ?: 1,
                episode = f.episode ?: 0,
                fileIndex = f.id
            )
        }
        val idx = torr.files.indexOfFirst { it.id == file.id }.coerceAtLeast(0)
        container.activePlaybackQueue = PlaybackQueueContext(
            torrHash = torr.hash,
            items = queueItems,
            currentIndex = idx
        )
        if (movieItem != null) {
            container.repository.addToHistory(movieItem)
        }
        activeTorrTorrent = null
        onPlayStream(
            streamUrl,
            "${torr.title.removePrefix("[LAMPA] ").trim()} — ${file.displayTitle}",
            cardId,
            mediaType,
            file.season ?: 1,
            file.episode ?: 0
        )
    }

    fun onTorrentSelected(torrent: TorrentResult) {
        scope.launch { container.repository.markTorrentViewed(torrent.hash) }
        val magnetOrLink = torrent.magnetUri.ifBlank { torrent.link }
        if (magnetOrLink.isBlank()) {
            torrError = "Пустая ссылка торрента"
            return
        }
        addJob?.cancel()
        addingTitle = torrent.title
        addingStats = null
        addingElapsedSec = 0
        torrError = null
        addJob = scope.launch {
            val ticker = launch {
                while (isActive) {
                    delay(1000L)
                    addingElapsedSec++
                }
            }
            val res = container.torrServer.addAndWaitForFiles(
                title = title.ifBlank { torrent.title },
                magnetOrLink = magnetOrLink,
                posterUrl = TmdbApi.imageUrl(movieItem?.posterPath, "w342", settings).orEmpty(),
                movie = movieItem,
                onProgress = { st -> addingStats = st }
            )
            ticker.cancel()
            addingTitle = null
            res.onSuccess { torr ->
                if (torr.files.size == 1) {
                    playResolvedFile(torr, torr.files.first())
                } else {
                    activeTorrTorrent = torr
                }
            }.onFailure { err ->
                torrError = err.localizedMessage ?: "Не удалось открыть торрент в TorrServer"
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 36.dp, vertical = 22.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "Торренты: $searchQuery",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Найдено: ${filtered.size} / ${rawResults.size} • TorrServer: ${settings.activeTorrServerUrl}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            OutlinedButton(onClick = { runSearch() }) {
                Text(strings.retry)
            }
        }

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = true,
                onClick = {
                    val next = when (filterState.sort) {
                        TorrentSort.POPULAR -> TorrentSort.SEEDERS
                        TorrentSort.SEEDERS -> TorrentSort.SIZE
                        TorrentSort.SIZE -> TorrentSort.POPULAR
                        else -> TorrentSort.POPULAR
                    }
                    filterState = filterState.copy(sort = next)
                }
            ) {
                Text("Сорт: ${filterState.sort.label}")
            }

            FilterChip(
                selected = filterState.hideCamRip,
                onClick = { filterState = filterState.copy(hideCamRip = !filterState.hideCamRip) }
            ) {
                Text("Без CAMRip")
            }

            listOf("4k", "1080p", "720p").forEach { q ->
                val sel = q in filterState.quality
                FilterChip(
                    selected = sel,
                    onClick = {
                        val next = if (sel) filterState.quality - q else filterState.quality + q
                        filterState = filterState.copy(quality = next)
                    }
                ) {
                    Text(q.uppercase())
                }
            }
        }

        torrError?.let { err ->
            Text(text = err, color = Color(0xFFFF8A80), style = MaterialTheme.typography.bodyMedium)
        }

        when {
            loading -> TvLoadingCenter("Поиск раздач...")
            errorMessage != null -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(errorMessage.orEmpty(), color = Color(0xFFFF8A80))
                        Button(onClick = { runSearch() }) { Text(strings.retry) }
                    }
                }
            }
            filtered.isEmpty() -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("Раздачи не найдены", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            else -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filtered, key = { "${it.hash}_${it.tracker}_${it.title}" }) { t ->
                        val isPref = TorrentFilterEngine.isPreferredVoice(t, preferredVoicesLower)
                        Card(
                            onClick = { onTorrentSelected(t) },
                            scale = CardDefaults.scale(focusedScale = 1.02f),
                            border = CardDefaults.border(
                                focusedBorder = Border(
                                    border = BorderStroke(2.dp, MaterialTheme.colorScheme.primary),
                                    shape = RoundedCornerShape(12.dp)
                                )
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 18.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = if (isPref) "★ ${t.title}" else t.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val meta = buildList {
                                        add(t.sizeFormatted)
                                        add("▲ ${t.seeders}")
                                        add("▼ ${t.peers}")
                                        if (t.parsed.isCamRip) add("CAM")
                                        if (t.parsed.quality.isNotBlank()) add(t.parsed.quality.uppercase())
                                        if (t.parsed.hdr) add("HDR")
                                        addAll(t.parsed.voices.take(2))
                                        if (t.tracker.isNotBlank()) add(t.tracker)
                                    }
                                    Text(
                                        text = meta.joinToString("  •  "),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (isPref) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(Modifier.width(12.dp))
                                Icon(
                                    Icons.Rounded.PlayArrow,
                                    contentDescription = "Открыть",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (addingTitle != null) {
        AlertDialog(
            onDismissRequest = {
                addJob?.cancel()
                addingTitle = null
            },
            title = { androidx.compose.material3.Text("TorrServer") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        CircularProgressIndicator()
                        androidx.compose.material3.Text("Добавление торрента (${addingElapsedSec}с)...")
                    }
                    addingStats?.let { st ->
                        androidx.compose.material3.Text(
                            "Пиры: ${st.activePeers}/${st.totalPeers} • ↓ ${TorrentTitleParser.formatBytes(st.downloadSpeedBytesPerSec)}/с"
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    addJob?.cancel()
                    addingTitle = null
                }) { androidx.compose.material3.Text(strings.cancel) }
            }
        )
    }

    activeTorrTorrent?.let { torr ->
        AlertDialog(
            onDismissRequest = { activeTorrTorrent = null },
            title = { androidx.compose.material3.Text("Выберите серию / файл (${torr.files.size})") },
            text = {
                LazyColumn(
                    modifier = Modifier.heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(torr.files, key = { it.id }) { file ->
                        Button(
                            onClick = { scope.launch { playResolvedFile(torr, file) } },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                "${file.displayTitle} (${TorrentTitleParser.formatBytes(file.lengthBytes)})",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { activeTorrTorrent = null }) {
                    androidx.compose.material3.Text(strings.close)
                }
            }
        )
    }
}
