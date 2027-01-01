package com.lampa.nativeapp.ui.components

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lampa.nativeapp.AppContainer
import com.lampa.nativeapp.data.model.AppSettings
import com.lampa.nativeapp.data.model.MediaItem
import com.lampa.nativeapp.data.model.TorrServerFileStat
import com.lampa.nativeapp.data.model.TorrServerTorrent
import com.lampa.nativeapp.data.model.TorrentResult
import com.lampa.nativeapp.data.remote.DownloadRequest
import com.lampa.nativeapp.data.remote.TorrServerClient
import com.lampa.nativeapp.data.remote.TorrentParserClient
import com.lampa.nativeapp.data.remote.TorrentTitleParser
import com.lampa.nativeapp.plugin.PluginActionItem
import com.lampa.nativeapp.plugin.PluginPlayRequest
import com.lampa.nativeapp.ui.i18n.LocalStrings
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DownloadSourcePickerSheet(
    item: MediaItem,
    container: AppContainer,
    pluginActions: List<PluginActionItem>,
    targetSeason: Int? = null,
    targetEpisode: Int? = null,
    initialCapturedPluginPlay: PluginPlayRequest? = null,
    onRequestPluginPick: (PluginActionItem) -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenSettings: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val strings = LocalStrings.current
    val scope = rememberCoroutineScope()
    val settings by container.settingsRepository.settingsFlow.collectAsState(initial = AppSettings())

    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Torrents, 1 = My TorrServer, 2 = Plugins

    // Torrent Search State
    var query by remember(item.id) { mutableStateOf(item.title.ifBlank { item.originalTitle }) }
    var searchingTorrents by remember { mutableStateOf(false) }
    var torrentResults by remember { mutableStateOf<List<TorrentResult>>(emptyList()) }
    var torrentSearchError by remember { mutableStateOf<String?>(null) }
    var qualityFilter by remember { mutableStateOf<String?>(null) }
    var searchJob by remember { mutableStateOf<Job?>(null) }

    // TorrServer My Torrents State
    var loadingMyTorrents by remember { mutableStateOf(false) }
    var myTorrents by remember { mutableStateOf<List<TorrServerTorrent>>(emptyList()) }

    // Resolving Torrent -> File List
    var resolvingTorrentTitle by remember { mutableStateOf<String?>(null) }
    var resolvingStats by remember { mutableStateOf<TorrServerClient.TorrServerLiveStats?>(null) }
    var resolveJob by remember { mutableStateOf<Job?>(null) }

    // Selected File List (from Torrent or Captured Plugin Playlist)
    var selectedTorrTorrent by remember { mutableStateOf<TorrServerTorrent?>(null) }
    var capturedPluginPlay by remember(initialCapturedPluginPlay) { mutableStateOf(initialCapturedPluginPlay) }
    val checkedFileIds = remember { mutableStateListOf<Int>() }

    fun applyDefaultFileSelection(files: List<TorrServerFileStat>) {
        checkedFileIds.clear()
        val preselected = when {
            targetEpisode != null && targetSeason != null ->
                files.filter { it.season == targetSeason && it.episode == targetEpisode }.map { it.id }
            targetSeason != null ->
                files.filter { it.season == targetSeason }.map { it.id }
            files.size == 1 -> listOf(files.first().id)
            else -> emptyList()
        }
        checkedFileIds.addAll(preselected.ifEmpty { if (files.size == 1) listOf(files.first().id) else emptyList() })
    }

    fun runTorrentSearch(q: String) {
        searchJob?.cancel()
        searchJob = scope.launch {
            searchingTorrents = true
            torrentSearchError = null
            when (val out = container.torrentParser.search(q, item, clarification = false)) {
                is TorrentParserClient.SearchOutcome.Success -> {
                    torrentResults = out.results.sortedByDescending { it.seeders }
                }
                is TorrentParserClient.SearchOutcome.Error -> {
                    torrentResults = emptyList()
                    torrentSearchError = out.message
                }
            }
            searchingTorrents = false
        }
    }

    fun openTorrentFiles(torrent: TorrentResult) {
        val magnetOrLink = torrent.magnetUri.ifBlank { torrent.link }
        if (settings.activeTorrServerUrl.isBlank()) {
            Toast.makeText(context, "Укажите адрес TorrServer в настройках для выбора файлов", Toast.LENGTH_LONG).show()
            return
        }
        resolveJob?.cancel()
        resolveJob = scope.launch {
            resolvingTorrentTitle = torrent.title
            resolvingStats = null
            torrentSearchError = null
            try {
                val res = container.torrServer.addAndWaitForFiles(
                    title = torrent.title,
                    magnetOrLink = magnetOrLink,
                    posterUrl = com.lampa.nativeapp.data.remote.TmdbApi.imageUrl(item.posterPath, "w300", settings),
                    movie = item,
                    onProgress = { resolvingStats = it }
                )
                res.onSuccess { torr ->
                    selectedTorrTorrent = torr
                    applyDefaultFileSelection(torr.files)
                }.onFailure { err ->
                    torrentSearchError = err.localizedMessage ?: "Не удалось получить файлы торрента"
                }
            } finally {
                resolvingTorrentTitle = null
            }
        }
    }

    LaunchedEffect(Unit) {
        if (initialCapturedPluginPlay == null) {
            runTorrentSearch(query)
        }
    }

    LaunchedEffect(selectedTab) {
        if (selectedTab == 1 && myTorrents.isEmpty() && settings.activeTorrServerUrl.isNotBlank()) {
            loadingMyTorrents = true
            myTorrents = runCatching { container.torrServer.listTorrents() }.getOrDefault(emptyList())
            loadingMyTorrents = false
        }
    }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = {
            searchJob?.cancel()
            resolveJob?.cancel()
            onDismiss()
        },
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 16.dp)
        ) {
            val subtitleTag = when {
                targetSeason != null && targetEpisode != null -> "S${targetSeason}E${targetEpisode}"
                targetSeason != null -> "Сезон $targetSeason"
                else -> item.year
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = strings.downloadSourceTitle,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = listOf(item.title, subtitleTag).filter { it.isNotBlank() }.joinToString(" • "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                TextButton(onClick = {
                    onDismiss()
                    onOpenDownloads()
                }) {
                    Text(strings.downloadsTitle)
                }
            }

            // View A: Captured Plugin Stream or Playlist Picker
            val pluginReq = capturedPluginPlay
            if (pluginReq != null) {
                val episodesList = if (pluginReq.playlist.isNotEmpty()) {
                    pluginReq.playlist
                } else {
                    listOf(
                        com.lampa.nativeapp.PlaybackEpisodeItem(
                            title = pluginReq.title.ifBlank { item.title },
                            streamUrl = pluginReq.url,
                            season = targetSeason ?: 0,
                            episode = targetEpisode ?: 0
                        )
                    )
                }
                val checkedIdx = remember(pluginReq) {
                    mutableStateListOf<Int>().apply {
                        val pre = when {
                            targetSeason != null && targetEpisode != null ->
                                episodesList.mapIndexedNotNull { i, ep ->
                                    if (ep.season == targetSeason && ep.episode == targetEpisode) i else null
                                }
                            targetSeason != null ->
                                episodesList.mapIndexedNotNull { i, ep ->
                                    if (ep.season == targetSeason) i else null
                                }
                            else -> emptyList()
                        }
                        addAll(pre.ifEmpty { if (episodesList.size == 1) listOf(0) else listOf(0) })
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    TextButton(onClick = { capturedPluginPlay = null }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(strings.back)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(onClick = {
                            checkedIdx.clear()
                            checkedIdx.addAll(episodesList.indices)
                        }) { Text("Все (${episodesList.size})") }
                        TextButton(onClick = { checkedIdx.clear() }) { Text("Сброс") }
                    }
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp)
                ) {
                    itemsIndexed(episodesList) { idx, ep ->
                        val isChecked = idx in checkedIdx
                        ListItem(
                            headlineContent = { Text(ep.title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                            supportingContent = {
                                if (ep.season > 0 || ep.episode > 0) {
                                    Text("S${ep.season}E${ep.episode}")
                                }
                            },
                            leadingContent = {
                                Checkbox(
                                    checked = isChecked,
                                    onCheckedChange = { c ->
                                        if (c && !isChecked) checkedIdx.add(idx) else if (!c) checkedIdx.remove(idx)
                                    }
                                )
                            },
                            modifier = Modifier.clickable {
                                if (isChecked) checkedIdx.remove(idx) else checkedIdx.add(idx)
                            }
                        )
                    }
                }

                Button(
                    enabled = checkedIdx.isNotEmpty(),
                    onClick = {
                        val reqs = checkedIdx.sorted().mapNotNull { i ->
                            val ep = episodesList.getOrNull(i) ?: return@mapNotNull null
                            val dlTitle = buildString {
                                append(item.title)
                                if (ep.season > 0 && ep.episode > 0) append(" S%02dE%02d".format(ep.season, ep.episode))
                                else if (ep.title.isNotBlank() && ep.title != item.title) append(" - ${ep.title}")
                            }
                            DownloadRequest(
                                url = ep.streamUrl,
                                title = dlTitle,
                                sourceType = "ONLINE",
                                cardId = item.id,
                                mediaType = item.mediaType,
                                season = ep.season,
                                episode = ep.episode,
                                posterPath = item.posterPath
                            )
                        }
                        scope.launch {
                            container.downloadManager.enqueueBatch(reqs)
                                .onSuccess {
                                    Toast.makeText(context, "В очереди загрузок: ${reqs.size}", Toast.LENGTH_SHORT).show()
                                    onDismiss()
                                }
                                .onFailure { err ->
                                    Toast.makeText(context, err.localizedMessage ?: "Ошибка добавления", Toast.LENGTH_SHORT).show()
                                }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 8.dp)
                ) {
                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("${strings.downloadSelected} (${checkedIdx.size})")
                }
                return@Column
            }

            // View B: Selected Torrent File Multi-Picker
            val torr = selectedTorrTorrent
            if (torr != null) {
                val hasSeasons = torr.files.any { (it.season ?: 0) > 0 }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    TextButton(onClick = { selectedTorrTorrent = null }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(strings.back)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        if (targetSeason != null && hasSeasons) {
                            TextButton(onClick = {
                                checkedFileIds.clear()
                                checkedFileIds.addAll(torr.files.filter { it.season == targetSeason }.map { it.id })
                            }) { Text("Сезон $targetSeason") }
                        }
                        TextButton(onClick = {
                            checkedFileIds.clear()
                            checkedFileIds.addAll(torr.files.map { it.id })
                        }) { Text("Все (${torr.files.size})") }
                        TextButton(onClick = { checkedFileIds.clear() }) { Text("Сброс") }
                    }
                }

                Text(
                    torr.title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
                )

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 350.dp)
                ) {
                    items(torr.files, key = { it.id }) { file ->
                        val isChecked = file.id in checkedFileIds
                        ListItem(
                            headlineContent = {
                                Text(file.displayTitle, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            },
                            supportingContent = {
                                val seLabel = if (file.season != null && file.episode != null) {
                                    "S${file.season}E${file.episode} • "
                                } else ""
                                Text("$seLabel${TorrentTitleParser.formatBytes(file.lengthBytes)}")
                            },
                            leadingContent = {
                                Checkbox(
                                    checked = isChecked,
                                    onCheckedChange = { c ->
                                        if (c && !isChecked) checkedFileIds.add(file.id) else if (!c) checkedFileIds.remove(file.id)
                                    }
                                )
                            },
                            modifier = Modifier.clickable {
                                if (isChecked) checkedFileIds.remove(file.id) else checkedFileIds.add(file.id)
                            }
                        )
                    }
                }

                val selectedFiles = torr.files.filter { it.id in checkedFileIds }
                val totalSelectedBytes = selectedFiles.sumOf { it.lengthBytes }
                Button(
                    enabled = selectedFiles.isNotEmpty(),
                    onClick = {
                        scope.launch {
                            val reqs = selectedFiles.map { f ->
                                val streamUrl = container.torrServer.buildStreamUrl(torr.hash, f)
                                DownloadRequest(
                                    url = streamUrl,
                                    title = f.displayTitle,
                                    sourceType = "TORRENT",
                                    cardId = item.id,
                                    mediaType = item.mediaType,
                                    season = f.season ?: (targetSeason ?: 0),
                                    episode = f.episode ?: (targetEpisode ?: 0),
                                    posterPath = item.posterPath,
                                    torrHash = torr.hash,
                                    torrFileId = f.id
                                )
                            }
                            container.downloadManager.enqueueBatch(reqs)
                                .onSuccess {
                                    Toast.makeText(
                                        context,
                                        "Добавлено в загрузки: ${reqs.size}",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                    onDismiss()
                                }
                                .onFailure { err ->
                                    Toast.makeText(
                                        context,
                                        err.localizedMessage ?: "Ошибка добавления",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 8.dp)
                ) {
                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    val sizeSuffix = if (totalSelectedBytes > 0L) " • ${TorrentTitleParser.formatBytes(totalSelectedBytes)}" else ""
                    Text("${strings.downloadSelected} (${selectedFiles.size})$sizeSuffix")
                }
                return@Column
            }

            // View C: Source Tabs (Torrents Search / My TorrServer / Plugins)
            PrimaryTabRow(selectedTabIndex = selectedTab) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("Торренты", maxLines = 1) },
                    icon = { Icon(Icons.Rounded.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp)) }
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("TorrServer", maxLines = 1) },
                    icon = { Icon(Icons.Rounded.Storage, contentDescription = null, modifier = Modifier.size(18.dp)) }
                )
                Tab(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    text = { Text("Плагины", maxLines = 1) },
                    icon = { Icon(Icons.Rounded.Extension, contentDescription = null, modifier = Modifier.size(18.dp)) }
                )
            }

            resolvingTorrentTitle?.let { resolvingTitle ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            "Получаем список файлов: $resolvingTitle",
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(5.dp)
                                .clip(RoundedCornerShape(3.dp))
                        )
                        resolvingStats?.let { TorrentStatsTelemetryRow(it) }
                    }
                }
            }

            when (selectedTab) {
                0 -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = query,
                            onValueChange = { query = it },
                            singleLine = true,
                            placeholder = { Text("Запрос на трекеры") },
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = {
                                focusManager.clearFocus()
                                runTorrentSearch(query)
                            }),
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = {
                            focusManager.clearFocus()
                            runTorrentSearch(query)
                        }) {
                            Icon(Icons.Rounded.Search, contentDescription = "Найти")
                        }
                    }

                    val qualities = listOf(null to "Все", "2160p" to "4K", "1080p" to "1080p", "720p" to "720p")
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(qualities) { (qKey, label) ->
                            FilterChip(
                                selected = qualityFilter == qKey,
                                onClick = { qualityFilter = qKey },
                                label = { Text(label) }
                            )
                        }
                    }

                    Spacer(Modifier.height(6.dp))

                    val shown = remember(torrentResults, qualityFilter) {
                        if (qualityFilter == null) torrentResults
                        else torrentResults.filter {
                            it.parsed.quality.equals(qualityFilter, ignoreCase = true) ||
                                (qualityFilter == "2160p" && it.parsed.quality.equals("4k", ignoreCase = true))
                        }
                    }

                    when {
                        searchingTorrents -> Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(220.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator()
                        }
                        torrentSearchError != null -> Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                torrentSearchError.orEmpty(),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = { runTorrentSearch(query) }) { Text(strings.retry) }
                                TextButton(onClick = {
                                    onDismiss()
                                    onOpenSettings()
                                }) { Text(strings.menuSettings) }
                            }
                        }
                        shown.isEmpty() -> Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("Ничего не найдено", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        else -> LazyColumn(
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 360.dp)
                        ) {
                            items(shown) { t ->
                                Card(
                                    onClick = { openTorrentFiles(t) },
                                    shape = RoundedCornerShape(14.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            t.title,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            SourceBadge(t.sizeFormatted.ifBlank { TorrentTitleParser.formatBytes(t.sizeBytes) })
                                            SourceBadge("▲ ${t.seeders}")
                                            if (t.parsed.quality.isNotBlank()) SourceBadge(t.parsed.quality.uppercase())
                                            if (t.parsed.hdr) SourceBadge("HDR")
                                            t.parsed.voices.take(2).forEach { SourceBadge(it) }
                                            if (t.tracker.isNotBlank()) SourceBadge(t.tracker)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                1 -> {
                    when {
                        settings.activeTorrServerUrl.isBlank() -> Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("TorrServer не настроен", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            OutlinedButton(onClick = {
                                onDismiss()
                                onOpenSettings()
                            }) { Text(strings.menuSettings) }
                        }
                        loadingMyTorrents -> Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(200.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator()
                        }
                        myTorrents.isEmpty() -> Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("Список раздач TorrServer пуст", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        else -> LazyColumn(
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 360.dp)
                        ) {
                            items(myTorrents, key = { it.hash }) { torr ->
                                Card(
                                    onClick = {
                                        scope.launch {
                                            val detailed = container.torrServer.waitForFiles(torr.hash, maxAttempts = 3).getOrNull() ?: torr
                                            selectedTorrTorrent = detailed
                                            applyDefaultFileSelection(detailed.files)
                                        }
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
                                ) {
                                    ListItem(
                                        headlineContent = { Text(torr.title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                                        supportingContent = { Text(TorrentTitleParser.formatBytes(torr.torrentSize)) },
                                        leadingContent = { Icon(Icons.Rounded.Storage, contentDescription = null) }
                                    )
                                }
                            }
                        }
                    }
                }

                2 -> {
                    if (pluginActions.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                "Установленные плагины не добавили онлайн-источники для этого фильма",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                "Выберите плагин (далее выберите озвучку/серию — вместо плеера откроется очередь загрузки):",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            pluginActions.forEach { act ->
                                OutlinedButton(
                                    onClick = { onRequestPluginPick(act) },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Rounded.Extension, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(act.title)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SourceBadge(text: String) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}
