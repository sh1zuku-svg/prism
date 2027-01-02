package com.lampa.nativeapp.tv.ui.screens

import android.app.Activity
import android.graphics.Color as AndroidColor
import android.media.AudioManager
import android.content.Context
import android.util.TypedValue
import android.view.KeyEvent
import android.view.SurfaceView
import android.view.WindowManager
import android.widget.Toast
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
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.CaptionStyleCompat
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
import com.lampa.nativeapp.data.remote.LanRemoteStatus
import com.lampa.nativeapp.player.AfrHelper
import com.lampa.nativeapp.player.CleanGainAudioProcessor
import com.lampa.nativeapp.player.PrismExoPlayerFactory
import com.lampa.nativeapp.player.PrismExternalPlayer
import com.lampa.nativeapp.player.PrismPlaybackTracker
import com.lampa.nativeapp.player.PrismPlayerHelpers
import com.lampa.nativeapp.player.PrismTrackOption
import com.lampa.nativeapp.tv.remote.TvRemoteBus
import com.lampa.nativeapp.tv.ui.components.TvLoadingCenter
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale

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
    // Wait for persisted DataStore AppSettings before initializing ExoPlayer so TorrServer Basic Auth,
    // HDMI Audio Passthrough, AFR, and ResumeMode are applied from frame 1.
    var loadedSettings by remember { mutableStateOf<AppSettings?>(null) }
    LaunchedEffect(container) {
        loadedSettings = container.settingsRepository.settingsFlow.first()
    }
    val readySettings = loadedSettings
    if (readySettings == null) {
        TvLoadingCenter("Подготовка плеера...")
        return
    }

    TvPlayerContent(
        container = container,
        initialSettings = readySettings,
        streamUrl = streamUrl,
        title = title,
        cardId = cardId,
        mediaType = mediaType,
        season = season,
        episode = episode,
        onBack = onBack
    )
}

