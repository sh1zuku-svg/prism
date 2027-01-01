package com.lampa.nativeapp.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.lampa.nativeapp.AppContainer
import com.lampa.nativeapp.data.model.AppSettings
import com.lampa.nativeapp.data.model.BookmarkType
import com.lampa.nativeapp.data.model.CubAchievement
import com.lampa.nativeapp.data.model.CubNotice
import com.lampa.nativeapp.data.model.MediaItem
import com.lampa.nativeapp.data.model.MediaType
import com.lampa.nativeapp.data.model.TorrServerFileStat
import com.lampa.nativeapp.data.model.TorrServerTorrent
import com.lampa.nativeapp.data.remote.TmdbApi
import com.lampa.nativeapp.data.remote.TorrServerClient
import com.lampa.nativeapp.data.remote.TorrentTitleParser
import com.lampa.nativeapp.ui.components.EmptyOrErrorState
import com.lampa.nativeapp.ui.components.LoadingCenter
import com.lampa.nativeapp.ui.components.PosterMediaCard
import com.lampa.nativeapp.ui.components.TorrentPreloadDialog
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookmarksScreen(
    container: AppContainer,
    onOpenDetail: (MediaType, Int) -> Unit
) {
    val settings by container.settingsRepository.settingsFlow.collectAsState(initial = AppSettings())
    val account by container.settingsRepository.accountFlow.collectAsState(initial = com.lampa.nativeapp.data.model.CubAccount())
    val scope = rememberCoroutineScope()

    var selectedType by remember { mutableStateOf(BookmarkType.BOOK) }
    var mediaFilter by remember { mutableStateOf<MediaType?>(null) }

    val items by container.repository.observeBookmarksByType(selectedType).collectAsState(initial = emptyList())
    val filtered = remember(items, mediaFilter) {
        if (mediaFilter == null) items else items.filter { it.mediaType == mediaFilter }
    }

    val bookmarkTabs = remember { BookmarkType.entries.filter { it != BookmarkType.HISTORY } }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Закладки") },
                actions = {
                    if (account.isLoggedIn) {
                        IconButton(onClick = { scope.launch { container.repository.syncBookmarksWithCub() } }) {
                            Icon(Icons.Rounded.Sync, contentDescription = "Синхронизировать CUB")
                        }
                    }
                    if (items.isNotEmpty()) {
                        IconButton(onClick = { scope.launch { container.repository.clearBookmarks(selectedType) } }) {
                            Icon(Icons.Rounded.DeleteSweep, contentDescription = "Очистить категорию")
                        }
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
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(bookmarkTabs) { tab ->
                    FilterChip(
                        selected = selectedType == tab,
                        onClick = { selectedType = tab },
                        label = { Text(tab.labelRu) }
                    )
                }
            }
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(selected = mediaFilter == null, onClick = { mediaFilter = null }, label = { Text("Все") })
                FilterChip(selected = mediaFilter == MediaType.MOVIE, onClick = { mediaFilter = MediaType.MOVIE }, label = { Text("Фильмы") })
                FilterChip(selected = mediaFilter == MediaType.TV, onClick = { mediaFilter = MediaType.TV }, label = { Text("Сериалы") })
            }

            if (filtered.isEmpty()) {
                EmptyOrErrorState(
                    title = "В разделе «${selectedType.labelRu}» пусто",
                    subtitle = "Добавляйте фильмы и сериалы на их карточке"
                )
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 112.dp),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(filtered, key = { it.uniqueKey }) { item ->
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
    container: AppContainer,
    onBack: () -> Unit,
    onOpenDetail: (MediaType, Int) -> Unit
) {
    val settings by container.settingsRepository.settingsFlow.collectAsState(initial = AppSettings())
    val items by container.repository.observeBookmarksByType(BookmarkType.HISTORY).collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("История просмотров") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Назад")
                    }
                },
                actions = {
                    if (items.isNotEmpty()) {
                        IconButton(onClick = { scope.launch { container.repository.clearBookmarks(BookmarkType.HISTORY) } }) {
                            Icon(Icons.Rounded.DeleteSweep, contentDescription = "Очистить")
                        }
                    }
                }
            )
        }
    ) { padding ->
        if (items.isEmpty()) {
            Box(Modifier.padding(padding)) { EmptyOrErrorState("История пуста") }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
            ) {
                items(items, key = { it.uniqueKey }) { item ->
                    Card(
                        onClick = { onOpenDetail(item.mediaType, item.id) },
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            AsyncImage(
                                model = TmdbApi.imageUrl(item.posterPath, settings.posterSize, settings),
                                contentDescription = item.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .width(56.dp)
                                    .aspectRatio(2f / 3f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                if (item.year.isNotBlank()) {
                                    Text(item.year, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            IconButton(onClick = { scope.launch { container.repository.removeHistoryItem(item.id) } }) {
                                Icon(Icons.Rounded.Delete, contentDescription = "Удалить")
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
fun TimetableScreen(
    container: AppContainer,
    onBack: () -> Unit,
    onOpenDetail: (MediaType, Int) -> Unit
) {
    val settings by container.settingsRepository.settingsFlow.collectAsState(initial = AppSettings())
    val entries by container.repository.observeUpcomingTimetable().collectAsState(initial = emptyList())
    val grouped = remember(entries) { entries.groupBy { it.airDate } }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Календарь выхода серий") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Назад")
                    }
                }
            )
        }
    ) { padding ->
        if (grouped.isEmpty()) {
            Box(Modifier.padding(padding)) {
                EmptyOrErrorState(
                    title = "Расписание пусто",
                    subtitle = "Откройте интересующие сериалы, чтобы их новые серии появились в календаре"
                )
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
            ) {
                grouped.forEach { (date, list) ->
                    item("date_$date") {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.CalendarMonth, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text(date, style = MaterialTheme.typography.titleMedium)
                        }
                    }
                    items(list, key = { "${it.cardId}_${it.seasonNumber}_${it.episodeNumber}" }) { ep ->
                        Card(
                            onClick = { onOpenDetail(MediaType.TV, ep.cardId) },
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AsyncImage(
                                    model = TmdbApi.imageUrl(ep.posterPath ?: ep.stillPath, "w200", settings),
                                    contentDescription = ep.seriesName,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .width(52.dp)
                                        .aspectRatio(2f / 3f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(ep.seriesName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("S${ep.seasonNumber}E${ep.episodeNumber} • ${ep.episodeName}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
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
fun SubscribesScreen(
    container: AppContainer,
    onBack: () -> Unit,
    onOpenDetail: (MediaType, Int) -> Unit
) {
    val settings by container.settingsRepository.settingsFlow.collectAsState(initial = AppSettings())
    var items by remember { mutableStateOf<List<MediaItem>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        items = runCatching { container.cubApi.loadSubscribes() }.getOrDefault(emptyList())
        loading = false
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Подписки") },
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
            items.isEmpty() -> Box(Modifier.padding(padding)) {
                EmptyOrErrorState("Подписок нет", "Войдите в аккаунт CUB и подпишитесь на выход серий")
            }
            else -> LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 112.dp),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
            ) {
                items(items, key = { it.uniqueKey }) { item ->
                    PosterMediaCard(item = item, settings = settings, onClick = { onOpenDetail(item.mediaType, item.id) }, modifier = Modifier.fillMaxWidth())
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NoticesScreen(
    container: AppContainer,
    onBack: () -> Unit,
    onOpenDetail: (MediaType, Int) -> Unit
) {
    var notices by remember { mutableStateOf<List<CubNotice>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        notices = runCatching { container.cubApi.loadNotices() }.getOrDefault(emptyList())
        loading = false
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Уведомления") },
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
            notices.isEmpty() -> Box(Modifier.padding(padding)) {
                EmptyOrErrorState("Новых уведомлений нет")
            }
            else -> LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
            ) {
                items(notices, key = { it.id }) { n ->
                    Card(
                        onClick = {
                            n.card?.let { onOpenDetail(it.mediaType, it.id) }
                        },
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
                    ) {
                        ListItem(
                            headlineContent = { Text(n.title) },
                            supportingContent = { Text(n.description) },
                            leadingContent = { Icon(Icons.Rounded.Notifications, contentDescription = null) },
                            trailingContent = { Text(n.time, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AchievementsScreen(
    container: AppContainer,
    onBack: () -> Unit
) {
    var items by remember { mutableStateOf<List<CubAchievement>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        items = runCatching { container.cubApi.loadAchievements() }.getOrDefault(emptyList())
        loading = false
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Достижения") },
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
            items.isEmpty() -> Box(Modifier.padding(padding)) {
                EmptyOrErrorState("Достижения недоступны", "Войдите в аккаунт CUB для синхронизации")
            }
            else -> LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
            ) {
                items(items, key = { it.id }) { a ->
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = if (a.unlocked) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer
                        )
                    ) {
                        ListItem(
                            headlineContent = { Text(a.title) },
                            supportingContent = { Text(a.description) },
                            leadingContent = { Icon(Icons.Rounded.EmojiEvents, contentDescription = null) },
                            trailingContent = { Text("${a.progress}/${a.target}") }
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MyTorrentsScreen(
    container: AppContainer,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
    onPlayStream: (String, String, Int, MediaType, Int, Int) -> Unit
) {
    val context = LocalContext.current
    val settings by container.settingsRepository.settingsFlow.collectAsState(initial = AppSettings())
    var list by remember { mutableStateOf<List<TorrServerTorrent>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var activeFilesTorrent by remember { mutableStateOf<TorrServerTorrent?>(null) }
    var preloadJob by remember { mutableStateOf<Job?>(null) }
    var preloadingFileTitle by remember { mutableStateOf<String?>(null) }
    var preloadStats by remember { mutableStateOf<TorrServerClient.TorrServerLiveStats?>(null) }
    var preloadElapsedSec by remember { mutableIntStateOf(0) }
    var preloadLaunchAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    val scope = rememberCoroutineScope()

    fun startMyTorrentPreload(torr: TorrServerTorrent, idx: Int, file: TorrServerFileStat) {
        val hash = torr.hash
        activeFilesTorrent = null
        preloadJob?.cancel()
        preloadStats = null
        preloadElapsedSec = 0
        preloadingFileTitle = file.displayTitle

        var launched = false
        fun launchNow(queueItems: List<com.lampa.nativeapp.PlaybackEpisodeItem>) {
            if (launched) return
            launched = true
            preloadJob?.cancel()
            preloadingFileTitle = null
            preloadLaunchAction = null
            val url = queueItems[idx].streamUrl
            if (settings.useExternalPlayer) {
                val intent = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(Uri.parse(url), "video/*")
                    if (settings.externalPlayerPackage.isNotBlank()) {
                        setPackage(settings.externalPlayerPackage)
                    }
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                runCatching { context.startActivity(intent) }
            } else {
                container.activePlaybackQueue = com.lampa.nativeapp.PlaybackQueueContext(
                    torrHash = hash,
                    items = queueItems,
                    currentIndex = idx
                )
                onPlayStream(url, file.displayTitle, 0, MediaType.MOVIE, file.season ?: 0, file.episode ?: 0)
            }
        }

        preloadJob = scope.launch {
            val queueItems = torr.files.map { f ->
                com.lampa.nativeapp.PlaybackEpisodeItem(
                    title = f.displayTitle,
                    streamUrl = container.torrServer.buildStreamUrl(hash, f),
                    season = f.season ?: 0,
                    episode = f.episode ?: 0,
                    fileIndex = f.id
                )
            }
            preloadLaunchAction = { launchNow(queueItems) }

            launch { container.torrServer.markViewed(hash, file.id) }

            if (!settings.torrserverPreload) {
                launchNow(queueItems)
                return@launch
            }

            val preloadDeferred = async {
                container.torrServer.preload(hash, file.id)
            }
            val timerJob = launch {
                while (isActive) {
                    delay(1000L)
                    preloadElapsedSec += 1
                }
            }
            val statsJob = launch {
                while (isActive && !preloadDeferred.isCompleted) {
                    val st = container.torrServer.getTorrentLiveStats(hash)
                    if (st != null) {
                        preloadStats = st
                        if (st.preloadSize > 0L && st.preloadedBytes >= st.preloadSize) {
                            break
                        }
                    }
                    delay(400L)
                }
            }
            try {
                while (isActive && !preloadDeferred.isCompleted && statsJob.isActive) {
                    delay(150L)
                }
                if (preloadDeferred.isCompleted) {
                    preloadDeferred.await()
                } else {
                    withTimeoutOrNull(450L) { preloadDeferred.await() }
                }
            } finally {
                statsJob.cancel()
                timerJob.cancel()
                preloadDeferred.cancel()
            }
            if (isActive) {
                launchNow(queueItems)
            }
        }
    }

    suspend fun reload() {
        loading = true
        list = runCatching { container.torrServer.listTorrents() }.getOrDefault(emptyList())
        loading = false
    }

    LaunchedEffect(settings.activeTorrServerUrl) { reload() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Мои торренты") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Назад")
                    }
                },
                actions = {
                    IconButton(onClick = { scope.launch { reload() } }) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Обновить")
                    }
                }
            )
        }
    ) { padding ->
        when {
            loading -> Box(Modifier.padding(padding)) { LoadingCenter() }
            settings.activeTorrServerUrl.isBlank() -> Box(Modifier.padding(padding)) {
                EmptyOrErrorState(
                    title = "TorrServer не настроен",
                    subtitle = "Укажите адрес TorrServer в настройках",
                    onRetry = onOpenSettings
                )
            }
            list.isEmpty() -> Box(Modifier.padding(padding)) {
                EmptyOrErrorState("Список торрентов на сервере пуст")
            }
            else -> LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
            ) {
                items(list, key = { it.hash }) { torr ->
                    Card(
                        onClick = {
                            scope.launch {
                                val res = container.torrServer.waitForFiles(torr.hash, maxAttempts = 4)
                                activeFilesTorrent = res.getOrNull() ?: torr
                            }
                        },
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(torr.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text(
                                    TorrentTitleParser.formatBytes(torr.torrentSize),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(onClick = {
                                scope.launch {
                                    container.torrServer.dropTorrent(torr.hash)
                                    reload()
                                }
                            }) {
                                Icon(Icons.Rounded.Delete, contentDescription = "Удалить")
                            }
                        }
                    }
                }
            }
        }
    }

    activeFilesTorrent?.let { torr ->
        ModalBottomSheet(onDismissRequest = { activeFilesTorrent = null }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(bottom = 16.dp)
            ) {
                Text(
                    torr.title,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
                )
                if (torr.files.isEmpty()) {
                    Text(
                        "Файлы ещё не получены",
                        modifier = Modifier.padding(20.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 460.dp)
                    ) {
                        itemsIndexed(torr.files, key = { _, f -> f.id }) { idx, file ->
                            ListItem(
                                headlineContent = { Text(file.displayTitle, maxLines = 2) },
                                supportingContent = { Text(TorrentTitleParser.formatBytes(file.lengthBytes)) },
                                leadingContent = { Icon(Icons.Rounded.PlayArrow, contentDescription = null) },
                                trailingContent = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        if (file.viewed) Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                        IconButton(onClick = {
                                            val hash = torr.hash
                                            scope.launch {
                                                val dlUrl = container.torrServer.buildStreamUrl(hash, file)
                                                container.downloadManager.enqueue(
                                                    com.lampa.nativeapp.data.remote.DownloadRequest(
                                                        url = dlUrl,
                                                        title = file.displayTitle,
                                                        sourceType = "TORRENT",
                                                        season = file.season ?: 0,
                                                        episode = file.episode ?: 0,
                                                        torrHash = hash,
                                                        torrFileId = file.id
                                                    )
                                                ).onSuccess {
                                                    Toast.makeText(context, "Добавлено в загрузки: ${file.displayTitle}", Toast.LENGTH_SHORT).show()
                                                }.onFailure { err ->
                                                    Toast.makeText(context, err.localizedMessage ?: "Ошибка загрузки", Toast.LENGTH_SHORT).show()
                                                }
                                            }
                                        }) {
                                            Icon(Icons.Rounded.Download, contentDescription = "Скачать")
                                        }
                                    }
                                },
                                modifier = Modifier.clickable {
                                    startMyTorrentPreload(torr, idx, file)
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    preloadingFileTitle?.let { fileTitle ->
        TorrentPreloadDialog(
            fileTitle = fileTitle,
            stats = preloadStats,
            elapsedSeconds = preloadElapsedSec,
            onLaunchNow = { preloadLaunchAction?.invoke() },
            onCancel = {
                preloadJob?.cancel()
                preloadingFileTitle = null
                preloadLaunchAction = null
            }
        )
    }
}
