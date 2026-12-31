package com.lampa.nativeapp.ui.screens

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.util.Base64
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.lampa.nativeapp.AppContainer
import com.lampa.nativeapp.data.model.AppSettings
import com.lampa.nativeapp.data.model.MediaType
import com.lampa.nativeapp.data.model.ResumeMode
import com.lampa.nativeapp.ui.components.LoadingCenter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(
    streamUrl: String,
    title: String,
    cardId: Int,
    mediaType: MediaType,
    season: Int,
    episode: Int,
    container: AppContainer,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current

    val loadedSettings by produceState<AppSettings?>(initialValue = null, streamUrl) {
        value = container.settingsRepository.currentSettings()
    }

    // Keep screen awake & enable immersive fullscreen while in player
    DisposableEffect(view) {
        view.keepScreenOn = true
        val window = (view.context as? Activity)?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller?.hide(WindowInsetsCompat.Type.systemBars())
        onDispose {
            view.keepScreenOn = false
            controller?.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    val settings = loadedSettings
    if (settings == null) {
        Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
            LoadingCenter("Подготовка плеера...")
        }
        return
    }

    var showControls by remember { mutableStateOf(true) }
    var isPlaying by remember { mutableStateOf(true) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var resizeMode by remember { mutableIntStateOf(AspectRatioFrameLayout.RESIZE_MODE_FIT) }
    var playbackSpeed by remember { mutableFloatStateOf(1.0f) }
    var playerError by remember { mutableStateOf<String?>(null) }

    var showSpeedMenu by remember { mutableStateOf(false) }
    var showAudioDialog by remember { mutableStateOf(false) }
    var showSubtitleDialog by remember { mutableStateOf(false) }
    var resumePromptPosMs by remember { mutableStateOf<Long?>(null) }
    var externalPlayerError by remember { mutableStateOf(false) }

    val exoPlayer = remember(streamUrl, settings.torrserverAuthEnabled, settings.torrserverLogin, settings.torrserverPassword) {
        val headers = buildMap {
            if (settings.torrserverAuthEnabled && settings.torrserverLogin.isNotBlank()) {
                val raw = "${settings.torrserverLogin}:${settings.torrserverPassword}"
                val enc = Base64.encodeToString(raw.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
                put("Authorization", "Basic $enc")
            }
        }
        val httpFactory = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setDefaultRequestProperties(headers)
        val audioAttrs = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()
        ExoPlayer.Builder(context)
            .setMediaSourceFactory(DefaultMediaSourceFactory(httpFactory))
            .setAudioAttributes(audioAttrs, true)
            .build().apply {
                setMediaItem(MediaItem.fromUri(streamUrl))
                prepare()
                playWhenReady = true
            }
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                playerError = error.localizedMessage ?: "Ошибка воспроизведения (${error.errorCodeName})"
            }

            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            val finalPos = exoPlayer.currentPosition.coerceAtLeast(0L)
            val finalDur = exoPlayer.duration.coerceAtLeast(0L)
            if (cardId > 0 && finalDur > 0L) {
                CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                    container.repository.saveTimeline(cardId, mediaType, season, episode, finalPos, finalDur)
                }
            }
            exoPlayer.release()
        }
    }

    LaunchedEffect(cardId, season, episode, settings.resumeMode) {
        if (cardId > 0) {
            val key = container.repository.timelineKey(cardId, mediaType, season, episode)
            val saved = container.repository.getTimeline(key)
            if (saved != null && saved.positionMs > 10_000L && saved.percent < 95) {
                when (settings.resumeMode) {
                    ResumeMode.CONTINUE -> exoPlayer.seekTo(saved.positionMs)
                    ResumeMode.ASK -> resumePromptPosMs = saved.positionMs
                    ResumeMode.AGAIN -> Unit
                }
            }
        }
    }

    LaunchedEffect(exoPlayer) {
        var tick = 0
        while (true) {
            isPlaying = exoPlayer.isPlaying
            positionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
            durationMs = exoPlayer.duration.coerceAtLeast(0L)
            tick++
            if (tick % 5 == 0 && cardId > 0 && durationMs > 0L) {
                container.repository.saveTimeline(cardId, mediaType, season, episode, positionMs, durationMs)
            }
            delay(1000L)
        }
    }

    fun openExternalPlayer() {
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(Uri.parse(streamUrl), "video/*")
            if (settings.externalPlayerPackage.isNotBlank()) {
                setPackage(settings.externalPlayerPackage)
            }
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
            .onFailure { externalPlayerError = true }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { showControls = !showControls }
    ) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    player = exoPlayer
                    useController = false
                    layoutParams = FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                }
            },
            update = { pv -> pv.resizeMode = resizeMode },
            modifier = Modifier.fillMaxSize()
        )

        AnimatedVisibility(
            visible = showControls || playerError != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.48f))
                    .systemBarsPadding()
                    .displayCutoutPadding()
                    .padding(16.dp)
            ) {
                // Top Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Назад", tint = Color.White)
                        }
                        Text(
                            title,
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row {
                        IconButton(onClick = { showAudioDialog = true }) {
                            Icon(Icons.Rounded.Audiotrack, contentDescription = "Аудиодорожки", tint = Color.White)
                        }
                        IconButton(onClick = { showSubtitleDialog = true }) {
                            Icon(Icons.Rounded.Subtitles, contentDescription = "Субтитры", tint = Color.White)
                        }
                        Box {
                            IconButton(onClick = { showSpeedMenu = true }) {
                                Icon(Icons.Rounded.Speed, contentDescription = "Скорость", tint = Color.White)
                            }
                            DropdownMenu(expanded = showSpeedMenu, onDismissRequest = { showSpeedMenu = false }) {
                                listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f).forEach { spd ->
                                    DropdownMenuItem(
                                        text = { Text("${spd}x") },
                                        onClick = {
                                            playbackSpeed = spd
                                            exoPlayer.setPlaybackSpeed(spd)
                                            showSpeedMenu = false
                                        }
                                    )
                                }
                            }
                        }
                        IconButton(onClick = {
                            resizeMode = when (resizeMode) {
                                AspectRatioFrameLayout.RESIZE_MODE_FIT -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                                AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                                else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                            }
                        }) {
                            Icon(Icons.Rounded.AspectRatio, contentDescription = "Масштаб", tint = Color.White)
                        }
                        IconButton(onClick = { openExternalPlayer() }) {
                            Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = "Внешний плеер", tint = Color.White)
                        }
                    }
                }

                // Error overlay or Center Play/Pause
                val err = playerError
                if (err != null) {
                    Column(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(err, color = Color.White, style = MaterialTheme.typography.bodyMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(onClick = {
                                playerError = null
                                exoPlayer.prepare()
                                exoPlayer.play()
                            }) { Text("Повторить") }
                            OutlinedButton(onClick = { openExternalPlayer() }) {
                                Text("Открыть во внешнем")
                            }
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalArrangement = Arrangement.spacedBy(28.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val stepMs = settings.rewindSeconds * 1000L
                        IconButton(onClick = { exoPlayer.seekTo((exoPlayer.currentPosition - stepMs).coerceAtLeast(0L)) }) {
                            Icon(Icons.Rounded.Replay10, contentDescription = "Назад", tint = Color.White, modifier = Modifier.size(38.dp))
                        }
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(64.dp)
                        ) {
                            IconButton(
                                onClick = { if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play() },
                                modifier = Modifier.fillMaxSize()
                            ) {
                                Icon(
                                    if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = "Play/Pause",
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(36.dp)
                                )
                            }
                        }
                        IconButton(onClick = { exoPlayer.seekTo(exoPlayer.currentPosition + stepMs) }) {
                            Icon(Icons.Rounded.Forward10, contentDescription = "Вперёд", tint = Color.White, modifier = Modifier.size(38.dp))
                        }
                    }
                }

                // Bottom Scrubber
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                ) {
                    val max = durationMs.coerceAtLeast(1L).toFloat()
                    Slider(
                        value = positionMs.toFloat().coerceIn(0f, max),
                        onValueChange = { exoPlayer.seekTo(it.toLong()) },
                        valueRange = 0f..max
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(formatTime(positionMs), color = Color.White, style = MaterialTheme.typography.bodySmall)
                        Text("${playbackSpeed}x", color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.bodySmall)
                        Text(formatTime(durationMs), color = Color.White, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }

    resumePromptPosMs?.let { savedPos ->
        AlertDialog(
            onDismissRequest = { resumePromptPosMs = null },
            title = { Text("Продолжить просмотр?") },
            text = { Text("Остановились на ${formatTime(savedPos)}") },
            confirmButton = {
                TextButton(onClick = {
                    exoPlayer.seekTo(savedPos)
                    resumePromptPosMs = null
                }) { Text("Продолжить") }
            },
            dismissButton = {
                TextButton(onClick = { resumePromptPosMs = null }) { Text("С начала") }
            }
        )
    }

    if (externalPlayerError) {
        AlertDialog(
            onDismissRequest = { externalPlayerError = false },
            title = { Text("Внешний плеер не найден") },
            text = { Text("Установите VLC, MX Player или Nova Video Player, либо очистите пакет плеера в настройках.") },
            confirmButton = { TextButton(onClick = { externalPlayerError = false }) { Text("ОК") } }
        )
    }

    if (showAudioDialog) {
        TrackPickerDialog(
            title = "Аудиодорожки",
            exoPlayer = exoPlayer,
            trackType = C.TRACK_TYPE_AUDIO,
            onDismiss = { showAudioDialog = false }
        )
    }

    if (showSubtitleDialog) {
        TrackPickerDialog(
            title = "Субтитры",
            exoPlayer = exoPlayer,
            trackType = C.TRACK_TYPE_TEXT,
            onDismiss = { showSubtitleDialog = false }
        )
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun TrackPickerDialog(
    title: String,
    exoPlayer: ExoPlayer,
    trackType: Int,
    onDismiss: () -> Unit
) {
    val groups = exoPlayer.currentTracks.groups.filter { it.type == trackType }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                if (groups.isEmpty()) {
                    Text("Дорожки не найдены")
                } else {
                    groups.forEachIndexed { idx, group ->
                        val format = group.getTrackFormat(0)
                        val label = listOfNotNull(
                            format.label,
                            format.language?.uppercase()
                        ).joinToString(" • ").ifBlank { "Дорожка ${idx + 1}" }
                        TextButton(onClick = {
                            exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                                .buildUpon()
                                .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, 0))
                                .build()
                            onDismiss()
                        }) {
                            Text(label)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Закрыть") }
        }
    )
}

private fun formatTime(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val h = totalSec / 3600
    val m = (totalSec % 3600) / 60
    val s = totalSec % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
}
