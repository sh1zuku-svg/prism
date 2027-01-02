package com.lampa.nativeapp.tv.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.tv.material3.FilterChip
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.OutlinedButton
import androidx.tv.material3.Text
import com.lampa.nativeapp.AppContainer
import com.lampa.nativeapp.data.model.AppSettings
import com.lampa.nativeapp.data.model.BookmarkType
import com.lampa.nativeapp.data.model.ContentRow
import com.lampa.nativeapp.data.model.MediaType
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

    LaunchedEffect(selectedCategory, settings.tmdbLanguage) {
        loading = true
        rows = runCatching { container.tmdbApi.loadCategoryRows(selectedCategory) }.getOrDefault(emptyList())
        loading = false
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 36.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            listOf(
                "movie" to strings.chipMovies,
                "tv" to strings.chipSeries,
                "cartoon" to strings.chipCartoons,
                "anime" to "Аниме"
            ).forEach { (cat, label) ->
                FilterChip(
                    selected = selectedCategory == cat,
                    onClick = { selectedCategory = cat }
                ) {
                    Text(label)
                }
            }
        }

        if (loading) {
            TvLoadingCenter()
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(22.dp)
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
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = strings.navBookmarks,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 36.dp)
        )
        Row(
            modifier = Modifier.padding(horizontal = 36.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            listOf(
                BookmarkType.BOOK,
                BookmarkType.WATCH_LATER,
                BookmarkType.LOOK,
                BookmarkType.VIEWED,
                BookmarkType.LIKE
            ).forEach { bType ->
                FilterChip(
                    selected = selectedType == bType,
                    onClick = { selectedType = bType }
                ) {
                    Text(bType.labelRu)
                }
            }
        }

        if (items.isEmpty()) {
            androidx.compose.foundation.layout.Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = androidx.compose.ui.Alignment.Center
            ) {
                Text("Список пуст", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 156.dp),
                contentPadding = PaddingValues(horizontal = 36.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 36.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
        ) {
            Text(
                text = "История просмотров",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            if (items.isNotEmpty()) {
                OutlinedButton(onClick = {
                    scope.launch { container.repository.clearBookmarks(BookmarkType.HISTORY) }
                }) {
                    Text("Очистить")
                }
            }
        }

        if (items.isEmpty()) {
            androidx.compose.foundation.layout.Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = androidx.compose.ui.Alignment.Center
            ) {
                Text("История пуста", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 156.dp),
                contentPadding = PaddingValues(horizontal = 36.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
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
