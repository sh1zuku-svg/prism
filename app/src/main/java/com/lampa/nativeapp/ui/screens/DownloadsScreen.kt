package com.lampa.nativeapp.ui.screens

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Downloading
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FolderCopy
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.lampa.nativeapp.AppContainer
import com.lampa.nativeapp.data.local.DownloadEntity
import com.lampa.nativeapp.data.model.AppSettings
import com.lampa.nativeapp.data.model.MediaType
import com.lampa.nativeapp.data.remote.DownloadStatus
import com.lampa.nativeapp.data.remote.TmdbApi
import com.lampa.nativeapp.data.remote.TorrentTitleParser
import com.lampa.nativeapp.ui.components.EmptyOrErrorState
import com.lampa.nativeapp.ui.i18n.LocalStrings
import kotlinx.coroutines.launch

private enum class DownloadFilterTab(val label: String) {
    ALL("Все"),
    ACTIVE("Активные"),
    COMPLETED("Готовые"),
    FAILED("Ошибки")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadsScreen(
    container: AppContainer,
    onBack: () -> Unit,
    onOpenDetail: (MediaType, Int) -> Unit,
    onPlayLocal: (uri: String, title: String, cardId: Int, mediaType: MediaType, season: Int, episode: Int) -> Unit
) {
    val context = LocalContext.current
    val strings = LocalStrings.current
    val scope = rememberCoroutineScope()
    val settings by container.settingsRepository.settingsFlow.collectAsState(initial = AppSettings())
    val downloads by container.downloadManager.observeDownloads().collectAsState(initial = emptyList())
    val storageStats = remember(downloads) { container.downloadManager.computeStorageStats(downloads) }

    var activeTab by remember { mutableStateOf(DownloadFilterTab.ALL) }
    var topMenuOpen by remember { mutableStateOf(false) }
    var showClearConfirm by remember { mutableStateOf(false) }

    val filteredDownloads = remember(downloads, activeTab) {
        when (activeTab) {
            DownloadFilterTab.ALL -> downloads
            DownloadFilterTab.ACTIVE -> downloads.filter {
                it.status == DownloadStatus.DOWNLOADING ||
                    it.status == DownloadStatus.QUEUED ||
                    it.status == DownloadStatus.PAUSED ||
                    it.status == DownloadStatus.WAITING_WIFI
            }
            DownloadFilterTab.COMPLETED -> downloads.filter { it.status == DownloadStatus.COMPLETED }
            DownloadFilterTab.FAILED -> downloads.filter {
                it.status == DownloadStatus.FAILED || it.status == DownloadStatus.CANCELLED
            }
        }
    }

    val hasRunningOrQueued = downloads.any {
        it.status == DownloadStatus.DOWNLOADING ||
            it.status == DownloadStatus.QUEUED ||
            it.status == DownloadStatus.WAITING_WIFI
    }
    val hasPausedOrFailed = downloads.any {
        it.status == DownloadStatus.PAUSED ||
            it.status == DownloadStatus.FAILED ||
            it.status == DownloadStatus.WAITING_WIFI
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(strings.downloadsTitle) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = strings.back)
                    }
                },
                actions = {
                    if (hasRunningOrQueued) {
                        IconButton(onClick = { scope.launch { container.downloadManager.pauseAll() } }) {
                            Icon(Icons.Rounded.Pause, contentDescription = strings.downloadPause)
                        }
                    }
                    if (hasPausedOrFailed) {
                        IconButton(onClick = { scope.launch { container.downloadManager.resumeAll() } }) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = strings.downloadResume)
                        }
                    }
                    Box {
                        IconButton(onClick = { topMenuOpen = true }) {
                            Icon(Icons.Rounded.MoreVert, contentDescription = strings.more)
                        }
                        DropdownMenu(expanded = topMenuOpen, onDismissRequest = { topMenuOpen = false }) {
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        if (settings.wifiOnlyDownloads) "✓ ${strings.downloadWifiOnly}" else strings.downloadWifiOnly
                                    )
                                },
                                leadingIcon = { Icon(Icons.Rounded.Wifi, contentDescription = null) },
                                onClick = {
                                    topMenuOpen = false
                                    scope.launch {
                                        container.settingsRepository.updateSettings {
                                            it.copy(wifiOnlyDownloads = !it.wifiOnlyDownloads)
                                        }
                                    }
                                }
                            )
                            if (downloads.any { it.status == DownloadStatus.COMPLETED || it.status == DownloadStatus.FAILED }) {
                                DropdownMenuItem(
                                    text = { Text("Очистить завершённые") },
                                    leadingIcon = { Icon(Icons.Rounded.DeleteSweep, contentDescription = null) },
                                    onClick = {
                                        topMenuOpen = false
                                        showClearConfirm = true
                                    }
                                )
                            }
                            if (downloads.any { it.status == DownloadStatus.COMPLETED && it.cardId > 0 }) {
                                DropdownMenuItem(
                                    text = { Text("Удалить просмотренные") },
                                    leadingIcon = { Icon(Icons.Rounded.Delete, contentDescription = null) },
                                    onClick = {
                                        topMenuOpen = false
                                        scope.launch {
                                            val timelines = container.database.timelineDao().getAll()
                                            val watchedKeys = timelines.filter { it.percent >= 90 }.map { it.timelineKey }.toSet()
                                            var removed = 0
                                            downloads.filter { it.status == DownloadStatus.COMPLETED && it.cardId > 0 }.forEach { d ->
                                                val key = if (d.mediaType == "tv" && d.season > 0 && d.episode > 0) {
                                                    "tv_${d.cardId}_s${d.season}_e${d.episode}"
                                                } else {
                                                    "${d.mediaType}_${d.cardId}"
                                                }
                                                if (key in watchedKeys) {
                                                    container.downloadManager.delete(d.id, deleteFile = true)
                                                    removed++
                                                }
                                            }
                                            Toast.makeText(
                                                context,
                                                if (removed > 0) "Удалено просмотренных: $removed" else "Просмотренных загрузок нет",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .navigationBarsPadding()
        ) {
            // Storage & Wi-Fi Summary Bar
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Занято Prism: ${TorrentTitleParser.formatBytes(storageStats.usedBytes)}",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        val freeLabel = if (storageStats.availableBytes > 0L) {
                            "Свободно: ${TorrentTitleParser.formatBytes(storageStats.availableBytes)}"
                        } else ""
                        Text(
                            text = listOf(
                                "Активных: ${storageStats.activeCount}",
                                "Готово: ${storageStats.completedCount}",
                                freeLabel
                            ).filter { it.isNotBlank() }.joinToString(" • "),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = settings.smartDownloadsEnabled,
                            onClick = {
                                scope.launch {
                                    container.settingsRepository.updateSettings {
                                        it.copy(smartDownloadsEnabled = !it.smartDownloadsEnabled)
                                    }
                                }
                            },
                            label = { Text("Smart", maxLines = 1) }
                        )
                        FilterChip(
                            selected = settings.wifiOnlyDownloads,
                            onClick = {
                                scope.launch {
                                    container.settingsRepository.updateSettings {
                                        it.copy(wifiOnlyDownloads = !it.wifiOnlyDownloads)
                                    }
                                }
                            },
                            leadingIcon = {
                                Icon(Icons.Rounded.Wifi, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                            label = { Text("Wi-Fi", maxLines = 1) }
                        )
                    }
                }
            }

            // Filter Chips
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(DownloadFilterTab.entries) { tab ->
                    val count = when (tab) {
                        DownloadFilterTab.ALL -> downloads.size
                        DownloadFilterTab.ACTIVE -> downloads.count {
                            it.status == DownloadStatus.DOWNLOADING ||
                                it.status == DownloadStatus.QUEUED ||
                                it.status == DownloadStatus.PAUSED ||
                                it.status == DownloadStatus.WAITING_WIFI
                        }
                        DownloadFilterTab.COMPLETED -> downloads.count { it.status == DownloadStatus.COMPLETED }
                        DownloadFilterTab.FAILED -> downloads.count {
                            it.status == DownloadStatus.FAILED || it.status == DownloadStatus.CANCELLED
                        }
                    }
                    FilterChip(
                        selected = activeTab == tab,
                        onClick = { activeTab = tab },
                        label = { Text("${tab.label} ($count)") }
                    )
                }
            }

            if (filteredDownloads.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize()) {
                    EmptyOrErrorState(strings.downloadsEmpty)
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(filteredDownloads, key = { it.id }) { entry ->
                        DownloadManagerCard(
                            entry = entry,
                            settings = settings,
                            onPlay = {
                                val mt = if (entry.mediaType == "tv") MediaType.TV else MediaType.MOVIE
                                onPlayLocal(
                                    container.downloadManager.playableUriFor(entry),
                                    entry.title,
                                    entry.cardId,
                                    mt,
                                    entry.season,
                                    entry.episode
                                )
                            },
                            onPause = { scope.launch { container.downloadManager.pause(entry.id) } },
                            onResume = { scope.launch { container.downloadManager.resume(entry.id) } },
                            onRetry = { scope.launch { container.downloadManager.retry(entry.id) } },
                            onDelete = { scope.launch { container.downloadManager.delete(entry.id, deleteFile = true) } },
                            onOpenDetail = {
                                if (entry.cardId > 0) {
                                    val mt = if (entry.mediaType == "tv") MediaType.TV else MediaType.MOVIE
                                    onOpenDetail(mt, entry.cardId)
                                }
                            },
                            onOpenExternal = {
                                val intent = container.downloadManager.buildShareOrOpenIntent(entry)
                                if (intent != null) {
                                    runCatching { context.startActivity(Intent.createChooser(intent, entry.title)) }
                                } else {
                                    Toast.makeText(context, "Файл недоступен", Toast.LENGTH_SHORT).show()
                                }
                            },
                            onExportToDownloads = {
                                scope.launch {
                                    container.downloadManager.exportToPublicDownloads(entry)
                                        .onSuccess { path ->
                                            Toast.makeText(context, "Скопировано в $path", Toast.LENGTH_LONG).show()
                                        }
                                        .onFailure { err ->
                                            Toast.makeText(context, err.localizedMessage ?: "Ошибка экспорта", Toast.LENGTH_SHORT).show()
                                        }
                                }
                            }
                        )
                    }
                }
            }
        }
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text("Очистить завершённые загрузки?") },
            text = { Text("Удалить завершённые и ошибочные загрузки вместе с их файлами с устройства?") },
            confirmButton = {
                TextButton(onClick = {
                    showClearConfirm = false
                    scope.launch { container.downloadManager.clearCompleted(deleteFiles = true) }
                }) { Text("Удалить с файлами") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        showClearConfirm = false
                        scope.launch { container.downloadManager.clearCompleted(deleteFiles = false) }
                    }) { Text("Только список") }
                    TextButton(onClick = { showClearConfirm = false }) { Text(strings.cancel) }
                }
            }
        )
    }
}

