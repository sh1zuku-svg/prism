package com.lampa.nativeapp.tv.channels

import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import androidx.tvprovider.media.tv.Channel
import androidx.tvprovider.media.tv.ChannelLogoUtils
import androidx.tvprovider.media.tv.PreviewProgram
import androidx.tvprovider.media.tv.TvContractCompat
import androidx.tvprovider.media.tv.WatchNextProgram
import com.lampa.nativeapp.AppContainer
import com.lampa.nativeapp.data.model.BookmarkType
import com.lampa.nativeapp.data.model.MediaItem
import com.lampa.nativeapp.data.model.MediaType
import com.lampa.nativeapp.data.remote.TmdbApi
import com.lampa.nativeapp.tv.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

object TvHomeChannelSync {
    private const val PREFS_NAME = "prism_tv_channels"
    private const val KEY_CHANNEL_ID = "continue_channel_id"
    private const val INTERNAL_CHANNEL_ID = "prism_tv_continue_watching"

    suspend fun sync(context: Context, container: AppContainer): Boolean = withContext(Dispatchers.IO) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return@withContext false
        val settings = container.settingsRepository.currentSettings()
        if (!settings.tvChannelSyncEnabled) {
            clear(context)
            return@withContext true
        }

        runCatching {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val existingChannelId = prefs.getLong(KEY_CHANNEL_ID, -1L)
            val channelId = ensureChannel(context, existingChannelId)
            if (channelId <= 0L) return@runCatching false
            prefs.edit().putLong(KEY_CHANNEL_ID, channelId).apply()

            val continueItems = container.repository.observeContinueWatching().first()
                .ifEmpty { container.repository.observeBookmarksByType(BookmarkType.HISTORY).first() }
                .take(12)

            // Replace preview programs on Prism TV Continue Watching channel
            context.contentResolver.delete(
                TvContractCompat.buildPreviewProgramsUriForChannel(channelId),
                null,
                null
            )

            continueItems.forEachIndexed { index, item ->
                val poster = TmdbApi.imageUrl(item.posterPath, "w342", settings)
                val deepLink = Uri.parse("prismtv://detail/${item.mediaType.apiValue}/${item.id}")
                val programType = if (item.mediaType == MediaType.TV) {
                    TvContractCompat.PreviewPrograms.TYPE_TV_SERIES
                } else {
                    TvContractCompat.PreviewPrograms.TYPE_MOVIE
                }

                val builder = PreviewProgram.Builder()
                    .setChannelId(channelId)
                    .setType(programType)
                    .setTitle(item.title)
                    .setDescription(item.overview.take(160))
                    .setIntentUri(deepLink)
                    .setInternalProviderId("${item.mediaType.apiValue}_${item.id}")
                    .setWeight(100 - index)
                    .setPosterArtAspectRatio(TvContractCompat.PreviewPrograms.ASPECT_RATIO_2_3)

                if (poster.isNotBlank()) {
                    builder.setPosterArtUri(Uri.parse(poster))
                }
                context.contentResolver.insert(
                    TvContractCompat.PreviewPrograms.CONTENT_URI,
                    builder.build().toContentValues()
                )
            }

            syncWatchNext(context, continueItems.take(5), settings)
            true
        }.getOrDefault(false)
    }

    private fun ensureChannel(context: Context, savedId: Long): Long {
        if (savedId > 0L) {
            val uri = TvContractCompat.buildChannelUri(savedId)
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) return savedId
            }
        }

        val channel = Channel.Builder()
            .setType(TvContractCompat.Channels.TYPE_PREVIEW)
            .setDisplayName("Prism TV")
            .setDescription("Продолжить просмотр в Prism TV")
            .setInternalProviderId(INTERNAL_CHANNEL_ID)
            .setAppLinkIntent(Intent(Intent.ACTION_VIEW, Uri.parse("prismtv://home")))
            .build()

        val insertedUri = context.contentResolver.insert(
            TvContractCompat.Channels.CONTENT_URI,
            channel.toContentValues()
        ) ?: return -1L

        val id = ContentUris.parseId(insertedUri)
        if (id > 0L) {
            runCatching {
                val bmp = BitmapFactory.decodeResource(context.resources, R.mipmap.ic_launcher)
                if (bmp != null) {
                    ChannelLogoUtils.storeChannelLogo(context, id, bmp)
                }
            }
            runCatching {
                TvContractCompat.requestChannelBrowsable(context, id)
            }
        }
        return id
    }

    private fun syncWatchNext(
        context: Context,
        items: List<MediaItem>,
        settings: com.lampa.nativeapp.data.model.AppSettings
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        runCatching {
            context.contentResolver.delete(TvContractCompat.WatchNextPrograms.CONTENT_URI, null, null)
            items.forEachIndexed { idx, item ->
                val poster = TmdbApi.imageUrl(item.posterPath, "w342", settings)
                val deepLink = Uri.parse("prismtv://detail/${item.mediaType.apiValue}/${item.id}")
                val type = if (item.mediaType == MediaType.TV) {
                    TvContractCompat.WatchNextPrograms.TYPE_TV_SERIES
                } else {
                    TvContractCompat.WatchNextPrograms.TYPE_MOVIE
                }
                val builder = WatchNextProgram.Builder()
                    .setType(type)
                    .setWatchNextType(TvContractCompat.WatchNextPrograms.WATCH_NEXT_TYPE_CONTINUE)
                    .setTitle(item.title)
                    .setDescription(item.overview.take(140))
                    .setIntentUri(deepLink)
                    .setInternalProviderId("wn_${item.mediaType.apiValue}_${item.id}")
                    .setLastEngagementTimeUtcMillis(System.currentTimeMillis() - idx * 60_000L)

                if (poster.isNotBlank()) {
                    builder.setPosterArtUri(Uri.parse(poster))
                }
                context.contentResolver.insert(
                    TvContractCompat.WatchNextPrograms.CONTENT_URI,
                    builder.build().toContentValues()
                )
            }
        }
    }

    suspend fun clear(context: Context) = withContext(Dispatchers.IO) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return@withContext
        runCatching {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val savedId = prefs.getLong(KEY_CHANNEL_ID, -1L)
            if (savedId > 0L) {
                context.contentResolver.delete(TvContractCompat.buildChannelUri(savedId), null, null)
                prefs.edit().remove(KEY_CHANNEL_ID).apply()
            }
            context.contentResolver.delete(TvContractCompat.WatchNextPrograms.CONTENT_URI, null, null)
        }
    }
}
