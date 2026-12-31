package com.lampa.nativeapp.ui.screens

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import com.lampa.nativeapp.AppContainer
import com.lampa.nativeapp.data.model.AppSettings
import com.lampa.nativeapp.data.model.CastMember
import com.lampa.nativeapp.data.model.ContentRow
import com.lampa.nativeapp.data.model.MediaItem
import com.lampa.nativeapp.data.model.MediaType
import com.lampa.nativeapp.data.model.TorrentResult
import com.lampa.nativeapp.data.remote.TmdbApi
import com.lampa.nativeapp.data.remote.TorrentParserClient
import com.lampa.nativeapp.ui.components.EmptyOrErrorState
import com.lampa.nativeapp.ui.components.LoadingCenter
import com.lampa.nativeapp.ui.components.MediaCarouselRow
import com.lampa.nativeapp.ui.components.SectionHeader
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(
    container: AppContainer,
    onOpenDetail: (MediaType, Int) -> Unit,
    onOpenPerson: (Int) -> Unit,
    onOpenMoreList: (String, String, String, MediaType) -> Unit,
    onOpenTorrentSearch: (MediaType, Int, String, String, String) -> Unit
) {
    val settings by container.settingsRepository.settingsFlow.collectAsState(initial = AppSettings())
    val history by container.repository.observeSearchHistory().collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()

    var query by remember { mutableStateOf("") }
    var movieResults by remember { mutableStateOf<List<MediaItem>>(emptyList()) }
    var tvResults by remember { mutableStateOf<List<MediaItem>>(emptyList()) }
    var personResults by remember { mutableStateOf<List<CastMember>>(emptyList()) }
    var torrentResults by remember { mutableStateOf<List<TorrentResult>>(emptyList()) }
    var isSearching by remember { mutableStateOf(false) }

    LaunchedEffect(query, settings.parseInGlobalSearch) {
        val trimmed = query.trim()
        if (trimmed.length < 2) {
            movieResults = emptyList()
            tvResults = emptyList()
            personResults = emptyList()
            torrentResults = emptyList()
            isSearching = false
            return@LaunchedEffect
        }
        isSearching = true
        delay(420L)
        container.repository.recordSearchQuery(trimmed)
        val (movies, tvs, persons) = container.tmdbApi.searchMulti(trimmed)
        movieResults = movies.results
        tvResults = tvs.results
        personResults = persons.results

        if (settings.parseInGlobalSearch) {
            val outcome = container.torrentParser.search(trimmed, null)
            torrentResults = (outcome as? TorrentParserClient.SearchOutcome.Success)
                ?.results?.sortedByDescending { it.seeders }?.take(8).orEmpty()
        } else {
            torrentResults = emptyList()
        }
        isSearching = false
    }

    Scaffold(
        topBar = { TopAppBar(title = { Text("Поиск") }) }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Название фильма, сериала или актёр...") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Rounded.Clear, contentDescription = "Очистить")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(28.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            )

            if (query.trim().length < 2) {
                if (history.isEmpty()) {
                    EmptyOrErrorState(
                        title = "Поиск по базе TMDB и торрентам",
                        subtitle = "Введите минимум 2 символа"
                    )
                } else {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("История поиска", style = MaterialTheme.typography.titleMedium)
                            TextButton(onClick = { scope.launch { container.repository.clearSearchHistory() } }) {
                                Text("Очистить")
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            history.forEach { item ->
                                InputChip(
                                    selected = false,
                                    onClick = { query = item },
                                    label = { Text(item) },
                                    leadingIcon = { Icon(Icons.Rounded.History, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                    trailingIcon = {
                                        Icon(
                                            Icons.Rounded.DeleteOutline,
                                            contentDescription = "Удалить",
                                            modifier = Modifier
                                                .size(16.dp)
                                                .clickable {
                                                    scope.launch { container.repository.deleteSearchQuery(item) }
                                                }
                                        )
                                    }
                                )
                            }
                        }
                    }
                }
            } else if (isSearching) {
                LoadingCenter("Ищем «$query»...")
            } else if (movieResults.isEmpty() && tvResults.isEmpty() && personResults.isEmpty() && torrentResults.isEmpty()) {
                EmptyOrErrorState("По запросу «$query» ничего не найдено")
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) {
                    if (movieResults.isNotEmpty()) {
                        item("movies") {
                            MediaCarouselRow(
                                row = ContentRow(
                                    id = "search_movies",
                                    title = "Фильмы",
                                    items = movieResults,
                                    categoryUrl = "search/movie?query=${java.net.URLEncoder.encode(query.trim(), "UTF-8")}"
                                ),
                                settings = settings,
                                onItemClick = { onOpenDetail(it.mediaType, it.id) },
                                onMoreClick = {
                                    onOpenMoreList("tmdb", "search/movie?query=${java.net.URLEncoder.encode(query.trim(), "UTF-8")}", "Фильмы: $query", MediaType.MOVIE)
                                }
                            )
                        }
                    }
                    if (tvResults.isNotEmpty()) {
                        item("tvs") {
                            MediaCarouselRow(
                                row = ContentRow(
                                    id = "search_tvs",
                                    title = "Сериалы",
                                    items = tvResults,
                                    categoryUrl = "search/tv?query=${java.net.URLEncoder.encode(query.trim(), "UTF-8")}"
                                ),
                                settings = settings,
                                onItemClick = { onOpenDetail(it.mediaType, it.id) },
                                onMoreClick = {
                                    onOpenMoreList("tmdb", "search/tv?query=${java.net.URLEncoder.encode(query.trim(), "UTF-8")}", "Сериалы: $query", MediaType.TV)
                                }
                            )
                        }
                    }
                    if (personResults.isNotEmpty()) {
                        item("persons") {
                            SectionHeader("Персоны")
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                items(personResults, key = { it.id }) { person ->
                                    Column(
                                        modifier = Modifier
                                            .width(92.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable { onOpenPerson(person.id) },
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        SubcomposeAsyncImage(
                                            model = TmdbApi.imageUrl(person.profilePath, "w200", settings),
                                            contentDescription = person.name,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(72.dp)
                                                .clip(CircleShape)
                                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                        )
                                        Spacer(Modifier.height(4.dp))
                                        Text(
                                            person.name,
                                            style = MaterialTheme.typography.bodySmall,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.height(12.dp))
                        }
                    }
                    if (torrentResults.isNotEmpty()) {
                        item("torrents_header") {
                            SectionHeader(
                                title = "Торренты (парсер)",
                                onMoreClick = { onOpenTorrentSearch(MediaType.MOVIE, 0, query.trim(), "", "") }
                            )
                        }
                        items(torrentResults, key = { it.hash + it.tracker }) { t ->
                            Card(
                                onClick = { onOpenTorrentSearch(MediaType.MOVIE, 0, query.trim(), "", "") },
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 4.dp)
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(t.title, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        "${t.sizeFormatted} • Сиды: ${t.seeders} • ${t.tracker}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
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
