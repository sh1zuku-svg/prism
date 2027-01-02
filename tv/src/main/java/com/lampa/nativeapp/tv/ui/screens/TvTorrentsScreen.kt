package com.lampa.nativeapp.tv.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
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
import androidx.tv.material3.Surface
import androidx.tv.material3.SurfaceDefaults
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
import com.lampa.nativeapp.player.PrismExternalPlayer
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
    targetSeason: Int = 0,
    targetEpisode: Int = 0,
    container: AppContainer,
    onBack: () -> Unit,
    onPlayStream: (streamUrl: String, playTitle: String, cardId: Int, mediaType: MediaType, season: Int, episode: Int) -> Unit
) {
    val context = LocalContext.current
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
    var loading by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    var filterState by remember(settings.defaultTorrentSort, settings.hideCamRipTorrents) {
        mutableStateOf(
            TorrentFilterState(
                sort = settings.defaultTorrentSort,
                hideCamRip = settings.hideCamRipTorrents
            )
        )
    }

    var addingTitle by remember { mutableStateOf<String?>(null) }
    var addingStats by remember { mutableStateOf<TorrServerClient.TorrServerLiveStats?>(null) }
    var addingElapsedSec by remember { mutableIntStateOf(0) }
    var activeTorrTorrent by remember { mutableStateOf<TorrServerTorrent?>(null) }
    var lastTorrTorrent by remember { mutableStateOf<TorrServerTorrent?>(null) }
    var torrError by remember { mutableStateOf<String?>(null) }
    var addJob by remember { mutableStateOf<Job?>(null) }

    val filePickerFocus = remember { FocusRequester() }

    LaunchedEffect(activeTorrTorrent) {
        val torr = activeTorrTorrent
        if (torr != null) {
            lastTorrTorrent = torr
            delay(80L)
            runCatching { filePickerFocus.requestFocus() }
        }
    }

    BackHandler(enabled = activeTorrTorrent != null) {
        activeTorrTorrent = null
    }

    fun runSearch() {
        loading = true
        errorMessage = null
        scope.launch {
            when (val outcome = container.torrentParser.search(
                query = searchQuery,
                movie = movieItem
            )) {
                is TorrentParserClient.SearchOutcome.Success -> {
                    rawResults = outcome.results
                    loading = false
                }
                is TorrentParserClient.SearchOutcome.Error -> {
                    errorMessage = outcome.message
                    loading = false
                }
            }
        }
    }

    LaunchedEffect(searchQuery) { runSearch() }

    val preferredVoicesLower = remember(settings.preferredTorrentVoices) {
        TorrentFilterEngine.normalizePreferredVoices(settings.preferredTorrentVoices)
    }
    val filtered = remember(rawResults, filterState, settings.preferredTorrentVoices) {
        TorrentFilterEngine.filterAndSort(rawResults, filterState, settings.preferredTorrentVoices)
    }

    suspend fun playResolvedFile(
        torr: TorrServerTorrent,
        file: TorrServerFileStat,
        forceExternal: Boolean = false
    ) {
        val streamUrl = container.torrServer.buildStreamUrl(torr.hash, file)
        val effSeason = if (mediaType == MediaType.TV) (file.season ?: 1) else 0
        val effEpisode = if (mediaType == MediaType.TV) (file.episode ?: 0) else 0
        val queueItems = torr.files.map { f ->
            PlaybackEpisodeItem(
                title = f.displayTitle,
                streamUrl = container.torrServer.buildStreamUrl(torr.hash, f),
                season = if (mediaType == MediaType.TV) (f.season ?: 1) else 0,
                episode = if (mediaType == MediaType.TV) (f.episode ?: 0) else 0,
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
        val displayTitle = "${torr.title.removePrefix("[LAMPA] ").trim()} — ${file.displayTitle}"

        if (forceExternal || settings.useExternalPlayer) {
            val launched = PrismExternalPlayer.launch(
                context = context,
                streamUrl = streamUrl,
                title = displayTitle,
                settings = settings
            )
            launched.onFailure {
                Toast.makeText(context, "Не найден внешний видеоплеер", Toast.LENGTH_SHORT).show()
            }
            return
        }

        onPlayStream(
            streamUrl,
            displayTitle,
            cardId,
            mediaType,
            effSeason,
            effEpisode
        )
    }

    fun onTorrentSelected(torrent: TorrentResult) {
        if (settings.activeTorrServerUrl.isBlank()) {
            torrError = "TorrServer URL не задан — укажите его в Настройках Prism TV"
            return
        }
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
                posterUrl = TmdbApi.imageUrl(movieItem?.posterPath, "w342", settings),
                movie = movieItem,
                onProgress = { st -> addingStats = st }
            )
            ticker.cancel()
            addingTitle = null
            res.onSuccess { torr ->
                if (torr.files.size == 1) {
                    playResolvedFile(torr, torr.files.first())
                } else if (targetSeason > 0 && targetEpisode > 0) {
                    val matched = torr.files.firstOrNull {
                        it.season == targetSeason && it.episode == targetEpisode
                    }
                    if (matched != null) {
                        playResolvedFile(torr, matched)
                    } else {
                        activeTorrTorrent = torr
                    }
                } else {
                    activeTorrTorrent = torr
                }
            }.onFailure { err ->
                torrError = err.localizedMessage ?: "Не удалось открыть торрент в TorrServer"
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    OutlinedButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = strings.back)
                    }
                    Column {
                        val epSuffix = if (targetSeason > 0 && targetEpisode > 0) {
                            " (S%02dE%02d)".format(targetSeason, targetEpisode)
                        } else ""
                        Text(
                            text = "Торренты: $searchQuery$epSuffix",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Найдено: ${filtered.size} / ${rawResults.size} • TorrServer: ${settings.activeTorrServerUrl.ifBlank { "не задан" }}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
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
                        val allSorts = TorrentSort.entries
                        val next = allSorts[(allSorts.indexOf(filterState.sort) + 1) % allSorts.size]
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

                FilterChip(
                    selected = filterState.hdr == true,
                    onClick = {
                        filterState = filterState.copy(hdr = if (filterState.hdr == true) null else true)
                    }
                ) {
                    Text("HDR")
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
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(onClick = { runSearch() }) { Text(strings.retry) }
                                OutlinedButton(onClick = onBack) { Text(strings.back) }
                            }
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
                        itemsIndexed(filtered, key = { idx, it -> "${idx}_${it.hash}_${it.tracker}" }) { _, t ->
                            val isPref = TorrentFilterEngine.isPreferredVoice(t, preferredVoicesLower)
                            val titleLower = remember(t.title) { t.title.lowercase() }
                            val isHevc = "hevc" in titleLower || "x265" in titleLower || "h265" in titleLower
                            val qualityNorm = t.parsed.quality.trim().lowercase()

                            Card(
                                onClick = { onTorrentSelected(t) },
                                shape = CardDefaults.shape(RoundedCornerShape(14.dp)),
                                scale = CardDefaults.scale(focusedScale = 1.02f),
                                colors = CardDefaults.colors(
                                    containerColor = if (isPref) {
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.08f)
                                    } else {
                                        Color(0xFF151822)
                                    },
                                    focusedContainerColor = Color(0xFF1E2331)
                                ),
                                border = CardDefaults.border(
                                    border = Border(
                                        border = BorderStroke(
                                            1.dp,
                                            if (isPref) {
                                                MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)
                                            } else {
                                                Color.White.copy(alpha = 0.07f)
                                            }
                                        ),
                                        shape = RoundedCornerShape(14.dp)
                                    ),
                                    focusedBorder = Border(
                                        border = BorderStroke(2.dp, MaterialTheme.colorScheme.primary),
                                        shape = RoundedCornerShape(14.dp)
                                    )
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 18.dp, vertical = 14.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    // Top tag pill row
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        if (qualityNorm.isNotBlank()) {
                                            when (qualityNorm) {
                                                "4k", "2160p" -> TvTorrentPill(
                                                    text = "4K",
                                                    containerColor = Color(0x33F5B841),
                                                    contentColor = Color(0xFFFFD56B),
                                                    borderColor = Color(0x66F5B841),
                                                    bold = true
                                                )
                                                "1080p" -> TvTorrentPill(
                                                    text = "1080p",
                                                    containerColor = Color(0x2E38BDF8),
                                                    contentColor = Color(0xFF7DD3FC),
                                                    borderColor = Color(0x5938BDF8),
                                                    bold = true
                                                )
                                                "720p" -> TvTorrentPill(
                                                    text = "720p",
                                                    containerColor = Color(0x3364748B),
                                                    contentColor = Color(0xFFCBD5E1),
                                                    borderColor = Color(0x5564748B),
                                                    bold = true
                                                )
                                                else -> TvTorrentPill(
                                                    text = t.parsed.quality.uppercase(),
                                                    containerColor = Color(0x2E64748B),
                                                    contentColor = Color(0xFFCBD5E1),
                                                    borderColor = Color(0x4D64748B),
                                                    bold = true
                                                )
                                            }
                                        }

                                        if (t.parsed.dolbyVision.isNotBlank()) {
                                            TvTorrentPill(
                                                text = t.parsed.dolbyVision,
                                                containerColor = Color(0x33A855F7),
                                                contentColor = Color(0xFFD8B4FE),
                                                borderColor = Color(0x66A855F7),
                                                bold = true
                                            )
                                        }

                                        if (t.parsed.hdr) {
                                            TvTorrentPill(
                                                text = "HDR",
                                                containerColor = Color(0x2EF59E0B),
                                                contentColor = Color(0xFFFCD34D),
                                                borderColor = Color(0x5CF59E0B),
                                                bold = true
                                            )
                                        }

                                        if (isHevc) {
                                            TvTorrentPill(
                                                text = "HEVC",
                                                containerColor = Color(0x262DD4BF),
                                                contentColor = Color(0xFF99F6E4),
                                                borderColor = Color(0x4D2DD4BF),
                                                bold = true
                                            )
                                        }

                                        if (t.parsed.isCamRip) {
                                            TvTorrentPill(
                                                text = "CAM",
                                                containerColor = Color(0x3AEF4444),
                                                contentColor = Color(0xFFFCA5A5),
                                                borderColor = Color(0x73EF4444),
                                                bold = true
                                            )
                                        }

                                        t.parsed.voices.take(2).forEach { voice ->
                                            val favVoice = voice.lowercase() in preferredVoicesLower
                                            if (favVoice) {
                                                TvTorrentPill(
                                                    text = "★ $voice",
                                                    containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.22f),
                                                    contentColor = MaterialTheme.colorScheme.primary,
                                                    borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.55f),
                                                    bold = true
                                                )
                                            } else {
                                                TvTorrentPill(
                                                    text = voice,
                                                    containerColor = Color(0x1FFFFFFF),
                                                    contentColor = Color(0xFFD8DCE8),
                                                    borderColor = Color(0x26FFFFFF)
                                                )
                                            }
                                        }

                                        if (t.tracker.isNotBlank()) {
                                            TvTorrentPill(
                                                text = t.tracker,
                                                containerColor = Color(0x17FFFFFF),
                                                contentColor = Color(0xFFA6ACBE),
                                                borderColor = Color(0x1FFFFFFF)
                                            )
                                        }

                                        if (t.sizeFormatted.isNotBlank()) {
                                            TvTorrentPill(
                                                text = t.sizeFormatted,
                                                containerColor = Color(0x24FFFFFF),
                                                contentColor = Color(0xFFE5E7EB),
                                                borderColor = Color(0x2BFFFFFF),
                                                bold = true
                                            )
                                        }
                                    }

                                    // Middle / bottom: release title on left, seeders pill + play icon on right
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = t.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Spacer(Modifier.width(16.dp))
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            val seederDotColor = when {
                                                t.seeders >= 20 -> Color(0xFF4ADE80)
                                                t.seeders >= 5 -> Color(0xFFFACC15)
                                                else -> Color(0xFFF87171)
                                            }
                                            Surface(
                                                shape = RoundedCornerShape(999.dp),
                                                colors = SurfaceDefaults.colors(
                                                    containerColor = seederDotColor.copy(alpha = 0.14f)
                                                ),
                                                modifier = Modifier.border(
                                                    width = 1.dp,
                                                    color = seederDotColor.copy(alpha = 0.38f),
                                                    shape = RoundedCornerShape(999.dp)
                                                )
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(8.dp)
                                                            .clip(CircleShape)
                                                            .background(seederDotColor)
                                                    )
                                                    Text(
                                                        text = "▲ ${t.seeders}  ▼ ${t.peers}",
                                                        style = MaterialTheme.typography.labelMedium,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = Color(0xFFECEAEF)
                                                    )
                                                }
                                            }
                                            Icon(
                                                imageVector = Icons.Rounded.PlayArrow,
                                                contentDescription = "Открыть",
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(24.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Scrim behind right-aligned TV side sheet
        AnimatedVisibility(
            visible = activeTorrTorrent != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0x99000000))
            )
        }

        // Right-aligned TV Side Sheet for file / episode picker
        AnimatedVisibility(
            visible = activeTorrTorrent != null,
            enter = slideInHorizontally(initialOffsetX = { it }) + fadeIn(),
            exit = slideOutHorizontally(targetOffsetX = { it }) + fadeOut(),
            modifier = Modifier.align(Alignment.CenterEnd)
        ) {
            lastTorrTorrent?.let { torr ->
                val sheetShape = RoundedCornerShape(topStart = 20.dp, bottomStart = 20.dp)
                Surface(
                    shape = sheetShape,
                    colors = SurfaceDefaults.colors(containerColor = Color(0xF011131A)),
                    modifier = Modifier
                        .width(480.dp)
                        .fillMaxHeight()
                        .border(
                            width = 1.dp,
                            color = Color.White.copy(alpha = 0.10f),
                            shape = sheetShape
                        )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .focusGroup()
                            .padding(horizontal = 24.dp, vertical = 22.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "Выберите серию / файл (${torr.files.size})",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = torr.title.removePrefix("[LAMPA] ").trim(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            OutlinedButton(onClick = { activeTorrTorrent = null }) {
                                Icon(Icons.Rounded.Close, contentDescription = strings.close)
                            }
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(1.dp)
                                .background(Color.White.copy(alpha = 0.08f))
                        )

                        LazyColumn(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            contentPadding = PaddingValues(vertical = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            itemsIndexed(torr.files, key = { idx, f -> "${idx}_${f.id}" }) { index, file ->
                                val isTarget = targetSeason > 0 && targetEpisode > 0 &&
                                    file.season == targetSeason && file.episode == targetEpisode
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Card(
                                        onClick = { scope.launch { playResolvedFile(torr, file) } },
                                        shape = CardDefaults.shape(RoundedCornerShape(12.dp)),
                                        scale = CardDefaults.scale(focusedScale = 1.02f),
                                        colors = CardDefaults.colors(
                                            containerColor = if (isTarget) {
                                                MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                                            } else {
                                                Color(0xFF191D29)
                                            },
                                            focusedContainerColor = Color(0xFF23293B)
                                        ),
                                        border = CardDefaults.border(
                                            border = Border(
                                                border = BorderStroke(
                                                    1.dp,
                                                    if (isTarget) {
                                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                                                    } else {
                                                        Color.White.copy(alpha = 0.08f)
                                                    }
                                                ),
                                                shape = RoundedCornerShape(12.dp)
                                            ),
                                            focusedBorder = Border(
                                                border = BorderStroke(2.dp, MaterialTheme.colorScheme.primary),
                                                shape = RoundedCornerShape(12.dp)
                                            )
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .then(if (index == 0) Modifier.focusRequester(filePickerFocus) else Modifier)
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 14.dp, vertical = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.PlayArrow,
                                                contentDescription = "Воспроизвести",
                                                tint = if (isTarget) {
                                                    MaterialTheme.colorScheme.primary
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                },
                                                modifier = Modifier.size(20.dp)
                                            )
                                            Column(
                                                modifier = Modifier.weight(1f),
                                                verticalArrangement = Arrangement.spacedBy(3.dp)
                                            ) {
                                                Text(
                                                    text = "${if (isTarget) "★ " else ""}${file.displayTitle}",
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = if (isTarget) FontWeight.Bold else FontWeight.Medium,
                                                    color = if (isTarget) {
                                                        MaterialTheme.colorScheme.primary
                                                    } else {
                                                        MaterialTheme.colorScheme.onSurface
                                                    },
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = TorrentTitleParser.formatBytes(file.lengthBytes),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            if (file.viewed) {
                                                Icon(
                                                    imageVector = Icons.Rounded.CheckCircle,
                                                    contentDescription = "Просмотрено",
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                    }

                                    OutlinedButton(
                                        onClick = {
                                            scope.launch { playResolvedFile(torr, file, forceExternal = true) }
                                        }
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.OpenInNew,
                                            contentDescription = "Внешний плеер"
                                        )
                                    }
                                }
                            }
                        }

                        Text(
                            text = "OK — воспроизвести  •  → — внешний плеер  •  Назад — закрыть",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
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
                        if (st.preloadSize > 0L) {
                            LinearProgressIndicator(
                                progress = { st.preloadFraction },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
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
}

@Composable
private fun TvTorrentPill(
    text: String,
    containerColor: Color,
    contentColor: Color,
    borderColor: Color = Color.Transparent,
    bold: Boolean = false
) {
    val shape = RoundedCornerShape(7.dp)
    Surface(
        shape = shape,
        colors = SurfaceDefaults.colors(containerColor = containerColor),
        modifier = if (borderColor != Color.Transparent) {
            Modifier.border(width = 1.dp, color = borderColor, shape = shape)
        } else {
            Modifier
        }
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium,
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

