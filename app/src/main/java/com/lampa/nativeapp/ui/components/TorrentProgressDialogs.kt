package com.lampa.nativeapp.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lampa.nativeapp.data.remote.TorrServerClient.TorrServerLiveStats
import com.lampa.nativeapp.data.remote.TorrentTitleParser
import com.lampa.nativeapp.ui.i18n.LocalStrings

@Composable
fun TorrentMetadataDialog(
    torrentTitle: String,
    stats: TorrServerLiveStats?,
    elapsedSeconds: Int,
    onCancel: () -> Unit
) {
    val strings = LocalStrings.current
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text("TorrServer") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (torrentTitle.isNotBlank()) {
                    Text(
                        text = torrentTitle,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp))
                )
                val statusLabel = stats?.statString?.takeIf { it.isNotBlank() }
                    ?.let { localizeTorrStatString(it) }
                    ?: strings.torrentFetchingFiles
                Text(
                    text = if (elapsedSeconds > 0) "$statusLabel (${elapsedSeconds}с)" else statusLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (stats != null) {
                    TorrentStatsTelemetryRow(stats = stats)
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onCancel) {
                Text(strings.cancel)
            }
        }
    )
}

@Composable
fun TorrentPreloadDialog(
    fileTitle: String,
    stats: TorrServerLiveStats?,
    elapsedSeconds: Int,
    onLaunchNow: () -> Unit,
    onCancel: () -> Unit
) {
    val strings = LocalStrings.current
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(strings.torrentPreloadTitle) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = fileTitle,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                val hasKnownTarget = stats != null && stats.preloadSize > 0L
                if (hasKnownTarget && stats != null) {
                    LinearProgressIndicator(
                        progress = { stats.preloadFraction },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp))
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${stats.preloadPercent}%",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "${TorrentTitleParser.formatBytes(stats.preloadedBytes)} / ${TorrentTitleParser.formatBytes(stats.preloadSize)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp))
                    )
                    val waitText = stats?.statString?.takeIf { it.isNotBlank() }
                        ?.let { localizeTorrStatString(it) }
                        ?: strings.torrentBufferingBuffer
                    Text(
                        text = if (elapsedSeconds > 0) "$waitText (${elapsedSeconds}с)" else waitText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (stats != null) {
                    TorrentStatsTelemetryRow(stats = stats)
                }
            }
        },
        confirmButton = {
            Button(onClick = onLaunchNow) {
                Text(strings.torrentLaunchNow)
            }
        },
        dismissButton = {
            TextButton(onClick = onCancel) {
                Text(strings.cancel)
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TorrentStatsTelemetryRow(stats: TorrServerLiveStats) {
    val strings = LocalStrings.current
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        TelemetryChip("↓ ${TorrentTitleParser.formatBytes(stats.downloadSpeedBytesPerSec)}/с")
        TelemetryChip("${strings.torrentPeersLabel}: ${stats.activePeers}/${stats.totalPeers}")
        if (stats.connectedSeeders > 0 || stats.totalPeers > 0) {
            TelemetryChip("${strings.torrentSeedersLabel}: ${stats.connectedSeeders}")
        }
        val stateText = localizeTorrStatString(stats.statString)
        if (stateText.isNotBlank()) {
            TelemetryChip(stateText)
        }
    }
}

@Composable
private fun TelemetryChip(text: String) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

fun localizeTorrStatString(raw: String): String {
    val normalized = raw.trim().lowercase()
    return when {
        normalized.isBlank() -> ""
        "getting info" in normalized -> "Поиск метаданных"
        "preload" in normalized -> "Буферизация"
        "working" in normalized -> "Раздача / поток"
        "added" in normalized -> "Добавлен"
        "closed" in normalized -> "Остановлен"
        "in db" in normalized -> "В базе TorrServer"
        else -> raw.trim()
    }
}
