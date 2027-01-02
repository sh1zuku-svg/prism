package com.lampa.nativeapp.player

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Base64
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioCapabilities
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import com.lampa.nativeapp.data.model.AppSettings

data class PrismTrackOption(
    val group: Tracks.Group,
    val groupIndex: Int,
    val trackIndex: Int,
    val label: String,
    val isSelected: Boolean,
    val isSupported: Boolean
)

data class KnownExternalPlayer(
    val packageName: String,
    val label: String
)

object PrismExternalPlayer {
    val KNOWN_TV_PLAYERS = listOf(
        KnownExternalPlayer("", "Спрашивать каждый раз"),
        KnownExternalPlayer("net.gtvbox.videoplayer", "Vimu Media Player"),
        KnownExternalPlayer("org.xbmc.kodi", "Kodi"),
        KnownExternalPlayer("org.courville.nova", "Nova Video Player"),
        KnownExternalPlayer("com.mxtech.videoplayer.pro", "MX Player Pro"),
        KnownExternalPlayer("com.mxtech.videoplayer.ad", "MX Player"),
        KnownExternalPlayer("org.videolan.vlc", "VLC"),
        KnownExternalPlayer("com.brouken.player", "Just (Video) Player")
    )

    fun launch(
        context: Context,
        streamUrl: String,
        title: String,
        settings: AppSettings,
        positionMs: Long = 0L,
        externalSubtitleUri: Uri? = null,
        packageOverride: String? = null
    ): Result<Unit> = runCatching {
        val headers = PrismExoPlayerFactory.buildAuthHeaders(settings)
        val headerArray = headers.entries.flatMap { listOf(it.key, it.value) }.toTypedArray()

        fun buildIntent(targetPkg: String?): Intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(Uri.parse(streamUrl), "video/*")
            if (!targetPkg.isNullOrBlank()) {
                setPackage(targetPkg)
            }
            if (title.isNotBlank()) {
                putExtra("title", title)
            }
            if (positionMs > 0L) {
                putExtra("position", positionMs.coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
            }
            if (headerArray.isNotEmpty()) {
                putExtra("headers", headerArray)
            }
            externalSubtitleUri?.let { subUri ->
                putExtra("subs", arrayOf(subUri))
                putExtra("subs.enable", arrayOf(subUri))
            }
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }

        val chosenPackage = (packageOverride ?: settings.externalPlayerPackage).trim()
        val intent = buildIntent(chosenPackage.ifBlank { null })
        try {
            context.startActivity(intent)
        } catch (_: Exception) {
            val fallback = Intent.createChooser(buildIntent(null), title.ifBlank { "Открыть в плеере" }).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(fallback)
        }
    }
}

@OptIn(UnstableApi::class)
object PrismExoPlayerFactory {

