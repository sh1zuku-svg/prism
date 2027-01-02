package com.lampa.nativeapp.tv.ui.screens

import android.app.Activity
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.tv.material3.Button
import androidx.tv.material3.FilterChip
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.OutlinedButton
import androidx.tv.material3.Surface
import androidx.tv.material3.SurfaceDefaults
import androidx.tv.material3.Text
import com.lampa.nativeapp.AppContainer
import com.lampa.nativeapp.PlaybackEpisodeItem
import com.lampa.nativeapp.data.model.AppSettings
import com.lampa.nativeapp.data.model.MediaType
import com.lampa.nativeapp.data.model.ResumeMode
import com.lampa.nativeapp.player.CleanGainAudioProcessor
import com.lampa.nativeapp.player.PrismExoPlayerFactory
import com.lampa.nativeapp.player.PrismPlaybackTracker
import com.lampa.nativeapp.player.PrismPlayerHelpers
import com.lampa.nativeapp.player.PrismTrackOption
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

@OptIn(UnstableApi::class, ExperimentalLayoutApi::class)
@Composable
fun TvPlayerScreen(
    container: AppContainer,
    streamUrl: String,
    title: String,
    cardId: Int,
    mediaType: MediaType,
    season: Int,
    episode: Int,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val scope = rememberCoroutineScope()
    val settings by container.settingsRepository.settingsFlow.collectAsState(initial = AppSettings())

    val cleanGain = remember { CleanGainAudioProcessor() }
    val tracker = remember(cardId, mediaType, title) {
        PrismPlaybackTracker(container, cardId, mediaType, title)
    }

    val initialQueue = remember(streamUrl) { container.activePlaybackQueue }
    val playlist = remember(streamUrl, title, season, episode, initialQueue) {
        val qItems = initialQueue?.items.orEmpty()
        if (qItems.isNotEmpty()) qItems else listOf(PlaybackEpisodeItem(title, streamUrl, season, episode))
    }
    var currentIndex by remember(streamUrl, initialQueue) {
        mutableIntStateOf((initialQueue?.currentIndex ?: 0).coerceIn(0, (playlist.size - 1).coerceAtLeast(0)))
    }
    val currentItem = playlist.getOrElse(currentIndex) { PlaybackEpisodeItem(title, streamUrl, season, episode) }
    val torrHash = remember(initialQueue) { initialQueue?.torrHash.orEmpty() }

    val player = remember {
        PrismExoPlayerFactory.create(context, settings, cleanGain, handleAudioFocus = true)
    }

    var isPlaying by remember { mutableStateOf(false) }
    var isBuffering by remember { mutableStateOf(true) }
    var playerError by remember { mutableStateOf<String?>(null) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var currentTracks by remember { mutableStateOf(Tracks.EMPTY) }
    var audioWarning by remember { mutableStateOf<String?>(null) }

    var showOsd by remember { mutableStateOf(true) }
    var lastInteractionMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    var playbackSpeed by remember { mutableFloatStateOf(1.0f) }
    var resizeModeIndex by remember { mutableIntStateOf(0) }
    val resizeModes = remember {
        listOf(
            AspectRatioFrameLayout.RESIZE_MODE_FIT to "По размеру",
            AspectRatioFrameLayout.RESIZE_MODE_ZOOM to "Заполнить",
            AspectRatioFrameLayout.RESIZE_MODE_FILL to "Растянуть"
        )
    }
    var boostDb by remember { mutableFloatStateOf(0f) }
    var nightMode by remember(settings.nightModeAudio) { mutableStateOf(settings.nightModeAudio) }
    var sleepTimerRemainingSec by remember { mutableIntStateOf(0) }

    var showAudioDialog by remember { mutableStateOf(false) }
    var showSubtitleDialog by remember { mutableStateOf(false) }
    var showEpisodesDialog by remember { mutableStateOf(false) }
    var showSleepDialog by remember { mutableStateOf(false) }
    var resumePromptPos by remember { mutableStateOf<Long?>(null) }

    val aniSkipIntervals by tracker.aniSkipIntervals.collectAsState()
    val liveStats by tracker.liveStats.collectAsState()

    val rootFocusRequester = remember { FocusRequester() }
    val playPauseFocusRequester = remember { FocusRequester() }

    fun touchOsd(visible: Boolean = true) {
        showOsd = visible
        if (visible) lastInteractionMs = System.currentTimeMillis()
    }

    DisposableEffect(activity) {
        container.isInPlayerScreen = true
        activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose {
            container.isInPlayerScreen = false
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            tracker.saveAndScrobbleOnDisposeAsync(
                item = currentItem,
                positionMs = player.currentPosition,
                durationMs = player.duration,
                settings = settings
            )
            player.release()
        }
    }

    LaunchedEffect(boostDb, nightMode) {
        cleanGain.boostDb = boostDb
        cleanGain.nightModeEnabled = nightMode
    }

    LaunchedEffect(currentItem.streamUrl) {
        playerError = null
        isBuffering = true
        resumePromptPos = null

        val key = container.repository.timelineKey(cardId, mediaType, currentItem.season, currentItem.episode)
        val saved = if (cardId > 0) container.repository.getTimeline(key) else null
        val savedPos = saved?.positionMs?.takeIf { it > 10_000L && (saved.percent < 92) }

        val mediaItem = PrismPlayerHelpers.buildMediaItem(currentItem.streamUrl, currentItem.title)
        player.setMediaItem(mediaItem)
        player.prepare()
        if (savedPos != null) {
            when (settings.resumeMode) {
                ResumeMode.CONTINUE -> player.seekTo(savedPos)
                ResumeMode.ASK -> resumePromptPos = savedPos
                ResumeMode.AGAIN -> Unit
            }
        }
        player.playWhenReady = true

        launch {
            tracker.notifyEpisodeLoaded(currentItem, torrHash, settings)
        }
        launch {
            tracker.loadAniSkipForEpisode(currentItem.episode, settings.aniSkipEnabled)
        }
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering = playbackState == Player.STATE_BUFFERING
                if (playbackState == Player.STATE_ENDED &&
                    settings.autoPlayNextEpisode &&
                    currentIndex + 1 < playlist.size
                ) {
                    tracker.saveOnEpisodeSwitchAsync(currentItem, player.duration, player.duration)
                    currentIndex += 1
                }
            }

            override fun onTracksChanged(tracks: Tracks) {
                currentTracks = tracks
                audioWarning = PrismPlayerHelpers.unsupportedAudioWarning(tracks)
            }

            override fun onPlayerError(error: PlaybackException) {
                playerError = error.localizedMessage ?: "Ошибка воспроизведения"
                isBuffering = false
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }

    LaunchedEffect(player, currentItem.streamUrl) {
        var tick = 0
        while (isActive) {
            tick++
            val pos = player.currentPosition.coerceAtLeast(0L)
            val dur = player.duration.coerceAtLeast(0L)
            positionMs = pos
            durationMs = dur

            if (sleepTimerRemainingSec > 0) {
                sleepTimerRemainingSec -= 1
                if (sleepTimerRemainingSec <= 0) {
                    player.pause()
                    touchOsd(true)
                }
            }

            val activeSkip = tracker.activeIntervalAt(pos)
            if (activeSkip != null && settings.autoSkipIntro && tracker.markAutoSkippedIfEligible(activeSkip)) {
                player.seekTo(activeSkip.endMs)
            }

            tracker.onPlaybackTick(
                tick = tick,
                currentItem = currentItem,
                nextItem = playlist.getOrNull(currentIndex + 1),
                positionMs = pos,
                durationMs = dur,
                torrHash = torrHash,
                isBuffering = isBuffering,
                settings = settings
            )

            if (showOsd && isPlaying &&
                !showAudioDialog && !showSubtitleDialog && !showEpisodesDialog && !showSleepDialog &&
                System.currentTimeMillis() - lastInteractionMs > 5500L
            ) {
                showOsd = false
            }
            delay(1000L)
        }
    }

    LaunchedEffect(showOsd) {
        if (showOsd) {
            runCatching { playPauseFocusRequester.requestFocus() }
        } else {
            runCatching { rootFocusRequester.requestFocus() }
        }
    }

    BackHandler {
        if (showOsd) {
            showOsd = false
        } else {
            onBack()
        }
    }

    val rewindStepMs = settings.rewindSeconds.coerceIn(5, 60) * 1000L

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(rootFocusRequester)
            .focusable()
            .onPreviewKeyEvent { keyEvent ->
                if (keyEvent.nativeKeyEvent.action != KeyEvent.ACTION_DOWN) return@onPreviewKeyEvent false
                when (keyEvent.nativeKeyEvent.keyCode) {
                    KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> {
                        if (player.isPlaying) player.pause() else player.play()
                        touchOsd(true)
                        true
                    }
                    KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> {
                        if (!showOsd) {
                            if (player.isPlaying) player.pause() else player.play()
                            touchOsd(true)
                            true
                        } else {
                            touchOsd(true)
                            false
                        }
                    }
                    KeyEvent.KEYCODE_DPAD_LEFT -> {
                        if (!showOsd) {
                            player.seekTo((player.currentPosition - rewindStepMs).coerceAtLeast(0L))
                            touchOsd(true)
                            true
                        } else {
                            touchOsd(true)
                            false
                        }
                    }
                    KeyEvent.KEYCODE_DPAD_RIGHT -> {
                        if (!showOsd) {
                            val maxDur = player.duration.takeIf { it > 0L } ?: Long.MAX_VALUE
                            player.seekTo((player.currentPosition + rewindStepMs).coerceAtMost(maxDur))
                            touchOsd(true)
                            true
                        } else {
                            touchOsd(true)
                            false
                        }
                    }
                    KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_MENU -> {
                        touchOsd(true)
                        false
                    }
                    else -> {
                        if (showOsd) lastInteractionMs = System.currentTimeMillis()
                        false
                    }
                }
            }
    ) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    this.player = player
                    useController = false
                    keepScreenOn = true
                }
            },
            update = { view ->
                view.resizeMode = resizeModes[resizeModeIndex].first
            },
            modifier = Modifier.fillMaxSize()
        )

        if (isBuffering) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    liveStats?.takeIf { it.statString.isNotBlank() || it.downloadSpeedBytesPerSec > 0L }?.let { stats ->
                        val mbps = stats.downloadSpeedBytesPerSec / (1024f * 1024f)
                        Text(
                            text = String.format("%.1f МБ/с • Пиры: %d/%d", mbps, stats.activePeers, stats.totalPeers),
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White
                        )
                    }
                }
            }
        }

        val activeSkip = remember(positionMs, aniSkipIntervals) { tracker.activeIntervalAt(positionMs) }
        if (activeSkip != null && !showOsd) {
            Button(
                onClick = { player.seekTo(activeSkip.endMs) },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 36.dp, bottom = 36.dp)
            ) {
                Text("Пропустить (${activeSkip.skipType.uppercase()})")
            }
        }

        playerError?.let { err ->
            Surface(
                shape = RoundedCornerShape(16.dp),
                colors = SurfaceDefaults.colors(containerColor = Color(0xDD1B1115)),
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(32.dp)
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodyLarge,
                        color = Color(0xFFFFB4AB)
                    )
                    Button(onClick = onBack) {
                        Text("Назад")
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = showOsd,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                // Top gradient + title bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .background(
                            Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.82f), Color.Transparent))
                        )
                        .padding(horizontal = 36.dp, vertical = 24.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        OutlinedButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null)
                        }
                        Column {
                            Text(
                                text = currentItem.title,
                                style = MaterialTheme.typography.titleLarge,
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (currentItem.season > 0 && currentItem.episode > 0) {
                                Text(
                                    text = "Сезон ${currentItem.season} • Серия ${currentItem.episode}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color.White.copy(alpha = 0.78f)
                                )
                            }
                            audioWarning?.let { warn ->
                                Text(text = warn, style = MaterialTheme.typography.labelMedium, color = Color(0xFFFFD54F))
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (sleepTimerRemainingSec > 0) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                colors = SurfaceDefaults.colors(containerColor = Color.White.copy(alpha = 0.16f))
                            ) {
                                Text(
                                    text = "Сон: ${sleepTimerRemainingSec / 60}м",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                        liveStats?.takeIf { it.downloadSpeedBytesPerSec > 0L }?.let { stats ->
                            val mbps = stats.downloadSpeedBytesPerSec / (1024f * 1024f)
                            Text(
                                text = String.format("%.1f МБ/с • %d пиров", mbps, stats.activePeers),
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White.copy(alpha = 0.85f)
                            )
                        }
                    }
                }

                // Bottom gradient + seekbar + focusable action bar
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.9f)))
                        )
                        .padding(horizontal = 36.dp, vertical = 22.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val safeDur = durationMs.coerceAtLeast(1L)
                    Slider(
                        value = (positionMs.toFloat() / safeDur.toFloat()).coerceIn(0f, 1f),
                        onValueChange = { frac ->
                            touchOsd(true)
                            player.seekTo((frac * safeDur).toLong())
                        },
                        colors = SliderDefaults.colors(
                            thumbColor = MaterialTheme.colorScheme.primary,
                            activeTrackColor = MaterialTheme.colorScheme.primary,
                            inactiveTrackColor = Color.White.copy(alpha = 0.25f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = PrismPlayerHelpers.formatDurationMs(positionMs),
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White
                        )
                        Text(
                            text = PrismPlayerHelpers.formatDurationMs(durationMs),
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.8f)
                        )
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                touchOsd(true)
                                if (player.isPlaying) player.pause() else player.play()
                            },
                            modifier = Modifier.focusRequester(playPauseFocusRequester)
                        ) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = null
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(if (isPlaying) "Пауза" else "Играть")
                        }

                        OutlinedButton(onClick = {
                            touchOsd(true)
                            player.seekTo((player.currentPosition - rewindStepMs).coerceAtLeast(0L))
                        }) {
                            Icon(Icons.Rounded.FastRewind, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text("-${settings.rewindSeconds}с")
                        }

                        OutlinedButton(onClick = {
                            touchOsd(true)
                            val maxDur = player.duration.takeIf { it > 0L } ?: Long.MAX_VALUE
                            player.seekTo((player.currentPosition + rewindStepMs).coerceAtMost(maxDur))
                        }) {
                            Icon(Icons.Rounded.FastForward, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text("+${settings.rewindSeconds}с")
                        }

                        activeSkip?.let { interval ->
                            Button(onClick = {
                                touchOsd(true)
                                player.seekTo(interval.endMs)
                            }) {
                                Text("Пропустить")
                            }
                        }

                        if (currentIndex + 1 < playlist.size) {
                            OutlinedButton(onClick = {
                                tracker.saveOnEpisodeSwitchAsync(currentItem, player.currentPosition, player.duration)
                                currentIndex += 1
                            }) {
                                Icon(Icons.Rounded.SkipNext, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text("След.")
                            }
                        }

                        if (playlist.size > 1) {
                            OutlinedButton(onClick = {
                                touchOsd(true)
                                showEpisodesDialog = true
                            }) {
                                Icon(Icons.AutoMirrored.Rounded.PlaylistPlay, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text("Серии (${playlist.size})")
                            }
                        }

                        OutlinedButton(onClick = {
                            touchOsd(true)
                            showAudioDialog = true
                        }) {
                            Icon(Icons.Rounded.Audiotrack, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text("Звук")
                        }

                        OutlinedButton(onClick = {
                            touchOsd(true)
                            showSubtitleDialog = true
                        }) {
                            Icon(Icons.Rounded.Subtitles, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text("Субтитры")
                        }

                        OutlinedButton(onClick = {
                            touchOsd(true)
                            val speeds = listOf(1.0f, 1.25f, 1.5f, 2.0f, 0.75f)
                            val next = speeds[(speeds.indexOf(playbackSpeed) + 1) % speeds.size]
                            playbackSpeed = next
                            player.playbackParameters = PlaybackParameters(next)
                        }) {
                            Icon(Icons.Rounded.Speed, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text("${playbackSpeed}x")
                        }

                        OutlinedButton(onClick = {
                            touchOsd(true)
                            resizeModeIndex = (resizeModeIndex + 1) % resizeModes.size
                        }) {
                            Icon(Icons.Rounded.AspectRatio, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text(resizeModes[resizeModeIndex].second)
                        }

                        OutlinedButton(onClick = {
                            touchOsd(true)
                            showSleepDialog = true
                        }) {
                            Icon(Icons.Rounded.Bedtime, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text("Сон")
                        }
                    }
                }
            }
        }
    }

    resumePromptPos?.let { pos ->
        AlertDialog(
            onDismissRequest = { resumePromptPos = null },
            title = { Text("Продолжить просмотр?") },
            text = { Text("Сохранённая позиция: ${PrismPlayerHelpers.formatDurationMs(pos)}") },
            confirmButton = {
                TextButton(onClick = {
                    player.seekTo(pos)
                    resumePromptPos = null
                }) { Text("Продолжить") }
            },
            dismissButton = {
                TextButton(onClick = {
                    player.seekTo(0L)
                    resumePromptPos = null
                }) { Text("С начала") }
            }
        )
    }

    if (showAudioDialog) {
        val audioOptions = remember(currentTracks) {
            PrismPlayerHelpers.extractTrackOptions(currentTracks, C.TRACK_TYPE_AUDIO)
        }
        AlertDialog(
            onDismissRequest = { showAudioDialog = false },
            title = { Text("Звуковая дорожка и громкость") },
            text = {
                LazyColumn(
                    modifier = Modifier.heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(0f to "0 дБ", 4f to "+4 дБ", 8f to "+8 дБ", 12f to "+12 дБ").forEach { (db, label) ->
                                FilterChip(selected = boostDb == db, onClick = { boostDb = db }) {
                                    Text(label)
                                }
                            }
                            FilterChip(selected = nightMode, onClick = { nightMode = !nightMode }) {
                                Text("Ночной DRC: ${if (nightMode) "Вкл" else "Выкл"}")
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                    }
                    if (audioOptions.isEmpty()) {
                        item { Text("Нет доступных аудиодорожек") }
                    } else {
                        items(audioOptions) { opt: PrismTrackOption ->
                            FilterChip(
                                selected = opt.isSelected,
                                onClick = {
                                    PrismPlayerHelpers.selectTrack(player, opt)
                                    showAudioDialog = false
                                }
                            ) {
                                Text(opt.label)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAudioDialog = false }) { Text("Закрыть") }
            }
        )
    }

    if (showSubtitleDialog) {
        val subOptions = remember(currentTracks) {
            PrismPlayerHelpers.extractTrackOptions(currentTracks, C.TRACK_TYPE_TEXT)
        }
        AlertDialog(
            onDismissRequest = { showSubtitleDialog = false },
            title = { Text("Субтитры") },
            text = {
                LazyColumn(
                    modifier = Modifier.heightIn(max = 340.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item {
                        FilterChip(
                            selected = subOptions.none { it.isSelected },
                            onClick = {
                                player.trackSelectionParameters = player.trackSelectionParameters
                                    .buildUpon()
                                    .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                                    .build()
                                showSubtitleDialog = false
                            }
                        ) {
                            Text("Отключить субтитры")
                        }
                    }
                    items(subOptions) { opt: PrismTrackOption ->
                        FilterChip(
                            selected = opt.isSelected,
                            onClick = {
                                player.trackSelectionParameters = player.trackSelectionParameters
                                    .buildUpon()
                                    .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                                    .build()
                                PrismPlayerHelpers.selectTrack(player, opt)
                                showSubtitleDialog = false
                            }
                        ) {
                            Text(opt.label)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSubtitleDialog = false }) { Text("Закрыть") }
            }
        )
    }

    if (showEpisodesDialog) {
        AlertDialog(
            onDismissRequest = { showEpisodesDialog = false },
            title = { Text("Плейлист (${playlist.size})") },
            text = {
                LazyColumn(
                    modifier = Modifier.heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    itemsIndexed(playlist) { index, item ->
                        FilterChip(
                            selected = index == currentIndex,
                            onClick = {
                                tracker.saveOnEpisodeSwitchAsync(currentItem, player.currentPosition, player.duration)
                                currentIndex = index
                                showEpisodesDialog = false
                            }
                        ) {
                            Text(item.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showEpisodesDialog = false }) { Text("Закрыть") }
            }
        )
    }

    if (showSleepDialog) {
        AlertDialog(
            onDismissRequest = { showSleepDialog = false },
            title = { Text("Таймер сна") },
            text = {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0 to "Выкл", 15 to "15 мин", 30 to "30 мин", 45 to "45 мин", 60 to "60 мин").forEach { (mins, label) ->
                        FilterChip(
                            selected = (mins == 0 && sleepTimerRemainingSec == 0) ||
                                (mins > 0 && sleepTimerRemainingSec in ((mins - 1) * 60 + 1)..(mins * 60)),
                            onClick = {
                                sleepTimerRemainingSec = mins * 60
                                showSleepDialog = false
                            }
                        ) {
                            Text(label)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSleepDialog = false }) { Text("Закрыть") }
            }
        )
    }
}