@OptIn(UnstableApi::class, ExperimentalLayoutApi::class)
@Composable
private fun TvPlayerContent(
    container: AppContainer,
    initialSettings: AppSettings,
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
    val lifecycleOwner = LocalLifecycleOwner.current
    val settings by container.settingsRepository.settingsFlow.collectAsState(initial = initialSettings)
    val audioManager = remember(context) { context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager }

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

    val player = remember(initialSettings.hdmiPassthroughEnabled) {
        PrismExoPlayerFactory.create(context, initialSettings, cleanGain, handleAudioFocus = true)
    }

    var playerViewRef by remember { mutableStateOf<PlayerView?>(null) }
    var isPlaying by remember { mutableStateOf(false) }
    var isBuffering by remember { mutableStateOf(true) }
    var playerError by remember { mutableStateOf<String?>(null) }
    var retryNonce by remember { mutableIntStateOf(0) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var currentTracks by remember { mutableStateOf(Tracks.EMPTY) }
    var audioWarning by remember { mutableStateOf<String?>(null) }
    var activeAfrHz by remember { mutableStateOf<Float?>(null) }

    var showOsd by remember { mutableStateOf(true) }
    var lastInteractionMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var seekHudLabel by remember { mutableStateOf<String?>(null) }
    var seekHudStamp by remember { mutableLongStateOf(0L) }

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
    var nightMode by remember(initialSettings.nightModeAudio) { mutableStateOf(initialSettings.nightModeAudio) }
    var sleepTimerRemainingSec by remember { mutableIntStateOf(0) }

    var showAudioDialog by remember { mutableStateOf(false) }
    var showSubtitleDialog by remember { mutableStateOf(false) }
    var showEpisodesDialog by remember { mutableStateOf(false) }
    var showSleepDialog by remember { mutableStateOf(false) }
    var resumePromptPos by remember { mutableStateOf<Long?>(null) }
    var nextEpisodeCountdown by remember { mutableIntStateOf(-1) }

    val aniSkipIntervals by tracker.aniSkipIntervals.collectAsState()
    val liveStats by tracker.liveStats.collectAsState()

    val rootFocusRequester = remember { FocusRequester() }
    val playPauseFocusRequester = remember { FocusRequester() }
    val errorRetryFocusRequester = remember { FocusRequester() }

    fun touchOsd(visible: Boolean = true) {
        showOsd = visible
        if (visible) lastInteractionMs = System.currentTimeMillis()
    }

    fun launchExternalPlayer() {
        player.pause()
        PrismExternalPlayer.launch(
            context = context,
            streamUrl = currentItem.streamUrl,
            title = currentItem.title,
            settings = settings,
            positionMs = player.currentPosition.coerceAtLeast(0L)
        ).onFailure {
            Toast.makeText(context, "Внешний плеер не найден", Toast.LENGTH_SHORT).show()
        }
    }

    fun triggerSeekBy(deltaMs: Long) {
        val maxDur = player.duration.takeIf { it > 0L } ?: Long.MAX_VALUE
        val target = (player.currentPosition + deltaMs).coerceIn(0L, maxDur)
        player.seekTo(target)
        positionMs = target
        val sign = if (deltaMs >= 0) "+" else "-"
        val sec = kotlin.math.abs(deltaMs / 1000L)
        seekHudLabel = "$sign${sec}с • ${PrismPlayerHelpers.formatDurationMs(target)}"
        seekHudStamp = System.currentTimeMillis()
    }

    fun tryApplyAfr() {
        if (!settings.afrEnabled) return
        val fps = player.videoFormat?.frameRate?.takeIf { it.isFinite() && it > 10f } ?: return
        val surface = (playerViewRef?.videoSurfaceView as? SurfaceView)?.holder?.surface
        val matched = AfrHelper.applyAfrForActivity(activity, surface, fps, enabled = true)
        if (matched != null) {
            activeAfrHz = matched.refreshRate
        }
    }

    DisposableEffect(activity) {
        container.isInPlayerScreen = true
        activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose {
            container.isInPlayerScreen = false
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            val surface = (playerViewRef?.videoSurfaceView as? SurfaceView)?.holder?.surface
            AfrHelper.restoreDefaultDisplayMode(activity, surface)
            TvRemoteBus.clearPlaybackStatus()
            container.activePlaybackQueue = null
            tracker.saveAndScrobbleOnDisposeAsync(
                item = currentItem,
                positionMs = player.currentPosition,
                durationMs = player.duration,
                settings = settings
            )
            player.release()
        }
    }

    DisposableEffect(lifecycleOwner, player) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                player.pause()
                tracker.saveOnEpisodeSwitchAsync(currentItem, player.currentPosition, player.duration)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(boostDb, nightMode) {
        cleanGain.boostDb = boostDb
        cleanGain.nightModeEnabled = nightMode
    }

    LaunchedEffect(currentItem.streamUrl, retryNonce) {
        playerError = null
        isBuffering = true
        resumePromptPos = null
        nextEpisodeCountdown = -1
        activeAfrHz = null

        val key = container.repository.timelineKey(cardId, mediaType, currentItem.season, currentItem.episode)
        val saved = if (cardId > 0) container.repository.getTimeline(key) else null
        val savedPos = saved?.positionMs?.takeIf { it > 10_000L && saved.percent < 92 }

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

        launch { tracker.notifyEpisodeLoaded(currentItem, torrHash, settings) }
        launch { tracker.loadAniSkipForEpisode(currentItem.episode, settings.aniSkipEnabled) }
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                tryApplyAfr()
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering = playbackState == Player.STATE_BUFFERING
                if (playbackState == Player.STATE_READY) {
                    tryApplyAfr()
                }
                if (playbackState == Player.STATE_ENDED &&
                    settings.autoPlayNextEpisode &&
                    currentIndex + 1 < playlist.size &&
                    nextEpisodeCountdown < 0
                ) {
                    nextEpisodeCountdown = 5
                }
            }

            override fun onTracksChanged(tracks: Tracks) {
                currentTracks = tracks
                audioWarning = PrismPlayerHelpers.unsupportedAudioWarning(tracks)
                tryApplyAfr()
            }

            override fun onPlayerError(error: PlaybackException) {
                playerError = error.localizedMessage ?: "Ошибка воспроизведения"
                isBuffering = false
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }

    // Listen for phone LAN Remote commands (/remote)
    LaunchedEffect(player) {
        TvRemoteBus.commands.collect { cmd ->
            when (cmd.action.lowercase()) {
                "toggle" -> {
                    if (player.isPlaying) player.pause() else player.play()
                    touchOsd(true)
                }
                "pause" -> player.pause()
                "play" -> player.play()
                "seek" -> {
                    triggerSeekBy(cmd.value)
                    touchOsd(false)
                }
                "seek_abs" -> {
                    val dur = player.duration.takeIf { it > 0L } ?: Long.MAX_VALUE
                    val clamped = cmd.value.coerceIn(0L, dur)
                    player.seekTo(clamped)
                    positionMs = clamped
                }
                "next" -> {
                    if (currentIndex + 1 < playlist.size) {
                        tracker.saveOnEpisodeSwitchAsync(currentItem, player.currentPosition, player.duration)
                        currentIndex += 1
                    }
                }
                "prev" -> {
                    if (currentIndex > 0) {
                        tracker.saveOnEpisodeSwitchAsync(currentItem, player.currentPosition, player.duration)
                        currentIndex -= 1
                    }
                }
                "volume" -> {
                    audioManager?.let { am ->
                        val maxVol = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                        val targetVol = ((cmd.value.coerceIn(0L, 100L) / 100f) * maxVol).toInt()
                        am.setStreamVolume(AudioManager.STREAM_MUSIC, targetVol, 0)
                    }
                }
                "stop" -> onBack()
            }
        }
    }

    // Main playback ticker + LAN status publisher + next-episode countdown
    LaunchedEffect(player, currentItem.streamUrl) {
        var tick = 0
        while (isActive) {
            tick++
            val pos = player.currentPosition.coerceAtLeast(0L)
            val dur = player.duration.coerceAtLeast(0L)
            positionMs = pos
            durationMs = dur

            val volPct = audioManager?.let { am ->
                val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                ((am.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / max) * 100f).toInt().coerceIn(0, 100)
            } ?: 100

            TvRemoteBus.updatePlaybackStatus(
                LanRemoteStatus(
                    active = true,
                    playing = player.isPlaying,
                    paused = !player.isPlaying,
                    title = currentItem.title,
                    positionMs = pos,
                    durationMs = dur,
                    volume = volPct
                )
            )

            if (nextEpisodeCountdown > 0) {
                nextEpisodeCountdown -= 1
                if (nextEpisodeCountdown == 0 && currentIndex + 1 < playlist.size) {
                    tracker.saveOnEpisodeSwitchAsync(currentItem, dur, dur)
                    currentIndex += 1
                    nextEpisodeCountdown = -1
                }
            }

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

            if (seekHudLabel != null && System.currentTimeMillis() - seekHudStamp > 1800L) {
                seekHudLabel = null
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

            val modalOpen = showAudioDialog || showSubtitleDialog || showEpisodesDialog || showSleepDialog ||
                resumePromptPos != null || playerError != null
            if (showOsd && isPlaying && !modalOpen &&
                System.currentTimeMillis() - lastInteractionMs > 5500L
            ) {
                showOsd = false
            }
            delay(1000L)
        }
    }

    LaunchedEffect(showOsd, playerError) {
        if (playerError != null) {
            delay(60L)
            runCatching { errorRetryFocusRequester.requestFocus() }
        } else if (showOsd) {
            delay(60L)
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
                    KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_SPACE -> {
                        if (player.isPlaying) player.pause() else player.play()
                        touchOsd(true)
                        true
                    }
                    KeyEvent.KEYCODE_MEDIA_PLAY -> {
                        player.play()
                        touchOsd(true)
                        true
                    }
                    KeyEvent.KEYCODE_MEDIA_PAUSE -> {
                        player.pause()
                        touchOsd(true)
                        true
                    }
                    KeyEvent.KEYCODE_MEDIA_NEXT -> {
                        if (currentIndex + 1 < playlist.size) {
                            tracker.saveOnEpisodeSwitchAsync(currentItem, player.currentPosition, player.duration)
                            currentIndex += 1
                            true
                        } else false
                    }
                    KeyEvent.KEYCODE_MEDIA_PREVIOUS -> {
                        if (currentIndex > 0) {
                            tracker.saveOnEpisodeSwitchAsync(currentItem, player.currentPosition, player.duration)
                            currentIndex -= 1
                            true
                        } else false
                    }
                    KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> {
                        triggerSeekBy(rewindStepMs)
                        true
                    }
                    KeyEvent.KEYCODE_MEDIA_REWIND -> {
                        triggerSeekBy(-rewindStepMs)
                        true
                    }
                    KeyEvent.KEYCODE_CAPTIONS -> {
                        touchOsd(true)
                        showSubtitleDialog = true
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
                            triggerSeekBy(-rewindStepMs)
                            true
                        } else {
                            touchOsd(true)
                            false
                        }
                    }
                    KeyEvent.KEYCODE_DPAD_RIGHT -> {
                        if (!showOsd) {
                            triggerSeekBy(rewindStepMs)
                            true
                        } else {
                            touchOsd(true)
                            false
                        }
                    }
                    KeyEvent.KEYCODE_DPAD_UP -> {
                        val active = tracker.activeIntervalAt(player.currentPosition)
                        if (!showOsd && active != null) {
                            tracker.markAutoSkippedIfEligible(active)
                            player.seekTo(active.endMs)
                            true
                        } else {
                            touchOsd(true)
                            false
                        }
                    }
                    KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_MENU -> {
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
                    playerViewRef = this
                }
            },
            update = { view ->
                playerViewRef = view
                view.resizeMode = resizeModes[resizeModeIndex].first
                view.subtitleView?.apply {
                    setApplyEmbeddedStyles(false)
                    setApplyEmbeddedFontSizes(false)
                    setFixedTextSize(TypedValue.COMPLEX_UNIT_SP, settings.subtitlesSizeSp.toFloat())
                    val bgArgb = if (settings.subtitlesBackground) 0xAA000000.toInt() else AndroidColor.TRANSPARENT
                    setStyle(
                        CaptionStyleCompat(
                            settings.subtitlesColorHex.toInt(),
                            bgArgb,
                            AndroidColor.TRANSPARENT,
                            CaptionStyleCompat.EDGE_TYPE_OUTLINE,
                            AndroidColor.BLACK,
                            null
                        )
                    )
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        if (isBuffering && playerError == null) {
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
                        if (stats.preloadSize > 0L) {
                            LinearProgressIndicator(
                                progress = { stats.preloadFraction },
                                modifier = Modifier.width(220.dp)
                            )
                        }
                        val mbps = stats.downloadSpeedBytesPerSec / (1024f * 1024f)
                        Text(
                            text = String.format(Locale.US, "%.1f МБ/с • Пиры: %d/%d", mbps, stats.activePeers, stats.totalPeers),
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White
                        )
                    }
                }
            }
        }

        // Scrub indicator badge when seeking while OSD is hidden
        seekHudLabel?.takeIf { !showOsd }?.let { hud ->
            Surface(
                shape = RoundedCornerShape(12.dp),
                colors = SurfaceDefaults.colors(containerColor = Color.Black.copy(alpha = 0.8f)),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 36.dp)
            ) {
                Text(
                    text = hud,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)
                )
            }
        }

        val activeSkip = remember(positionMs, aniSkipIntervals) { tracker.activeIntervalAt(positionMs) }
        if (activeSkip != null && !showOsd && playerError == null) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                colors = SurfaceDefaults.colors(containerColor = MaterialTheme.colorScheme.primary),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 36.dp, bottom = 36.dp)
            ) {
                Text(
                    text = "▲ Пропустить (${activeSkip.skipType.uppercase()})",
                    color = Color.Black,
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                )
            }
        }

        if (nextEpisodeCountdown > 0 && currentIndex + 1 < playlist.size) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                colors = SurfaceDefaults.colors(containerColor = Color(0xE6151822)),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 36.dp, bottom = 44.dp)
            ) {
                Row(
                    modifier = Modifier.padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Следующая серия через ${nextEpisodeCountdown}с",
                        color = Color.White,
                        style = MaterialTheme.typography.bodyLarge
                    )
                    Button(onClick = {
                        tracker.saveOnEpisodeSwitchAsync(currentItem, durationMs, durationMs)
                        currentIndex += 1
                        nextEpisodeCountdown = -1
                    }) { Text("Смотреть") }
                    OutlinedButton(onClick = { nextEpisodeCountdown = -1 }) { Text("Отмена") }
                }
            }
        }

        AnimatedVisibility(
            visible = showOsd && playerError == null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .background(
                            Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.85f), Color.Transparent))
                        )
                        .padding(horizontal = 36.dp, vertical = 22.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        OutlinedButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Назад")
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
                            val subInfo = buildList {
                                if (currentItem.season > 0 && currentItem.episode > 0) {
                                    add("Сезон ${currentItem.season} • Серия ${currentItem.episode}")
                                }
                                activeAfrHz?.let { add(String.format(Locale.US, "AFR %.2f Hz", it)) }
                                if (settings.hdmiPassthroughEnabled) add("HDMI Passthrough")
                            }
                            if (subInfo.isNotEmpty()) {
                                Text(
                                    text = subInfo.joinToString("  •  "),
                                    style = MaterialTheme.typography.bodySmall,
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
                                text = String.format(Locale.US, "%.1f МБ/с • %d пиров", mbps, stats.activePeers),
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White.copy(alpha = 0.85f)
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.92f)))
                        )
                        .padding(horizontal = 36.dp, vertical = 20.dp),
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
                            triggerSeekBy(-rewindStepMs)
                        }) {
                            Icon(Icons.Rounded.FastRewind, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text("-${settings.rewindSeconds}с")
                        }

                        OutlinedButton(onClick = {
                            touchOsd(true)
                            triggerSeekBy(rewindStepMs)
                        }) {
                            Icon(Icons.Rounded.FastForward, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text("+${settings.rewindSeconds}с")
                        }

                        activeSkip?.let { interval ->
                            Button(onClick = {
                                touchOsd(true)
                                tracker.markAutoSkippedIfEligible(interval)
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

                        OutlinedButton(onClick = { launchExternalPlayer() }) {
                            Icon(Icons.Rounded.OpenInNew, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text("Внешний")
                        }
                    }
                }
            }
        }

        // Error overlay always above OSD so Retry/External/Back stay reachable
        playerError?.let { err ->
            Surface(
                shape = RoundedCornerShape(16.dp),
                colors = SurfaceDefaults.colors(containerColor = Color(0xEB1B1115)),
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(32.dp)
            ) {
                Column(
                    modifier = Modifier.padding(26.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodyLarge,
                        color = Color(0xFFFFB4AB)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Button(
                            onClick = { retryNonce++ },
                            modifier = Modifier.focusRequester(errorRetryFocusRequester)
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Повторить")
                        }
                        OutlinedButton(onClick = { launchExternalPlayer() }) {
                            Icon(Icons.Rounded.OpenInNew, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Внешний плеер")
                        }
                        OutlinedButton(onClick = onBack) {
                            Text("Назад")
                        }
                    }
                }
            }
        }
    }

    resumePromptPos?.let { pos ->
        AlertDialog(
            onDismissRequest = { resumePromptPos = null },
            title = { androidx.compose.material3.Text("Продолжить просмотр?") },
            text = { androidx.compose.material3.Text("Сохранённая позиция: ${PrismPlayerHelpers.formatDurationMs(pos)}") },
            confirmButton = {
                TextButton(onClick = {
                    player.seekTo(pos)
                    resumePromptPos = null
                }) { androidx.compose.material3.Text("Продолжить") }
            },
            dismissButton = {
                TextButton(onClick = {
                    player.seekTo(0L)
                    resumePromptPos = null
                }) { androidx.compose.material3.Text("С начала") }
            }
        )
    }

    if (showAudioDialog) {
        val audioOptions = remember(currentTracks) {
            PrismPlayerHelpers.extractTrackOptions(currentTracks, C.TRACK_TYPE_AUDIO)
        }
        AlertDialog(
            onDismissRequest = { showAudioDialog = false },
            title = { androidx.compose.material3.Text("Звуковая дорожка и усиление") },
            text = {
                LazyColumn(
                    modifier = Modifier.heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item {
                        if (settings.hdmiPassthroughEnabled) {
                            androidx.compose.material3.Text(
                                "Активен режим HDMI Passthrough — усиление и DRC отключены для передачи исходного потока.",
                                color = MaterialTheme.colorScheme.primary
                            )
                        } else {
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
                        }
                        Spacer(Modifier.height(8.dp))
                    }
                    if (audioOptions.isEmpty()) {
                        item { androidx.compose.material3.Text("Нет доступных аудиодорожек") }
                    } else {
                        items(audioOptions) { opt: PrismTrackOption ->
                            FilterChip(
                                selected = opt.isSelected,
                                enabled = opt.isSupported,
                                onClick = {
                                    if (opt.isSupported) {
                                        PrismPlayerHelpers.selectTrack(player, opt)
                                        showAudioDialog = false
                                    }
                                }
                            ) {
                                Text(opt.label)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAudioDialog = false }) { androidx.compose.material3.Text("Закрыть") }
            }
        )
    }

    if (showSubtitleDialog) {
        val subOptions = remember(currentTracks) {
            PrismPlayerHelpers.extractTrackOptions(currentTracks, C.TRACK_TYPE_TEXT)
        }
        AlertDialog(
            onDismissRequest = { showSubtitleDialog = false },
            title = { androidx.compose.material3.Text("Субтитры") },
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
                TextButton(onClick = { showSubtitleDialog = false }) { androidx.compose.material3.Text("Закрыть") }
            }
        )
    }

    if (showEpisodesDialog) {
        AlertDialog(
            onDismissRequest = { showEpisodesDialog = false },
            title = { androidx.compose.material3.Text("Плейлист (${playlist.size})") },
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
                TextButton(onClick = { showEpisodesDialog = false }) { androidx.compose.material3.Text("Закрыть") }
            }
        )
    }

    if (showSleepDialog) {
        AlertDialog(
            onDismissRequest = { showSleepDialog = false },
            title = { androidx.compose.material3.Text("Таймер сна") },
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
                TextButton(onClick = { showSleepDialog = false }) { androidx.compose.material3.Text("Закрыть") }
            }
        )
    }
}
