package com.lampa.nativeapp.ui.components

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lampa.nativeapp.AppContainer
import com.lampa.nativeapp.data.model.AppSettings
import com.lampa.nativeapp.data.model.MediaType
import com.lampa.nativeapp.data.remote.DlnaDevice
import com.lampa.nativeapp.data.remote.LanCastClient
import com.lampa.nativeapp.data.remote.LanDesktopTarget
import com.lampa.nativeapp.data.remote.LanRemoteStatus
import com.lampa.nativeapp.ui.i18n.LocalStrings
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

@Composable
fun CastHubDialog(
    container: AppContainer,
    streamUrl: String,
    title: String,
    cardId: Int,
    mediaType: MediaType,
    season: Int,
    episode: Int,
    torrHash: String,
    onSentToExternal: () -> Unit,
    onOpenSystemCast: () -> Unit,
    onOpenPcRemote: (ip: String, port: Int, name: String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val strings = LocalStrings.current
    val scope = rememberCoroutineScope()
    val settings by container.settingsRepository.settingsFlow.collectAsState(initial = AppSettings())

    var scanningPc by remember { mutableStateOf(true) }
    var pcTargets by remember { mutableStateOf<List<LanDesktopTarget>>(emptyList()) }
    var scanningDlna by remember { mutableStateOf(true) }
    var dlnaDevices by remember { mutableStateOf<List<DlnaDevice>>(emptyList()) }
    var activeDlnaDevice by remember { mutableStateOf<DlnaDevice?>(null) }
    var manualIp by remember(settings.lastLanDesktopIp) {
        mutableStateOf(
            if (settings.lastLanDesktopIp.isNotBlank()) {
                if (settings.lastLanDesktopPort == 8195) settings.lastLanDesktopIp
                else "${settings.lastLanDesktopIp}:${settings.lastLanDesktopPort}"
            } else ""
        )
    }
    var sending by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        launch {
            scanningPc = true
            pcTargets = LanCastClient.discoverDesktops()
            scanningPc = false
        }
        launch {
            scanningDlna = true
            dlnaDevices = container.dlnaCast.discoverDevices()
            scanningDlna = false
        }
    }

    fun sendToPc(ip: String, port: Int, name: String) {
        if (sending) return
        sending = true
        scope.launch {
            val ok = LanCastClient.sendToDesktop(
                ip, port, streamUrl, title, cardId, mediaType, season, episode, torrHash
            )
            sending = false
            if (ok) {
                container.settingsRepository.updateSettings {
                    it.copy(
                        lastLanDesktopIp = ip,
                        lastLanDesktopPort = port,
                        lastLanDesktopName = name
                    )
                }
                Toast.makeText(context, "${strings.sentToPc}: $name", Toast.LENGTH_SHORT).show()
                onSentToExternal()
                onOpenPcRemote(ip, port, name)
            } else {
                Toast.makeText(context, "${strings.pcConnectionError} ($ip:$port)", Toast.LENGTH_SHORT).show()
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.castHubTitle) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    "Prism Desktop (Wi-Fi)",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                if (scanningPc) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Text(strings.searchingPcWifi, style = MaterialTheme.typography.bodySmall)
                    }
                } else if (pcTargets.isNotEmpty()) {
                    pcTargets.forEach { t ->
                        Button(
                            onClick = { sendToPc(t.ip, t.port, t.name) },
                            enabled = !sending,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.Computer, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("${t.name} (${t.ip})")
                        }
                    }
                } else {
                    Text(
                        strings.pcNotFoundHint,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedTextField(
                        value = manualIp,
                        onValueChange = { manualIp = it },
                        label = { Text("IP:порт ПК") },
                        placeholder = { Text("192.168.1.15") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        enabled = manualIp.isNotBlank() && !sending,
                        onClick = {
                            val parts = manualIp.trim().split(":")
                            val ip = parts[0]
                            val port = parts.getOrNull(1)?.toIntOrNull() ?: 8195
                            sendToPc(ip, port, ip)
                        }
                    ) { Text(strings.sendAction) }
                }

                HorizontalDivider()

                Text(
                    "Smart TV (DLNA / UPnP)",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                if (scanningDlna) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Text(strings.searchingTvDlna, style = MaterialTheme.typography.bodySmall)
                    }
                } else if (dlnaDevices.isEmpty()) {
                    Text(
                        strings.noDlnaDevicesFound,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    dlnaDevices.forEach { dev ->
                        OutlinedButton(
                            onClick = {
                                if (sending) return@OutlinedButton
                                sending = true
                                scope.launch {
                                    val ok = container.dlnaCast.castAndPlay(dev, streamUrl, title)
                                    sending = false
                                    if (ok) {
                                        activeDlnaDevice = dev
                                        onSentToExternal()
                                        Toast.makeText(context, "${strings.sentToTv}: ${dev.friendlyName}", Toast.LENGTH_SHORT).show()
                                    } else {
                                        Toast.makeText(context, strings.tvCastError, Toast.LENGTH_SHORT).show()
                                    }
                                }
                            },
                            enabled = !sending,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.Tv, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(dev.friendlyName, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }

                activeDlnaDevice?.let { dev ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                dev.friendlyName,
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row {
                                IconButton(onClick = { scope.launch { container.dlnaCast.pause(dev) } }) {
                                    Icon(Icons.Rounded.Pause, contentDescription = "Pause TV")
                                }
                                IconButton(onClick = { scope.launch { container.dlnaCast.stop(dev) } }) {
                                    Icon(Icons.Rounded.Stop, contentDescription = "Stop TV")
                                }
                            }
                        }
                    }
                }

                HorizontalDivider()

                OutlinedButton(
                    onClick = {
                        onDismiss()
                        onOpenSystemCast()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.Cast, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(strings.systemCastChooser)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(strings.close) }
        }
    )
}

@Composable
fun PcRemoteControlDialog(
    container: AppContainer,
    initialIp: String = "",
    initialPort: Int = 8195,
    initialName: String = "",
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val strings = LocalStrings.current
    val scope = rememberCoroutineScope()
    val settings by container.settingsRepository.settingsFlow.collectAsState(initial = AppSettings())

    var targetIp by remember(initialIp, settings.lastLanDesktopIp) {
        mutableStateOf(initialIp.ifBlank { settings.lastLanDesktopIp })
    }
    var targetPort by remember(initialPort, settings.lastLanDesktopPort) {
        mutableStateOf(if (initialIp.isNotBlank()) initialPort else settings.lastLanDesktopPort)
    }
    var targetName by remember(initialName, settings.lastLanDesktopName) {
        mutableStateOf(initialName.ifBlank { settings.lastLanDesktopName.ifBlank { "Prism Desktop" } })
    }

    var discovered by remember { mutableStateOf<List<LanDesktopTarget>>(emptyList()) }
    var scanning by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<LanRemoteStatus?>(null) }
    var syncing by remember { mutableStateOf(false) }
    var volumeDraft by remember { mutableFloatStateOf(100f) }

    fun scanForPc() {
        scope.launch {
            scanning = true
            discovered = LanCastClient.discoverDesktops()
            if (targetIp.isBlank() && discovered.isNotEmpty()) {
                val first = discovered.first()
                targetIp = first.ip
                targetPort = first.port
                targetName = first.name
                container.settingsRepository.updateSettings {
                    it.copy(lastLanDesktopIp = first.ip, lastLanDesktopPort = first.port, lastLanDesktopName = first.name)
                }
            }
            scanning = false
        }
    }

    LaunchedEffect(Unit) { scanForPc() }

    LaunchedEffect(targetIp, targetPort) {
        if (targetIp.isBlank()) return@LaunchedEffect
        while (isActive) {
            val st = LanCastClient.fetchRemoteStatus(targetIp, targetPort)
            status = st
            if (st != null) volumeDraft = st.volume.toFloat()
            delay(1500L)
        }
    }

    fun sendCmd(action: String, value: Long = 0L) {
        if (targetIp.isBlank()) return
        scope.launch {
            LanCastClient.sendRemoteCommand(targetIp, targetPort, action, value)
            delay(180L)
            status = LanCastClient.fetchRemoteStatus(targetIp, targetPort)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Rounded.Computer, contentDescription = null)
                Column(modifier = Modifier.weight(1f)) {
                    Text(strings.pcRemoteTitle, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (targetIp.isNotBlank()) {
                        Text(
                            "$targetName ($targetIp:$targetPort)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                IconButton(onClick = { scanForPc() }) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Scan")
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (scanning) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
                if (discovered.size > 1) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        discovered.forEach { d ->
                            FilterChip(
                                selected = d.ip == targetIp,
                                onClick = {
                                    targetIp = d.ip
                                    targetPort = d.port
                                    targetName = d.name
                                },
                                label = { Text(d.name) }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = targetIp,
                    onValueChange = { targetIp = it.trim() },
                    label = { Text("IP Prism Desktop") },
                    placeholder = { Text("192.168.1.15") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                val st = status
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = when {
                                st == null -> strings.pcRemoteOffline
                                st.active && st.title.isNotBlank() -> st.title
                                else -> strings.pcRemoteIdle
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )

                        if (st != null && st.active && st.durationMs > 0L) {
                            val dur = st.durationMs.coerceAtLeast(1L).toFloat()
                            Slider(
                                value = st.positionMs.toFloat().coerceIn(0f, dur),
                                onValueChange = { sendCmd("seek_abs", it.toLong()) },
                                valueRange = 0f..dur
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(onClick = { sendCmd("prev") }) {
                                Icon(Icons.Rounded.SkipPrevious, contentDescription = "Prev")
                            }
                            IconButton(onClick = { sendCmd("seek", -15_000L) }) {
                                Icon(Icons.Rounded.FastRewind, contentDescription = "-15s")
                            }
                            Surface(
                                onClick = { sendCmd("toggle") },
                                shape = RoundedCornerShape(50),
                                color = MaterialTheme.colorScheme.primary
                            ) {
                                Icon(
                                    if (st?.playing == true) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = "Play/Pause",
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier
                                        .padding(12.dp)
                                        .size(26.dp)
                                )
                            }
                            IconButton(onClick = { sendCmd("seek", 15_000L) }) {
                                Icon(Icons.Rounded.FastForward, contentDescription = "+15s")
                            }
                            IconButton(onClick = { sendCmd("next") }) {
                                Icon(Icons.Rounded.SkipNext, contentDescription = "Next")
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("Vol: ${volumeDraft.toInt()}%", style = MaterialTheme.typography.labelMedium)
                            Slider(
                                value = volumeDraft,
                                onValueChange = { volumeDraft = it },
                                onValueChangeFinished = { sendCmd("volume", volumeDraft.toLong()) },
                                valueRange = 0f..100f,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = { sendCmd("fullscreen") }) {
                                Icon(Icons.Rounded.Fullscreen, contentDescription = "Fullscreen")
                            }
                            IconButton(onClick = { sendCmd("stop") }) {
                                Icon(Icons.Rounded.Stop, contentDescription = "Stop")
                            }
                        }
                    }
                }

                HorizontalDivider()

                Text(
                    strings.wifiSyncTitle,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        enabled = !syncing && targetIp.isNotBlank(),
                        onClick = {
                            syncing = true
                            scope.launch {
                                val jsonBackup = container.repository.exportBackupJson(includeSettings = false)
                                val res = LanCastClient.pushBackupToDesktop(targetIp, targetPort, jsonBackup)
                                syncing = false
                                val msg = if (res.ok) {
                                    "${strings.wifiSyncDone} (${res.importedBookmarks}/${res.importedTimelines})"
                                } else {
                                    res.error.ifBlank { strings.pcConnectionError }
                                }
                                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(strings.wifiSyncToPc, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    OutlinedButton(
                        enabled = !syncing && targetIp.isNotBlank(),
                        onClick = {
                            syncing = true
                            scope.launch {
                                LanCastClient.pullBackupFromDesktop(targetIp, targetPort)
                                    .onSuccess { raw ->
                                        container.repository.importBackupJson(raw, importSettings = false)
                                            .onSuccess { (b, t, _) ->
                                                Toast.makeText(context, "${strings.wifiSyncDone} ($b/$t)", Toast.LENGTH_SHORT).show()
                                            }
                                            .onFailure {
                                                Toast.makeText(context, it.localizedMessage ?: "Import error", Toast.LENGTH_SHORT).show()
                                            }
                                    }
                                    .onFailure {
                                        Toast.makeText(context, it.localizedMessage ?: strings.pcConnectionError, Toast.LENGTH_SHORT).show()
                                    }
                                syncing = false
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(strings.wifiSyncFromPc, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(strings.close) }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SleepTimerDialog(
    remainingSec: Int?,
    atEpisodeEnd: Boolean,
    onSetMinutes: (Int?) -> Unit,
    onSetEndOfEpisode: () -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalStrings.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.sleepTimerTitle) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = remainingSec == null && !atEpisodeEnd,
                        onClick = {
                            onSetMinutes(null)
                            onDismiss()
                        },
                        label = { Text(strings.audioBoostOff) }
                    )
                    listOf(15, 30, 45, 60).forEach { min ->
                        FilterChip(
                            selected = remainingSec != null && ((remainingSec + 59) / 60) == min && !atEpisodeEnd,
                            onClick = {
                                onSetMinutes(min)
                                onDismiss()
                            },
                            label = { Text("$min ${strings.minutesShort}") }
                        )
                    }
                    FilterChip(
                        selected = atEpisodeEnd,
                        onClick = {
                            onSetEndOfEpisode()
                            onDismiss()
                        },
                        label = { Text(strings.sleepEndOfEpisode) }
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(strings.close) }
        }
    )
}
