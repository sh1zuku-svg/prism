package com.lampa.nativeapp.tv.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.WatchLater
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Theaters
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.WatchLater
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.FilterChip
import androidx.tv.material3.FilterChipDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.OutlinedButton
import androidx.tv.material3.OutlinedButtonDefaults
import androidx.tv.material3.OutlinedIconButton
import androidx.tv.material3.OutlinedIconButtonDefaults
import androidx.tv.material3.Surface
import androidx.tv.material3.SurfaceDefaults
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import com.lampa.nativeapp.AppContainer
import com.lampa.nativeapp.PlaybackEpisodeItem
import com.lampa.nativeapp.PlaybackQueueContext
import com.lampa.nativeapp.data.local.TimelineEntity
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
    onBack: () -> Unit,
    onOpenDetail: (MediaType, Int) -> Unit,
    onOpenTorrents: (MediaType, Int, String, String, String, Int, Int) -> Unit,
    onPlayStream: (streamUrl: String, title: String, cardId: Int, mediaType: MediaType, season: Int, episode: Int) -> Unit
) {
    val context = LocalContext.current
    val settings by container.settingsRepository.settingsFlow.collectAsState(initial = AppSettings())
    val activeBookmarks by container.repository.observeCardBookmarkTypes(id).collectAsState(initial = emptySet())
    val timelines by container.repository.observeTimelinesForCard(id).collectAsState(initial = emptyList())
    val episodeProgressMap = remember(timelines) {
        timelines.associate { tl: TimelineEntity -> (tl.season to tl.episode) to tl.percent }
    }
    val allPluginActions by container.pluginBridge.cardActionsByKey.collectAsState()
    val strings = LocalStrings.current
    val scope = rememberCoroutineScope()

    val detailLoader = remember(container) { MediaDetailLoader(container) }
    val detailState by detailLoader.state.collectAsState()
    val d = detailState.detail

    var selectedSeason by remember { mutableIntStateOf(1) }
    var episodes by remember { mutableStateOf<List<EpisodeInfo>>(emptyList()) }
    var loadingEpisodes by remember { mutableStateOf(false) }
    var seasonJob by remember { mutableStateOf<Job?>(null) }
    var reloadNonce by remember { mutableIntStateOf(0) }
    var showTrailersDialog by remember { mutableStateOf(false) }

    val watchFocusRequester = remember { FocusRequester() }
    val retryFocusRequester = remember { FocusRequester() }
    var requestedInitialFocus by remember { mutableStateOf(false) }

    LaunchedEffect(mediaType, id, reloadNonce) {
        requestedInitialFocus = false
        detailLoader.load(mediaType, id)
    }

    LaunchedEffect(detailState.detail) {
        val loaded = detailState.detail ?: return@LaunchedEffect
        episodes = loaded.episodes
        selectedSeason = loaded.seasons.firstOrNull()?.seasonNumber ?: 1
        if (!requestedInitialFocus) {
            requestedInitialFocus = true
            runCatching { watchFocusRequester.requestFocus() }
        }
    }

    LaunchedEffect(detailState.isLoading, d) {
        if (!detailState.isLoading && d == null) {
            runCatching { retryFocusRequester.requestFocus() }
        }
    }

    LaunchedEffect(Unit) {
        container.pluginBridge.playRequests.collect { ev ->
            val loaded = detailState.detail ?: return@collect
            if (ev.url.isNotBlank()) {
                val qItems = ev.playlist.ifEmpty {
                    listOf(PlaybackEpisodeItem(ev.title.ifBlank { loaded.item.title }, ev.url, 0, 0))
                }
                container.activePlaybackQueue = PlaybackQueueContext(
                    torrHash = "",
                    items = qItems,
                    currentIndex = 0
                )
                onPlayStream(ev.url, ev.title.ifBlank { loaded.item.title }, loaded.item.id, loaded.item.mediaType, 0, 0)
            }
        }
    }

    if (detailState.isLoading) {
        TvLoadingCenter()
        return
    }

    if (d == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(strings.noConnection, style = MaterialTheme.typography.headlineSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(
                        onClick = { reloadNonce++ },
                        modifier = Modifier.focusRequester(retryFocusRequester)
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(strings.retry)
                    }
                    OutlinedButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(strings.back)
                    }
                }
            }
        }
        return
    }

    if (d.isAdultBlocked || d.isLgbtBlocked) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = if (d.isAdultBlocked) {
                        "Контент 18+ скрыт настройками профиля"
                    } else {
                        "Контент ограничен фильтрами профиля"
                    },
                    style = MaterialTheme.typography.headlineSmall
                )
                Button(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(strings.back)
                }
            }
        }
        return
    }

    val cardKey = "${mediaType.apiValue}_$id"
    val pluginActions = allPluginActions[cardKey].orEmpty()
    val bg = MaterialTheme.colorScheme.background
    val accent = MaterialTheme.colorScheme.primary

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 40.dp),
        verticalArrangement = Arrangement.spacedBy(22.dp)
    ) {
        item("tv_detail_hero") {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 360.dp, max = 420.dp)
            ) {
                val backdropUrl = TmdbApi.imageUrl(d.item.backdropPath ?: d.item.posterPath, "w1280", settings)
                Crossfade(
                    targetState = backdropUrl,
                    animationSpec = tween(400),
                    label = "detailBackdrop",
                    modifier = Modifier.matchParentSize()
                ) { url ->
                    if (url.isNotBlank()) {
                        AsyncImage(
                            model = url,
                            contentDescription = d.item.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(
                            Brush.horizontalGradient(
                                listOf(bg.copy(alpha = 0.96f), bg.copy(alpha = 0.78f), bg.copy(alpha = 0.35f))
                            )
                        )
                )
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(Brush.verticalGradient(listOf(Color.Transparent, bg)))
                )

                Row(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(horizontal = 36.dp, vertical = 22.dp)
                        .fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(26.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    Box(
                        modifier = Modifier
                            .width(178.dp)
                            .aspectRatio(2f / 3f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Movie,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                            modifier = Modifier.size(44.dp)
                        )
                        val posterUrl = TmdbApi.imageUrl(d.item.posterPath, "w342", settings)
                        if (posterUrl.isNotBlank()) {
                            AsyncImage(
                                model = posterUrl,
                                contentDescription = d.item.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }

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
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    onOpenTorrents(
                                        mediaType,
                                        d.item.id,
                                        d.item.title,
                                        d.item.originalTitle,
                                        d.item.year,
                                        0,
                                        0
                                    )
                                },
                                scale = ButtonDefaults.scale(focusedScale = 1.05f),
                                modifier = Modifier
                                    .align(Alignment.CenterVertically)
                                    .focusRequester(watchFocusRequester)
                            ) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(strings.watchTorrents, fontWeight = FontWeight.SemiBold)
                            }

                            if (d.trailers.isNotEmpty()) {
                                OutlinedButton(
                                    onClick = { showTrailersDialog = true },
                                    scale = OutlinedButtonDefaults.scale(focusedScale = 1.05f),
                                    border = OutlinedButtonDefaults.border(
                                        border = Border(
                                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.24f)),
                                            shape = CircleShape
                                        ),
                                        focusedBorder = Border(
                                            border = BorderStroke(2.dp, accent),
                                            shape = CircleShape
                                        )
                                    ),
                                    modifier = Modifier.align(Alignment.CenterVertically)
                                ) {
                                    Icon(Icons.Rounded.Theaters, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("${strings.trailers} (${d.trailers.size})")
                                }
                            }

                            listOf(
                                BookmarkToggleSpec(BookmarkType.BOOK, "Избранное", Icons.Rounded.Bookmark, Icons.Rounded.BookmarkBorder),
                                BookmarkToggleSpec(BookmarkType.WATCH_LATER, "Позже", Icons.Rounded.WatchLater, Icons.Outlined.WatchLater),
                                BookmarkToggleSpec(BookmarkType.LOOK, "Смотрю", Icons.Rounded.Visibility, Icons.Outlined.Visibility),
                                BookmarkToggleSpec(BookmarkType.LIKE, "Нравится", Icons.Rounded.Favorite, Icons.Rounded.FavoriteBorder)
                            ).forEach { spec ->
                                val active = spec.type in activeBookmarks
                                FilterChip(
                                    selected = active,
                                    onClick = {
                                        scope.launch {
                                            container.repository.toggleBookmark(spec.type, d.item)
                                        }
                                    },
                                    modifier = Modifier.align(Alignment.CenterVertically),
                                    scale = FilterChipDefaults.scale(focusedScale = 1.06f),
                                    colors = FilterChipDefaults.colors(
                                        containerColor = Color.White.copy(alpha = 0.08f),
                                        contentColor = Color.White.copy(alpha = 0.9f),
                                        focusedContainerColor = Color.White.copy(alpha = 0.18f),
                                        focusedContentColor = Color.White,
                                        selectedContainerColor = accent.copy(alpha = 0.22f),
                                        selectedContentColor = accent,
                                        focusedSelectedContainerColor = accent,
                                        focusedSelectedContentColor = MaterialTheme.colorScheme.onPrimary
                                    ),
                                    border = FilterChipDefaults.border(
                                        border = Border(
                                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
                                            shape = FilterChipDefaults.ContainerShape
                                        ),
                                        focusedBorder = Border(
                                            border = BorderStroke(2.dp, accent),
                                            shape = FilterChipDefaults.ContainerShape
                                        ),
                                        selectedBorder = Border(
                                            border = BorderStroke(1.dp, accent.copy(alpha = 0.65f)),
                                            shape = FilterChipDefaults.ContainerShape
                                        ),
                                        focusedSelectedBorder = Border(
                                            border = BorderStroke(2.dp, Color.White),
                                            shape = FilterChipDefaults.ContainerShape
                                        )
                                    ),
                                    leadingIcon = {
                                        Icon(
                                            imageVector = if (active) spec.activeIcon else spec.idleIcon,
                                            contentDescription = spec.type.labelRu,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                ) {
                                    Text(
                                        text = spec.shortLabel,
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1
                                    )
                                }
                            }

                            pluginActions.forEach { act ->
                                OutlinedButton(
                                    onClick = { container.pluginBridge.triggerAction(act.id) },
                                    scale = OutlinedButtonDefaults.scale(focusedScale = 1.05f),
                                    border = OutlinedButtonDefaults.border(
                                        border = Border(
                                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.24f)),
                                            shape = CircleShape
                                        ),
                                        focusedBorder = Border(
                                            border = BorderStroke(2.dp, accent),
                                            shape = CircleShape
                                        )
                                    ),
                                    modifier = Modifier.align(Alignment.CenterVertically)
                                ) {
                                    Icon(Icons.Rounded.Extension, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(act.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }

                            OutlinedIconButton(
                                onClick = onBack,
                                scale = OutlinedIconButtonDefaults.scale(focusedScale = 1.06f),
                                colors = OutlinedIconButtonDefaults.colors(
                                    containerColor = Color.White.copy(alpha = 0.08f),
                                    contentColor = Color.White.copy(alpha = 0.9f),
                                    focusedContainerColor = Color.White.copy(alpha = 0.2f),
                                    focusedContentColor = Color.White
                                ),
                                border = OutlinedIconButtonDefaults.border(
                                    border = Border(
                                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                                        shape = CircleShape
                                    ),
                                    focusedBorder = Border(
                                        border = BorderStroke(2.dp, accent),
                                        shape = CircleShape
                                    )
                                ),
                                modifier = Modifier.align(Alignment.CenterVertically)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = strings.back,
                                    modifier = Modifier.size(18.dp)
                                )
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
                            contentPadding = PaddingValues(horizontal = 36.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            items(episodes, key = { "${it.seasonNumber}_${it.episodeNumber}" }) { ep ->
                                val epPercent = episodeProgressMap[ep.seasonNumber to ep.episodeNumber] ?: 0
                                val isWatched = epPercent >= 88
                                val isInProgress = epPercent in 1..87
                                val stillUrl = TmdbApi.imageUrl(ep.stillPath ?: d.item.backdropPath, "w500", settings)

                                Card(
                                    onClick = {
                                        onOpenTorrents(
                                            mediaType,
                                            d.item.id,
                                            d.item.title,
                                            d.item.originalTitle,
                                            d.item.year,
                                            ep.seasonNumber,
                                            ep.episodeNumber
                                        )
                                    },
                                    shape = CardDefaults.shape(RoundedCornerShape(12.dp)),
                                    scale = CardDefaults.scale(focusedScale = 1.05f),
                                    border = CardDefaults.border(
                                        focusedBorder = Border(
                                            border = BorderStroke(2.5.dp, accent),
                                            shape = RoundedCornerShape(12.dp)
                                        )
                                    ),
                                    colors = CardDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                                    modifier = Modifier
                                        .width(256.dp)
                                        .height(148.dp)
                                ) {
                                    Box(modifier = Modifier.fillMaxSize()) {
                                        Icon(
                                            imageVector = Icons.Rounded.Movie,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.25f),
                                            modifier = Modifier
                                                .align(Alignment.Center)
                                                .size(36.dp)
                                        )

                                        if (stillUrl.isNotBlank()) {
                                            AsyncImage(
                                                model = stillUrl,
                                                contentDescription = ep.name,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        }

                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .background(
                                                    Brush.verticalGradient(
                                                        0.0f to Color.Black.copy(alpha = 0.56f),
                                                        0.36f to Color.Black.copy(alpha = 0.14f),
                                                        0.65f to Color.Black.copy(alpha = 0.68f),
                                                        1.0f to Color.Black.copy(alpha = 0.94f)
                                                    )
                                                )
                                        )

                                        Row(
                                            modifier = Modifier
                                                .align(Alignment.TopStart)
                                                .padding(10.dp),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Surface(
                                                colors = SurfaceDefaults.colors(containerColor = Color.Black.copy(alpha = 0.72f)),
                                                shape = RoundedCornerShape(6.dp)
                                            ) {
                                                Text(
                                                    text = "S%02dE%02d".format(ep.seasonNumber, ep.episodeNumber),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color.White,
                                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                                )
                                            }
                                            if (ep.runtime > 0) {
                                                Surface(
                                                    colors = SurfaceDefaults.colors(containerColor = Color.Black.copy(alpha = 0.65f)),
                                                    shape = RoundedCornerShape(6.dp)
                                                ) {
                                                    Text(
                                                        text = "${ep.runtime} мин",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = Color.White.copy(alpha = 0.9f),
                                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                                    )
                                                }
                                            }
                                        }

                                        if (isWatched) {
                                            Surface(
                                                colors = SurfaceDefaults.colors(containerColor = Color(0xFF22C55E)),
                                                shape = CircleShape,
                                                modifier = Modifier
                                                    .align(Alignment.TopEnd)
                                                    .padding(10.dp)
                                                    .size(22.dp)
                                            ) {
                                                Box(
                                                    modifier = Modifier.fillMaxSize(),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Text(
                                                        text = "✓",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.ExtraBold,
                                                        color = Color(0xFF052E16)
                                                    )
                                                }
                                            }
                                        }

                                        Column(
                                            modifier = Modifier
                                                .align(Alignment.BottomStart)
                                                .fillMaxWidth()
                                        ) {
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(
                                                        start = 10.dp,
                                                        end = 10.dp,
                                                        bottom = if (isInProgress) 7.dp else 10.dp
                                                    ),
                                                verticalArrangement = Arrangement.spacedBy(2.dp)
                                            ) {
                                                Text(
                                                    text = ep.name.ifBlank { "Серия ${ep.episodeNumber}" },
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = Color.White,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                if (ep.airDate.isNotBlank()) {
                                                    Text(
                                                        text = if (ep.isUpcoming) "Скоро: ${ep.airDate}" else ep.airDate,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = if (ep.isUpcoming) accent else Color.White.copy(alpha = 0.78f),
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }

                                            if (isInProgress) {
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(3.5.dp)
                                                        .background(Color.White.copy(alpha = 0.24f))
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .fillMaxWidth((epPercent / 100f).coerceIn(0f, 1f))
                                                            .fillMaxHeight()
                                                            .background(accent)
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
        }

        if (d.cast.isNotEmpty()) {
            item("tv_cast") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = strings.cast,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 36.dp)
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 36.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(d.cast.take(15), key = { "cast_${it.id}_${it.name}" }) { person ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                colors = SurfaceDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                                modifier = Modifier.width(190.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    val photo = TmdbApi.imageUrl(person.profilePath, "w185", settings)
                                    Box(
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(Color.White.copy(alpha = 0.08f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Rounded.Person, contentDescription = null, modifier = Modifier.size(22.dp))
                                        if (photo.isNotBlank()) {
                                            AsyncImage(
                                                model = photo,
                                                contentDescription = person.name,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        }
                                    }
                                    Column {
                                        Text(
                                            person.name,
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (person.character.isNotBlank()) {
                                            Text(
                                                person.character,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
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

        if (d.collectionItems.isNotEmpty()) {
            item("tv_collection") {
                TvCarouselRow(
                    row = ContentRow(
                        id = "col_${d.item.id}",
                        title = d.collectionTitle.ifBlank { strings.franchiseTitle },
                        items = d.collectionItems
                    ),
                    settings = settings,
                    onItemClick = { onOpenDetail(it.mediaType, it.id) }
                )
            }
        }

        if (d.recommendations.isNotEmpty()) {
            item("tv_rec") {
                TvCarouselRow(
                    row = ContentRow("rec_${d.item.id}", strings.recommendations, d.recommendations),
                    settings = settings,
                    onItemClick = { onOpenDetail(it.mediaType, it.id) }
                )
            }
        }

        if (d.similar.isNotEmpty()) {
            item("tv_sim") {
                TvCarouselRow(
                    row = ContentRow("sim_${d.item.id}", strings.similar, d.similar),
                    settings = settings,
                    onItemClick = { onOpenDetail(it.mediaType, it.id) }
                )
            }
        }
    }

    if (showTrailersDialog) {
        AlertDialog(
            onDismissRequest = { showTrailersDialog = false },
            title = { androidx.compose.material3.Text(strings.trailers) },
            text = {
                LazyColumn(
                    modifier = Modifier.heightIn(max = 320.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(d.trailers, key = { it.id }) { tr ->
                        Button(
                            onClick = {
                                showTrailersDialog = false
                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(tr.youtubeUrl)).apply {
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                                runCatching { context.startActivity(intent) }.onFailure {
                                    Toast.makeText(context, "Не найдено приложение YouTube/браузер", Toast.LENGTH_SHORT).show()
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                tr.name.ifBlank { tr.type },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showTrailersDialog = false }) {
                    androidx.compose.material3.Text(strings.close)
                }
            }
        )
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

private data class BookmarkToggleSpec(
    val type: BookmarkType,
    val shortLabel: String,
    val activeIcon: ImageVector,
    val idleIcon: ImageVector
)
