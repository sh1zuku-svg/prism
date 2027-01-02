package com.lampa.nativeapp.tv.ui.screens

import android.app.Activity
import android.graphics.Color as AndroidColor
import android.media.AudioManager
import android.content.Context
import android.net.Uri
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
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import com.lampa.nativeapp.data.remote.OnlineSubtitleClient
import com.lampa.nativeapp.data.remote.OnlineSubtitleItem
import com.lampa.nativeapp.player.AfrHelper
import com.lampa.nativeapp.player.CleanGainAudioProcessor
import com.lampa.nativeapp.player.PrismExoPlayerFactory
import com.lampa.nativeapp.player.PrismExternalPlayer
import com.lampa.nativeapp.player.PrismPlaybackTracker
import com.lampa.nativeapp.player.PrismPlayerHelpers
import com.lampa.nativeapp.player.PrismTrackOption
import com.lampa.nativeapp.player.SubtitleSyncHelper
import com.lampa.nativeapp.tv.remote.TvRemoteBus
import com.lampa.nativeapp.tv.ui.components.TvLoadingCenter
import com.lampa.nativeapp.ui.i18n.LocalStrings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class PlayerSideTab(val label: String) {
    AUDIO("Звук"),
    SUBTITLES("Субтитры"),
    EPISODES("Серии"),
    SETTINGS("Опции")
}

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

    var activeSideTab by remember { mutableStateOf<PlayerSideTab?>(null) }
    var lastSideTab by remember { mutableStateOf(PlayerSideTab.AUDIO) }
    var resumePromptPos by remember { mutableStateOf<Long?>(null) }
    var nextEpisodeCountdown by remember { mutableIntStateOf(-1) }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val timeFormatter = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }

    val strings = LocalStrings.current
    val scope = rememberCoroutineScope()
    var externalSubUri by remember(currentItem.streamUrl) { mutableStateOf<Uri?>(null) }
    var activeExternalSubUri by remember(currentItem.streamUrl) { mutableStateOf<Uri?>(null) }
    var subtitleOffsetMs by remember(currentItem.streamUrl) { mutableLongStateOf(0L) }
    var onlineSubsLoading by remember(currentItem.streamUrl) { mutableStateOf(false) }
    var onlineSubsSearched by remember(currentItem.streamUrl) { mutableStateOf(false) }
    var onlineSubsResults by remember(currentItem.streamUrl) { mutableStateOf<List<OnlineSubtitleItem>>(emptyList()) }
    var downloadingSubId by remember(currentItem.streamUrl) { mutableStateOf<String?>(null) }
    var activeOnlineSubId by remember(currentItem.streamUrl) { mutableStateOf<String?>(null) }

    val aniSkipIntervals by tracker.aniSkipIntervals.collectAsState()
    val liveStats by tracker.liveStats.collectAsState()

    val rootFocusRequester = remember { FocusRequester() }
    val playPauseFocusRequester = remember { FocusRequester() }
    val sideSheetFocusRequester = remember { FocusRequester() }
    val resumeConfirmFocusRequester = remember { FocusRequester() }
    val errorRetryFocusRequester = remember { FocusRequester() }

    fun touchOsd(visible: Boolean = true) {
        showOsd = visible
        if (visible) {
            val current = System.currentTimeMillis()
            lastInteractionMs = current
            nowMs = current
        }
    }

    fun applyExternalSubtitle(subUri: Uri) {
        val resumePos = player.currentPosition.coerceAtLeast(0L)
        val wasPlaying = player.playWhenReady || player.isPlaying
        player.setMediaItem(
            PrismPlayerHelpers.buildMediaItem(currentItem.streamUrl, currentItem.title, subUri),
            false
        )
        player.trackSelectionParameters = player.trackSelectionParameters
            .buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
            .build()
        player.prepare()
        if (resumePos > 0L) {
            player.seekTo(resumePos)
        }
        player.playWhenReady = wasPlaying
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

        val mediaItem = PrismPlayerHelpers.buildMediaItem(currentItem.streamUrl, currentItem.title, activeExternalSubUri)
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
            nowMs = System.currentTimeMillis()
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

            val modalOpen = activeSideTab != null || resumePromptPos != null || playerError != null
            if (showOsd && isPlaying && !modalOpen &&
                System.currentTimeMillis() - lastInteractionMs > 5500L
            ) {
                showOsd = false
            }
            delay(1000L)
        }
    }

    LaunchedEffect(activeSideTab) {
        activeSideTab?.let { lastSideTab = it }
    }

    LaunchedEffect(showOsd, playerError, activeSideTab, resumePromptPos) {
        if (playerError != null) {
            delay(60L)
            runCatching { errorRetryFocusRequester.requestFocus() }
        } else if (resumePromptPos != null) {
            delay(60L)
            runCatching { resumeConfirmFocusRequester.requestFocus() }
        } else if (activeSideTab != null) {
            delay(60L)
            runCatching { sideSheetFocusRequester.requestFocus() }
        } else if (showOsd) {
            delay(60L)
            runCatching { playPauseFocusRequester.requestFocus() }
        } else {
            runCatching { rootFocusRequester.requestFocus() }
        }
    }

    BackHandler {
        when {
            activeSideTab != null -> {
                touchOsd(true)
                activeSideTab = null
            }
            resumePromptPos != null -> resumePromptPos = null
            showOsd -> showOsd = false
            else -> onBack()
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
                        activeSideTab = PlayerSideTab.SUBTITLES
                        true
                    }
                    KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> {
                        if (!showOsd && activeSideTab == null && resumePromptPos == null) {
                            if (player.isPlaying) player.pause() else player.play()
                            touchOsd(true)
                            true
                        } else {
                            touchOsd(true)
                            false
                        }
                    }
                    KeyEvent.KEYCODE_DPAD_LEFT -> {
                        if (!showOsd && activeSideTab == null && resumePromptPos == null) {
                            triggerSeekBy(-rewindStepMs)
                            true
                        } else {
                            touchOsd(true)
                            false
                        }
                    }
                    KeyEvent.KEYCODE_DPAD_RIGHT -> {
                        if (!showOsd && activeSideTab == null && resumePromptPos == null) {
                            triggerSeekBy(rewindStepMs)
                            true
                        } else {
                            touchOsd(true)
                            false
                        }
                    }
                    KeyEvent.KEYCODE_DPAD_UP -> {
                        val active = tracker.activeIntervalAt(player.currentPosition)
                        if (!showOsd && activeSideTab == null && resumePromptPos == null && active != null) {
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
        seekHudLabel?.takeIf { !showOsd && activeSideTab == null }?.let { hud ->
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
        if (activeSkip != null && !showOsd && activeSideTab == null && playerError == null) {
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

                    val currentClockText = remember(nowMs) { timeFormatter.format(Date(nowMs)) }
                    Column(
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (sleepTimerRemainingSec > 0) {
                                val sleepLabel = if (sleepTimerRemainingSec < 60) {
                                    "Сон: ${sleepTimerRemainingSec}с"
                                } else {
                                    "Сон: ${(sleepTimerRemainingSec + 59) / 60}м"
                                }
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    colors = SurfaceDefaults.colors(containerColor = Color.White.copy(alpha = 0.16f))
                                ) {
                                    Text(
                                        text = sleepLabel,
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
                            Text(
                                text = currentClockText,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White
                            )
                        }
                        if (durationMs > positionMs) {
                            val remainingMs = ((durationMs - positionMs) / playbackSpeed.coerceAtLeast(0.25f)).toLong()
                            val finishText = timeFormatter.format(Date(nowMs + remainingMs))
                            Text(
                                text = "Закончится в $finishText",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White.copy(alpha = 0.78f)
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

                    val compactButtonPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                    LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        item("play_pause") {
                            Button(
                                onClick = {
                                    touchOsd(true)
                                    if (player.isPlaying) player.pause() else player.play()
                                },
                                contentPadding = compactButtonPadding,
                                modifier = Modifier.focusRequester(playPauseFocusRequester)
                            ) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    text = if (isPlaying) "Пауза" else "Играть",
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }

                        item("rewind") {
                            OutlinedButton(
                                onClick = {
                                    touchOsd(true)
                                    triggerSeekBy(-rewindStepMs)
                                },
                                contentPadding = compactButtonPadding
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.FastRewind,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text("-${settings.rewindSeconds}с", maxLines = 1, softWrap = false)
                            }
                        }

                        item("forward") {
                            OutlinedButton(
                                onClick = {
                                    touchOsd(true)
                                    triggerSeekBy(rewindStepMs)
                                },
                                contentPadding = compactButtonPadding
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.FastForward,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text("+${settings.rewindSeconds}с", maxLines = 1, softWrap = false)
                            }
                        }

                        activeSkip?.let { interval ->
                            item("aniskip") {
                                Button(
                                    onClick = {
                                        touchOsd(true)
                                        tracker.markAutoSkippedIfEligible(interval)
                                        player.seekTo(interval.endMs)
                                    },
                                    contentPadding = compactButtonPadding
                                ) {
                                    Text("Пропустить", maxLines = 1, softWrap = false)
                                }
                            }
                        }

                        if (currentIndex + 1 < playlist.size) {
                            item("next_episode") {
                                OutlinedButton(
                                    onClick = {
                                        touchOsd(true)
                                        tracker.saveOnEpisodeSwitchAsync(currentItem, player.currentPosition, player.duration)
                                        currentIndex += 1
                                    },
                                    contentPadding = compactButtonPadding
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.SkipNext,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text("След.", maxLines = 1, softWrap = false)
                                }
                            }
                        }

                        item("audio") {
                            OutlinedButton(
                                onClick = {
                                    touchOsd(true)
                                    activeSideTab = PlayerSideTab.AUDIO
                                },
                                contentPadding = compactButtonPadding
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Audiotrack,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text("Звук", maxLines = 1, softWrap = false)
                            }
                        }

                        item("subtitles") {
                            OutlinedButton(
                                onClick = {
                                    touchOsd(true)
                                    activeSideTab = PlayerSideTab.SUBTITLES
                                },
                                contentPadding = compactButtonPadding
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Subtitles,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text("Субтитры", maxLines = 1, softWrap = false)
                            }
                        }

                        if (playlist.size > 1) {
                            item("episodes") {
                                OutlinedButton(
                                    onClick = {
                                        touchOsd(true)
                                        activeSideTab = PlayerSideTab.EPISODES
                                    },
                                    contentPadding = compactButtonPadding
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.PlaylistPlay,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text("Серии", maxLines = 1, softWrap = false)
                                }
                            }
                        }

                        item("settings") {
                            OutlinedButton(
                                onClick = {
                                    touchOsd(true)
                                    activeSideTab = PlayerSideTab.SETTINGS
                                },
                                contentPadding = compactButtonPadding
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Settings,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text("Настройки", maxLines = 1, softWrap = false)
                            }
                        }

                        item("external") {
                            OutlinedButton(
                                onClick = { launchExternalPlayer() },
                                contentPadding = compactButtonPadding
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.OpenInNew,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text("Внешний", maxLines = 1, softWrap = false)
                            }
                        }
                    }
                }
            }
        }

        // Unified Right Side Sheet drawer replacing playback AlertDialogs
        AnimatedVisibility(
            visible = activeSideTab != null && playerError == null,
            enter = fadeIn() + slideInHorizontally { it / 2 },
            exit = fadeOut() + slideOutHorizontally { it / 2 },
            modifier = Modifier.align(Alignment.CenterEnd)
        ) {
            val currentTab = activeSideTab ?: lastSideTab
            BackHandler(enabled = activeSideTab != null) {
                touchOsd(true)
                activeSideTab = null
            }

            Surface(
                shape = RoundedCornerShape(topStart = 20.dp, bottomStart = 20.dp),
                colors = SurfaceDefaults.colors(containerColor = Color(0xF0101219)),
                modifier = Modifier
                    .width(410.dp)
                    .fillMaxHeight()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 22.dp, vertical = 22.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = when (currentTab) {
                                PlayerSideTab.AUDIO -> "Звуковая дорожка и усиление"
                                PlayerSideTab.SUBTITLES -> "Субтитры"
                                PlayerSideTab.EPISODES -> "Серии (${playlist.size})"
                                PlayerSideTab.SETTINGS -> "Настройки плеера"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(8.dp))
                        OutlinedButton(
                            onClick = {
                                touchOsd(true)
                                activeSideTab = null
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Закрыть",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(PlayerSideTab.entries) { tabItem ->
                            val selected = tabItem == currentTab
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    touchOsd(true)
                                    activeSideTab = tabItem
                                },
                                modifier = if (selected) Modifier.focusRequester(sideSheetFocusRequester) else Modifier
                            ) {
                                Text(tabItem.label, maxLines = 1, softWrap = false)
                            }
                        }
                    }

                    when (currentTab) {
                        PlayerSideTab.AUDIO -> {
                            val audioOptions = remember(currentTracks) {
                                PrismPlayerHelpers.extractTrackOptions(currentTracks, C.TRACK_TYPE_AUDIO)
                            }
                            LazyColumn(
                                modifier = Modifier.weight(1f).fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                item {
                                    if (settings.hdmiPassthroughEnabled) {
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            colors = SurfaceDefaults.colors(containerColor = Color.White.copy(alpha = 0.08f)),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(
                                                text = "Активен режим HDMI Passthrough — усиление и DRC отключены для передачи исходного потока.",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.padding(12.dp)
                                            )
                                        }
                                    } else {
                                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Text(
                                                text = "Усиление и DRC",
                                                style = MaterialTheme.typography.labelLarge,
                                                color = Color.White.copy(alpha = 0.75f)
                                            )
                                            FlowRow(
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                verticalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                listOf(0f to "0 дБ", 4f to "+4 дБ", 8f to "+8 дБ", 12f to "+12 дБ").forEach { (db, label) ->
                                                    FilterChip(
                                                        selected = boostDb == db,
                                                        onClick = {
                                                            touchOsd(true)
                                                            boostDb = db
                                                        }
                                                    ) {
                                                        Text(label, maxLines = 1, softWrap = false)
                                                    }
                                                }
                                                FilterChip(
                                                    selected = nightMode,
                                                    onClick = {
                                                        touchOsd(true)
                                                        nightMode = !nightMode
                                                    }
                                                ) {
                                                    Text("Ночной DRC: ${if (nightMode) "Вкл" else "Выкл"}", maxLines = 1, softWrap = false)
                                                }
                                            }
                                        }
                                    }
                                }

                                item {
                                    Text(
                                        text = "Аудиодорожки",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = Color.White.copy(alpha = 0.75f),
                                        modifier = Modifier.padding(top = 4.dp)
                                    )
                                }

                                if (audioOptions.isEmpty()) {
                                    item {
                                        Text(
                                            text = "Нет доступных аудиодорожек",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = Color.White.copy(alpha = 0.7f)
                                        )
                                    }
                                } else {
                                    items(audioOptions) { opt: PrismTrackOption ->
                                        FilterChip(
                                            selected = opt.isSelected,
                                            enabled = opt.isSupported,
                                            onClick = {
                                                if (opt.isSupported) {
                                                    touchOsd(true)
                                                    PrismPlayerHelpers.selectTrack(player, opt)
                                                    activeSideTab = null
                                                }
                                            },
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(opt.label, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                        }
                                    }
                                }
                            }
                        }

                        PlayerSideTab.SUBTITLES -> {
                            val subOptions = remember(currentTracks) {
                                PrismPlayerHelpers.extractTrackOptions(currentTracks, C.TRACK_TYPE_TEXT)
                            }
                            LazyColumn(
                                modifier = Modifier.weight(1f).fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                item {
                                    FilterChip(
                                        selected = subOptions.none { it.isSelected },
                                        onClick = {
                                            touchOsd(true)
                                            player.trackSelectionParameters = player.trackSelectionParameters
                                                .buildUpon()
                                                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                                                .build()
                                            activeSideTab = null
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text("Отключить субтитры")
                                    }
                                }
                                if (subOptions.isEmpty()) {
                                    item {
                                        Text(
                                            text = "Дорожки субтитров не найдены",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = Color.White.copy(alpha = 0.7f)
                                        )
                                    }
                                } else {
                                    items(subOptions) { opt: PrismTrackOption ->
                                        FilterChip(
                                            selected = opt.isSelected,
                                            onClick = {
                                                touchOsd(true)
                                                PrismPlayerHelpers.selectTrack(player, opt)
                                                activeSideTab = null
                                            },
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(opt.label, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                        }
                                    }
                                }

                                externalSubUri?.let { baseUri ->
                                    item("subtitle_sync_section") {
                                        Column(
                                            modifier = Modifier.padding(top = 6.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            val sign = if (subtitleOffsetMs > 0L) "+" else ""
                                            Text(
                                                text = "${strings.subtitleSync}: $sign${String.format(Locale.US, "%.1f", subtitleOffsetMs / 1000f)}с",
                                                style = MaterialTheme.typography.labelLarge,
                                                color = Color.White.copy(alpha = 0.78f)
                                            )
                                            FlowRow(
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                verticalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                OutlinedButton(
                                                    onClick = {
                                                        touchOsd(true)
                                                        val nextOffset = subtitleOffsetMs - 500L
                                                        scope.launch {
                                                            val shifted = if (nextOffset == 0L) {
                                                                baseUri
                                                            } else {
                                                                withContext(Dispatchers.IO) {
                                                                    SubtitleSyncHelper.createShiftedSubtitleFile(context, baseUri, nextOffset)
                                                                } ?: baseUri
                                                            }
                                                            subtitleOffsetMs = nextOffset
                                                            activeExternalSubUri = shifted
                                                            applyExternalSubtitle(shifted)
                                                        }
                                                    },
                                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                                ) {
                                                    Text("-0.5с", maxLines = 1, softWrap = false)
                                                }
                                                OutlinedButton(
                                                    onClick = {
                                                        touchOsd(true)
                                                        val nextOffset = subtitleOffsetMs + 500L
                                                        scope.launch {
                                                            val shifted = if (nextOffset == 0L) {
                                                                baseUri
                                                            } else {
                                                                withContext(Dispatchers.IO) {
                                                                    SubtitleSyncHelper.createShiftedSubtitleFile(context, baseUri, nextOffset)
                                                                } ?: baseUri
                                                            }
                                                            subtitleOffsetMs = nextOffset
                                                            activeExternalSubUri = shifted
                                                            applyExternalSubtitle(shifted)
                                                        }
                                                    },
                                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                                ) {
                                                    Text("+0.5с", maxLines = 1, softWrap = false)
                                                }
                                                OutlinedButton(
                                                    onClick = {
                                                        touchOsd(true)
                                                        subtitleOffsetMs = 0L
                                                        activeExternalSubUri = baseUri
                                                        applyExternalSubtitle(baseUri)
                                                    },
                                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                                ) {
                                                    Text("Сброс", maxLines = 1, softWrap = false)
                                                }
                                            }
                                        }
                                    }
                                }

                                if (cardId > 0) {
                                    item("online_subtitles_header") {
                                        Column(
                                            modifier = Modifier.padding(top = 6.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text(
                                                text = strings.onlineSubtitles,
                                                style = MaterialTheme.typography.labelLarge,
                                                color = Color.White.copy(alpha = 0.78f)
                                            )
                                            Button(
                                                onClick = {
                                                    if (onlineSubsLoading) return@Button
                                                    touchOsd(true)
                                                    scope.launch {
                                                        onlineSubsLoading = true
                                                        onlineSubsResults = OnlineSubtitleClient.search(
                                                            tmdbId = cardId,
                                                            mediaType = mediaType,
                                                            season = currentItem.season,
                                                            episode = currentItem.episode
                                                        )
                                                        onlineSubsSearched = true
                                                        onlineSubsLoading = false
                                                    }
                                                },
                                                enabled = !onlineSubsLoading,
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Search,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Spacer(Modifier.width(8.dp))
                                                Text(
                                                    text = if (onlineSubsLoading) "Поиск субтитров..." else "Найти субтитры (Wyzie)",
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }

                                    if (onlineSubsSearched && !onlineSubsLoading && onlineSubsResults.isEmpty()) {
                                        item("online_subtitles_empty") {
                                            Text(
                                                text = "Субтитры не найдены",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = Color.White.copy(alpha = 0.68f)
                                            )
                                        }
                                    } else if (onlineSubsResults.isNotEmpty()) {
                                        items(
                                            items = onlineSubsResults.take(15),
                                            key = { "wyzie_${it.id}" }
                                        ) { sub ->
                                            val isDownloading = downloadingSubId == sub.id
                                            val isLoaded = activeOnlineSubId == sub.id
                                            val label = buildString {
                                                append(sub.displayName.ifBlank { sub.language })
                                                if (sub.language.isNotBlank()) append(" (${sub.language.uppercase()})")
                                                if (sub.isHearingImpaired) append(" [HI]")
                                                if (isDownloading) append(" • Загрузка...")
                                            }
                                            FilterChip(
                                                selected = isLoaded,
                                                enabled = downloadingSubId == null,
                                                onClick = {
                                                    touchOsd(true)
                                                    scope.launch {
                                                        downloadingSubId = sub.id
                                                        val uri = OnlineSubtitleClient.downloadToCache(context, sub)
                                                        downloadingSubId = null
                                                        if (uri != null) {
                                                            externalSubUri = uri
                                                            activeExternalSubUri = uri
                                                            activeOnlineSubId = sub.id
                                                            subtitleOffsetMs = 0L
                                                            applyExternalSubtitle(uri)
                                                            Toast.makeText(context, "Субтитры подключены", Toast.LENGTH_SHORT).show()
                                                        } else {
                                                            Toast.makeText(context, "Не удалось загрузить субтитры", Toast.LENGTH_SHORT).show()
                                                        }
                                                    }
                                                },
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Text(label, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        PlayerSideTab.EPISODES -> {
                            LazyColumn(
                                modifier = Modifier.weight(1f).fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                itemsIndexed(playlist) { index, item ->
                                    val epLabel = buildString {
                                        if (item.season > 0 && item.episode > 0) {
                                            append("S${item.season}E${item.episode} • ")
                                        }
                                        append(item.title)
                                    }
                                    FilterChip(
                                        selected = index == currentIndex,
                                        onClick = {
                                            touchOsd(true)
                                            tracker.saveOnEpisodeSwitchAsync(currentItem, player.currentPosition, player.duration)
                                            currentIndex = index
                                            activeSideTab = null
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(epLabel, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                        }

                        PlayerSideTab.SETTINGS -> {
                            LazyColumn(
                                modifier = Modifier.weight(1f).fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                item {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text(
                                            text = "Скорость воспроизведения",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = Color.White.copy(alpha = 0.75f)
                                        )
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f).forEach { spd ->
                                                FilterChip(
                                                    selected = playbackSpeed == spd,
                                                    onClick = {
                                                        touchOsd(true)
                                                        playbackSpeed = spd
                                                        player.playbackParameters = PlaybackParameters(spd)
                                                    }
                                                ) {
                                                    Text("${spd}x", maxLines = 1, softWrap = false)
                                                }
                                            }
                                        }
                                    }
                                }

                                item {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text(
                                            text = "Масштаб экрана",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = Color.White.copy(alpha = 0.75f)
                                        )
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            resizeModes.forEachIndexed { idx, (_, label) ->
                                                FilterChip(
                                                    selected = resizeModeIndex == idx,
                                                    onClick = {
                                                        touchOsd(true)
                                                        resizeModeIndex = idx
                                                    }
                                                ) {
                                                    Text(label, maxLines = 1, softWrap = false)
                                                }
                                            }
                                        }
                                    }
                                }

                                item {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        val sleepTitle = if (sleepTimerRemainingSec > 0) {
                                            "Таймер сна (осталось ${(sleepTimerRemainingSec + 59) / 60} мин)"
                                        } else {
                                            "Таймер сна"
                                        }
                                        Text(
                                            text = sleepTitle,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = Color.White.copy(alpha = 0.75f)
                                        )
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            listOf(0 to "Выкл", 15 to "15м", 30 to "30м", 45 to "45м", 60 to "60м").forEach { (mins, label) ->
                                                val selected = (mins == 0 && sleepTimerRemainingSec == 0) ||
                                                    (mins > 0 && sleepTimerRemainingSec in ((mins - 1) * 60 + 1)..(mins * 60))
                                                FilterChip(
                                                    selected = selected,
                                                    onClick = {
                                                        touchOsd(true)
                                                        sleepTimerRemainingSec = mins * 60
                                                    }
                                                ) {
                                                    Text(label, maxLines = 1, softWrap = false)
                                                }
                                            }
                                        }
                                    }
                                }

                                item {
                                    OutlinedButton(
                                        onClick = {
                                            activeSideTab = null
                                            launchExternalPlayer()
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.OpenInNew,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text("Внешний плеер", maxLines = 1, softWrap = false)
                                    }
                                }

                                item {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        colors = SurfaceDefaults.colors(containerColor = Color.White.copy(alpha = 0.08f)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(14.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = "Статус вывода",
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.SemiBold,
                                                color = Color.White
                                            )
                                            val afrSummary = when {
                                                !settings.afrEnabled -> "AFR: Выключен"
                                                activeAfrHz != null -> String.format(Locale.US, "AFR: Активен (%.2f Hz)", activeAfrHz)
                                                else -> "AFR: Авто (ожидание/совпадает)"
                                            }
                                            val hdmiSummary = if (settings.hdmiPassthroughEnabled) {
                                                "HDMI Passthrough: Включён (bitstream)"
                                            } else {
                                                "HDMI Passthrough: Выключен (PCM)"
                                            }
                                            Text(
                                                text = afrSummary,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = Color.White.copy(alpha = 0.85f)
                                            )
                                            Text(
                                                text = hdmiSummary,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = Color.White.copy(alpha = 0.85f)
                                            )
                                            val videoFmt = player.videoFormat
                                            if (videoFmt != null && videoFmt.width > 0 && videoFmt.height > 0) {
                                                val fpsText = videoFmt.frameRate
                                                    .takeIf { it.isFinite() && it > 0f }
                                                    ?.let { String.format(Locale.US, " • %.2f fps", it) }
                                                    .orEmpty()
                                                Text(
                                                    text = "Видео: ${videoFmt.width}×${videoFmt.height}$fpsText",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = Color.White.copy(alpha = 0.72f)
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
        }

        // TV-native Resume Prompt overlay (no Material3 AlertDialog)
        resumePromptPos?.takeIf { playerError == null }?.let { pos ->
            BackHandler(enabled = true) {
                resumePromptPos = null
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.55f)),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    colors = SurfaceDefaults.colors(containerColor = Color(0xF0101219)),
                    modifier = Modifier.padding(32.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(28.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "Продолжить просмотр?",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Text(
                            text = "Сохранённая позиция: ${PrismPlayerHelpers.formatDurationMs(pos)}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.82f)
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Button(
                                onClick = {
                                    player.seekTo(pos)
                                    resumePromptPos = null
                                },
                                modifier = Modifier.focusRequester(resumeConfirmFocusRequester)
                            ) {
                                Text("Продолжить")
                            }
                            OutlinedButton(
                                onClick = {
                                    player.seekTo(0L)
                                    resumePromptPos = null
                                }
                            ) {
                                Text("С начала")
                            }
                        }
                    }
                }
            }
        }

        // Error overlay always above OSD and side sheet so Retry/External/Back stay reachable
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
}