@Composable
private fun DownloadManagerCard(
    entry: DownloadEntity,
    settings: AppSettings,
    onPlay: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onRetry: () -> Unit,
    onDelete: () -> Unit,
    onOpenDetail: () -> Unit,
    onOpenExternal: () -> Unit,
    onExportToDownloads: () -> Unit
) {
    val strings = LocalStrings.current
    var menuOpen by remember { mutableStateOf(false) }

    val fraction: Float? = if (entry.totalBytes > 0L) {
        (entry.bytesDownloaded.toFloat() / entry.totalBytes.toFloat()).coerceIn(0f, 1f)
    } else if (entry.isHls && entry.hlsSegmentsTotal > 0) {
        (entry.hlsSegmentsDone.toFloat() / entry.hlsSegmentsTotal.toFloat()).coerceIn(0f, 1f)
    } else null

    val percentText = fraction?.let { "${(it * 100f).toInt().coerceIn(0, 100)}%" }

    val statusText = when (entry.status) {
        DownloadStatus.COMPLETED -> strings.downloadDone
        DownloadStatus.PAUSED -> strings.downloadPaused
        DownloadStatus.WAITING_WIFI -> strings.downloadWaitingWifi
        DownloadStatus.QUEUED -> strings.downloadQueued
        DownloadStatus.FAILED, DownloadStatus.CANCELLED -> entry.errorMessage?.let { "${strings.downloadFailed}: $it" } ?: strings.downloadFailed
        else -> strings.downloadRunning
    }

    val etaText = if (entry.status == DownloadStatus.DOWNLOADING &&
        entry.speedBytesPerSec > 0L &&
        entry.totalBytes > entry.bytesDownloaded
    ) {
        val remSec = (entry.totalBytes - entry.bytesDownloaded) / entry.speedBytesPerSec
        formatEta(remSec)
    } else null

    val detailsLine = buildString {
        append(statusText)
        if (percentText != null && entry.status != DownloadStatus.COMPLETED) {
            append(" • $percentText")
        }
        if (entry.bytesDownloaded > 0L || entry.totalBytes > 0L) {
            append(" • ")
            if (entry.status == DownloadStatus.COMPLETED) {
                append(TorrentTitleParser.formatBytes(entry.totalBytes.takeIf { it > 0 } ?: entry.bytesDownloaded))
            } else {
                append(TorrentTitleParser.formatBytes(entry.bytesDownloaded))
                if (entry.totalBytes > 0L) {
                    append(" / ${TorrentTitleParser.formatBytes(entry.totalBytes)}")
                }
            }
        }
        if (entry.status == DownloadStatus.DOWNLOADING && entry.speedBytesPerSec > 0L) {
            append(" • ↓ ${TorrentTitleParser.formatBytes(entry.speedBytesPerSec)}/с")
        }
        if (etaText != null) {
            append(" • ~$etaText")
        }
        if (entry.isHls && entry.hlsSegmentsTotal > 0 && entry.status == DownloadStatus.DOWNLOADING) {
            append(" (${entry.hlsSegmentsDone}/${entry.hlsSegmentsTotal})")
        }
    }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val posterUrl = TmdbApi.imageUrl(entry.posterPath, "w200", settings)
                Box(
                    modifier = Modifier
                        .width(46.dp)
                        .aspectRatio(2f / 3f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .clickable(enabled = entry.cardId > 0, onClick = onOpenDetail),
                    contentAlignment = Alignment.Center
                ) {
                    if (posterUrl.isNotBlank()) {
                        AsyncImage(
                            model = posterUrl,
                            contentDescription = entry.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Icon(
                            imageVector = when (entry.status) {
                                DownloadStatus.COMPLETED -> Icons.Rounded.DownloadDone
                                DownloadStatus.FAILED, DownloadStatus.CANCELLED -> Icons.Rounded.ErrorOutline
                                DownloadStatus.QUEUED, DownloadStatus.WAITING_WIFI -> Icons.Rounded.HourglassTop
                                else -> Icons.Rounded.Downloading
                            },
                            contentDescription = null,
                            tint = if (entry.status == DownloadStatus.FAILED) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.primary
                            }
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        entry.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Medium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val sourceBadge = when {
                            entry.isHls -> "HLS"
                            entry.sourceType == "TORRENT" -> "Торрент"
                            entry.sourceType == "ONLINE" -> "Онлайн"
                            else -> "Видео"
                        }
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHighest
                        ) {
                            Text(
                                sourceBadge,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                            )
                        }
                        if (entry.season > 0 && entry.episode > 0) {
                            Text(
                                "S%02dE%02d".format(entry.season, entry.episode),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    Text(
                        detailsLine,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (entry.status == DownloadStatus.FAILED) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    when (entry.status) {
                        DownloadStatus.DOWNLOADING, DownloadStatus.QUEUED, DownloadStatus.WAITING_WIFI -> {
                            IconButton(onClick = onPause) {
                                Icon(Icons.Rounded.Pause, contentDescription = strings.downloadPause)
                            }
                        }
                        DownloadStatus.PAUSED -> {
                            IconButton(onClick = onResume) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = strings.downloadResume, tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                        DownloadStatus.FAILED, DownloadStatus.CANCELLED -> {
                            IconButton(onClick = onRetry) {
                                Icon(Icons.Rounded.Refresh, contentDescription = strings.retry, tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                        DownloadStatus.COMPLETED -> {
                            IconButton(onClick = onPlay) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = strings.downloadOfflineWatch, tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }

                    Box {
                        IconButton(onClick = { menuOpen = true }) {
                            Icon(Icons.Rounded.MoreVert, contentDescription = strings.more)
                        }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            if (entry.status == DownloadStatus.COMPLETED) {
                                DropdownMenuItem(
                                    text = { Text("Открыть во внешнем / Поделиться") },
                                    leadingIcon = { Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null) },
                                    onClick = {
                                        menuOpen = false
                                        onOpenExternal()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Экспорт в Загрузки/Prism") },
                                    leadingIcon = { Icon(Icons.Rounded.FolderCopy, contentDescription = null) },
                                    onClick = {
                                        menuOpen = false
                                        onExportToDownloads()
                                    }
                                )
                            }
                            if (entry.cardId > 0) {
                                DropdownMenuItem(
                                    text = { Text("Открыть карточку") },
                                    leadingIcon = { Icon(Icons.Rounded.Movie, contentDescription = null) },
                                    onClick = {
                                        menuOpen = false
                                        onOpenDetail()
                                    }
                                )
                            }
                            DropdownMenuItem(
                                text = { Text(strings.delete) },
                                leadingIcon = { Icon(Icons.Rounded.Delete, contentDescription = null) },
                                onClick = {
                                    menuOpen = false
                                    onDelete()
                                }
                            )
                        }
                    }
                }
            }

            if (entry.status == DownloadStatus.DOWNLOADING ||
                entry.status == DownloadStatus.PAUSED ||
                entry.status == DownloadStatus.QUEUED ||
                entry.status == DownloadStatus.WAITING_WIFI
            ) {
                if (fraction != null) {
                    LinearProgressIndicator(
                        progress = { fraction },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp))
                    )
                } else {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp))
                    )
                }
            }
        }
    }
}

private fun formatEta(seconds: Long): String {
    val s = seconds.coerceAtLeast(1L)
    val h = s / 3600
    val m = (s % 3600) / 60
    val rem = s % 60
    return when {
        h > 0 -> "${h}ч ${m}м"
        m > 0 -> "${m}м ${rem}с"
        else -> "${rem}с"
    }
}
