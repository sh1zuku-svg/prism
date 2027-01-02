package com.lampa.nativeapp.tv.ui.screens

import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import android.view.KeyEvent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.FilterChip
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.OutlinedButton
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import com.lampa.nativeapp.AppContainer
import com.lampa.nativeapp.data.model.AppSettings
import com.lampa.nativeapp.data.model.ContentRow
import com.lampa.nativeapp.data.model.MediaType
import com.lampa.nativeapp.data.remote.TmdbApi
import com.lampa.nativeapp.tv.ui.components.TvCarouselRow
import com.lampa.nativeapp.tv.ui.components.TvLoadingCenter
import com.lampa.nativeapp.ui.i18n.LocalStrings
import com.lampa.nativeapp.ui.state.GlobalSearchController
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TvSearchScreen(
    container: AppContainer,
    initialQuery: String = "",
    onConsumeInitialQuery: () -> Unit = {},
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
    val searchFieldFocus = remember { FocusRequester() }

    LaunchedEffect(initialQuery) {
        val cleaned = initialQuery.trim()
        if (cleaned.isNotBlank()) {
            query = cleaned
            scope.launch { container.repository.recordSearchQuery(cleaned) }
            onConsumeInitialQuery()
        } else {
            runCatching { searchFieldFocus.requestFocus() }
        }
    }

    val voiceIntent = remember(settings.appLanguage) {
        val bcp47 = when (settings.appLanguage) {
            "uk" -> "uk-UA"
            "en" -> "en-US"
            else -> "ru-RU"
        }
        Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, bcp47)
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Назовите фильм или сериал")
        }
    }
    val hasVoiceRecognizer = remember(voiceIntent) {
        voiceIntent.resolveActivity(context.packageManager) != null
    }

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
                    focusManager.moveFocus(FocusDirection.Down)
                }),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.border,
                    focusedTextColor = MaterialTheme.colorScheme.onSurface,
                    unfocusedTextColor = MaterialTheme.colorScheme.onSurface
                ),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .weight(1f)
                    .focusRequester(searchFieldFocus)
                    .onPreviewKeyEvent { keyEvent ->
                        if (keyEvent.nativeKeyEvent.action == KeyEvent.ACTION_DOWN &&
                            keyEvent.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_DPAD_DOWN
                        ) {
                            focusManager.moveFocus(FocusDirection.Down)
                            true
                        } else {
                            false
                        }
                    }
            )
            OutlinedButton(onClick = {
                if (!hasVoiceRecognizer) {
                    Toast.makeText(
                        context,
                        "Голосовой поиск Google Ассистента недоступен на этом устройстве",
                        Toast.LENGTH_SHORT
                    ).show()
                } else {
                    runCatching { voiceLauncher.launch(voiceIntent) }.onFailure {
                        Toast.makeText(context, "Не удалось запустить голосовой ввод", Toast.LENGTH_SHORT).show()
                    }
                }
            }) {
                Icon(Icons.Rounded.Mic, contentDescription = "Голосовой поиск")
                Spacer(Modifier.width(6.dp))
                Text("Голос")
            }
            if (query.isNotEmpty()) {
                OutlinedButton(onClick = {
                    query = ""
                    runCatching { searchFieldFocus.requestFocus() }
                }) {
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
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("История поиска", style = MaterialTheme.typography.titleMedium)
                            OutlinedButton(onClick = {
                                scope.launch { container.repository.clearSearchHistory() }
                                runCatching { searchFieldFocus.requestFocus() }
                            }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Очистить")
                            }
                        }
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
                } else {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = "Введите минимум 2 символа или нажмите «Голос»",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            searchState.isSearching -> TvLoadingCenter("Ищем «$trimmed»...")
            searchState.movieResults.isEmpty() &&
                searchState.tvResults.isEmpty() &&
                searchState.personResults.isEmpty() &&
                searchState.torrentResults.isEmpty() -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = "По запросу «$trimmed» ничего не найдено",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            else -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 32.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp)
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
                    if (searchState.personResults.isNotEmpty()) {
                        item("tv_search_people") {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = "Персоны",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 36.dp)
                                )
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 36.dp, vertical = 12.dp),
                                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    items(searchState.personResults, key = { "person_${it.id}" }) { person ->
                                        Card(
                                            onClick = { query = person.name },
                                            shape = CardDefaults.shape(RoundedCornerShape(12.dp)),
                                            scale = CardDefaults.scale(focusedScale = 1.06f),
                                            border = CardDefaults.border(
                                                focusedBorder = Border(
                                                    border = BorderStroke(2.dp, MaterialTheme.colorScheme.primary),
                                                    shape = RoundedCornerShape(12.dp)
                                                )
                                            ),
                                            modifier = Modifier.width(136.dp)
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(10.dp),
                                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                                horizontalAlignment = Alignment.CenterHorizontally
                                            ) {
                                                val photo = TmdbApi.imageUrl(person.profilePath, "w185", settings)
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .aspectRatio(1f)
                                                        .clip(RoundedCornerShape(10.dp)),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Person,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                    if (photo.isNotBlank()) {
                                                        AsyncImage(
                                                            model = photo,
                                                            contentDescription = person.name,
                                                            contentScale = ContentScale.Crop,
                                                            modifier = Modifier.fillMaxSize()
                                                        )
                                                    }
                                                }
                                                Text(
                                                    text = person.name,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    fontWeight = FontWeight.Medium,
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
                    if (searchState.torrentResults.isNotEmpty()) {
                        item("tv_search_torrents") {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = "Торренты",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 36.dp)
                                )
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 36.dp, vertical = 12.dp),
                                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    itemsIndexed(searchState.torrentResults) { idx, t ->
                                        Card(
                                            onClick = {
                                                scope.launch { container.repository.recordSearchQuery(trimmed) }
                                                onOpenTorrents(MediaType.MOVIE, 0, t.title.ifBlank { trimmed }, "", "")
                                            },
                                            shape = CardDefaults.shape(RoundedCornerShape(12.dp)),
                                            scale = CardDefaults.scale(focusedScale = 1.05f),
                                            border = CardDefaults.border(
                                                focusedBorder = Border(
                                                    border = BorderStroke(2.dp, MaterialTheme.colorScheme.primary),
                                                    shape = RoundedCornerShape(12.dp)
                                                )
                                            ),
                                            modifier = Modifier
                                                .width(300.dp)
                                                .height(108.dp)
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
                                                    color = MaterialTheme.colorScheme.primary,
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
