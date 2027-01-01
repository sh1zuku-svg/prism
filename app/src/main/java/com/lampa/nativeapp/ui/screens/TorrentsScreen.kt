package com.lampa.nativeapp.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lampa.nativeapp.AppContainer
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
import com.lampa.nativeapp.ui.components.EmptyOrErrorState
import com.lampa.nativeapp.ui.components.LoadingCenter
import com.lampa.nativeapp.ui.components.TorrentMetadataDialog
import com.lampa.nativeapp.ui.components.TorrentPreloadDialog
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TorrentsScreen(
    mediaType: MediaType,
    cardId: Int,
    title: String,
    originalTitle: String,
    year: String,
    container: AppContainer,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
    onPlayStream: (streamUrl: String, playTitle: String, cardId: Int, mediaType: MediaType, season: Int, episode: Int) -> Unit
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val settings by container.settingsRepository.settingsFlow.collectAsState(initial = AppSettings())
    val scope = rememberCoroutineScope()

    var searchQuery by rememberSaveable { mutableStateOf(title.trim().ifBlank { originalTitle.trim() }) }
    var rawResults by remember { mutableStateOf<List<TorrentResult>>(emptyList()) }
    var filterState by remember { mutableStateOf(TorrentFilterState()) }
    var defaultsApplied by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var sortMenuOpen by remember { mutableStateOf(false) }

    LaunchedEffect(settings.defaultTorrentSort, settings.hideCamRipTorrents) {
        if (!defaultsApplied) {
            filterState = filterState.copy(
                sort = settings.defaultTorrentSort,
                hideCamRip = settings.hideCamRipTorrents
            )
            defaultsApplied = true
        }
    }

    var searchJob by remember { mutableStateOf<Job?>(null) }
    var addTorrentJob by remember { mutableStateOf<Job?>(null) }
    var addingTorrent by remember { mutableStateOf(false) }
    var addingTorrentTitle by remember { mutableStateOf("") }
    var addingTorrentStats by remember { mutableStateOf<TorrServerClient.TorrServerLiveStats?>(null) }
    var addingElapsedSec by remember { mutableIntStateOf(0) }
    var activeTorrTorrent by remember { mutableStateOf<TorrServerTorrent?>(null) }
    var torrError by remember { mutableStateOf<String?>(null) }

    var preloadJob by remember { mutableStateOf<Job?>(null) }
    var preloadingFileTitle by remember { mutableStateOf<String?>(null) }
    var preloadStats by remember { mutableStateOf<TorrServerClient.TorrServerLiveStats?>(null) }
    var preloadElapsedSec by remember { mutableIntStateOf(0) }
    var preloadLaunchAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    val movieItem = remember(cardId, title, originalTitle, year, mediaType) {
        if (cardId > 0) MediaItem(
            id = cardId,
            title = title.trim(),
            originalTitle = originalTitle.trim(),
            releaseDate = year.trim(),
            mediaType = mediaType
        ) else null
    }

    val initialQuery = remember { title.trim().ifBlank { originalTitle.trim() } }

    fun triggerSearch(q: String) {
        searchJob?.cancel()
        searchJob = scope.launch {
            loading = true
            errorMessage = null
            val isClarification = q.trim().isNotEmpty() && !q.trim().equals(initialQuery, ignoreCase = true)
            try {
                when (val outcome = container.torrentParser.search(q, movieItem, clarification = isClarification)) {
                    is TorrentParserClient.SearchOutcome.Success -> {
                        rawResults = outcome.results
                    }
                    is TorrentParserClient.SearchOutcome.Error -> {
                        rawResults = emptyList()
                        errorMessage = outcome.message
                    }
                }
            } catch (e: Exception) {
                rawResults = emptyList()
                errorMessage = e.localizedMessage ?: "Ошибка поиска"
            } finally {
                loading = false
            }
        }
    }

    LaunchedEffect(Unit) {
        triggerSearch(searchQuery)
    }

    val preferredVoicesLower = remember(settings.preferredTorrentVoices) {
        settings.preferredTorrentVoices.map { it.trim().lowercase() }.filter { it.isNotBlank() }.toSet()
    }

    val filtered = remember(rawResults, filterState, preferredVoicesLower) {
        rawResults.filter { t ->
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
                    val prefBonus = if (preferredVoicesLower.isNotEmpty() && t.parsed.voices.any { it.lowercase() in preferredVoicesLower }) 500 else 0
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

    val availableVoices = remember(rawResults) {
        rawResults.flatMap { it.parsed.voices }.distinct().take(12)
    }
    val availableLanguages = remember(rawResults) {
        rawResults.flatMap { it.parsed.languages }.distinct().take(6)
    }

    fun launchExternalUri(uriString: String, mime: String? = null) {
        val intent = Intent(Intent.ACTION_VIEW).apply {
            if (mime != null) {
                setDataAndType(Uri.parse(uriString), mime)
                if (settings.externalPlayerPackage.isNotBlank()) {
                    setPackage(settings.externalPlayerPackage)
                }
            } else {
                data = Uri.parse(uriString)
            }
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
            .onFailure {
                torrError = "Не найдено приложение для открытия ссылки ($uriString)"
            }
    }

    fun handleTorrentSelect(torrent: TorrentResult) {
        scope.launch { container.repository.markTorrentViewed(torrent.hash) }
        val magnetOrLink = torrent.magnetUri.ifBlank { torrent.link }
        if (settings.useExternalTorrServeApp || settings.activeTorrServerUrl.isBlank()) {
            launchExternalUri(magnetOrLink)
            return
        }
        addTorrentJob?.cancel()
        addTorrentJob = scope.launch {
            addingTorrentTitle = torrent.title
            addingTorrentStats = null
            addingElapsedSec = 0
            addingTorrent = true
            torrError = null
            val timerJob = launch {
                while (isActive) {
                    delay(1000L)
                    addingElapsedSec += 1
                }
            }
            try {
                val res = container.torrServer.addAndWaitForFiles(
                    title = torrent.title,
                    magnetOrLink = magnetOrLink,
                    posterUrl = TmdbApi.imageUrl(movieItem?.posterPath, "w300", settings),
                    movie = movieItem,
                    onProgress = { addingTorrentStats = it }
                )
                res.onSuccess { activeTorrTorrent = it }
                    .onFailure { torrError = it.localizedMessage ?: "Ошибка TorrServer" }
            } finally {
                timerJob.cancel()
                addingTorrent = false
            }
        }
    }

    fun startFilePreload(torr: TorrServerTorrent, idx: Int, file: TorrServerFileStat) {
        val selectedHash = torr.hash
        activeTorrTorrent = null
        preloadJob?.cancel()
        preloadStats = null
        preloadElapsedSec = 0
        preloadingFileTitle = file.displayTitle

        var launched = false
        fun launchPlayback(queueItems: List<com.lampa.nativeapp.PlaybackEpisodeItem>) {
            if (launched) return
            launched = true
            preloadJob?.cancel()
            preloadingFileTitle = null
            preloadLaunchAction = null
            val streamUrl = queueItems[idx].streamUrl
            if (settings.useExternalPlayer) {
                launchExternalUri(streamUrl, "video/*")
            } else {
                container.activePlaybackQueue = com.lampa.nativeapp.PlaybackQueueContext(
                    torrHash = selectedHash,
                    items = queueItems,
                    currentIndex = idx
                )
                onPlayStream(
                    streamUrl,
                    file.displayTitle,
                    cardId,
                    mediaType,
                    file.season ?: 0,
                    file.episode ?: 0
                )
            }
        }

        preloadJob = scope.launch {
            val queueItems = torr.files.map { f ->
                com.lampa.nativeapp.PlaybackEpisodeItem(
                    title = f.displayTitle,
                    streamUrl = container.torrServer.buildStreamUrl(selectedHash, f),
                    season = f.season ?: 0,
                    episode = f.episode ?: 0,
                    fileIndex = f.id
                )
            }
            preloadLaunchAction = { launchPlayback(queueItems) }

            launch { container.torrServer.markViewed(selectedHash, file.id) }

            if (!settings.torrserverPreload) {
                launchPlayback(queueItems)
                return@launch
            }

            val preloadDeferred = async {
                container.torrServer.preload(selectedHash, file.id)
            }
            val timerJob = launch {
                while (isActive) {
                    delay(1000L)
                    preloadElapsedSec += 1
                }
            }
            val statsJob = launch {
                while (isActive && !preloadDeferred.isCompleted) {
                    val st = container.torrServer.getTorrentLiveStats(selectedHash)
                    if (st != null) {
                        preloadStats = st
                        if (st.preloadSize > 0L && st.preloadedBytes >= st.preloadSize) {
                            break
                        }
                    }
                    delay(400L)
                }
            }
            try {
                while (isActive && !preloadDeferred.isCompleted && statsJob.isActive) {
                    delay(150L)
                }
                if (preloadDeferred.isCompleted) {
                    preloadDeferred.await()
                } else {
                    withTimeoutOrNull(450L) { preloadDeferred.await() }
                }
            } finally {
                statsJob.cancel()
                timerJob.cancel()
                preloadDeferred.cancel()
            }
            if (isActive) {
                launchPlayback(queueItems)
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Торренты", maxLines = 1) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Назад")
                    }
                },
                actions = {
                    Box {
                        IconButton(onClick = { sortMenuOpen = true }) {
                            Icon(Icons.AutoMirrored.Rounded.Sort, contentDescription = "Сортировка")
                        }
                        DropdownMenu(expanded = sortMenuOpen, onDismissRequest = { sortMenuOpen = false }) {
                            TorrentSort.entries.forEach { s ->
                                DropdownMenuItem(
                                    text = { Text(s.label) },
                                    onClick = {
                                        filterState = filterState.copy(sort = s)
                                        sortMenuOpen = false
                                    }
                                )
                            }
                        }
                    }
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Rounded.Settings, contentDescription = "Настройки")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Уточнить запрос...") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(
                        onSearch = {
                            focusManager.clearFocus()
                            triggerSearch(searchQuery)
                        }
                    ),
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = {
                    focusManager.clearFocus()
                    triggerSearch(searchQuery)
                }) {
                    Icon(Icons.Rounded.Search, contentDescription = "Искать")
                }
            }

            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("4k", "1080p", "720p").forEach { q ->
                    item("q_$q") {
                        val sel = q in filterState.quality
                        FilterChip(
                            selected = sel,
                            onClick = {
                                val next = if (sel) filterState.quality - q else filterState.quality + q
                                filterState = filterState.copy(quality = next)
                            },
                            label = { Text(q.uppercase()) }
                        )
                    }
                }
                item("no_cam") {
                    FilterChip(
                        selected = filterState.hideCamRip,
                        onClick = { filterState = filterState.copy(hideCamRip = !filterState.hideCamRip) },
                        label = { Text("Без CAMRip") }
                    )
                }
                item("hdr") {
                    FilterChip(
                        selected = filterState.hdr == true,
                        onClick = { filterState = filterState.copy(hdr = if (filterState.hdr == true) null else true) },
                        label = { Text("HDR") }
                    )
                }
                item("dv") {
                    FilterChip(
                        selected = filterState.dolbyVision != null,
                        onClick = { filterState = filterState.copy(dolbyVision = if (filterState.dolbyVision != null) null else "DV") },
                        label = { Text("Dolby Vision") }
                    )
                }
                item("subs") {
                    FilterChip(
                        selected = filterState.subtitles == true,
                        onClick = { filterState = filterState.copy(subtitles = if (filterState.subtitles == true) null else true) },
                        label = { Text("Субтитры") }
                    )
                }
                items(availableLanguages, key = { "lang_$it" }) { lang ->
                    val sel = lang in filterState.languages
                    FilterChip(
                        selected = sel,
                        onClick = {
                            val next = if (sel) filterState.languages - lang else filterState.languages + lang
                            filterState = filterState.copy(languages = next)
                        },
                        label = { Text(lang) }
                    )
                }
                items(availableVoices, key = { "v_$it" }) { voice ->
                    val sel = voice in filterState.voices
                    val isFav = voice.lowercase() in preferredVoicesLower
                    FilterChip(
                        selected = sel,
                        onClick = {
                            val next = if (sel) filterState.voices - voice else filterState.voices + voice
                            filterState = filterState.copy(voices = next)
                        },
                        label = { Text(if (isFav) "★ $voice" else voice) }
                    )
                }
            }

            when {
                loading -> LoadingCenter("Ищем раздачи...")
                errorMessage != null -> Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    EmptyOrErrorState(
                        title = "Не удалось получить торренты",
                        subtitle = errorMessage.orEmpty(),
                        isError = true,
                        onRetry = { triggerSearch(searchQuery) }
                    )
                    Text(
                        "Быстрое подключение Jackett:",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(horizontal = 16.dp)
                    ) {
                        TorrentParserClient.JACKETT_PRESETS.take(3).forEach { preset ->
                            FilterChip(
                                selected = false,
                                onClick = {
                                    scope.launch {
                                        container.settingsRepository.updateSettings {
                                            it.copy(
                                                parserType = com.lampa.nativeapp.data.model.ParserType.JACKETT,
                                                jackettUrl = preset.primaryUrl,
                                                jackettKey = preset.primaryKey,
                                                jackettUrlTwo = preset.secondaryUrl,
                                                jackettKeyTwo = preset.secondaryKey,
                                                parserUseLink = preset.linkMode
                                            )
                                        }
                                        triggerSearch(searchQuery)
                                    }
                                },
                                label = { Text(preset.title) }
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = onOpenSettings,
                        modifier = Modifier.padding(top = 10.dp, bottom = 24.dp)
                    ) {
                        Text("Открыть настройки парсера")
                    }
                }
                filtered.isEmpty() -> EmptyOrErrorState("Раздачи не найдены")
                else -> LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    itemsIndexed(filtered, key = { idx, t -> "${idx}_${t.hash}_${t.tracker}" }) { _, torrent ->
                        val hasPreferredVoice = preferredVoicesLower.isNotEmpty() &&
                            torrent.parsed.voices.any { it.lowercase() in preferredVoicesLower }
                        Card(
                            onClick = { handleTorrentSelect(torrent) },
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = if (hasPreferredVoice) {
                                    MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainer
                                }
                            )
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Text(
                                        text = torrent.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.weight(1f),
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (torrent.viewed) {
                                        Icon(
                                            Icons.Rounded.CheckCircle,
                                            contentDescription = "Просмотрено",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier
                                                .padding(start = 6.dp)
                                                .size(18.dp)
                                        )
                                    }
                                }

                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    if (torrent.parsed.quality.isNotBlank()) {
                                        TorrentBadge(torrent.parsed.quality.uppercase(), highlight = true)
                                    }
                                    if (torrent.parsed.hdr) TorrentBadge("HDR")
                                    if (torrent.parsed.dolbyVision.isNotBlank()) TorrentBadge("DV")
                                    if (torrent.parsed.isCamRip) TorrentBadge("CAMRip")
                                    TorrentBadge(torrent.sizeFormatted)
                                    TorrentBadge("▲ ${torrent.seeders} / ▼ ${torrent.peers}")
                                    if (torrent.tracker.isNotBlank()) TorrentBadge(torrent.tracker)
                                    torrent.parsed.voices.take(2).forEach { v ->
                                        val fav = v.lowercase() in preferredVoicesLower
                                        TorrentBadge(if (fav) "★ $v" else v, highlight = fav)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (addingTorrent) {
        TorrentMetadataDialog(
            torrentTitle = addingTorrentTitle,
            stats = addingTorrentStats,
            elapsedSeconds = addingElapsedSec,
            onCancel = {
                addTorrentJob?.cancel()
                addingTorrent = false
            }
        )
    }

    preloadingFileTitle?.let { fileTitle ->
        TorrentPreloadDialog(
            fileTitle = fileTitle,
            stats = preloadStats,
            elapsedSeconds = preloadElapsedSec,
            onLaunchNow = { preloadLaunchAction?.invoke() },
            onCancel = {
                preloadJob?.cancel()
                preloadingFileTitle = null
                preloadLaunchAction = null
            }
        )
    }

    if (torrError != null) {
        AlertDialog(
            onDismissRequest = { torrError = null },
            title = { Text("Ошибка") },
            text = { Text(torrError.orEmpty()) },
            confirmButton = {
                TextButton(onClick = { torrError = null }) { Text("ОК") }
            }
        )
    }

    activeTorrTorrent?.let { torr ->
        ModalBottomSheet(onDismissRequest = { activeTorrTorrent = null }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(bottom = 16.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        torr.title,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (torr.files.size > 1) {
                        TextButton(onClick = {
                            val selectedHash = torr.hash
                            scope.launch {
                                val reqs = torr.files.map { f ->
                                    com.lampa.nativeapp.data.remote.DownloadRequest(
                                        url = container.torrServer.buildStreamUrl(selectedHash, f),
                                        title = f.displayTitle,
                                        sourceType = "TORRENT",
                                        cardId = cardId,
                                        mediaType = mediaType,
                                        season = f.season ?: 0,
                                        episode = f.episode ?: 0,
                                        posterPath = movieItem?.posterPath,
                                        torrHash = selectedHash,
                                        torrFileId = f.id
                                    )
                                }
                                container.downloadManager.enqueueBatch(reqs)
                                    .onSuccess {
                                        Toast.makeText(context, "Добавлено в загрузки: ${reqs.size}", Toast.LENGTH_SHORT).show()
                                    }
                                    .onFailure { err ->
                                        Toast.makeText(context, err.localizedMessage ?: "Ошибка загрузки", Toast.LENGTH_SHORT).show()
                                    }
                            }
                        }) {
                            Text("Скачать все (${torr.files.size})")
                        }
                    }
                }
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 460.dp)
                ) {
                    itemsIndexed(torr.files, key = { _, f -> f.id }) { idx, file ->
                        ListItem(
                            headlineContent = { Text(file.displayTitle, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                            supportingContent = { Text(TorrentTitleParser.formatBytes(file.lengthBytes)) },
                            leadingContent = { Icon(Icons.Rounded.PlayArrow, contentDescription = null) },
                            trailingContent = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (file.viewed) {
                                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    }
                                    IconButton(onClick = {
                                        val selectedHash = torr.hash
                                        scope.launch {
                                            val dlUrl = container.torrServer.buildStreamUrl(selectedHash, file)
                                            container.downloadManager.enqueue(
                                                com.lampa.nativeapp.data.remote.DownloadRequest(
                                                    url = dlUrl,
                                                    title = file.displayTitle,
                                                    sourceType = "TORRENT",
                                                    cardId = cardId,
                                                    mediaType = mediaType,
                                                    season = file.season ?: 0,
                                                    episode = file.episode ?: 0,
                                                    posterPath = movieItem?.posterPath,
                                                    torrHash = selectedHash,
                                                    torrFileId = file.id
                                                )
                                            ).onSuccess {
                                                Toast.makeText(context, "Добавлено в загрузки: ${file.displayTitle}", Toast.LENGTH_SHORT).show()
                                            }.onFailure { err ->
                                                Toast.makeText(context, err.localizedMessage ?: "Ошибка загрузки", Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    }) {
                                        Icon(Icons.Rounded.Download, contentDescription = "Скачать")
                                    }
                                }
                            },
                            modifier = Modifier.clickable {
                                startFilePreload(torr, idx, file)
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TorrentBadge(text: String, highlight: Boolean = false) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (highlight) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = if (highlight) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}
