package com.lampa.nativeapp.tv.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Refresh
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
import com.lampa.nativeapp.data.model.AppSettings
import com.lampa.nativeapp.data.model.BookmarkType
import com.lampa.nativeapp.data.model.ContentRow
import com.lampa.nativeapp.data.model.MediaType
import com.lampa.nativeapp.data.remote.TmdbApi
import com.lampa.nativeapp.tv.ui.components.TvCarouselRow
import com.lampa.nativeapp.tv.ui.components.TvLoadingCenter
import com.lampa.nativeapp.tv.ui.components.TvMediaCard
import com.lampa.nativeapp.ui.i18n.LocalStrings
import kotlinx.coroutines.launch

@Composable
fun TvCatalogScreen(
    container: AppContainer,
    onOpenDetail: (MediaType, Int) -> Unit
) {
    val settings by container.settingsRepository.settingsFlow.collectAsState(initial = AppSettings())
    val strings = LocalStrings.current
    var selectedCategory by remember { mutableStateOf("movie") }
    var rows by remember { mutableStateOf<List<ContentRow>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var reloadNonce by remember { mutableIntStateOf(0) }

    LaunchedEffect(selectedCategory, settings.tmdbLanguage, reloadNonce) {
        loading = true
        errorMessage = null
        val res = runCatching { container.tmdbApi.loadCategoryRows(selectedCategory) }
        rows = res.getOrDefault(emptyList())
        errorMessage = res.exceptionOrNull()?.let { it.localizedMessage ?: strings.noConnection }
        loading = false
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = 36.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            val categories = listOf(
                "movie" to strings.chipMovies,
                "tv" to strings.chipSeries,
                "cartoon" to strings.chipCartoons,
                "multtv" to "Мультсериалы",
                "anime" to "Аниме",
                "relise" to strings.chipReleases
            )
            items(categories, key = { it.first }) { (cat, label) ->
                FilterChip(
                    selected = selectedCategory == cat,
                    onClick = { selectedCategory = cat }
                ) {
                    Text(label)
                }
            }
        }

        when {
            loading -> TvLoadingCenter()
            errorMessage != null && rows.isEmpty() -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(errorMessage.orEmpty(), style = MaterialTheme.typography.bodyLarge)
                        Button(onClick = { reloadNonce++ }) {
                            Text(strings.retry)
                        }
                    }
                }
            }
            rows.isEmpty() -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("Каталог пуст", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            else -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 32.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp)
                ) {
                    items(rows, key = { it.id }) { row ->
                        TvCarouselRow(
                            row = row,
                            settings = settings,
                            onItemClick = { onOpenDetail(it.mediaType, it.id) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun TvBookmarksScreen(
    container: AppContainer,
    onOpenDetail: (MediaType, Int) -> Unit
) {
    val settings by container.settingsRepository.settingsFlow.collectAsState(initial = AppSettings())
    val strings = LocalStrings.current
    var selectedType by remember { mutableStateOf(BookmarkType.BOOK) }
    val items by container.repository.observeBookmarksByType(selectedType).collectAsState(initial = emptyList())

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = strings.navBookmarks,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 36.dp)
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 36.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            val types = listOf(
                BookmarkType.BOOK,
                BookmarkType.WATCH_LATER,
                BookmarkType.LOOK,
                BookmarkType.VIEWED,
                BookmarkType.LIKE
            )
            items(types, key = { it.name }) { bType ->
                FilterChip(
                    selected = selectedType == bType,
                    onClick = { selectedType = bType }
                ) {
                    Text(bType.labelRu)
                }
            }
        }

        if (items.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Text("Список пуст", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 156.dp),
                contentPadding = PaddingValues(horizontal = 36.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(22.dp),
                horizontalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                items(items, key = { "${it.mediaType}_${it.id}" }) { item ->
                    TvMediaCard(
                        item = item,
                        settings = settings,
                        onClick = { onOpenDetail(item.mediaType, item.id) }
                    )
                }
            }
        }
    }
}

@Composable
fun TvHistoryScreen(
    container: AppContainer,
    onOpenDetail: (MediaType, Int) -> Unit
) {
    val settings by container.settingsRepository.settingsFlow.collectAsState(initial = AppSettings())
    val items by container.repository.observeBookmarksByType(BookmarkType.HISTORY).collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    var confirmClear by remember { mutableStateOf(false) }
    val headingFocus = remember { FocusRequester() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 36.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "История просмотров",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            if (items.isNotEmpty()) {
                OutlinedButton(
                    onClick = { confirmClear = true },
                    modifier = Modifier.focusRequester(headingFocus)
                ) {
                    Text("Очистить")
                }
            }
        }

        if (items.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Text("История пуста", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 156.dp),
                contentPadding = PaddingValues(horizontal = 36.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(22.dp),
                horizontalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                items(items, key = { "${it.mediaType}_${it.id}" }) { item ->
                    TvMediaCard(
                        item = item,
                        settings = settings,
                        onClick = { onOpenDetail(item.mediaType, item.id) }
                    )
                }
            }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { androidx.compose.material3.Text("Очистить историю?") },
            text = { androidx.compose.material3.Text("Вся локальная история просмотров будет удалена.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmClear = false
                    scope.launch { container.repository.clearBookmarks(BookmarkType.HISTORY) }
                }) {
                    androidx.compose.material3.Text("Очистить")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) {
                    androidx.compose.material3.Text("Отмена")
                }
            }
        )
    }
}

