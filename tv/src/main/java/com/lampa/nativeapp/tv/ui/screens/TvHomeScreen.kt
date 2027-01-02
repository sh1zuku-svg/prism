package com.lampa.nativeapp.tv.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.Button
import androidx.tv.material3.FilterChip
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
import com.lampa.nativeapp.ui.state.MoodEra
import com.lampa.nativeapp.ui.state.MoodMediaTarget
import com.lampa.nativeapp.ui.state.MoodPickerHelper
import com.lampa.nativeapp.ui.state.MoodPreset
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
    var showMoodPicker by remember { mutableStateOf(false) }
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

    Box(modifier = Modifier.fillMaxSize()) {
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
                                onOpenMoodPicker = { showMoodPicker = true },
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

        if (showMoodPicker) {
            TvMoodPickerOverlay(
                container = container,
                settings = settings,
                onDismiss = { showMoodPicker = false },
                onOpenItem = { picked ->
                    showMoodPicker = false
                    onOpenDetail(picked.mediaType, picked.id)
                }
            )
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
    onOpenMoodPicker: () -> Unit,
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
                .fillMaxWidth(0.75f),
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

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onOpen,
                    modifier = Modifier.focusRequester(ctaFocusRequester)
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(strings.watchNow)
                }
                OutlinedButton(onClick = onOpenMoodPicker) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(strings.moodPickerTitle)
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
private fun TvMoodPickerOverlay(
    container: AppContainer,
    settings: AppSettings,
    onDismiss: () -> Unit,
    onOpenItem: (MediaItem) -> Unit
) {
    val strings = LocalStrings.current
    val accent = MaterialTheme.colorScheme.primary
    val scope = rememberCoroutineScope()

    var selectedPreset by remember { mutableStateOf(MoodPreset.ADRENALINE) }
    var selectedTarget by remember { mutableStateOf(MoodMediaTarget.ANY) }
    var selectedEra by remember { mutableStateOf(MoodEra.ANY) }
    var minRating by remember { mutableDoubleStateOf(7.0) }
    var useWatchlist by remember { mutableStateOf(false) }

    var isSpinning by remember { mutableStateOf(false) }
    var pickedItem by remember { mutableStateOf<MediaItem?>(null) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var seenIds by remember { mutableStateOf(emptySet<Int>()) }

    val spinFocusRequester = remember { FocusRequester() }
    val openFocusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        delay(60L)
        runCatching { spinFocusRequester.requestFocus() }
    }

    BackHandler(enabled = true) {
        onDismiss()
    }

    fun spin() {
        if (isSpinning) return
        scope.launch {
            isSpinning = true
            errorMsg = null
            if (useWatchlist) {
                val item = MoodPickerHelper.pickRandomFromWatchlist(
                    container = container,
                    target = selectedTarget,
                    excludeIds = seenIds
                ) ?: MoodPickerHelper.pickRandomFromWatchlist(
                    container = container,
                    target = selectedTarget,
                    excludeIds = emptySet()
                )
                if (item != null) {
                    pickedItem = item
                    seenIds = seenIds + item.id
                } else {
                    pickedItem = null
                    errorMsg = "В вашем списке («Позже» / «Смотрю») ничего не найдено."
                }
            } else {
                val res = MoodPickerHelper.pickRandomFromTmdb(
                    container = container,
                    preset = selectedPreset,
                    target = selectedTarget,
                    minRating = minRating,
                    era = selectedEra,
                    excludeIds = seenIds
                )
                res.onSuccess { item ->
                    if (item != null) {
                        pickedItem = item
                        seenIds = seenIds + item.id
                    } else {
                        val fallback = MoodPickerHelper.pickRandomFromTmdb(
                            container = container,
                            preset = selectedPreset,
                            target = selectedTarget,
                            minRating = minRating,
                            era = selectedEra,
                            excludeIds = emptySet()
                        ).getOrNull()
                        if (fallback != null) {
                            pickedItem = fallback
                            seenIds = setOf(fallback.id)
                        } else {
                            pickedItem = null
                            errorMsg = "Ничего не найдено под эти фильтры. Попробуйте смягчить рейтинг или эпоху."
                        }
                    }
                }.onFailure { err ->
                    errorMsg = err.localizedMessage ?: strings.noConnection
                }
            }
            isSpinning = false
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.82f)),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            colors = SurfaceDefaults.colors(containerColor = Color(0xF511141D)),
            border = Border(
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                shape = RoundedCornerShape(20.dp)
            ),
            modifier = Modifier
                .fillMaxWidth(0.88f)
                .widthIn(max = 960.dp)
                .heightIn(max = 620.dp)
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = accent
                        )
                        Text(
                            text = strings.moodPickerTitle,
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                    OutlinedButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = strings.close, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(strings.close)
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(22.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1.25f)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Источник",
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White.copy(alpha = 0.78f)
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = !useWatchlist,
                                onClick = { useWatchlist = false }
                            ) { Text("TMDB") }
                            FilterChip(
                                selected = useWatchlist,
                                onClick = { useWatchlist = true }
                            ) { Text("Мой список") }
                        }

                        Text(
                            text = "Тип",
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White.copy(alpha = 0.78f)
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(
                                MoodMediaTarget.ANY to "Любое",
                                MoodMediaTarget.MOVIE to "Фильмы",
                                MoodMediaTarget.TV to "Сериалы"
                            ).forEach { (target, label) ->
                                FilterChip(
                                    selected = selectedTarget == target,
                                    onClick = { selectedTarget = target }
                                ) { Text(label) }
                            }
                        }

                        if (!useWatchlist) {
                            Text(
                                text = "Настроение",
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White.copy(alpha = 0.78f)
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                MoodPreset.entries.forEach { preset ->
                                    FilterChip(
                                        selected = selectedPreset == preset,
                                        onClick = { selectedPreset = preset }
                                    ) {
                                        Text(preset.label(settings.appLanguage), maxLines = 1)
                                    }
                                }
                            }

                            Text(
                                text = "Мин. рейтинг",
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White.copy(alpha = 0.78f)
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                listOf(
                                    0.0 to "Любой",
                                    6.5 to "6.5+",
                                    7.0 to "7.0+",
                                    7.5 to "7.5+",
                                    8.0 to "8.0+"
                                ).forEach { (rating, label) ->
                                    FilterChip(
                                        selected = minRating == rating,
                                        onClick = { minRating = rating }
                                    ) { Text(label) }
                                }
                            }

                            Text(
                                text = "Эпоха",
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White.copy(alpha = 0.78f)
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                listOf(
                                    MoodEra.ANY to "Любая",
                                    MoodEra.FRESH to "Свежее (2023+)",
                                    MoodEra.MODERN to "2015–2022",
                                    MoodEra.CLASSIC to "Классика"
                                ).forEach { (era, label) ->
                                    FilterChip(
                                        selected = selectedEra == era,
                                        onClick = { selectedEra = era }
                                    ) { Text(label) }
                                }
                            }
                        }

                        Spacer(Modifier.height(4.dp))
                        Button(
                            onClick = { spin() },
                            enabled = !isSpinning,
                            modifier = Modifier.focusRequester(spinFocusRequester)
                        ) {
                            Icon(Icons.Rounded.Casino, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (pickedItem == null) strings.moodSpin else strings.moodSpinAgain,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        colors = SurfaceDefaults.colors(containerColor = Color.White.copy(alpha = 0.05f)),
                        modifier = Modifier
                            .weight(0.95f)
                            .fillMaxWidth()
                            .heightIn(min = 320.dp, max = 470.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(18.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            when {
                                isSpinning -> {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        CircularProgressIndicator(color = accent)
                                        Text(
                                            text = "Подбираем вариант...",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = Color.White.copy(alpha = 0.8f)
                                        )
                                    }
                                }
                                errorMsg != null -> {
                                    Text(
                                        text = errorMsg.orEmpty(),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = Color(0xFFFFB4AB)
                                    )
                                }
                                pickedItem != null -> {
                                    val picked = pickedItem!!
                                    Column(
                                        modifier = Modifier.fillMaxSize(),
                                        verticalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                                            verticalAlignment = Alignment.Top
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .width(128.dp)
                                                    .aspectRatio(2f / 3f)
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .background(Color.White.copy(alpha = 0.08f))
                                            ) {
                                                val posterUrl = TmdbApi.imageUrl(picked.posterPath, "w342", settings)
                                                if (posterUrl.isNotBlank()) {
                                                    AsyncImage(
                                                        model = posterUrl,
                                                        contentDescription = picked.title,
                                                        contentScale = ContentScale.Crop,
                                                        modifier = Modifier.fillMaxSize()
                                                    )
                                                }
                                            }
                                            Column(
                                                modifier = Modifier.weight(1f),
                                                verticalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Text(
                                                    text = picked.title,
                                                    style = MaterialTheme.typography.titleLarge,
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color.White,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Row(
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    if (picked.voteAverage > 0.1) {
                                                        Text(
                                                            text = String.format(Locale.US, "★ %.1f", picked.voteAverage),
                                                            style = MaterialTheme.typography.labelLarge,
                                                            fontWeight = FontWeight.Bold,
                                                            color = accent
                                                        )
                                                    }
                                                    if (picked.year.isNotBlank()) {
                                                        Text(
                                                            text = picked.year,
                                                            style = MaterialTheme.typography.labelMedium,
                                                            color = Color.White.copy(alpha = 0.78f)
                                                        )
                                                    }
                                                    Text(
                                                        text = if (picked.mediaType == MediaType.TV) strings.chipSeries else strings.chipMovies,
                                                        style = MaterialTheme.typography.labelMedium,
                                                        color = Color.White.copy(alpha = 0.72f)
                                                    )
                                                }
                                                if (picked.overview.isNotBlank()) {
                                                    Text(
                                                        text = picked.overview,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = Color.White.copy(alpha = 0.85f),
                                                        maxLines = 6,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                        }

                                        Button(
                                            onClick = { onOpenItem(picked) },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .focusRequester(openFocusRequester)
                                        ) {
                                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Открыть", fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                }
                                else -> {
                                    Text(
                                        text = "Выберите параметры и нажмите «${strings.moodSpin}»",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = Color.White.copy(alpha = 0.7f)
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
