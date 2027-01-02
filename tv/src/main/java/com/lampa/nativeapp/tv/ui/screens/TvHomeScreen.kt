package com.lampa.nativeapp.tv.ui.screens

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Button
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.OutlinedButton
import androidx.tv.material3.Surface
import androidx.tv.material3.SurfaceDefaults
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import com.lampa.nativeapp.AppContainer
import com.lampa.nativeapp.data.model.AppSettings
import com.lampa.nativeapp.data.model.ContentRow
import com.lampa.nativeapp.data.model.MediaItem
import com.lampa.nativeapp.data.model.MediaType
import com.lampa.nativeapp.data.model.RowIconType
import com.lampa.nativeapp.data.remote.TmdbApi
import com.lampa.nativeapp.tv.remote.TvRemoteBus
import com.lampa.nativeapp.tv.ui.components.TvCarouselRow
import com.lampa.nativeapp.tv.ui.components.TvLoadingCenter
import com.lampa.nativeapp.ui.i18n.LocalStrings
import com.lampa.nativeapp.ui.state.HomeFeedController
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun TvHomeScreen(
    container: AppContainer,
    onOpenDetail: (MediaType, Int) -> Unit
) {
    val settings by container.settingsRepository.settingsFlow.collectAsState(initial = AppSettings())
    val continueItems by container.repository.observeContinueWatching().collectAsState(initial = emptyList())
    val pluginHomeRows by container.pluginBridge.pluginHomeRows.collectAsState()
    val lanRunning by TvRemoteBus.serverRunning.collectAsState()
    val strings = LocalStrings.current

    val feedController = remember(container) { HomeFeedController(container) }
    val feedState by feedController.state.collectAsState()
    val scope = rememberCoroutineScope()

    var focusedItem by remember { mutableStateOf<MediaItem?>(null) }
    val heroCtaFocusRequester = remember { FocusRequester() }
    val retryFocusRequester = remember { FocusRequester() }
    var initialHeroFocused by remember { mutableStateOf(false) }

    var clockText by remember {
        mutableStateOf(SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date()))
    }
    LaunchedEffect(Unit) {
        val formatter = SimpleDateFormat("HH:mm", Locale.getDefault())
        while (isActive) {
            clockText = formatter.format(Date())
            delay(30_000L)
        }
    }

    LaunchedEffect(
        settings.catalogSource,
        settings.tmdbLanguage,
        settings.onlyReleased,
        settings.useTmdbProxy,
        settings.cubDomain,
        settings.homeRowOrder
    ) {
        feedController.load(refresh = false)
    }

    val heroItem = focusedItem
        ?: feedState.heroItems.firstOrNull()
        ?: continueItems.firstOrNull()
        ?: feedState.rows.firstOrNull()?.items?.firstOrNull()

    LaunchedEffect(heroItem?.id, feedState.isLoading, feedState.errorMessage) {
        if (!feedState.isLoading && feedState.errorMessage != null && feedState.rows.isEmpty()) {
            runCatching { retryFocusRequester.requestFocus() }
        } else if (!initialHeroFocused && heroItem != null && !feedState.isLoading) {
            initialHeroFocused = true
            runCatching { heroCtaFocusRequester.requestFocus() }
        }
    }

    when {
        feedState.isLoading && feedState.rows.isEmpty() -> {
            TvLoadingCenter(strings.homeLoading)
        }
        feedState.errorMessage != null && feedState.rows.isEmpty() -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 40.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(strings.noConnection, style = MaterialTheme.typography.headlineSmall)
                    Text(
                        feedState.errorMessage.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        onClick = { scope.launch { feedController.load(refresh = false) } },
                        modifier = Modifier.focusRequester(retryFocusRequester)
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(strings.retry)
                    }
                }
            }
        }
        else -> {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 36.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                if (heroItem != null) {
                    item("tv_hero") {
                        TvHeroBanner(
                            item = heroItem,
                            settings = settings,
                            isRefreshing = feedState.isRefreshing,
                            lanRunning = lanRunning,
                            clockText = clockText,
                            ctaFocusRequester = heroCtaFocusRequester,
                            onOpen = { onOpenDetail(heroItem.mediaType, heroItem.id) },
                            onToggleCatalogSource = {
                                scope.launch {
                                    val next = if (settings.catalogSource == "tmdb") "cub" else "tmdb"
                                    container.settingsRepository.updateSettings { it.copy(catalogSource = next) }
                                }
                            },
                            onRefresh = { scope.launch { feedController.load(refresh = true) } }
                        )
                    }
                }

                if (continueItems.isNotEmpty()) {
                    item("tv_continue") {
                        TvCarouselRow(
                            row = ContentRow(
                                id = "continue_watch",
                                title = strings.continueWatching,
                                items = continueItems,
                                iconType = RowIconType.CONTINUE,
                                hasMore = false
                            ),
                            settings = settings,
                            onItemClick = { onOpenDetail(it.mediaType, it.id) },
                            onItemFocused = { focusedItem = it },
                            useWideCards = true
                        )
                    }
                }

                if (pluginHomeRows.isNotEmpty()) {
                    items(pluginHomeRows, key = { "p_${it.id}" }) { pRow ->
                        TvCarouselRow(
                            row = pRow,
                            settings = settings,
                            onItemClick = { onOpenDetail(it.mediaType, it.id) },
                            onItemFocused = { focusedItem = it }
                        )
                    }
                }

                items(feedState.rows, key = { it.id }) { row ->
                    TvCarouselRow(
                        row = row,
                        settings = settings,
                        onItemClick = { onOpenDetail(it.mediaType, it.id) },
                        onItemFocused = { focusedItem = it }
                    )
                }
            }
        }
    }
}

