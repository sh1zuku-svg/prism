package com.lampa.nativeapp.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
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

    var rows by remember { mutableStateOf<List<ContentRow>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var isRefreshing by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val scope = rememberCoroutineScope()

    suspend fun loadData(refresh: Boolean = false) {
        if (refresh) isRefreshing = true else isLoading = true
        errorMsg = null
        runCatching {
            container.repository.loadHomeScreenRows()
        }.onSuccess { loaded ->
            rows = loaded
            if (loaded.isEmpty()) errorMsg = "Не удалось загрузить каталог"
        }.onFailure { e ->
            errorMsg = e.localizedMessage ?: "Ошибка сети"
        }
        isLoading = false
        isRefreshing = false
    }

    LaunchedEffect(
        settings.catalogSource,
        settings.tmdbLanguage,
        settings.onlyReleased,
        settings.useTmdbProxy,
        settings.cubDomain,
        settings.homeRowOrder
    ) {
        loadData(refresh = false)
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
            onRefresh = { scope.launch { loadData(refresh = true) } },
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
                    onRetry = { scope.launch { loadData(refresh = false) } }
                )
                else -> {
                    val heroItems = remember(rows) {
                        rows.firstOrNull()?.items?.filter { !it.backdropPath.isNullOrBlank() }?.take(6).orEmpty()
                    }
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
