package com.lampa.nativeapp.tv.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.WatchLater
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.Button
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.FilterChip
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.OutlinedButton
import androidx.tv.material3.Surface
import androidx.tv.material3.SurfaceDefaults
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import com.lampa.nativeapp.AppContainer
import com.lampa.nativeapp.PlaybackEpisodeItem
import com.lampa.nativeapp.PlaybackQueueContext
import com.lampa.nativeapp.data.model.AppSettings
import com.lampa.nativeapp.data.model.BookmarkType
import com.lampa.nativeapp.data.model.ContentRow
import com.lampa.nativeapp.data.model.EpisodeInfo
import com.lampa.nativeapp.data.model.MediaType
import com.lampa.nativeapp.data.remote.TmdbApi
import com.lampa.nativeapp.tv.ui.components.TvCarouselRow
import com.lampa.nativeapp.tv.ui.components.TvLoadingCenter
import com.lampa.nativeapp.ui.i18n.LocalStrings
import com.lampa.nativeapp.ui.state.MediaDetailLoader
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TvDetailScreen(
    mediaType: MediaType,
    id: Int,
    container: AppContainer,
    onOpenDetail: (MediaType, Int) -> Unit,
    onOpenTorrents: (MediaType, Int, String, String, String) -> Unit,
    onPlayStream: (streamUrl: String, title: String, cardId: Int, mediaType: MediaType, season: Int, episode: Int) -> Unit
) {
    val context = LocalContext.current
    val settings by container.settingsRepository.settingsFlow.collectAsState(initial = AppSettings())
    val activeBookmarks by container.repository.observeCardBookmarkTypes(id).collectAsState(initial = emptySet())
    val allPluginActions by container.pluginBridge.cardActionsByKey.collectAsState()
    val pluginStreams by container.pluginBridge.playRequests.collectAsState(initial = null)
    val strings = LocalStrings.current
    val scope = rememberCoroutineScope()

    val detailLoader = remember(container) { MediaDetailLoader(container) }
    val detailState by detailLoader.state.collectAsState()
    val d = detailState.detail

    var selectedSeason by remember { mutableIntStateOf(1) }
    var episodes by remember { mutableStateOf<List<EpisodeInfo>>(emptyList()) }
    var loadingEpisodes by remember { mutableStateOf(false) }
    var seasonJob by remember { mutableStateOf<Job?>(null) }

    LaunchedEffect(mediaType, id) {
        detailLoader.load(mediaType, id)
    }

    LaunchedEffect(detailState.detail) {
        val loaded = detailState.detail ?: return@LaunchedEffect
        episodes = loaded.episodes
        selectedSeason = loaded.seasons.firstOrNull()?.seasonNumber ?: 1
    }

    LaunchedEffect(pluginStreams) {
        val ev = pluginStreams ?: return@LaunchedEffect
        if (ev.url.isNotBlank() && d != null) {
            val qItems = ev.playlist.ifEmpty {
                listOf(PlaybackEpisodeItem(ev.title.ifBlank { d.item.title }, ev.url, 0, 0))
            }
            container.activePlaybackQueue = PlaybackQueueContext(
                torrHash = "",
                items = qItems,
                currentIndex = 0
            )
            onPlayStream(ev.url, ev.title.ifBlank { d.item.title }, d.item.id, d.item.mediaType, 0, 0)
        }
    }

    if (detailState.isLoading) {
        TvLoadingCenter()
        return
    }

    if (d == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(strings.noConnection)
        }
        return
    }

    val cardKey = "${mediaType.apiValue}_$id"
    val pluginActions = allPluginActions[cardKey].orEmpty()
    val bg = MaterialTheme.colorScheme.background
    val accent = MaterialTheme.colorScheme.primary
    val isBookmarked = BookmarkType.BOOK in activeBookmarks
    val isWatchLater = BookmarkType.WATCH_LATER in activeBookmarks

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 40.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp)
    ) {
        item("tv_detail_hero") {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(410.dp)
            ) {
                AsyncImage(
                    model = TmdbApi.imageUrl(d.item.backdropPath ?: d.item.posterPath, "w1280", settings),
                    contentDescription = d.item.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.horizontalGradient(
                                listOf(bg.copy(alpha = 0.96f), bg.copy(alpha = 0.78f), bg.copy(alpha = 0.35f))
                            )
                        )
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Brush.verticalGradient(listOf(Color.Transparent, bg)))
                )

                Row(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(horizontal = 36.dp, vertical = 24.dp)
                        .fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(28.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    AsyncImage(
                        model = TmdbApi.imageUrl(d.item.posterPath, "w342", settings),
                        contentDescription = d.item.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .width(185.dp)
                            .aspectRatio(2f / 3f)
                            .clip(RoundedCornerShape(14.dp))
                    )

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = d.item.title,
                            style = MaterialTheme.typography.headlineLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (d.item.voteAverage > 0.1) {
                                BadgeChip("TMDB ${String.format(Locale.US, "%.1f", d.item.voteAverage)}", accent, Color.Black)
                            }
                            (detailState.externalRatings?.imdbRating ?: d.item.imdbRating)?.takeIf { it.isNotBlank() }?.let {
                                BadgeChip("IMDb $it", Color(0xFFFBBF24), Color.Black)
                            }
                            (detailState.externalRatings?.kpRating ?: d.item.kpRating)?.takeIf { it.isNotBlank() }?.let {
                                BadgeChip("КП $it", Color(0xFFFB923C), Color.Black)
                            }
                            detailState.shikimoriScore?.let {
                                BadgeChip("Shikimori $it", Color(0xFF60A5FA), Color.Black)
                            }
                            if (d.item.year.isNotBlank()) {
                                BadgeChip(d.item.year, Color.White.copy(alpha = 0.18f), Color.White)
                            }
                            d.pgRating.takeIf { it.isNotBlank() }?.let {
                                BadgeChip(it, Color.White.copy(alpha = 0.18f), Color.White)
                            }
                            if (d.runtime > 0) {
                                BadgeChip("${d.runtime} мин", Color.White.copy(alpha = 0.16f), Color.White)
                            }
                        }

                        if (d.genres.isNotEmpty()) {
                            Text(
                                text = d.genres.joinToString(" • ") { it.name },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        if (d.item.overview.isNotBlank()) {
                            Text(
                                text = d.item.overview,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.9f),
                                maxLines = 4,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(onClick = {
                                onOpenTorrents(
                                    mediaType,
                                    d.item.id,
                                    d.item.title,
                                    d.item.originalTitle,
                                    d.item.year
                                )
                            }) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Торренты / Смотреть")
                            }

                            OutlinedButton(onClick = {
                                scope.launch {
                                    container.repository.toggleBookmark(BookmarkType.BOOK, d.item)
                                    Toast.makeText(
                                        context,
                                        if (isBookmarked) "Удалено из избранного" else "Добавлено в избранное",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }) {
                                Icon(
                                    if (isBookmarked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(if (isBookmarked) "В избранном" else "Избранное")
                            }

                            OutlinedButton(onClick = {
                                scope.launch {
                                    container.repository.toggleBookmark(BookmarkType.WATCH_LATER, d.item)
                                }
                            }) {
                                Icon(Icons.Rounded.WatchLater, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (isWatchLater) "Позже ✓" else "Позже")
                            }

                            pluginActions.forEach { act ->
                                OutlinedButton(onClick = { container.pluginBridge.triggerAction(act.id) }) {
                                    Icon(Icons.Rounded.Extension, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(act.title)
                                }
                            }
                        }
                    }
                }
            }
        }

        if (mediaType == MediaType.TV && d.seasons.isNotEmpty()) {
            item("tv_seasons") {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 36.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(d.seasons, key = { it.seasonNumber }) { season ->
                            FilterChip(
                                selected = selectedSeason == season.seasonNumber,
                                onClick = {
                                    selectedSeason = season.seasonNumber
                                    seasonJob?.cancel()
                                    seasonJob = scope.launch {
                                        loadingEpisodes = true
                                        episodes = runCatching {
                                            container.tmdbApi.loadSeasonEpisodes(d.item.id, season.seasonNumber)
                                        }.getOrDefault(emptyList())
                                        loadingEpisodes = false
                                    }
                                }
                            ) {
                                Text(season.name.ifBlank { "Сезон ${season.seasonNumber}" })
                            }
                        }
                    }

                    if (loadingEpisodes) {
                        Text(
                            "Загрузка серий...",
                            modifier = Modifier.padding(horizontal = 36.dp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else if (episodes.isNotEmpty()) {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 36.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            items(episodes, key = { "${it.seasonNumber}_${it.episodeNumber}" }) { ep ->
                                Card(
                                    onClick = {
                                        onOpenTorrents(
                                            mediaType,
                                            d.item.id,
                                            "${d.item.title} S${ep.seasonNumber}",
                                            d.item.originalTitle,
                                            d.item.year
                                        )
                                    },
                                    scale = CardDefaults.scale(focusedScale = 1.05f),
                                    border = CardDefaults.border(
                                        focusedBorder = Border(
                                            border = BorderStroke(2.dp, accent),
                                            shape = RoundedCornerShape(12.dp)
                                        )
                                    ),
                                    modifier = Modifier
                                        .width(230.dp)
                                        .height(110.dp)
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(12.dp),
                                        verticalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            "S%02dE%02d • %s".format(ep.seasonNumber, ep.episodeNumber, ep.name),
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (ep.airDate.isNotBlank()) {
                                            Text(
                                                ep.airDate,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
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

        if (d.recommendations.isNotEmpty()) {
            item("tv_rec") {
                TvCarouselRow(
                    row = ContentRow("rec_${d.item.id}", "Рекомендации", d.recommendations),
                    settings = settings,
                    onItemClick = { onOpenDetail(it.mediaType, it.id) }
                )
            }
        }

        if (d.similar.isNotEmpty()) {
            item("tv_sim") {
                TvCarouselRow(
                    row = ContentRow("sim_${d.item.id}", "Похожие", d.similar),
                    settings = settings,
                    onItemClick = { onOpenDetail(it.mediaType, it.id) }
                )
            }
        }
    }
}

@Composable
private fun BadgeChip(text: String, bgColor: Color, textColor: Color) {
    Surface(
        colors = SurfaceDefaults.colors(containerColor = bgColor),
        shape = RoundedCornerShape(8.dp)
    ) {
        Text(
            text = text,
            color = textColor,
            fontWeight = FontWeight.Bold,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
        )
    }
}
