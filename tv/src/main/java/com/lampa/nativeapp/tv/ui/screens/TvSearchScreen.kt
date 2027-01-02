package com.lampa.nativeapp.tv.ui.screens

import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.FilterChip
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.OutlinedButton
import androidx.tv.material3.Text
import com.lampa.nativeapp.AppContainer
import com.lampa.nativeapp.data.model.AppSettings
import com.lampa.nativeapp.data.model.ContentRow
import com.lampa.nativeapp.data.model.MediaType
import com.lampa.nativeapp.tv.ui.components.TvCarouselRow
import com.lampa.nativeapp.tv.ui.components.TvLoadingCenter
import com.lampa.nativeapp.ui.i18n.LocalStrings
import com.lampa.nativeapp.ui.state.GlobalSearchController
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TvSearchScreen(
    container: AppContainer,
    onOpenDetail: (MediaType, Int) -> Unit,
    onOpenTorrents: (MediaType, Int, String, String, String) -> Unit
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val settings by container.settingsRepository.settingsFlow.collectAsState(initial = AppSettings())
    val history by container.repository.observeSearchHistory().collectAsState(initial = emptyList())
    val strings = LocalStrings.current
    val scope = rememberCoroutineScope()

    var query by rememberSaveable { mutableStateOf("") }
    val searchController = remember(container) { GlobalSearchController(container) }
    val searchState by searchController.state.collectAsState()

    val voiceLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            val spoken = res.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.trim()
            if (!spoken.isNullOrBlank()) {
                query = spoken
                scope.launch { container.repository.recordSearchQuery(spoken) }
            }
        }
    }

    LaunchedEffect(query, settings.parseInGlobalSearch) {
        searchController.search(query, settings.parseInGlobalSearch)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 36.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { androidx.compose.material3.Text("Поиск фильмов, сериалов и торрентов...") },
                leadingIcon = { androidx.compose.material3.Icon(Icons.Rounded.Search, contentDescription = null) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = {
                    if (query.trim().length >= 2) {
                        scope.launch { container.repository.recordSearchQuery(query.trim()) }
                    }
                    focusManager.clearFocus()
                }),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.weight(1f)
            )
            OutlinedButton(onClick = {
                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_PROMPT, "Назовите фильм или сериал")
                }
                runCatching { voiceLauncher.launch(intent) }
                    .onFailure {
                        Toast.makeText(context, "Голосовой ввод недоступен на устройстве", Toast.LENGTH_SHORT).show()
                    }
            }) {
                Icon(Icons.Rounded.Mic, contentDescription = "Голосовой поиск")
                Spacer(Modifier.width(6.dp))
                Text("Голос")
            }
            if (query.isNotEmpty()) {
                OutlinedButton(onClick = { query = "" }) {
                    Icon(Icons.Rounded.Clear, contentDescription = strings.close)
                }
            }
        }

        val trimmed = query.trim()
        when {
            trimmed.length < 2 -> {
                if (history.isNotEmpty()) {
                    Column(
                        modifier = Modifier.padding(horizontal = 36.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text("История поиска", style = MaterialTheme.typography.titleMedium)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            history.forEach { item ->
                                FilterChip(
                                    selected = false,
                                    onClick = { query = item },
                                    leadingIcon = { Icon(Icons.Rounded.History, contentDescription = null) }
                                ) {
                                    Text(item)
                                }
                            }
                        }
                    }
                }
            }
            searchState.isSearching -> TvLoadingCenter("Ищем «$trimmed»...")
            else -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 32.dp),
                    verticalArrangement = Arrangement.spacedBy(22.dp)
                ) {
                    if (searchState.movieResults.isNotEmpty()) {
                        item("tv_search_movies") {
                            TvCarouselRow(
                                row = ContentRow("search_movies", strings.chipMovies, searchState.movieResults),
                                settings = settings,
                                onItemClick = {
                                    scope.launch { container.repository.recordSearchQuery(trimmed) }
                                    onOpenDetail(it.mediaType, it.id)
                                }
                            )
                        }
                    }
                    if (searchState.tvResults.isNotEmpty()) {
                        item("tv_search_tvs") {
                            TvCarouselRow(
                                row = ContentRow("search_tvs", strings.chipSeries, searchState.tvResults),
                                settings = settings,
                                onItemClick = {
                                    scope.launch { container.repository.recordSearchQuery(trimmed) }
                                    onOpenDetail(it.mediaType, it.id)
                                }
                            )
                        }
                    }
                    if (searchState.torrentResults.isNotEmpty()) {
                        item("tv_search_torrents") {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(
                                    text = "Торренты",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 36.dp)
                                )
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 36.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    items(searchState.torrentResults) { t ->
                                        Card(
                                            onClick = {
                                                scope.launch { container.repository.recordSearchQuery(trimmed) }
                                                onOpenTorrents(MediaType.MOVIE, 0, trimmed, "", "")
                                            },
                                            scale = CardDefaults.scale(focusedScale = 1.05f),
                                            modifier = Modifier
                                                .width(290.dp)
                                                .height(106.dp)
                                        ) {
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .padding(14.dp),
                                                verticalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text(
                                                    text = t.title,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis,
                                                    fontWeight = FontWeight.Medium
                                                )
                                                Text(
                                                    text = "${t.sizeFormatted} • ▲ ${t.seeders} • ${t.tracker}",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = MaterialTheme.colorScheme.primary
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