@Composable
fun TvTimetableScreen(
    container: AppContainer,
    onOpenDetail: (MediaType, Int) -> Unit
) {
    val settings by container.settingsRepository.settingsFlow.collectAsState(initial = AppSettings())
    val entries by container.repository.observeUpcomingTimetable().collectAsState(initial = emptyList())
    val strings = LocalStrings.current
    val scope = rememberCoroutineScope()
    val accent = MaterialTheme.colorScheme.primary
    val grouped = remember(entries) { entries.groupBy { it.airDate } }
    var refreshing by remember { mutableStateOf(false) }

    fun triggerRefresh() {
        if (refreshing) return
        scope.launch {
            refreshing = true
            runCatching {
                val tvBookmarks = container.database.bookmarkDao().getAll()
                    .filter { it.mediaType == MediaType.TV.apiValue }
                    .distinctBy { it.cardId }
                    .take(12)
                tvBookmarks.forEach { bm ->
                    runCatching {
                        val detail = container.tmdbApi.loadMediaDetail(bm.cardId, MediaType.TV)
                        if (detail != null) {
                            val lastSeason = detail.seasons.maxByOrNull { it.seasonNumber }?.seasonNumber ?: 1
                            val eps = if (lastSeason > 1) {
                                container.tmdbApi.loadSeasonEpisodes(bm.cardId, lastSeason)
                            } else {
                                detail.episodes
                            }
                            container.repository.updateTimetableFromDetail(detail.copy(episodes = eps))
                        }
                    }
                }
            }
            refreshing = false
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 36.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.CalendarMonth,
                contentDescription = null,
                tint = accent
            )
            Text(
                text = strings.timetableTitle,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            OutlinedButton(
                onClick = { triggerRefresh() },
                enabled = !refreshing
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (refreshing) "Обновление..." else "Обновить")
            }
        }

        if (grouped.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(horizontal = 40.dp)
                ) {
                    Text(
                        text = "Расписание пусто",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Откройте интересующие сериалы или нажмите «Обновить», чтобы их будущие серии появились здесь.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 36.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                grouped.forEach { (date, list) ->
                    item(key = "date_section_$date") {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.padding(horizontal = 36.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CalendarMonth,
                                    contentDescription = null,
                                    tint = accent,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = date,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }

                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 36.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                items(
                                    items = list,
                                    key = { "${it.cardId}_${it.seasonNumber}_${it.episodeNumber}_${it.airDate}" }
                                ) { ep ->
                                    val stillUrl = TmdbApi.imageUrl(ep.stillPath ?: ep.posterPath, "w500", settings)
                                    val epCode = "S%02dE%02d".format(ep.seasonNumber, ep.episodeNumber)
                                    val epSub = "$epCode • ${ep.episodeName.ifBlank { "Серия ${ep.episodeNumber}" }}"

                                    Card(
                                        onClick = { onOpenDetail(MediaType.TV, ep.cardId) },
                                        shape = CardDefaults.shape(RoundedCornerShape(14.dp)),
                                        scale = CardDefaults.scale(focusedScale = 1.06f),
                                        border = CardDefaults.border(
                                            focusedBorder = Border(
                                                border = BorderStroke(2.5.dp, accent),
                                                shape = RoundedCornerShape(14.dp)
                                            )
                                        ),
                                        colors = CardDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                                        modifier = Modifier
                                            .width(268.dp)
                                            .aspectRatio(16f / 9f)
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
                                                    contentDescription = ep.seriesName,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                            }
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .background(
                                                        Brush.verticalGradient(
                                                            0.0f to Color.Black.copy(alpha = 0.52f),
                                                            0.35f to Color.Black.copy(alpha = 0.14f),
                                                            0.65f to Color.Black.copy(alpha = 0.72f),
                                                            1.0f to Color.Black.copy(alpha = 0.94f)
                                                        )
                                                    )
                                            )
                                            Surface(
                                                colors = SurfaceDefaults.colors(containerColor = Color.Black.copy(alpha = 0.72f)),
                                                shape = RoundedCornerShape(6.dp),
                                                modifier = Modifier
                                                    .align(Alignment.TopStart)
                                                    .padding(10.dp)
                                            ) {
                                                Text(
                                                    text = epCode,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = accent,
                                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                                )
                                            }
                                            Surface(
                                                colors = SurfaceDefaults.colors(containerColor = Color.Black.copy(alpha = 0.68f)),
                                                shape = RoundedCornerShape(6.dp),
                                                modifier = Modifier
                                                    .align(Alignment.TopEnd)
                                                    .padding(10.dp)
                                            ) {
                                                Text(
                                                    text = ep.airDate,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = Color.White.copy(alpha = 0.92f),
                                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                                )
                                            }
                                            Column(
                                                modifier = Modifier
                                                    .align(Alignment.BottomStart)
                                                    .fillMaxWidth()
                                                    .padding(10.dp),
                                                verticalArrangement = Arrangement.spacedBy(2.dp)
                                            ) {
                                                Text(
                                                    text = ep.seriesName,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color.White,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = epSub,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = Color.White.copy(alpha = 0.85f),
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
        }
    }
}