@Composable
private fun TvHeroBanner(
    item: MediaItem,
    settings: AppSettings,
    isRefreshing: Boolean,
    lanRunning: Boolean,
    clockText: String,
    ctaFocusRequester: FocusRequester,
    onOpen: () -> Unit,
    onToggleCatalogSource: () -> Unit,
    onRefresh: () -> Unit
) {
    val bg = MaterialTheme.colorScheme.background
    val accent = MaterialTheme.colorScheme.primary
    val strings = LocalStrings.current

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 270.dp, max = 300.dp)
    ) {
        val backdropUrl = TmdbApi.imageUrl(item.backdropPath ?: item.posterPath, "w1280", settings)
        Crossfade(
            targetState = backdropUrl,
            animationSpec = tween(420),
            label = "tvHeroBackdrop",
            modifier = Modifier.matchParentSize()
        ) { url ->
            if (url.isNotBlank()) {
                AsyncImage(
                    model = url,
                    contentDescription = item.title,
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
                        listOf(
                            bg.copy(alpha = 0.96f),
                            bg.copy(alpha = 0.72f),
                            Color.Transparent
                        )
                    )
                )
        )
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, bg.copy(alpha = 0.45f), bg)
                    )
                )
        )

        TvTopStatusStrip(
            isRefreshing = isRefreshing,
            lanRunning = lanRunning,
            clockText = clockText,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(horizontal = 40.dp, vertical = 20.dp)
        )

        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(horizontal = 40.dp, vertical = 20.dp)
                .fillMaxWidth(0.65f),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (item.voteAverage > 0.1) {
                    Surface(
                        colors = SurfaceDefaults.colors(containerColor = Color.Black.copy(alpha = 0.65f)),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = String.format(Locale.US, "★ %.1f", item.voteAverage),
                            color = accent,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                        )
                    }
                }
                if (item.year.isNotBlank()) {
                    Surface(
                        colors = SurfaceDefaults.colors(containerColor = Color.White.copy(alpha = 0.16f)),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = item.year,
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                        )
                    }
                }
                Surface(
                    colors = SurfaceDefaults.colors(containerColor = Color.White.copy(alpha = 0.14f)),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = if (item.mediaType == MediaType.TV) strings.chipSeries else strings.chipMovies,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Text(
                text = item.title,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            if (item.overview.isNotBlank()) {
                Text(
                    text = item.overview,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(
                    onClick = onOpen,
                    modifier = Modifier.focusRequester(ctaFocusRequester)
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(strings.watchNow)
                }
                OutlinedButton(onClick = onToggleCatalogSource) {
                    Text("Каталог: ${settings.catalogSource.uppercase()}")
                }
                OutlinedButton(onClick = onRefresh) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Обновить", modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Обновить")
                }
            }
        }
    }
}

@Composable
private fun TvTopStatusStrip(
    isRefreshing: Boolean,
    lanRunning: Boolean,
    clockText: String,
    modifier: Modifier = Modifier
) {
    val accent = MaterialTheme.colorScheme.primary
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (isRefreshing) {
            Surface(
                colors = SurfaceDefaults.colors(containerColor = Color.Black.copy(alpha = 0.65f)),
                shape = RoundedCornerShape(999.dp)
            ) {
                Text(
                    text = "Обновление...",
                    style = MaterialTheme.typography.labelMedium,
                    color = accent,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                )
            }
        }
        if (lanRunning) {
            Surface(
                colors = SurfaceDefaults.colors(containerColor = Color.Black.copy(alpha = 0.58f)),
                shape = RoundedCornerShape(999.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .background(Color(0xFF4ADE80), CircleShape)
                    )
                    Text(
                        text = "LAN :8195",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White.copy(alpha = 0.9f),
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
        Surface(
            colors = SurfaceDefaults.colors(containerColor = Color.Black.copy(alpha = 0.58f)),
            shape = RoundedCornerShape(999.dp)
        ) {
            Text(
                text = clockText,
                style = MaterialTheme.typography.labelMedium,
                color = Color.White.copy(alpha = 0.92f),
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp)
            )
        }
    }
}
