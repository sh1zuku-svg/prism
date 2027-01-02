package com.lampa.nativeapp.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.lampa.nativeapp.AppContainer
import com.lampa.nativeapp.R
import com.lampa.nativeapp.data.model.AppSettings
import com.lampa.nativeapp.data.model.ContentRow
import com.lampa.nativeapp.data.model.MediaItem
import com.lampa.nativeapp.data.model.MediaType
import com.lampa.nativeapp.data.model.RowIconType
import com.lampa.nativeapp.data.remote.TmdbApi
import com.lampa.nativeapp.ui.components.EmptyOrErrorState
import com.lampa.nativeapp.ui.components.LoadingCenter
import com.lampa.nativeapp.ui.components.MediaCarouselRow
import com.lampa.nativeapp.ui.state.HomeFeedController
import com.lampa.nativeapp.ui.state.MoodEra
import com.lampa.nativeapp.ui.state.MoodMediaTarget
import com.lampa.nativeapp.ui.state.MoodPickerHelper
import com.lampa.nativeapp.ui.state.MoodPreset
import kotlinx.coroutines.launch
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    container: AppContainer,
    onOpenDetail: (MediaType, Int) -> Unit,
    onOpenMoreList: (source: String, path: String, title: String, mediaType: MediaType) -> Unit,
    onOpenCategory: (String) -> Unit,
    onOpenFeed: () -> Unit,
    onOpenReleases: () -> Unit,
    onOpenFilter: () -> Unit,
    onOpenNotices: () -> Unit,
    onOpenAccount: () -> Unit
) {
    val settings by container.settingsRepository.settingsFlow.collectAsState(initial = AppSettings())
    val continueItems by container.repository.observeContinueWatching().collectAsState(initial = emptyList())
    val account by container.settingsRepository.accountFlow.collectAsState(initial = com.lampa.nativeapp.data.model.CubAccount())
    val pluginHomeRows by container.pluginBridge.pluginHomeRows.collectAsState()
    val strings = com.lampa.nativeapp.ui.i18n.LocalStrings.current

    val feedController = remember(container) { HomeFeedController(container) }
    val feedState by feedController.state.collectAsState()
    val rows = feedState.rows
    val heroItems = feedState.heroItems
    val isLoading = feedState.isLoading
    val isRefreshing = feedState.isRefreshing
    val errorMsg = feedState.errorMessage

    val scope = rememberCoroutineScope()
    var showMoodPicker by remember { mutableStateOf(false) }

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

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Image(
                            painter = painterResource(R.drawable.ic_prism_logo),
                            contentDescription = "Prism",
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(10.dp))
                        )
                        Text("Prism", fontWeight = FontWeight.Bold)
                    }
                },
                actions = {
                    FilterChip(
                        selected = settings.catalogSource == "cub",
                        onClick = {
                            scope.launch {
                                val next = if (settings.catalogSource == "tmdb") "cub" else "tmdb"
                                container.settingsRepository.updateSettings { it.copy(catalogSource = next) }
                            }
                        },
                        label = { Text(settings.catalogSource.uppercase()) },
                        modifier = Modifier.padding(end = 4.dp)
                    )
                    IconButton(onClick = onOpenNotices) {
                        Icon(Icons.Rounded.Notifications, contentDescription = "Уведомления")
                    }
                    IconButton(onClick = onOpenAccount) {
                        Icon(
                            Icons.Rounded.AccountCircle,
                            contentDescription = "Аккаунт",
                            tint = if (account.isLoggedIn) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { innerPadding ->
        PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = { scope.launch { feedController.load(refresh = true) } },
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when {
                isLoading && rows.isEmpty() -> com.lampa.nativeapp.ui.components.HomeScreenSkeleton()
                errorMsg != null && rows.isEmpty() -> EmptyOrErrorState(
                    title = strings.noConnection,
                    subtitle = errorMsg.orEmpty(),
                    isError = true,
                    onRetry = { scope.launch { feedController.load(refresh = false) } }
                )
                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 24.dp)
                    ) {
                        if (heroItems.isNotEmpty()) {
                            item("hero_pager", contentType = "hero") {
                                HeroFeaturedPager(
                                    items = heroItems,
                                    settings = settings,
                                    onItemClick = { onOpenDetail(it.mediaType, it.id) }
                                )
                            }
                        }

                        item("quick_chips", contentType = "chips") {
                            QuickCategoriesRow(
                                moodPickerTitle = strings.moodPickerTitle,
                                onOpenMoodPicker = { showMoodPicker = true },
                                onOpenFeed = onOpenFeed,
                                onOpenCategory = onOpenCategory,
                                onOpenReleases = onOpenReleases,
                                onOpenFilter = onOpenFilter
                            )
                        }

                        if (continueItems.isNotEmpty()) {
                            item("continue_watching", contentType = "row") {
                                MediaCarouselRow(
                                    row = ContentRow(
                                        id = "continue_watch",
                                        title = strings.continueWatching,
                                        items = continueItems,
                                        iconType = RowIconType.CONTINUE,
                                        hasMore = false
                                    ),
                                    settings = settings,
                                    onItemClick = { onOpenDetail(it.mediaType, it.id) }
                                )
                            }
                        }

                        if (pluginHomeRows.isNotEmpty()) {
                            items(pluginHomeRows, key = { it.id }, contentType = { "row" }) { pRow ->
                                MediaCarouselRow(
                                    row = pRow,
                                    settings = settings,
                                    onItemClick = { item -> onOpenDetail(item.mediaType, item.id) }
                                )
                            }
                        }

                        items(rows, key = { it.id }, contentType = { "row" }) { row ->
                            MediaCarouselRow(
                                row = row,
                                settings = settings,
                                onItemClick = { item -> onOpenDetail(item.mediaType, item.id) },
                                onMoreClick = {
                                    val firstType = row.items.firstOrNull()?.mediaType ?: MediaType.MOVIE
                                    onOpenMoreList(row.source, row.categoryUrl, row.title, firstType)
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showMoodPicker) {
        MoodPickerSheet(
            container = container,
            settings = settings,
            onOpenDetail = { mediaType, id ->
                showMoodPicker = false
                onOpenDetail(mediaType, id)
            },
            onDismiss = { showMoodPicker = false }
        )
    }
}

@Composable
private fun HeroFeaturedPager(
    items: List<MediaItem>,
    settings: AppSettings,
    onItemClick: (MediaItem) -> Unit
) {
    val pagerState = rememberPagerState { items.size }
    Column(modifier = Modifier.fillMaxWidth()) {
        HorizontalPager(
            state = pagerState,
            contentPadding = PaddingValues(horizontal = 16.dp),
            pageSpacing = 12.dp,
            beyondViewportPageCount = 1,
            modifier = Modifier
                .fillMaxWidth()
                .height(216.dp)
                .padding(top = 8.dp)
        ) { page ->
            val item = items[page]
            val imgUrl = remember(item.backdropPath, item.posterPath, settings.useTmdbProxy, settings.tmdbProxyImage) {
                TmdbApi.imageUrl(item.backdropPath ?: item.posterPath, "w780", settings)
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(24.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .clickable { onItemClick(item) }
            ) {
                if (imgUrl.isNotBlank()) {
                    AsyncImage(
                        model = imgUrl,
                        contentDescription = item.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0.1f to Color.Transparent,
                                1f to Color.Black.copy(alpha = 0.88f)
                            )
                        )
                )
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(16.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (item.voteAverage > 0.0) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.primary
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.Star,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Text(
                                        String.format(Locale.US, "%.1f", item.voteAverage),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                }
                            }
                        }
                        if (item.year.isNotBlank()) {
                            Text(
                                text = item.year,
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White.copy(alpha = 0.85f)
                            )
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.titleLarge,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (item.overview.isNotBlank()) {
                        Text(
                            text = item.overview,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.78f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp, bottom = 4.dp),
            horizontalArrangement = Arrangement.Center
        ) {
            repeat(items.size) { index ->
                val selected = pagerState.currentPage == index
                Box(
                    modifier = Modifier
                        .padding(horizontal = 3.dp)
                        .height(6.dp)
                        .width(if (selected) 18.dp else 6.dp)
                        .clip(CircleShape)
                        .background(
                            if (selected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.outlineVariant
                        )
                )
            }
        }
    }
}

@Composable
private fun QuickCategoriesRow(
    moodPickerTitle: String,
    onOpenMoodPicker: () -> Unit,
    onOpenFeed: () -> Unit,
    onOpenCategory: (String) -> Unit,
    onOpenReleases: () -> Unit,
    onOpenFilter: () -> Unit
) {
    val chips = listOf(
        "Лента" to onOpenFeed,
        "Фильмы" to { onOpenCategory("movie") },
        "Сериалы" to { onOpenCategory("tv") },
        "Мультфильмы" to { onOpenCategory("cartoon") },
        "Мультсериалы" to { onOpenCategory("multtv") },
        "Аниме" to { onOpenCategory("anime") },
        "Релизы" to onOpenReleases,
        "Фильтр" to onOpenFilter
    )
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item("mood_picker") {
            AssistChip(
                onClick = onOpenMoodPicker,
                label = { Text(moodPickerTitle, fontWeight = FontWeight.SemiBold) },
                leadingIcon = {
                    Icon(
                        Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                },
                colors = AssistChipDefaults.assistChipColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    labelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    leadingIconContentColor = MaterialTheme.colorScheme.onPrimaryContainer
                ),
                border = null
            )
        }
        items(chips) { (label, action) ->
            AssistChip(
                onClick = action,
                label = { Text(label) },
                leadingIcon = if (label == "Фильтр") {
                    { Icon(Icons.Rounded.FilterList, contentDescription = null, modifier = Modifier.size(16.dp)) }
                } else null
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun MoodPickerSheet(
    container: AppContainer,
    settings: AppSettings,
    onOpenDetail: (MediaType, Int) -> Unit,
    onDismiss: () -> Unit
) {
    val strings = com.lampa.nativeapp.ui.i18n.LocalStrings.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val lang = settings.appLanguage.lowercase()

    var selectedPreset by remember { mutableStateOf(MoodPreset.ADRENALINE) }
    var selectedTarget by remember { mutableStateOf(MoodMediaTarget.ANY) }
    var minRating by remember { mutableStateOf(0.0) }
    var selectedEra by remember { mutableStateOf(MoodEra.ANY) }
    var fromWatchlist by remember { mutableStateOf(false) }

    var isSpinning by remember { mutableStateOf(false) }
    var pickedItem by remember { mutableStateOf<MediaItem?>(null) }
    var seenIds by remember { mutableStateOf<Set<Int>>(emptySet()) }
    var spinError by remember { mutableStateOf<String?>(null) }
    var nothingFound by remember { mutableStateOf(false) }

    fun spin() {
        if (isSpinning) return
        scope.launch {
            isSpinning = true
            spinError = null
            nothingFound = false
            try {
                if (fromWatchlist) {
                    var item = MoodPickerHelper.pickRandomFromWatchlist(
                        container = container,
                        target = selectedTarget,
                        excludeIds = seenIds
                    )
                    if (item == null && seenIds.isNotEmpty()) {
                        seenIds = emptySet()
                        item = MoodPickerHelper.pickRandomFromWatchlist(
                            container = container,
                            target = selectedTarget,
                            excludeIds = emptySet()
                        )
                    }
                    if (item != null) {
                        pickedItem = item
                        seenIds = seenIds + item.id
                    } else {
                        pickedItem = null
                        nothingFound = true
                    }
                } else {
                    var result = MoodPickerHelper.pickRandomFromTmdb(
                        container = container,
                        preset = selectedPreset,
                        target = selectedTarget,
                        minRating = minRating,
                        era = selectedEra,
                        excludeIds = seenIds
                    )
                    if (result.isSuccess && result.getOrNull() == null && seenIds.isNotEmpty()) {
                        seenIds = emptySet()
                        result = MoodPickerHelper.pickRandomFromTmdb(
                            container = container,
                            preset = selectedPreset,
                            target = selectedTarget,
                            minRating = minRating,
                            era = selectedEra,
                            excludeIds = emptySet()
                        )
                    }
                    result.onSuccess { item ->
                        if (item != null) {
                            pickedItem = item
                            seenIds = seenIds + item.id
                        } else {
                            pickedItem = null
                            nothingFound = true
                        }
                    }.onFailure { err ->
                        spinError = err.message ?: strings.noConnection
                    }
                }
            } finally {
                isSpinning = false
            }
        }
    }

    val anyLabel = when (lang) {
        "uk", "ua" -> "Будь-яке"
        "en" -> "Any"
        else -> "Любое"
    }
    val allRatingLabel = when (lang) {
        "uk", "ua" -> "Всі"
        "en" -> "All"
        else -> "Все"
    }
    val myListLabel = when (lang) {
        "uk", "ua" -> "Мій список"
        "en" -> "My list"
        else -> "Мой список"
    }
    val openLabel = when (lang) {
        "uk", "ua" -> "Відкрити"
        "en" -> "Open"
        else -> "Открыть"
    }
    val emptyHint = when (lang) {
        "uk", "ua" -> "Нічого не знайдено. Спробуйте змінити фільтри або джерело."
        "en" -> "Nothing matched these filters. Try adjusting them."
        else -> "Ничего не найдено. Попробуйте изменить фильтры или источник."
    }
    val ratingOptions = listOf(0.0 to allRatingLabel, 7.0 to "7.0+", 7.5 to "7.5+", 8.0 to "8.0+")
    val eraOptions = listOf(
        MoodEra.ANY to when (lang) {
            "uk", "ua" -> "Будь-які роки"
            "en" -> "Any era"
            else -> "Любые годы"
        },
        MoodEra.FRESH to "2023+",
        MoodEra.MODERN to "2015–2022",
        MoodEra.CLASSIC to when (lang) {
            "uk", "ua" -> "Класика"
            "en" -> "Classic"
            else -> "Классика"
        }
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = strings.moodPickerTitle,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
                TextButton(onClick = onDismiss) {
                    Text(strings.close)
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = !fromWatchlist,
                    onClick = {
                        if (fromWatchlist) {
                            fromWatchlist = false
                            seenIds = emptySet()
                        }
                    },
                    label = { Text("TMDB") }
                )
                FilterChip(
                    selected = fromWatchlist,
                    onClick = {
                        if (!fromWatchlist) {
                            fromWatchlist = true
                            seenIds = emptySet()
                        }
                    },
                    label = { Text(myListLabel) }
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                MoodPreset.entries.forEach { preset ->
                    FilterChip(
                        selected = selectedPreset == preset,
                        enabled = !fromWatchlist,
                        onClick = {
                            selectedPreset = preset
                            seenIds = emptySet()
                        },
                        label = { Text(preset.label(settings.appLanguage)) }
                    )
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                listOf(
                    MoodMediaTarget.ANY to anyLabel,
                    MoodMediaTarget.MOVIE to strings.chipMovies,
                    MoodMediaTarget.TV to strings.chipSeries
                ).forEach { (target, label) ->
                    FilterChip(
                        selected = selectedTarget == target,
                        onClick = {
                            selectedTarget = target
                            seenIds = emptySet()
                        },
                        label = { Text(label) }
                    )
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                ratingOptions.forEach { (rating, label) ->
                    FilterChip(
                        selected = minRating == rating,
                        enabled = !fromWatchlist,
                        onClick = {
                            minRating = rating
                            seenIds = emptySet()
                        },
                        label = { Text(label) }
                    )
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                eraOptions.forEach { (era, label) ->
                    FilterChip(
                        selected = selectedEra == era,
                        enabled = !fromWatchlist,
                        onClick = {
                            selectedEra = era
                            seenIds = emptySet()
                        },
                        label = { Text(label) }
                    )
                }
            }

            Button(
                onClick = { spin() },
                enabled = !isSpinning,
                modifier = Modifier.fillMaxWidth()
            ) {
                if (isSpinning) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                } else {
                    Icon(
                        Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(Modifier.width(8.dp))
                Text(if (pickedItem == null) strings.moodSpin else strings.moodSpinAgain)
            }

            if (spinError != null) {
                Text(
                    text = spinError.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            } else if (nothingFound) {
                Text(
                    text = emptyHint,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            val picked = pickedItem
            if (picked != null) {
                val posterUrl = remember(
                    picked.posterPath,
                    picked.backdropPath,
                    settings.useTmdbProxy,
                    settings.tmdbProxyImage
                ) {
                    TmdbApi.imageUrl(picked.posterPath ?: picked.backdropPath, "w342", settings)
                }
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                    ),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(92.dp)
                                    .aspectRatio(2f / 3f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                            ) {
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
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    if (picked.voteAverage > 0.0) {
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = MaterialTheme.colorScheme.primaryContainer
                                        ) {
                                            Text(
                                                text = "★ ${String.format(Locale.US, "%.1f", picked.voteAverage)}",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    if (picked.year.isNotBlank()) {
                                        Text(
                                            text = picked.year,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Text(
                                        text = if (picked.mediaType == MediaType.TV) strings.chipSeries else strings.chipMovies,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (picked.overview.isNotBlank()) {
                                    Text(
                                        text = picked.overview,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 4,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = { spin() },
                                enabled = !isSpinning,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    Icons.Rounded.Refresh,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(strings.moodSpinAgain, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Button(
                                onClick = { onOpenDetail(picked.mediaType, picked.id) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    Icons.Rounded.PlayArrow,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(openLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
    }
}

