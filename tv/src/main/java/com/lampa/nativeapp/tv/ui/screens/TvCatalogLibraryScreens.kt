package com.lampa.nativeapp.tv.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Button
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
