package com.lampa.nativeapp.ui.screens

import android.app.DownloadManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Downloading
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lampa.nativeapp.data.remote.DownloadEntry
import com.lampa.nativeapp.data.remote.MediaDownloadHelper
import com.lampa.nativeapp.data.remote.TorrentTitleParser
import com.lampa.nativeapp.ui.components.EmptyOrErrorState
import com.lampa.nativeapp.ui.i18n.LocalStrings
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadsScreen(
    onBack: () -> Unit,
    onPlayLocal: (uri: String, title: String) -> Unit
) {
    val context = LocalContext.current
    val strings = LocalStrings.current
    var downloads by remember { mutableStateOf<List<DownloadEntry>>(emptyList()) }

    fun refresh() {
        downloads = MediaDownloadHelper.queryPrismDownloads(context)
    }

    LaunchedEffect(Unit) {
        while (true) {
            refresh()
            val hasActive = downloads.any { it.isActive }
            delay(if (hasActive) 1200L else 4000L)
        }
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
                    IconButton(onClick = { refresh() }) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Обновить")
                    }
                }
            )
        }
    ) { padding ->
        if (downloads.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
            ) {
                EmptyOrErrorState(strings.downloadsEmpty)
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .navigationBarsPadding()
            ) {
                items(downloads, key = { it.id }) { entry ->
                    val statusLabel = when (entry.status) {
                        DownloadManager.STATUS_SUCCESSFUL -> strings.downloadDone
                        DownloadManager.STATUS_PAUSED -> strings.downloadPaused
                        DownloadManager.STATUS_FAILED -> strings.downloadFailed
                        else -> strings.downloadRunning
                    }
                    val sizeText = buildString {
                        if (entry.totalBytes > 0L) {
                            if (entry.isFinished) {
                                append(TorrentTitleParser.formatBytes(entry.totalBytes))
                            } else {
                                append(TorrentTitleParser.formatBytes(entry.bytesDownloaded))
                                append(" / ")
                                append(TorrentTitleParser.formatBytes(entry.totalBytes))
                            }
                        } else if (entry.bytesDownloaded > 0L) {
                            append(TorrentTitleParser.formatBytes(entry.bytesDownloaded))
                        }
                    }

                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = when {
                                        entry.isFinished -> Icons.Rounded.DownloadDone
                                        entry.isFailed -> Icons.Rounded.ErrorOutline
                                        else -> Icons.Rounded.Downloading
                                    },
                                    contentDescription = null,
                                    tint = if (entry.isFailed) {
                                        MaterialTheme.colorScheme.error
                                    } else {
                                        MaterialTheme.colorScheme.primary
                                    }
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        entry.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        if (sizeText.isNotBlank()) "$statusLabel • $sizeText" else statusLabel,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (entry.isFinished && entry.localUri.isNotBlank()) {
                                    IconButton(onClick = { onPlayLocal(entry.localUri, entry.title) }) {
                                        Icon(
                                            Icons.Rounded.PlayArrow,
                                            contentDescription = "Смотреть",
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                                IconButton(onClick = {
                                    MediaDownloadHelper.removeDownload(context, entry.id)
                                    refresh()
                                }) {
                                    Icon(Icons.Rounded.Delete, contentDescription = strings.delete)
                                }
                            }
                            if (entry.isActive) {
                                val frac = entry.progressFraction
                                if (frac != null) {
                                    LinearProgressIndicator(
                                        progress = { frac },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                } else {
                                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                }
                                Spacer(Modifier.height(2.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}
