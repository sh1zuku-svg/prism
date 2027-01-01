package com.lampa.nativeapp.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Animation
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChildCare
import androidx.compose.material.icons.rounded.DynamicFeed
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.lampa.nativeapp.AppContainer
import com.lampa.nativeapp.data.model.AppSettings
import com.lampa.nativeapp.data.model.CastMember
import com.lampa.nativeapp.data.model.CollectionCatalogItem
import com.lampa.nativeapp.data.model.ContentRow
import com.lampa.nativeapp.data.model.FeedItem
import com.lampa.nativeapp.data.model.MediaItem
import com.lampa.nativeapp.data.model.MediaType
import com.lampa.nativeapp.data.remote.TmdbApi
import com.lampa.nativeapp.ui.components.EmptyOrErrorState
import com.lampa.nativeapp.ui.components.LoadingCenter
import com.lampa.nativeapp.ui.components.MediaCarouselRow
import com.lampa.nativeapp.ui.components.PosterMediaCard
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CatalogHubScreen(
    onOpenCategory: (String) -> Unit,
    onOpenFeed: () -> Unit,
    onOpenReleases: () -> Unit,
    onOpenPersons: () -> Unit,
    onOpenCollections: () -> Unit,
    onOpenFilter: () -> Unit
) {
    val tiles = listOf(
        CatalogTile("Лента событий", "Новые серии, трейлеры, 4K", Icons.Rounded.DynamicFeed, onOpenFeed),
        CatalogTile("Фильмы", "Новинки и подборка жанров", Icons.Rounded.Movie) { onOpenCategory("movie") },
        CatalogTile("Сериалы", "Тренды и лучшие шоу", Icons.Rounded.Tv) { onOpenCategory("tv") },
        CatalogTile("Мультфильмы", "Семейная и полнометражная анимация", Icons.Rounded.ChildCare) { onOpenCategory("cartoon") },
        CatalogTile("Мультсериалы", "Анимационные сериалы", Icons.Rounded.LiveTv) { onOpenCategory("multtv") },
        CatalogTile("Аниме", "Японская анимация", Icons.Rounded.Animation) { onOpenCategory("anime") },
        CatalogTile("Релизы", "Цифровые релизы в качестве", Icons.Rounded.HighQuality, onOpenReleases),
        CatalogTile("Подборки CUB", "Тематические коллекции", Icons.Rounded.AutoAwesome, onOpenCollections),
        CatalogTile("Персоны", "Популярные актёры и режиссёры", Icons.Rounded.People, onOpenPersons),
        CatalogTile("Расширенный фильтр", "Поиск по жанру, году, рейтингу", Icons.Rounded.FilterList, onOpenFilter)
    )

    Scaffold(
        topBar = { TopAppBar(title = { Text("Каталог") }) }
    ) { padding ->
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 164.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            itemsIndexed(tiles) { _, tile ->
                Card(
                    onClick = tile.onClick,
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.size(40.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    tile.icon,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                        Text(tile.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            tile.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

private data class CatalogTile(
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val onClick: () -> Unit
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoryScreen(
    category: String,
    container: AppContainer,
    onBack: () -> Unit,
    onOpenDetail: (MediaType, Int) -> Unit,
    onOpenMoreList: (String, String, String, MediaType) -> Unit
) {
    val settings by container.settingsRepository.settingsFlow.collectAsState(initial = AppSettings())
    var selectedGenreId by remember { mutableStateOf<Int?>(null) }
    var rows by remember { mutableStateOf<List<ContentRow>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }

    val title = when (category) {
        "movie" -> "Фильмы"
        "cartoon" -> "Мультфильмы"
        "tv" -> "Сериалы"
        "multtv" -> "Мультсериалы"
        "anime" -> "Аниме"
        else -> "Категория"
    }
    val genres = if (category in listOf("tv", "multtv", "anime")) TmdbApi.TV_GENRES else TmdbApi.MOVIE_GENRES

    LaunchedEffect(category, selectedGenreId) {
        loading = true
        rows = runCatching { container.tmdbApi.loadCategoryRows(category, selectedGenreId) }.getOrDefault(emptyList())
        loading = false
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Назад")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    FilterChip(
                        selected = selectedGenreId == null,
                        onClick = { selectedGenreId = null },
                        label = { Text("Все жанры") }
                    )
                }
                items(genres) { g ->
                    FilterChip(
                        selected = selectedGenreId == g.id,
                        onClick = { selectedGenreId = if (selectedGenreId == g.id) null else g.id },
                        label = { Text(g.name) }
                    )
                }
            }

            if (loading) {
                LoadingCenter()
            } else if (rows.isEmpty()) {
                EmptyOrErrorState("Ничего не найдено")
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) {
                    items(rows, key = { it.id }) { row ->
                        MediaCarouselRow(
                            row = row,
                            settings = settings,
                            onItemClick = { onOpenDetail(it.mediaType, it.id) },
                            onMoreClick = {
                                val mt = if (category in listOf("tv", "multtv", "anime")) MediaType.TV else MediaType.MOVIE
                                onOpenMoreList(row.source, row.categoryUrl, row.title, mt)
                            }
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PagedListScreen(
    title: String,
    source: String,
    path: String,
    mediaType: MediaType,
    container: AppContainer,
    onBack: () -> Unit,
    onOpenDetail: (MediaType, Int) -> Unit
) {
    val settings by container.settingsRepository.settingsFlow.collectAsState(initial = AppSettings())
    var items by remember { mutableStateOf<List<MediaItem>>(emptyList()) }
    var page by remember { mutableIntStateOf(1) }
    var totalPages by remember { mutableIntStateOf(1) }
    var loading by remember { mutableStateOf(true) }
    val scope = rememberCoroutineScope()

    val gridState = androidx.compose.foundation.lazy.grid.rememberLazyGridState()

    suspend fun loadPage(targetPage: Int) {
        val result = when {
            path == "releases" -> container.cubApi.loadReleases(targetPage)
            path.startsWith("collection:") -> container.cubApi.loadCollectionItems(path.removePrefix("collection:"), targetPage)
            else -> container.tmdbApi.loadListPage(path, targetPage, mediaType)
        }
        items = if (targetPage == 1) result.results else (items + result.results).distinctBy { it.uniqueKey }
        page = result.page
        totalPages = result.totalPages
        loading = false
    }

    LaunchedEffect(path) { loadPage(1) }

    val shouldLoadMore by remember {
        androidx.compose.runtime.derivedStateOf {
            val lastVisible = gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            !loading && items.isNotEmpty() && page < totalPages && lastVisible >= items.lastIndex - 4
        }
    }

    LaunchedEffect(shouldLoadMore) {
        if (shouldLoadMore) {
            loading = true
            loadPage(page + 1)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Назад")
                    }
                }
            )
        }
    ) { padding ->
        if (loading && items.isEmpty()) {
            Box(Modifier.padding(padding)) { LoadingCenter() }
        } else if (items.isEmpty()) {
            Box(Modifier.padding(padding)) { EmptyOrErrorState("Список пуст") }
        } else {
            LazyVerticalGrid(
                state = gridState,
                columns = GridCells.Adaptive(minSize = 112.dp),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
            ) {
                itemsIndexed(items, key = { _, it -> it.uniqueKey }) { _, item ->
                    PosterMediaCard(
                        item = item,
                        settings = settings,
                        onClick = { onOpenDetail(item.mediaType, item.id) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeedScreen(
    container: AppContainer,
    onBack: () -> Unit,
    onOpenDetail: (MediaType, Int) -> Unit
) {
    val settings by container.settingsRepository.settingsFlow.collectAsState(initial = AppSettings())
    var feed by remember { mutableStateOf<List<FeedItem>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        feed = runCatching { container.cubApi.loadFeed() }.getOrDefault(emptyList())
        loading = false
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Лента") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Назад")
                    }
                }
            )
        }
    ) { padding ->
        when {
            loading -> Box(Modifier.padding(padding)) { LoadingCenter() }
            feed.isEmpty() -> Box(Modifier.padding(padding)) { EmptyOrErrorState("Лента пуста") }
            else -> LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
            ) {
                items(feed, key = { it.id }) { entry ->
                    Card(
                        onClick = { onOpenDetail(entry.card.mediaType, entry.card.id) },
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            val poster = TmdbApi.imageUrl(entry.card.posterPath, settings.posterSize, settings)
                            AsyncImage(
                                model = poster,
                                contentDescription = entry.card.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .width(88.dp)
                                    .aspectRatio(2f / 3f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                val badge = when (entry.type) {
                                    "episode" -> "Новая серия"
                                    "trailer" -> "Трейлер"
                                    "uhd" -> "4K UHD"
                                    "top" -> "В топе"
                                    "now_playing" -> "Сейчас смотрят"
                                    else -> "Новинка"
                                }
                                SuggestionChip(onClick = {}, label = { Text(badge) })
                                Text(
                                    entry.card.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (entry.card.overview.isNotBlank()) {
                                    Text(
                                        entry.card.overview,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 3,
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CollectionsScreen(
    container: AppContainer,
    onBack: () -> Unit,
    onOpenCollection: (String, String) -> Unit
) {
    var list by remember { mutableStateOf<List<CollectionCatalogItem>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        list = runCatching { container.cubApi.loadCollections() }.getOrDefault(emptyList())
        loading = false
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Подборки CUB") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Назад")
                    }
                }
            )
        }
    ) { padding ->
        if (loading) {
            Box(Modifier.padding(padding)) { LoadingCenter() }
        } else if (list.isEmpty()) {
            Box(Modifier.padding(padding)) { EmptyOrErrorState("Подборки не найдены") }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
            ) {
                items(list, key = { it.id }) { col ->
                    Card(
                        onClick = { onOpenCollection(col.id, col.title) },
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text(col.title, style = MaterialTheme.typography.titleMedium)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PersonsListScreen(
    container: AppContainer,
    onBack: () -> Unit,
    onOpenPerson: (Int) -> Unit
) {
    val settings by container.settingsRepository.settingsFlow.collectAsState(initial = AppSettings())
    var people by remember { mutableStateOf<List<CastMember>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        people = runCatching { container.tmdbApi.loadPopularPersons(1).results }.getOrDefault(emptyList())
        loading = false
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Персоны") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Назад")
                    }
                }
            )
        }
    ) { padding ->
        if (loading) {
            Box(Modifier.padding(padding)) { LoadingCenter() }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 112.dp),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
            ) {
                itemsIndexed(people, key = { _, it -> it.id }) { _, person ->
                    Column(
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { onOpenPerson(person.id) },
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        val img = TmdbApi.imageUrl(person.profilePath, "w300", settings)
                        AsyncImage(
                            model = img,
                            contentDescription = person.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(3f / 4f)
                                .clip(RoundedCornerShape(16.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            person.name,
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