    fun buildAuthHeaders(settings: AppSettings): Map<String, String> = buildMap {
        val (torrAuthEnabled, torrLogin, torrPassword) = settings.effectiveTorrServerAuth()
        if (torrAuthEnabled && torrLogin.isNotBlank()) {
            val raw = "$torrLogin:$torrPassword"
            val enc = Base64.encodeToString(raw.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
            put("Authorization", "Basic $enc")
        }
    }

    @Suppress("DEPRECATION")
    fun create(
        context: Context,
        settings: AppSettings,
        cleanGainProcessor: CleanGainAudioProcessor,
        handleAudioFocus: Boolean = true
    ): ExoPlayer {
        val headers = buildAuthHeaders(settings)
        val httpFactory = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setDefaultRequestProperties(headers)

        val audioAttrs = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()

        val passthrough = settings.hdmiPassthroughEnabled
        val renderersFactory = object : DefaultRenderersFactory(context) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink {
                val builder = DefaultAudioSink.Builder(context)
                    .setEnableFloatOutput(enableFloatOutput && !passthrough)
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                if (passthrough) {
                    builder.setAudioCapabilities(AudioCapabilities.getCapabilities(context))
                } else {
                    builder.setAudioProcessors(arrayOf(cleanGainProcessor))
                }
                return builder.build()
            }
        }.setExtensionRendererMode(
            if (passthrough) {
                DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON
            } else {
                DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER
            }
        )

        val trackSelector = DefaultTrackSelector(context).apply {
            parameters = buildUponParameters()
                .setPreferredAudioLanguage(settings.tmdbLanguage.ifBlank { "ru" })
                .setAllowAudioMixedMimeTypeAdaptiveness(true)
                .setAllowAudioMixedChannelCountAdaptiveness(true)
                .setAllowAudioMixedDecoderSupportAdaptiveness(true)
                .setExceedAudioConstraintsIfNecessary(true)
                .build()
        }

        val dataSourceFactory = DefaultDataSource.Factory(context, httpFactory)

        return ExoPlayer.Builder(context, renderersFactory)
            .setTrackSelector(trackSelector)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
            .setAudioAttributes(audioAttrs, handleAudioFocus)
            .build().apply {
                volume = 1.0f
            }
    }
}

@OptIn(UnstableApi::class)
object PrismPlayerHelpers {

    fun detectSubtitleMimeType(subUri: Uri): String {
        val pathLower = subUri.toString().lowercase()
        return when {
            ".vtt" in pathLower -> MimeTypes.TEXT_VTT
            ".ass" in pathLower || ".ssa" in pathLower -> MimeTypes.TEXT_SSA
            else -> MimeTypes.APPLICATION_SUBRIP
        }
    }

    fun buildMediaItem(
        streamUrl: String,
        title: String,
        externalSubtitleUri: Uri? = null
    ): MediaItem {
        val itemBuilder = MediaItem.Builder()
            .setUri(streamUrl)
            .setMediaMetadata(MediaMetadata.Builder().setTitle(title).build())
        externalSubtitleUri?.let { subUri ->
            val subCfg = MediaItem.SubtitleConfiguration.Builder(subUri)
                .setMimeType(detectSubtitleMimeType(subUri))
                .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                .build()
            itemBuilder.setSubtitleConfigurations(listOf(subCfg))
        }
        return itemBuilder.build()
    }

    fun extractTrackOptions(tracks: Tracks, trackType: Int): List<PrismTrackOption> {
        val groups = tracks.groups.filter { it.type == trackType }
        val options = mutableListOf<PrismTrackOption>()
        var trackCounter = 0
        groups.forEachIndexed { groupIdx, group ->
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
                options += PrismTrackOption(
                    group = group,
                    groupIndex = groupIdx,
                    trackIndex = trackIdx,
                    label = label,
                    isSelected = selected,
                    isSupported = supported
                )
            }
        }
        return options
    }

    fun selectTrack(player: Player, option: PrismTrackOption) {
        player.trackSelectionParameters = player.trackSelectionParameters
            .buildUpon()
            .setTrackTypeDisabled(option.group.type, false)
            .setOverrideForType(TrackSelectionOverride(option.group.mediaTrackGroup, option.trackIndex))
            .build()
    }

    fun unsupportedAudioWarning(tracks: Tracks): String? {
        val audioGroups = tracks.groups.filter { it.type == C.TRACK_TYPE_AUDIO }
        if (audioGroups.isNotEmpty() && audioGroups.none { it.isSupported }) {
            val mime = audioGroups.firstOrNull()?.getTrackFormat(0)?.sampleMimeType ?: "неизвестный"
            return "Аудиокодек ($mime) не поддерживается — попробуйте внешний плеер"
        }
        return null
    }

    fun formatDurationMs(ms: Long): String {
        val totalSec = (ms / 1000L).coerceAtLeast(0L)
        val h = totalSec / 3600
        val m = (totalSec % 3600) / 60
        val s = totalSec % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
    }
}
