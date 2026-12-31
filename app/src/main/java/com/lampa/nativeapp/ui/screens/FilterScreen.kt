package com.lampa.nativeapp.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.lampa.nativeapp.AppContainer
import com.lampa.nativeapp.data.model.AppSettings
import com.lampa.nativeapp.data.model.DiscoverFilter
import com.lampa.nativeapp.data.model.MediaItem
import com.lampa.nativeapp.data.model.MediaType
import com.lampa.nativeapp.data.remote.TmdbApi
import com.lampa.nativeapp.ui.components.EmptyOrErrorState
import com.lampa.nativeapp.ui.components.LoadingCenter
import com.lampa.nativeapp.ui.components.PosterMediaCard
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FilterScreen(
    container: AppContainer,
    onBack: () -> Unit,
    onOpenDetail: (MediaType, Int) -> Unit
) {
    val settings by container.settingsRepository.settingsFlow.collectAsState(initial = AppSettings())
    var filter by remember { mutableStateOf(DiscoverFilter()) }
    var showForm by remember { mutableStateOf(true) }
    var results by remember { mutableStateOf<List<MediaItem>>(emptyList()) }
    var page by remember { mutableIntStateOf(1) }
    var totalPages by remember { mutableIntStateOf(1) }
    var loading by remember { mutableStateOf(false) }
    val gridState = rememberLazyGridState()
    val scope = rememberCoroutineScope()

    suspend fun executeSearch(targetPage: Int) {
        if (loading) return
        loading = true
        try {
            val res = container.tmdbApi.discover(filter, targetPage)
            results = if (targetPage == 1) res.results else (results + res.results).distinctBy { it.uniqueKey }
            page = res.page
            totalPages = res.totalPages
        } finally {
            loading = false
        }
    }

    val shouldLoadMore by remember {
        derivedStateOf {
            val lastVisible = gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            !loading && results.isNotEmpty() && page < totalPages && lastVisible >= results.lastIndex - 4
        }
    }

    LaunchedEffect(shouldLoadMore) {
        if (shouldLoadMore && !showForm) {
            executeSearch(page + 1)
        }
    }

    val categories = listOf(
        "movie" to "Фильмы",
        "multmovie" to "Мультфильмы",
        "tv" to "Сериалы",
        "multtv" to "Мультсериалы",
        "anime" to "Аниме"
    )
    val sortOptions = listOf(
        "popularity.desc" to "Популярные",
        "vote_average.desc" to "Высокий рейтинг",
        "primary_release_date.desc" to "Сначала новые",
        "vote_count.desc" to "Больше голосов"
    )
    val ratingOptions = listOf(
        null to "Любой",
        8.0 to "От 8",
        7.0 to "От 7",
        6.0 to "От 6"
    )
    val yearOptions = listOf(
        Triple(null, null, "Любой год"),
        Triple(2024, 2026, "2024–2026"),
        Triple(2020, 2023, "2020–2023"),
        Triple(2010, 2019, "2010–2019"),
        Triple(2000, 2009, "2000–2009")
    )
    val languages = listOf(
        null to "Любой",
        "en" to "Английский",
        "ru" to "Русский",
        "uk" to "Украинский",
        "ja" to "Японский",
        "ko" to "Корейский",
        "fr" to "Французский"
    )
    val genres = if (filter.category in listOf("tv", "multtv", "anime")) TmdbApi.TV_GENRES else TmdbApi.MOVIE_GENRES

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Фильтр каталога") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Назад")
                    }
                },
                actions = {
                    IconButton(onClick = { showForm = !showForm }) {
                        Icon(Icons.Rounded.Tune, contentDescription = "Параметры")
                    }
                }
            )
        }
    ) { padding ->
        if (showForm) {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
            ) {
                item {
                    Text("Тип", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(6.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        categories.forEach { (key, label) ->
                            FilterChip(
                                selected = filter.category == key,
                                onClick = { filter = filter.copy(category = key, genreIds = emptyList()) },
                                label = { Text(label) }
                            )
                        }
                    }
                }

                item {
                    Text("Сортировка", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(6.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        sortOptions.forEach { (key, label) ->
                            FilterChip(
                                selected = filter.sortBy == key,
                                onClick = { filter = filter.copy(sortBy = key) },
                                label = { Text(label) }
                            )
                        }
                    }
                }

                item {
                    Text("Рейтинг", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(6.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ratingOptions.forEach { (valMin, label) ->
                            FilterChip(
                                selected = filter.ratingFrom == valMin,
                                onClick = { filter = filter.copy(ratingFrom = valMin) },
                                label = { Text(label) }
                            )
                        }
                    }
                }

                item {
                    Text("Годы", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(6.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        yearOptions.forEach { (yFrom, yTo, label) ->
                            FilterChip(
                                selected = filter.yearFrom == yFrom && filter.yearTo == yTo,
                                onClick = { filter = filter.copy(yearFrom = yFrom, yearTo = yTo) },
                                label = { Text(label) }
                            )
                        }
                    }
                }

                item {
                    Text("Язык оригинала", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(6.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        languages.forEach { (code, label) ->
                            FilterChip(
                                selected = filter.language == code,
                                onClick = { filter = filter.copy(language = code) },
                                label = { Text(label) }
                            )
                        }
                    }
                }

                item {
                    Text("Жанры", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(6.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        genres.forEach { g ->
                            val selected = g.id in filter.genreIds
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    val next = if (selected) filter.genreIds - g.id else filter.genreIds + g.id
                                    filter = filter.copy(genreIds = next)
                                },
                                label = { Text(g.name) }
                            )
                        }
                    }
                }

                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        OutlinedButton(
                            onClick = { filter = DiscoverFilter() },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Сбросить")
                        }
                        Button(
                            onClick = {
                                showForm = false
                                results = emptyList()
                                scope.launch { executeSearch(1) }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Показать")
                        }
                    }
                }
            }
        } else {
            if (loading && results.isEmpty()) {
                Box(Modifier.padding(padding)) { LoadingCenter() }
            } else if (results.isEmpty()) {
                Box(Modifier.padding(padding)) {
                    EmptyOrErrorState(
                        title = "Ничего не найдено",
                        subtitle = "Попробуйте смягчить параметры фильтра",
                        onRetry = { showForm = true }
                    )
                }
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
                    items(results, key = { it.uniqueKey }) { item ->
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
}
