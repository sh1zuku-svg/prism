package com.lampa.nativeapp.ui.screens

import android.app.Activity
import android.app.PictureInPictureParams
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Base64
import android.util.Rational
import android.util.TypedValue
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.BrightnessHigh
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.util.Consumer
import androidx.core.app.PictureInPictureModeChangedInfo
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.session.MediaSession
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView
import com.lampa.nativeapp.AppContainer
import com.lampa.nativeapp.PlaybackEpisodeItem
import com.lampa.nativeapp.data.model.AppSettings
import com.lampa.nativeapp.data.model.MediaType
import com.lampa.nativeapp.data.model.ResumeMode
import com.lampa.nativeapp.data.remote.MediaDownloadHelper
import com.lampa.nativeapp.data.remote.TorrServerClient
import com.lampa.nativeapp.data.remote.TorrentTitleParser
import com.lampa.nativeapp.player.CleanGainAudioProcessor
import com.lampa.nativeapp.ui.components.LoadingCenter
import com.lampa.nativeapp.ui.i18n.LocalStrings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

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
    val lifecycleOwner = LocalLifecycleOwner.current
    val configuration = LocalConfiguration.current
    val activity = remember(context, view) {
        generateSequence(view.context) { (it as? ContextWrapper)?.baseContext }
            .filterIsInstance<Activity>()
            .firstOrNull()
            ?: generateSequence(context) { (it as? ContextWrapper)?.baseContext }
                .filterIsInstance<Activity>()
                .firstOrNull()
    }
    val initialWindowBrightness = remember(activity) {
        activity?.window?.attributes?.screenBrightness
            ?: WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
    }
    var playerBrightness by remember { mutableStateOf<Float?>(null) }

    fun applyWindowBrightness(value: Float) {
        activity?.window?.let { w ->
            val lp = w.attributes
            if (lp.screenBrightness != value) {
                lp.screenBrightness = value
                w.attributes = lp
            }
        }
    }

    val loadedSettings by produceState<AppSettings?>(initialValue = null, streamUrl) {
        value = container.settingsRepository.currentSettings()
    }

    val queueContext = remember(streamUrl) { container.activePlaybackQueue }
    val queueItems = remember(queueContext, streamUrl, title, season, episode) {
        val items = queueContext?.items.orEmpty()
        if (items.isNotEmpty()) items
        else listOf(PlaybackEpisodeItem(title = title, streamUrl = streamUrl, season = season, episode = episode))
    }
    var activeQueueIdx by remember(queueContext, streamUrl) {
        val idx = queueContext?.currentIndex?.takeIf { it in queueItems.indices }
            ?: queueItems.indexOfFirst { it.streamUrl == streamUrl }.takeIf { it >= 0 }
            ?: 0
        mutableIntStateOf(idx)
    }

    val currentItem = queueItems.getOrElse(activeQueueIdx) {
        PlaybackEpisodeItem(title = title, streamUrl = streamUrl, season = season, episode = episode)
    }
    val latestCurrentItem by rememberUpdatedState(currentItem)

    var isInPipMode by remember {
        mutableStateOf(
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && activity?.isInPictureInPictureMode == true
        )
    }

    // Track player lifecycle for PiP, orientation, brightness restoration, keep-screen-on, and immersive bars
    DisposableEffect(view, activity) {
        container.isInPlayerScreen = true
        view.keepScreenOn = true
        val compActivity = activity as? ComponentActivity
        val pipListener = Consumer<PictureInPictureModeChangedInfo> { info ->
            isInPipMode = info.isInPictureInPictureMode
            if (info.isInPictureInPictureMode) {
                applyWindowBrightness(initialWindowBrightness)
            } else {
                playerBrightness?.let { applyWindowBrightness(it) }
            }
        }
        compActivity?.addOnPictureInPictureModeChangedListener(pipListener)

        val window = activity?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller?.hide(WindowInsetsCompat.Type.systemBars())

        onDispose {
            container.isInPlayerScreen = false
            container.activePlaybackQueue = null
            view.keepScreenOn = false
            compActivity?.removeOnPictureInPictureModeChangedListener(pipListener)
            applyWindowBrightness(initialWindowBrightness)
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            controller?.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    LaunchedEffect(loadedSettings?.playerAutoLandscape, activity) {
        if (loadedSettings?.playerAutoLandscape == true && activity != null) {
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        }
    }

    val settings = loadedSettings
    if (settings == null) {
        Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
            LoadingCenter("Подготовка плеера...")
        }
        return
    }

    val strings = LocalStrings.current
    var showControls by remember { mutableStateOf(true) }
    var isControlsLocked by remember { mutableStateOf(false) }
    var isPlaying by remember { mutableStateOf(true) }
    var isBuffering by remember { mutableStateOf(true) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var resizeMode by remember { mutableIntStateOf(AspectRatioFrameLayout.RESIZE_MODE_FIT) }
    var playbackSpeed by remember { mutableFloatStateOf(1.0f) }
    var isHolding2x by remember { mutableStateOf(false) }
    var audioBoostDb by remember { mutableFloatStateOf(0f) }
    val cleanGainProcessor = remember { CleanGainAudioProcessor() }
    var externalSubtitleUri by remember(currentItem.streamUrl) { mutableStateOf<Uri?>(null) }
    var pendingSubSeekMs by remember(currentItem.streamUrl) { mutableLongStateOf(0L) }
    var playerError by remember { mutableStateOf<String?>(null) }
    var nextCountdownSec by remember { mutableStateOf<Int?>(null) }

    var showSpeedMenu by remember { mutableStateOf(false) }
    var showAudioDialog by remember { mutableStateOf(false) }
    var showSubtitleDialog by remember { mutableStateOf(false) }
    var showEpisodesDialog by remember { mutableStateOf(false) }
    var showPcCastDialog by remember { mutableStateOf(false) }
    var showOnlineSubsDialog by remember { mutableStateOf(false) }
    var resumePromptPosMs by remember { mutableStateOf<Long?>(null) }
    var externalPlayerError by remember { mutableStateOf(false) }

    // Gesture & Telemetry HUD state
    var playerSize by remember { mutableStateOf(IntSize.Zero) }
    var hudFeedbackText by remember { mutableStateOf<String?>(null) }
    var hudFeedbackIsVolume by remember { mutableStateOf(false) }
    var hudFeedbackIsBrightness by remember { mutableStateOf(false) }
    var liveStats by remember { mutableStateOf<TorrServerClient.TorrServerLiveStats?>(null) }
    var audioUnsupportedMsg by remember { mutableStateOf<String?>(null) }

    val exoPlayer = remember(
        settings.torrserverAuthEnabled,
        settings.torrserverLogin,
        settings.torrserverPassword,
        settings.tmdbLanguage
    ) {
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

        val renderersFactory = object : DefaultRenderersFactory(context) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink {
                return DefaultAudioSink.Builder(context)
                    .setEnableFloatOutput(enableFloatOutput)
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    .setAudioProcessors(arrayOf(cleanGainProcessor))
                    .build()
            }
        }.setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER)

        val trackSelector = DefaultTrackSelector(context).apply {
            parameters = buildUponParameters()
                .setPreferredAudioLanguage(settings.tmdbLanguage.ifBlank { "ru" })
                .setAllowAudioMixedMimeTypeAdaptiveness(true)
                .setAllowAudioMixedChannelCountAdaptiveness(true)
                .setExceedAudioConstraintsIfNecessary(true)
                .build()
        }

        val audioAttrs = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()

        val dataSourceFactory = DefaultDataSource.Factory(context, httpFactory)

        ExoPlayer.Builder(context, renderersFactory)
            .setTrackSelector(trackSelector)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
            .setAudioAttributes(audioAttrs, true)
            .build().apply {
                volume = 1.0f
            }
    }

    val subtitlePickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            pendingSubSeekMs = exoPlayer.currentPosition.coerceAtLeast(0L)
            externalSubtitleUri = uri
        }
    }

    LaunchedEffect(audioBoostDb) {
        cleanGainProcessor.boostDb = audioBoostDb
    }

    LaunchedEffect(showAudioDialog, showSubtitleDialog, showEpisodesDialog, showSpeedMenu, isInPipMode) {
        if (!showAudioDialog && !showSubtitleDialog && !showEpisodesDialog && !showSpeedMenu && !isInPipMode) {
            activity?.window?.let { WindowCompat.getInsetsController(it, view) }
                ?.hide(WindowInsetsCompat.Type.systemBars())
        }
    }

    DisposableEffect(lifecycleOwner, exoPlayer, activity) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> {
                    if (!isInPipMode) {
                        applyWindowBrightness(initialWindowBrightness)
                    }
                }
                Lifecycle.Event.ON_STOP -> {
                    applyWindowBrightness(initialWindowBrightness)
                    if (!isInPipMode) {
                        exoPlayer.pause()
                    }
                }
                Lifecycle.Event.ON_RESUME -> {
                    if (!isInPipMode) {
                        playerBrightness?.let { applyWindowBrightness(it) }
                        activity?.window?.let { WindowCompat.getInsetsController(it, view) }
                            ?.hide(WindowInsetsCompat.Type.systemBars())
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Load active item when episode index or external subtitle changes
    LaunchedEffect(exoPlayer, currentItem.streamUrl, externalSubtitleUri) {
        playerError = null
        audioUnsupportedMsg = null
        nextCountdownSec = null
        isBuffering = true
        val itemBuilder = MediaItem.Builder()
            .setUri(currentItem.streamUrl)
            .setMediaMetadata(MediaMetadata.Builder().setTitle(currentItem.title).build())
        externalSubtitleUri?.let { subUri ->
            val pathLower = subUri.toString().lowercase()
            val mime = when {
                ".vtt" in pathLower -> MimeTypes.TEXT_VTT
                ".ass" in pathLower || ".ssa" in pathLower -> MimeTypes.TEXT_SSA
                else -> MimeTypes.APPLICATION_SUBRIP
            }
            val subCfg = MediaItem.SubtitleConfiguration.Builder(subUri)
                .setMimeType(mime)
                .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                .build()
            itemBuilder.setSubtitleConfigurations(listOf(subCfg))
        }
        exoPlayer.setMediaItem(itemBuilder.build())
        exoPlayer.prepare()
        if (pendingSubSeekMs > 0L) {
            exoPlayer.seekTo(pendingSubSeekMs)
            pendingSubSeekMs = 0L
        }
        exoPlayer.playWhenReady = true
        if (!queueContext?.torrHash.isNullOrBlank() && currentItem.fileIndex >= 0) {
            container.torrServer.markViewed(queueContext!!.torrHash, currentItem.fileIndex)
            container.torrServer.preload(queueContext.torrHash, currentItem.fileIndex)
        }
    }

    fun switchToEpisode(newIndex: Int) {
        if (newIndex !in queueItems.indices) return
        val curPos = exoPlayer.currentPosition.coerceAtLeast(0L)
        val curDur = exoPlayer.duration.coerceAtLeast(0L)
        val prevItem = currentItem
        if (cardId > 0 && curDur > 0L) {
            CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                container.repository.saveTimeline(cardId, mediaType, prevItem.season, prevItem.episode, curPos, curDur)
            }
        }
        nextCountdownSec = null
        activeQueueIdx = newIndex
    }

    // MediaSession + Player listener + safe release
    DisposableEffect(exoPlayer) {
        val mediaSession = runCatching {
            MediaSession.Builder(context, exoPlayer).build()
        }.getOrNull()

        val listener = object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                isBuffering = false
                playerError = error.localizedMessage ?: "Ошибка воспроизведения (${error.errorCodeName})"
            }

            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onTracksChanged(tracks: Tracks) {
                val audioGroups = tracks.groups.filter { it.type == C.TRACK_TYPE_AUDIO }
                if (audioGroups.isNotEmpty() && audioGroups.none { it.isSupported }) {
                    val mime = audioGroups.firstOrNull()?.getTrackFormat(0)?.sampleMimeType ?: "неизвестный"
                    audioUnsupportedMsg = "Аудиокодек ($mime) не поддерживается — попробуйте внешний плеер"
                } else {
                    audioUnsupportedMsg = null
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering = playbackState == Player.STATE_BUFFERING
                if (playbackState == Player.STATE_ENDED &&
                    settings.autoPlayNextEpisode &&
                    activeQueueIdx + 1 < queueItems.size
                ) {
                    nextCountdownSec = 5
                }
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            val finalPos = exoPlayer.currentPosition.coerceAtLeast(0L)
            val finalDur = exoPlayer.duration.coerceAtLeast(0L)
            val closingItem = latestCurrentItem
            if (cardId > 0 && finalDur > 0L) {
                CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                    container.repository.saveTimeline(
                        cardId, mediaType, closingItem.season, closingItem.episode, finalPos, finalDur
                    )
                }
            }
            mediaSession?.release()
            exoPlayer.release()
        }
    }

    // Auto-advance countdown on episode end
    LaunchedEffect(nextCountdownSec) {
        val sec = nextCountdownSec ?: return@LaunchedEffect
        if (sec <= 0) {
            switchToEpisode(activeQueueIdx + 1)
        } else {
            delay(1000L)
            if (nextCountdownSec != null) {
                nextCountdownSec = sec - 1
            }
        }
    }

    // Resume saved timeline per episode
    LaunchedEffect(cardId, currentItem.season, currentItem.episode, settings.resumeMode) {
        if (cardId > 0) {
            val key = container.repository.timelineKey(cardId, mediaType, currentItem.season, currentItem.episode)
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

    // Position ticker + periodic timeline save + TorrServer live stats when buffering
    LaunchedEffect(exoPlayer, activeQueueIdx) {
        var tick = 0
        val hash = queueContext?.torrHash.orEmpty()
        while (true) {
            isPlaying = exoPlayer.isPlaying
            positionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
            durationMs = exoPlayer.duration.coerceAtLeast(0L)
            tick++
            if (tick % 5 == 0 && cardId > 0 && durationMs > 0L) {
                container.repository.saveTimeline(
                    cardId, mediaType, currentItem.season, currentItem.episode, positionMs, durationMs
                )
            }
            if (hash.isNotBlank() && (isBuffering || tick % 2 == 0)) {
                liveStats = container.torrServer.getTorrentLiveStats(hash)
            }
            delay(1000L)
        }
    }

    // Auto-hide controls after 4 seconds while playing
    LaunchedEffect(showControls, isPlaying, isControlsLocked) {
        if (showControls && isPlaying && !isControlsLocked && !showSpeedMenu) {
            delay(4000L)
            showControls = false
        }
    }

    // Auto-clear gesture HUD banner
    LaunchedEffect(hudFeedbackText) {
        if (hudFeedbackText != null) {
            delay(1100L)
            hudFeedbackText = null
            hudFeedbackIsBrightness = false
            hudFeedbackIsVolume = false
        }
    }

    fun openExternalPlayer() {
        exoPlayer.pause()
        container.suppressAutoPipOnce = true
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(Uri.parse(currentItem.streamUrl), "video/*")
            if (settings.externalPlayerPackage.isNotBlank()) {
                setPackage(settings.externalPlayerPackage)
            }
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
            .onFailure {
                container.suppressAutoPipOnce = false
                externalPlayerError = true
            }
    }

    fun castStreamToTv() {
        exoPlayer.pause()
        container.suppressAutoPipOnce = true
        val viewIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(Uri.parse(currentItem.streamUrl), "video/*")
            putExtra("title", currentItem.title)
        }
        val chooser = Intent.createChooser(viewIntent, strings.castToTv).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(chooser) }
            .onFailure {
                container.suppressAutoPipOnce = false
                Toast.makeText(context, strings.castToTv, Toast.LENGTH_SHORT).show()
            }
    }

    fun enterPip() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            activity != null &&
            context.packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)
        ) {
            val params = PictureInPictureParams.Builder()
                .setAspectRatio(Rational(16, 9))
                .build()
            runCatching { activity.enterPictureInPictureMode(params) }
        }
    }

    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val maxVolume = remember { audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .onSizeChanged { playerSize = it }
            .pointerInput(isControlsLocked, settings.playerGesturesEnabled, settings.rewindSeconds, activeQueueIdx, playbackSpeed) {
                detectTapGestures(
                    onPress = {
                        tryAwaitRelease()
                        if (isHolding2x) {
                            isHolding2x = false
                            exoPlayer.setPlaybackSpeed(playbackSpeed)
                        }
                    },
                    onLongPress = {
                        if (!isControlsLocked && settings.playerGesturesEnabled) {
                            isHolding2x = true
                            exoPlayer.setPlaybackSpeed(2.0f)
                        }
                    },
                    onTap = { showControls = !showControls },
                    onDoubleTap = { offset ->
                        if (isControlsLocked || !settings.playerGesturesEnabled || playerSize.width <= 0) {
                            showControls = !showControls
                            return@detectTapGestures
                        }
                        val stepMs = settings.rewindSeconds * 1000L
                        if (offset.x < playerSize.width / 2f) {
                            exoPlayer.seekTo((exoPlayer.currentPosition - stepMs).coerceAtLeast(0L))
                            hudFeedbackIsVolume = false
                            hudFeedbackIsBrightness = false
                            hudFeedbackText = "⏪ -${settings.rewindSeconds}с"
                        } else {
                            val dur = exoPlayer.duration.takeIf { it > 0 } ?: Long.MAX_VALUE
                            exoPlayer.seekTo((exoPlayer.currentPosition + stepMs).coerceAtMost(dur))
                            hudFeedbackIsVolume = false
                            hudFeedbackIsBrightness = false
                            hudFeedbackText = "⏩ +${settings.rewindSeconds}с"
                        }
                    }
                )
            }
            .pointerInput(isControlsLocked, settings.playerGesturesEnabled, playerSize) {
                var gestureMode = 0 // 0=none, 1=horizontal, 2=left-brightness, 3=right-volume
                var dragStartX = 0f
                var totalDeltaX = 0f
                var totalDeltaY = 0f
                var startPosMs = 0L
                var startBrightness = 0.5f
                var startVolume = 0f

                detectDragGestures(
                    onDragStart = { startOffset ->
                        if (isControlsLocked || !settings.playerGesturesEnabled || playerSize.width <= 0 || isHolding2x) {
                            gestureMode = -1
                            return@detectDragGestures
                        }
                        gestureMode = 0
                        dragStartX = startOffset.x
                        totalDeltaX = 0f
                        totalDeltaY = 0f
                        startPosMs = exoPlayer.currentPosition.coerceAtLeast(0L)
                        val curBright = activity?.window?.attributes?.screenBrightness ?: -1f
                        startBrightness = if (curBright < 0f) {
                            playerBrightness ?: (runCatching {
                                Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS) / 255f
                            }.getOrNull() ?: 0.5f).coerceIn(0.05f, 1.0f)
                        } else {
                            curBright
                        }
                        startVolume = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat()
                    },
                    onDrag = { change, dragAmount ->
                        if (gestureMode == -1) return@detectDragGestures
                        change.consume()
                        totalDeltaX += dragAmount.x
                        totalDeltaY += dragAmount.y

                        if (gestureMode == 0 && (abs(totalDeltaX) > 20f || abs(totalDeltaY) > 20f)) {
                            gestureMode = when {
                                abs(totalDeltaX) > abs(totalDeltaY) -> 1
                                dragStartX < playerSize.width / 2f -> 2
                                else -> 3
                            }
                        }

                        when (gestureMode) {
                            1 -> {
                                val dur = exoPlayer.duration.coerceAtLeast(0L)
                                if (dur > 0L) {
                                    val deltaSec = (totalDeltaX / 12f).toLong()
                                    val previewPos = (startPosMs + deltaSec * 1000L).coerceIn(0L, dur)
                                    val sign = if (deltaSec >= 0) "+" else ""
                                    hudFeedbackIsBrightness = false
                                    hudFeedbackIsVolume = false
                                    hudFeedbackText = "${formatTime(previewPos)} ($sign${deltaSec}с)"
                                }
                            }
                            2 -> {
                                val norm = (-totalDeltaY / playerSize.height.coerceAtLeast(1) * 1.4f)
                                val nextBright = (startBrightness + norm).coerceIn(0.02f, 1.0f)
                                playerBrightness = nextBright
                                applyWindowBrightness(nextBright)
                                hudFeedbackIsBrightness = true
                                hudFeedbackIsVolume = false
                                hudFeedbackText = "Яркость ${(nextBright * 100).roundToInt()}%"
                            }
                            3 -> {
                                val norm = (-totalDeltaY / playerSize.height.coerceAtLeast(1) * maxVolume * 1.4f)
                                val nextVol = (startVolume + norm).roundToInt().coerceIn(0, maxVolume)
                                audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, nextVol, 0)
                                val pct = ((nextVol.toFloat() / maxVolume.toFloat()) * 100f).roundToInt()
                                hudFeedbackIsVolume = true
                                hudFeedbackIsBrightness = false
                                hudFeedbackText = "Громкость $pct%"
                            }
                        }
                    },
                    onDragEnd = {
                        if (gestureMode == 1) {
                            val dur = exoPlayer.duration.coerceAtLeast(0L)
                            if (dur > 0L) {
                                val deltaMs = (totalDeltaX / 12f).toLong() * 1000L
                                exoPlayer.seekTo((startPosMs + deltaMs).coerceIn(0L, dur))
                            }
                        }
                        gestureMode = 0
                    },
                    onDragCancel = { gestureMode = 0 }
                )
            }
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
            update = { pv ->
                pv.resizeMode = resizeMode
                pv.subtitleView?.apply {
                    setFixedTextSize(TypedValue.COMPLEX_UNIT_SP, settings.subtitlesSizeSp.toFloat())
                    val bgColor = if (settings.subtitlesBackground) 0x99000000.toInt() else android.graphics.Color.TRANSPARENT
                    setStyle(
                        CaptionStyleCompat(
                            android.graphics.Color.WHITE,
                            bgColor,
                            android.graphics.Color.TRANSPARENT,
                            CaptionStyleCompat.EDGE_TYPE_OUTLINE,
                            android.graphics.Color.BLACK,
                            null
                        )
                    )
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        if (!isInPipMode && isHolding2x) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.92f),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 24.dp)
            ) {
                Text(
                    strings.hold2xBadge,
                    color = MaterialTheme.colorScheme.onPrimary,
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                )
            }
        }

        // Buffering & TorrServer Telemetry badge (hidden in PiP)
        if (!isInPipMode && isBuffering && playerError == null) {
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                liveStats?.let { stats ->
                    val hasStats = stats.downloadSpeedBytesPerSec > 0L ||
                        stats.activePeers > 0 ||
                        stats.preloadSize > 0L ||
                        stats.statString.isNotBlank()
                    if (hasStats) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color.Black.copy(alpha = 0.72f)
                        ) {
                            Column(
                                modifier = Modifier
                                    .widthIn(min = 210.dp, max = 300.dp)
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                if (stats.preloadSize > 0L) {
                                    LinearProgressIndicator(
                                        progress = { stats.preloadFraction },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(5.dp)
                                            .clip(RoundedCornerShape(3.dp)),
                                        color = MaterialTheme.colorScheme.primary,
                                        trackColor = Color.White.copy(alpha = 0.2f)
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "${stats.preloadPercent}%",
                                            color = MaterialTheme.colorScheme.primary,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = "${TorrentTitleParser.formatBytes(stats.preloadedBytes)} / ${TorrentTitleParser.formatBytes(stats.preloadSize)}",
                                            color = Color.White.copy(alpha = 0.85f),
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    }
                                }
                                Text(
                                    text = "↓ ${TorrentTitleParser.formatBytes(stats.downloadSpeedBytesPerSec)}/с • ${strings.torrentPeersLabel}: ${stats.activePeers}/${stats.totalPeers} • ${strings.torrentSeedersLabel}: ${stats.connectedSeeders}",
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        }
                    }
                }
            }
        }

        // Gesture feedback HUD pill
        if (!isInPipMode) {
            hudFeedbackText?.let { msg ->
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color.Black.copy(alpha = 0.72f),
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 72.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (hudFeedbackIsBrightness) {
                            Icon(Icons.Rounded.BrightnessHigh, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                        } else if (hudFeedbackIsVolume) {
                            Icon(Icons.Rounded.VolumeUp, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                        }
                        Text(msg, color = Color.White, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
            audioUnsupportedMsg?.let { msg ->
                Surface(
                    onClick = { openExternalPlayer() },
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.92f),
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 64.dp)
                ) {
                    Text(
                        text = msg,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                    )
                }
            }
        }

        // Locked Screen Mini-HUD
        if (!isInPipMode && isControlsLocked && showControls) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = Color.Black.copy(alpha = 0.7f),
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 24.dp)
                    .clickable { isControlsLocked = false }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Rounded.Lock, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                    Text("Разблокировать", color = Color.White, style = MaterialTheme.typography.labelMedium)
                }
            }
        }

        // Main Player HUD (hidden in PiP or when locked)
        AnimatedVisibility(
            visible = !isInPipMode && !isControlsLocked && (showControls || playerError != null || nextCountdownSec != null),
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.45f))
                    .systemBarsPadding()
                    .displayCutoutPadding()
                    .padding(14.dp)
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
                            currentItem.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(modifier = Modifier.horizontalScroll(androidx.compose.foundation.rememberScrollState())) {
                        if (queueItems.size > 1) {
                            IconButton(onClick = { showEpisodesDialog = true }) {
                                Icon(Icons.Rounded.PlaylistPlay, contentDescription = "Серии", tint = Color.White)
                            }
                        }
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
                                listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f).forEach { spd ->
                                    DropdownMenuItem(
                                        text = { Text(if (spd == playbackSpeed) "✓ ${spd}x" else "${spd}x") },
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
                            val (nextMode, label) = when (resizeMode) {
                                AspectRatioFrameLayout.RESIZE_MODE_FIT -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM to "Zoom / Crop"
                                AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_FILL to "Fill"
                                AspectRatioFrameLayout.RESIZE_MODE_FILL -> AspectRatioFrameLayout.RESIZE_MODE_FIXED_WIDTH to "16:9 Width"
                                else -> AspectRatioFrameLayout.RESIZE_MODE_FIT to "Fit"
                            }
                            resizeMode = nextMode
                            hudFeedbackIsVolume = false
                            hudFeedbackIsBrightness = false
                            hudFeedbackText = "${strings.aspectMode}: $label"
                        }) {
                            Icon(Icons.Rounded.AspectRatio, contentDescription = strings.aspectMode, tint = Color.White)
                        }
                        IconButton(onClick = { showPcCastDialog = true }) {
                            Icon(Icons.Rounded.Computer, contentDescription = "Отправить на ПК", tint = Color.White)
                        }
                        IconButton(onClick = { castStreamToTv() }) {
                            Icon(Icons.Rounded.Cast, contentDescription = strings.castToTv, tint = Color.White)
                        }
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                            context.packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)
                        ) {
                            IconButton(onClick = { enterPip() }) {
                                Icon(Icons.Rounded.PictureInPictureAlt, contentDescription = "PiP", tint = Color.White)
                            }
                        }
                        IconButton(onClick = {
                            activity?.let { act ->
                                val isPortrait = configuration.orientation == Configuration.ORIENTATION_PORTRAIT
                                act.requestedOrientation = if (isPortrait) {
                                    ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                                } else {
                                    ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
                                }
                            }
                        }) {
                            Icon(Icons.Rounded.ScreenRotation, contentDescription = "Повернуть", tint = Color.White)
                        }
                        IconButton(onClick = {
                            CoroutineScope(SupervisorJob() + Dispatchers.Main).launch {
                                container.downloadManager.enqueue(
                                    com.lampa.nativeapp.data.remote.DownloadRequest(
                                        url = currentItem.streamUrl,
                                        title = currentItem.title,
                                        sourceType = if (!queueContext?.torrHash.isNullOrBlank()) "TORRENT" else "ONLINE",
                                        cardId = cardId,
                                        mediaType = mediaType,
                                        season = currentItem.season,
                                        episode = currentItem.episode,
                                        torrHash = queueContext?.torrHash.orEmpty(),
                                        torrFileId = currentItem.fileIndex
                                    )
                                ).onSuccess {
                                    Toast.makeText(context, "Добавлено в менеджер загрузок", Toast.LENGTH_SHORT).show()
                                }.onFailure { err ->
                                    Toast.makeText(context, err.localizedMessage ?: "Ошибка загрузки", Toast.LENGTH_SHORT).show()
                                }
                            }
                        }) {
                            Icon(Icons.Rounded.Download, contentDescription = "Скачать", tint = Color.White)
                        }
                        IconButton(onClick = { isControlsLocked = true }) {
                            Icon(Icons.Rounded.LockOpen, contentDescription = "Блокировать", tint = Color.White)
                        }
                        IconButton(onClick = { openExternalPlayer() }) {
                            Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = "Внешний плеер", tint = Color.White)
                        }
                    }
                }

                // Error overlay, Next-Episode Countdown, or Center Play/Pause
                val err = playerError
                val countdown = nextCountdownSec
                when {
                    err != null -> {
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
                    }
                    countdown != null && activeQueueIdx + 1 < queueItems.size -> {
                        val nextItem = queueItems[activeQueueIdx + 1]
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = Color.Black.copy(alpha = 0.8f),
                            modifier = Modifier.align(Alignment.Center)
                        ) {
                            Column(
                                modifier = Modifier.padding(20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    "Следующая серия через $countdown с",
                                    color = Color.White,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    nextItem.title,
                                    color = Color.White.copy(alpha = 0.8f),
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Button(onClick = { switchToEpisode(activeQueueIdx + 1) }) {
                                        Text("Смотреть сейчас")
                                    }
                                    OutlinedButton(onClick = { nextCountdownSec = null }) {
                                        Text("Отмена")
                                    }
                                }
                            }
                        }
                    }
                    else -> {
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
                            IconButton(onClick = {
                                val dur = exoPlayer.duration.takeIf { it > 0L } ?: Long.MAX_VALUE
                                exoPlayer.seekTo((exoPlayer.currentPosition + stepMs).coerceAtMost(dur))
                            }) {
                                Icon(Icons.Rounded.Forward10, contentDescription = "Вперёд", tint = Color.White, modifier = Modifier.size(38.dp))
                            }
                        }
                    }
                }

                // Bottom Scrubber + Next Episode chip
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            onClick = {
                                val dur = exoPlayer.duration.takeIf { it > 0L } ?: Long.MAX_VALUE
                                exoPlayer.seekTo((exoPlayer.currentPosition + 85_000L).coerceAtMost(dur))
                                hudFeedbackIsVolume = false
                                hudFeedbackIsBrightness = false
                                hudFeedbackText = strings.skipIntro85
                            },
                            shape = RoundedCornerShape(16.dp),
                            color = Color.White.copy(alpha = 0.2f)
                        ) {
                            Text(
                                strings.skipIntro85,
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                        if (activeQueueIdx + 1 < queueItems.size) {
                            val nearEnd = durationMs > 30_000L && (durationMs - positionMs) <= 30_000L
                            Surface(
                                onClick = { switchToEpisode(activeQueueIdx + 1) },
                                shape = RoundedCornerShape(16.dp),
                                color = if (nearEnd) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.2f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        strings.nextEpisode,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (nearEnd) MaterialTheme.colorScheme.onPrimary else Color.White
                                    )
                                    Icon(
                                        Icons.Rounded.SkipNext,
                                        contentDescription = null,
                                        tint = if (nearEnd) MaterialTheme.colorScheme.onPrimary else Color.White,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(4.dp))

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
                        val statsText = liveStats?.takeIf { it.downloadSpeedBytesPerSec > 0L }?.let {
                            " • ↓ ${TorrentTitleParser.formatBytes(it.downloadSpeedBytesPerSec)}/с"
                        }.orEmpty()
                        Text("${playbackSpeed}x$statsText", color = Color.White.copy(alpha = 0.78f), style = MaterialTheme.typography.bodySmall)
                        Text(formatTime(durationMs), color = Color.White, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }

    resumePromptPosMs?.let { savedPos ->
        AlertDialog(
            onDismissRequest = { resumePromptPosMs = null },
            title = { Text(strings.resumeTitle) },
            text = { Text("${formatTime(savedPos)}") },
            confirmButton = {
                TextButton(onClick = {
                    exoPlayer.seekTo(savedPos)
                    resumePromptPosMs = null
                }) { Text(strings.resumeContinue) }
            },
            dismissButton = {
                TextButton(onClick = { resumePromptPosMs = null }) { Text(strings.resumeStartOver) }
            }
        )
    }

    if (showEpisodesDialog) {
        AlertDialog(
            onDismissRequest = { showEpisodesDialog = false },
            title = { Text("Файлы и серии (${queueItems.size})") },
            text = {
                LazyColumn(modifier = Modifier.heightIn(max = 340.dp)) {
                    itemsIndexed(queueItems) { idx, item ->
                        val active = idx == activeQueueIdx
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    showEpisodesDialog = false
                                    switchToEpisode(idx)
                                }
                                .padding(vertical = 10.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                if (active) Icons.Rounded.Check else Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                item.title,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                                color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showEpisodesDialog = false }) { Text(strings.close) }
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
            title = strings.audioTracks,
            exoPlayer = exoPlayer,
            trackType = C.TRACK_TYPE_AUDIO,
            audioBoostDb = audioBoostDb,
            onAudioBoostChange = { audioBoostDb = it },
            onDismiss = { showAudioDialog = false }
        )
    }

    if (showSubtitleDialog) {
        TrackPickerDialog(
            title = strings.subtitles,
            exoPlayer = exoPlayer,
            trackType = C.TRACK_TYPE_TEXT,
            onSearchOnlineSubtitles = {
                showSubtitleDialog = false
                showOnlineSubsDialog = true
            },
            onPickExternalSubtitle = {
                showSubtitleDialog = false
                subtitlePickerLauncher.launch(arrayOf("application/x-subrip", "text/vtt", "text/plain", "*/*"))
            },
            onDismiss = { showSubtitleDialog = false }
        )
    }

    if (showOnlineSubsDialog) {
        OnlineSubtitlePickerDialog(
            tmdbId = cardId,
            mediaType = mediaType,
            season = currentItem.season,
            episode = currentItem.episode,
            onSelect = { sub ->
                showOnlineSubsDialog = false
                CoroutineScope(SupervisorJob() + Dispatchers.Main).launch {
                    Toast.makeText(context, "Загрузка субтитров...", Toast.LENGTH_SHORT).show()
                    val uri = com.lampa.nativeapp.data.remote.OnlineSubtitleClient.downloadToCache(context, sub)
                    if (uri != null) {
                        pendingSubSeekMs = exoPlayer.currentPosition.coerceAtLeast(0L)
                        externalSubtitleUri = uri
                    } else {
                        Toast.makeText(context, "Не удалось загрузить субтитры", Toast.LENGTH_SHORT).show()
                    }
                }
            },
            onDismiss = { showOnlineSubsDialog = false }
        )
    }

    if (showPcCastDialog) {
        PcCastDialog(
            streamUrl = currentItem.streamUrl,
            title = currentItem.title,
            cardId = cardId,
            mediaType = mediaType,
            season = currentItem.season,
            episode = currentItem.episode,
            torrHash = queueContext?.torrHash.orEmpty(),
            onSent = {
                showPcCastDialog = false
                exoPlayer.pause()
                Toast.makeText(context, "Отправлено в Prism Desktop", Toast.LENGTH_SHORT).show()
            },
            onDismiss = { showPcCastDialog = false }
        )
    }
}

@kotlin.OptIn(ExperimentalLayoutApi::class)
@OptIn(UnstableApi::class)
@Composable
private fun TrackPickerDialog(
    title: String,
    exoPlayer: ExoPlayer,
    trackType: Int,
    audioBoostDb: Float = 0f,
    onAudioBoostChange: ((Float) -> Unit)? = null,
    onSearchOnlineSubtitles: (() -> Unit)? = null,
    onPickExternalSubtitle: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val strings = LocalStrings.current
    val groups = exoPlayer.currentTracks.groups.filter { it.type == trackType }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (trackType == C.TRACK_TYPE_AUDIO && onAudioBoostChange != null) {
                    Text(strings.audioBoost, style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(
                            0f to strings.audioBoostOff,
                            3f to "+3 dB",
                            6f to "+6 dB",
                            9f to "+9 dB",
                            12f to "+12 dB"
                        ).forEach { (gainDb, label) ->
                            FilterChip(
                                selected = abs(audioBoostDb - gainDb) < 0.1f,
                                onClick = { onAudioBoostChange(gainDb) },
                                label = { Text(label) }
                            )
                        }
                    }
                }
                if (trackType == C.TRACK_TYPE_TEXT && onSearchOnlineSubtitles != null) {
                    Button(
                        onClick = onSearchOnlineSubtitles,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Найти субтитры онлайн")
                    }
                }
                if (trackType == C.TRACK_TYPE_TEXT && onPickExternalSubtitle != null) {
                    OutlinedButton(
                        onClick = onPickExternalSubtitle,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(strings.loadSubtitleFile)
                    }
                }
                if (groups.isEmpty()) {
                    Text("Дорожки не найдены")
                } else {
                    var trackCounter = 0
                    groups.forEach { group ->
                        for (trackIdx in 0 until group.length) {
                            trackCounter++
                            val format = group.getTrackFormat(trackIdx)
                            val codec = format.sampleMimeType?.substringAfter('/')?.uppercase()
                            val ch = if (format.channelCount > 0) "${format.channelCount}ch" else null
                            val selected = group.isTrackSelected(trackIdx)
                            val supported = group.isTrackSupported(trackIdx)
                            val label = buildString {
                                append(
                                    listOfNotNull(
                                        format.label,
                                        format.language?.uppercase(),
                                        codec,
                                        ch
                                    ).joinToString(" • ").ifBlank { "Дорожка $trackCounter" }
                                )
                                if (!supported) append(" (не поддерживается)")
                            }
                            TextButton(
                                enabled = supported,
                                onClick = {
                                    exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                                        .buildUpon()
                                        .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, trackIdx))
                                        .build()
                                    onDismiss()
                                }
                            ) {
                                Text(if (selected) "✓ $label" else label)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(strings.close) }
        }
    )
}

@Composable
private fun OnlineSubtitlePickerDialog(
    tmdbId: Int,
    mediaType: MediaType,
    season: Int,
    episode: Int,
    onSelect: (com.lampa.nativeapp.data.remote.OnlineSubtitleItem) -> Unit,
    onDismiss: () -> Unit
) {
    var loading by remember { mutableStateOf(true) }
    var items by remember { mutableStateOf<List<com.lampa.nativeapp.data.remote.OnlineSubtitleItem>>(emptyList()) }

    LaunchedEffect(tmdbId, season, episode) {
        loading = true
        items = com.lampa.nativeapp.data.remote.OnlineSubtitleClient.search(tmdbId, mediaType, season, episode)
        loading = false
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Поиск субтитров онлайн") },
        text = {
            if (loading) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(24.dp))
                    Text("Поиск по базе TMDB...")
                }
            } else if (items.isEmpty()) {
                Text("Субтитры для этого видео не найдены.")
            } else {
                LazyColumn(modifier = Modifier.heightIn(max = 320.dp)) {
                    itemsIndexed(items.take(25)) { _, sub ->
                        TextButton(
                            onClick = { onSelect(sub) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                "[${sub.language.uppercase()}] ${sub.displayName} (${sub.format})",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.fillMaxWidth()
                            )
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

@Composable
private fun PcCastDialog(
    streamUrl: String,
    title: String,
    cardId: Int,
    mediaType: MediaType,
    season: Int,
    episode: Int,
    torrHash: String,
    onSent: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var scanning by remember { mutableStateOf(true) }
    var targets by remember { mutableStateOf<List<com.lampa.nativeapp.data.remote.LanDesktopTarget>>(emptyList()) }
    var manualIp by remember { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        scanning = true
        targets = com.lampa.nativeapp.data.remote.LanCastClient.discoverDesktops()
        scanning = false
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Отправить на ПК") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (scanning) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp))
                        Text("Поиск Prism Desktop в Wi-Fi...")
                    }
                } else if (targets.isEmpty()) {
                    Text(
                        "ПК не найден автоматически. Убедитесь, что Prism Desktop запущен в той же сети Wi-Fi, или введите IP вручную:",
                        style = MaterialTheme.typography.bodySmall
                    )
                } else {
                    targets.forEach { t ->
                        Button(
                            onClick = {
                                if (sending) return@Button
                                sending = true
                                scope.launch {
                                    val ok = com.lampa.nativeapp.data.remote.LanCastClient.sendToDesktop(
                                        t.ip, t.port, streamUrl, title, cardId, mediaType, season, episode, torrHash
                                    )
                                    sending = false
                                    if (ok) onSent() else Toast.makeText(context, "Не удалось подключиться к ПК", Toast.LENGTH_SHORT).show()
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.Computer, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("${t.name} (${t.ip})")
                        }
                    }
                }
                OutlinedTextField(
                    value = manualIp,
                    onValueChange = { manualIp = it },
                    label = { Text("IP-адрес ПК (например 192.168.1.15)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = manualIp.isNotBlank() && !sending,
                onClick = {
                    val raw = manualIp.trim()
                    val parts = raw.split(":")
                    val ip = parts[0]
                    val port = parts.getOrNull(1)?.toIntOrNull() ?: 8195
                    sending = true
                    scope.launch {
                        val ok = com.lampa.nativeapp.data.remote.LanCastClient.sendToDesktop(
                            ip, port, streamUrl, title, cardId, mediaType, season, episode, torrHash
                        )
                        sending = false
                        if (ok) onSent() else Toast.makeText(context, "Не удалось подключиться к $ip:$port", Toast.LENGTH_SHORT).show()
                    }
                }
            ) { Text("Отправить") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Отмена") }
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
