package com.lampa.nativeapp.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AddReaction
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Downloading
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.lampa.nativeapp.AppContainer
import com.lampa.nativeapp.data.model.AppSettings
import com.lampa.nativeapp.data.model.BookmarkType
import com.lampa.nativeapp.data.model.CommentItem
import com.lampa.nativeapp.data.model.ContentRow
import com.lampa.nativeapp.data.model.EpisodeInfo
import com.lampa.nativeapp.data.model.MediaDetail
import com.lampa.nativeapp.data.model.MediaType
import com.lampa.nativeapp.data.model.PersonDetail
import com.lampa.nativeapp.data.model.ReactionItem
import com.lampa.nativeapp.data.remote.DownloadStatus
import com.lampa.nativeapp.data.remote.TmdbApi
import com.lampa.nativeapp.plugin.PluginPlayRequest
import com.lampa.nativeapp.ui.components.DownloadSourcePickerSheet
import com.lampa.nativeapp.ui.components.EmptyOrErrorState
import com.lampa.nativeapp.ui.components.LoadingCenter
import com.lampa.nativeapp.ui.components.MediaCarouselRow
import com.lampa.nativeapp.ui.components.SectionHeader
import com.lampa.nativeapp.ui.i18n.LocalStrings
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DetailScreen(
    mediaType: MediaType,
    id: Int,
    container: AppContainer,
    onBack: () -> Unit,
    onOpenDetail: (MediaType, Int) -> Unit,
    onOpenPerson: (Int) -> Unit,
    onOpenTorrents: (MediaType, Int, String, String, String) -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenSettings: () -> Unit,
    onPlayLocal: (String, String, Int, MediaType, Int, Int) -> Unit
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val settings by container.settingsRepository.settingsFlow.collectAsState(initial = AppSettings())
    val account by container.settingsRepository.accountFlow.collectAsState(initial = com.lampa.nativeapp.data.model.CubAccount())
    val activeBookmarks by container.repository.observeCardBookmarkTypes(id).collectAsState(initial = emptySet())
    val timelines by container.repository.observeTimelinesForCard(id).collectAsState(initial = emptyList())
    val cardDownloads by container.downloadManager.observeForCard(id).collectAsState(initial = emptyList())
    val allPluginActions by container.pluginBridge.cardActionsByKey.collectAsState()
    val activePluginModal by container.pluginBridge.activeModal.collectAsState()
    val cardKey = "${mediaType.apiValue}_$id"
    val pluginActions = allPluginActions[cardKey].orEmpty()
    val scope = rememberCoroutineScope()

    var detail by remember { mutableStateOf<MediaDetail?>(null) }
    var extRatings by remember { mutableStateOf<com.lampa.nativeapp.data.remote.ExternalRatings?>(null) }
    var shikimoriScore by remember { mutableStateOf<String?>(null) }
    var reactions by remember { mutableStateOf<List<ReactionItem>>(emptyList()) }
    var comments by remember { mutableStateOf<List<CommentItem>>(emptyList()) }
    var episodes by remember { mutableStateOf<List<EpisodeInfo>>(emptyList()) }
    var loadingEpisodes by remember { mutableStateOf(false) }
    var seasonJob by remember { mutableStateOf<Job?>(null) }
    var selectedSeason by remember { mutableIntStateOf(1) }
    var loading by remember { mutableStateOf(true) }
    var adultConfirmed by remember { mutableStateOf(false) }

    var showBookmarksSheet by remember { mutableStateOf(false) }
    var showReactionSheet by remember { mutableStateOf(false) }
    var showTrailersSheet by remember { mutableStateOf(false) }
    var showPcCastDialog by remember { mutableStateOf(false) }

    var showDownloadPicker by remember { mutableStateOf(false) }
    var downloadTargetSeason by remember { mutableStateOf<Int?>(null) }
    var downloadTargetEpisode by remember { mutableStateOf<Int?>(null) }
    var capturedPluginDownload by remember { mutableStateOf<PluginPlayRequest?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            container.pendingDownloadPluginRequest = null
        }
    }
    var commentDraft by remember { mutableStateOf("") }
    var sendingComment by remember { mutableStateOf(false) }
    var commentError by remember { mutableStateOf<String?>(null) }
    var reactionMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(mediaType, id) {
        loading = true
        extRatings = null
        shikimoriScore = null
        reactions = emptyList()
        comments = emptyList()
        val loaded = try {
            container.tmdbApi.loadMediaDetail(id, mediaType)
        } catch (_: Exception) {
            null
        }
        detail = loaded
        if (loaded != null) {
            episodes = loaded.episodes
            selectedSeason = loaded.seasons.firstOrNull()?.seasonNumber ?: 1
        }
        loading = false

        if (loaded != null) {
            launch {
                reactions = runCatching { container.cubApi.loadReactions(mediaType, id) }
                    .getOrDefault(emptyList())
            }
            launch {
                comments = runCatching { container.cubApi.loadComments(mediaType, id) }
                    .getOrDefault(emptyList())
            }
            launch {
                runCatching { container.repository.updateTimetableFromDetail(loaded) }
            }
            launch {
                container.pluginBridge.dispatchCardOpened(loaded.item)
            }
            launch {
                extRatings = runCatching {
                    container.ratingsApi.fetchRatings(
                        cardId = id,
                        mediaType = mediaType,
                        imdbId = loaded.item.imdbId,
                        initialImdbRating = loaded.item.imdbRating,
                        initialKpRating = loaded.item.kpRating
                    )
                }.getOrNull()
            }
            val looksAnime = loaded.genres.any { it.id == 16 } || loaded.item.originalLanguage.equals("ja", ignoreCase = true)
            if (looksAnime) {
                launch {
                    shikimoriScore = runCatching {
                        container.trackerSync.lookupShikimoriAnime(
                            loaded.item.title,
                            loaded.item.originalTitle
                        )?.score?.takeIf { it.isNotBlank() && it != "0.0" }
                    }.getOrNull()
                }
            }
        }
    }

    val strings = com.lampa.nativeapp.ui.i18n.LocalStrings.current
    if (loading) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {},
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = strings.back)
                        }
                    }
                )
            }
        ) { p -> com.lampa.nativeapp.ui.components.DetailScreenSkeleton(Modifier.padding(p)) }
        return
    }

    val d = detail
    if (d == null) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {},
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = strings.back)
                        }
                    }
                )
            }
        ) { p -> Box(Modifier.padding(p)) { EmptyOrErrorState("Карточка не найдена", isError = true) } }
        return
    }

    if ((d.isAdultBlocked && !adultConfirmed) || d.isLgbtBlocked) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text(d.item.title) },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = strings.back)
                        }
                    }
                )
            }
        ) { p ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(p)
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(Icons.Rounded.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(48.dp))
                    Text(
                        if (d.isLgbtBlocked) "Контент скрыт фильтром" else "Контент 18+",
                        style = MaterialTheme.typography.titleLarge
                    )
                    if (!d.isLgbtBlocked) {
                        Button(onClick = { adultConfirmed = true }) {
                            Text("Подтвердить 18+ и показать")
                        }
                    }
                }
            }
        }
        return
    }

    val timelineMap = remember(timelines) {
        timelines.associateBy { "${it.season}_${it.episode}" }
    }

    fun sendComment() {
        val txt = commentDraft.trim()
        if (txt.isBlank() || sendingComment) return
        scope.launch {
            sendingComment = true
            commentError = null
            try {
                val ok = container.cubApi.addComment(mediaType, id, txt)
                if (ok) {
                    commentDraft = ""
                    focusManager.clearFocus()
                    comments = container.cubApi.loadComments(mediaType, id)
                } else {
                    commentError = "Не удалось отправить комментарий"
                }
            } finally {
                sendingComment = false
            }
        }
    }

    fun shareCard() {
        val shareText = buildString {
            append(d.item.title)
            if (d.item.year.isNotBlank()) append(" (${d.item.year})")
            if (d.item.voteAverage > 0.0) {
                append("\nTMDB ${String.format(Locale.US, "%.1f", d.item.voteAverage)}")
            }
            extRatings?.imdbRating?.let { append(" • IMDb $it") }
            extRatings?.kpRating?.let { append(" • КП $it") }
            if (d.item.overview.isNotBlank()) {
                append("\n\n")
                append(d.item.overview.take(220))
                if (d.item.overview.length > 220) append("...")
            }
            append("\n\nhttps://www.themoviedb.org/${mediaType.apiValue}/$id")
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, d.item.title)
            putExtra(Intent.EXTRA_TEXT, shareText)
        }
        runCatching {
            context.startActivity(Intent.createChooser(intent, strings.share))
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(d.item.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = strings.back)
                    }
                },
                actions = {
                    IconButton(onClick = { shareCard() }) {
                        Icon(
                            Icons.Rounded.Share,
                            contentDescription = strings.share
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f)
                )
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .navigationBarsPadding()
                .imePadding(),
            contentPadding = PaddingValues(bottom = 32.dp)
        ) {
            // Backdrop + Poster Header
            item("header") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(240.dp)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                ) {
                    val backdrop = TmdbApi.imageUrl(d.item.backdropPath ?: d.item.posterPath, "w1280", settings)
                    if (backdrop.isNotBlank()) {
                        AsyncImage(
                            model = backdrop,
                            contentDescription = d.item.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    0.0f to Color.Transparent,
                                    1.0f to MaterialTheme.colorScheme.surface
                                )
                            )
                    )
                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.Bottom
                    ) {
                        val poster = TmdbApi.imageUrl(d.item.posterPath, settings.posterSize, settings)
                        AsyncImage(
                            model = poster,
                            contentDescription = d.item.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .width(104.dp)
                                .aspectRatio(2f / 3f)
                                .clip(RoundedCornerShape(16.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(d.item.title, style = MaterialTheme.typography.headlineMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            if (d.item.originalTitle.isNotBlank() && d.item.originalTitle != d.item.title) {
                                Text(
                                    d.item.originalTitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (d.tagline.isNotBlank()) {
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    d.tagline,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            // Metadata chips & ratings
            item("meta") {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (d.item.voteAverage > 0.0) {
                            SuggestionChip(
                                onClick = {},
                                icon = { Icon(Icons.Rounded.Star, contentDescription = null, tint = Color(0xFFFFC107), modifier = Modifier.size(16.dp)) },
                                label = { Text("TMDB ${String.format(Locale.US, "%.1f", d.item.voteAverage)}") }
                            )
                        }
                        val imdbScore = extRatings?.imdbRating ?: d.item.imdbRating
                        if (!imdbScore.isNullOrBlank()) {
                            SuggestionChip(
                                onClick = {},
                                label = { Text("IMDb $imdbScore") }
                            )
                        }
                        val kpScore = extRatings?.kpRating ?: d.item.kpRating
                        if (!kpScore.isNullOrBlank()) {
                            SuggestionChip(
                                onClick = {},
                                label = { Text("КП $kpScore") }
                            )
                        }
                        if (!shikimoriScore.isNullOrBlank()) {
                            SuggestionChip(
                                onClick = {},
                                label = { Text("Shikimori $shikimoriScore") }
                            )
                        }
                        if (d.item.year.isNotBlank()) {
                            SuggestionChip(onClick = {}, label = { Text(d.item.year) })
                        }
                        if (d.runtime > 0) {
                            SuggestionChip(onClick = {}, label = { Text("${d.runtime} мин") })
                        }
                        if (d.pgRating.isNotBlank()) {
                            SuggestionChip(onClick = {}, label = { Text(d.pgRating) })
                        }
                        if (d.productionCountries.isNotEmpty()) {
                            SuggestionChip(onClick = {}, label = { Text(d.productionCountries.take(2).joinToString(", ")) })
                        }
                    }

                    if (d.genres.isNotEmpty()) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            d.genres.joinToString(" • ") { it.name },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Action Buttons
            item("actions") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = {
                                scope.launch { container.repository.addToHistory(d.item) }
                                onOpenTorrents(
                                    d.item.mediaType,
                                    d.item.id,
                                    d.item.title,
                                    d.item.originalTitle,
                                    d.item.year
                                )
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Торренты")
                        }

                        FilledTonalButton(
                            onClick = {
                                downloadTargetSeason = if (d.item.mediaType == MediaType.TV) selectedSeason else null
                                downloadTargetEpisode = null
                                capturedPluginDownload = null
                                showDownloadPicker = true
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(strings.downloadSelected)
                        }
                    }

                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (d.trailers.isNotEmpty()) {
                            OutlinedButton(
                                onClick = { showTrailersSheet = true }
                            ) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Трейлер")
                            }
                        }

                        val hasAnyBookmark = activeBookmarks.any { it != BookmarkType.HISTORY }
                        OutlinedButton(
                            onClick = { showBookmarksSheet = true }
                        ) {
                            Icon(
                                if (hasAnyBookmark) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Закладки")
                        }

                        if (settings.showCardReactions) {
                            OutlinedButton(
                                onClick = { showReactionSheet = true }
                            ) {
                                Icon(Icons.Rounded.AddReaction, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Реакция")
                            }
                        }
                    }

                    val completedDownload = cardDownloads.firstOrNull { it.status == DownloadStatus.COMPLETED }
                    val activeDownload = cardDownloads.firstOrNull {
                        it.status == DownloadStatus.DOWNLOADING ||
                            it.status == DownloadStatus.QUEUED ||
                            it.status == DownloadStatus.WAITING_WIFI
                    }
                    if (completedDownload != null && d.item.mediaType == MediaType.MOVIE) {
                        Surface(
                            onClick = {
                                onPlayLocal(
                                    container.downloadManager.playableUriFor(completedDownload),
                                    completedDownload.title,
                                    d.item.id,
                                    d.item.mediaType,
                                    0,
                                    0
                                )
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Rounded.DownloadDone, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                                Text(
                                    strings.downloadOfflineWatch,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.weight(1f)
                                )
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                            }
                        }
                    } else if (activeDownload != null) {
                        Surface(
                            onClick = onOpenDownloads,
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh
                        ) {
                            val pct = if (activeDownload.totalBytes > 0L) {
                                " (${((activeDownload.bytesDownloaded * 100L) / activeDownload.totalBytes).toInt().coerceIn(0, 100)}%)"
                            } else ""
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Rounded.Downloading, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Text(
                                    "${strings.downloadRunning}$pct • ${strings.downloadsTitle}",
                                    style = MaterialTheme.typography.labelLarge,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }

                    if (pluginActions.isNotEmpty()) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            pluginActions.forEach { act ->
                                AssistChip(
                                    onClick = {
                                        container.pluginBridge.triggerAction(act.id)
                                    },
                                    label = { Text(act.title) },
                                    leadingIcon = { Icon(Icons.Rounded.Extension, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                )
                            }
                        }
                    }
                }
            }

            // CUB Reactions summary
            if (settings.showCardReactions && reactions.isNotEmpty()) {
                item("reactions_bar") {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(reactions, key = { it.type }) { r ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(reactionEmoji(r.type))
                                    Text(reactionLabel(r.type), style = MaterialTheme.typography.labelMedium)
                                    Text("${r.counter}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }
                    reactionMessage?.let { msg ->
                        Text(
                            msg,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            // Overview
            if (d.item.overview.isNotBlank()) {
                item("overview") {
                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                        Text("Описание", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            d.item.overview,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.9f)
                        )
                    }
                }
            }

            // TV Seasons & Episodes
            if (d.item.mediaType == MediaType.TV && d.seasons.isNotEmpty()) {
                item("seasons") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(end = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Box(modifier = Modifier.weight(1f)) {
                            SectionHeader("Сезоны и серии")
                        }
                        TextButton(onClick = {
                            downloadTargetSeason = selectedSeason
                            downloadTargetEpisode = null
                            capturedPluginDownload = null
                            showDownloadPicker = true
                        }) {
                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("${strings.downloadSeasonBtn} $selectedSeason")
                        }
                    }
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(d.seasons, key = { it.seasonNumber }) { s ->
                            FilterChip(
                                selected = selectedSeason == s.seasonNumber,
                                onClick = {
                                    selectedSeason = s.seasonNumber
                                    seasonJob?.cancel()
                                    seasonJob = scope.launch {
                                        loadingEpisodes = true
                                        try {
                                            episodes = container.tmdbApi.loadSeasonEpisodes(d.item.id, s.seasonNumber)
                                        } finally {
                                            loadingEpisodes = false
                                        }
                                    }
                                },
                                label = { Text("Сезон ${s.seasonNumber}") }
                            )
                        }
                    }
                    if (loadingEpisodes) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(24.dp))
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }

                items(episodes, key = { "ep_${it.seasonNumber}_${it.episodeNumber}" }) { ep ->
                    val tl = timelineMap["${ep.seasonNumber}_${ep.episodeNumber}"]
                    val pct = tl?.percent ?: 0
                    val watched = pct >= 85
                    val epDl = cardDownloads.firstOrNull {
                        it.season == ep.seasonNumber && it.episode == ep.episodeNumber
                    }
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 5.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(116.dp)
                                    .aspectRatio(16f / 9f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            ) {
                                val still = TmdbApi.imageUrl(ep.stillPath, "w300", settings)
                                if (still.isNotBlank()) {
                                    AsyncImage(
                                        model = still,
                                        contentDescription = ep.name,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                                if (pct > 0) {
                                    LinearProgressIndicator(
                                        progress = { (pct / 100f).coerceIn(0f, 1f) },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(3.dp)
                                            .align(Alignment.BottomCenter)
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "S${ep.seasonNumber}E${ep.episodeNumber} • ${ep.name}",
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (ep.airDate.isNotBlank()) {
                                    Text(
                                        if (ep.isUpcoming) "Скоро: ${ep.airDate}" else ep.airDate,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (ep.isUpcoming) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            IconButton(
                                onClick = {
                                    if (epDl != null && epDl.status == DownloadStatus.COMPLETED) {
                                        onPlayLocal(
                                            container.downloadManager.playableUriFor(epDl),
                                            epDl.title,
                                            d.item.id,
                                            d.item.mediaType,
                                            ep.seasonNumber,
                                            ep.episodeNumber
                                        )
                                    } else if (epDl != null && (epDl.status == DownloadStatus.DOWNLOADING || epDl.status == DownloadStatus.QUEUED)) {
                                        onOpenDownloads()
                                    } else {
                                        downloadTargetSeason = ep.seasonNumber
                                        downloadTargetEpisode = ep.episodeNumber
                                        capturedPluginDownload = null
                                        showDownloadPicker = true
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = when (epDl?.status) {
                                        DownloadStatus.COMPLETED -> Icons.Rounded.DownloadDone
                                        DownloadStatus.DOWNLOADING, DownloadStatus.QUEUED -> Icons.Rounded.Downloading
                                        else -> Icons.Rounded.Download
                                    },
                                    contentDescription = strings.downloadSelected,
                                    tint = if (epDl?.status == DownloadStatus.COMPLETED || epDl?.status == DownloadStatus.DOWNLOADING) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }
                            IconButton(
                                onClick = {
                                    scope.launch {
                                        container.repository.toggleEpisodeWatched(d.item.id, ep.seasonNumber, ep.episodeNumber)
                                    }
                                }
                            ) {
                                Icon(
                                    if (watched) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                    contentDescription = "Отметить просмотр",
                                    tint = if (watched) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            // Cast & Directors
            val people = (d.directors + d.cast).distinctBy { it.id }
            if (people.isNotEmpty()) {
                item("cast") {
                    Spacer(Modifier.height(8.dp))
                    SectionHeader("Актёры и создатели")
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(people, key = { "p_${it.id}" }) { p ->
                            Column(
                                modifier = Modifier
                                    .width(88.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { onOpenPerson(p.id) },
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                AsyncImage(
                                    model = TmdbApi.imageUrl(p.profilePath, "w200", settings),
                                    contentDescription = p.name,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(68.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(p.name, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                val role = p.job.ifBlank { p.character }
                                if (role.isNotBlank()) {
                                    Text(
                                        role,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Collection / Recommendations / Similar
            if (d.collectionItems.isNotEmpty()) {
                item("collection") {
                    Spacer(Modifier.height(10.dp))
                    MediaCarouselRow(
                        row = ContentRow("col", d.collectionTitle.ifBlank { "Коллекция" }, d.collectionItems, hasMore = false),
                        settings = settings,
                        onItemClick = { onOpenDetail(it.mediaType, it.id) }
                    )
                }
            }
            if (d.recommendations.isNotEmpty()) {
                item("recommendations") {
                    MediaCarouselRow(
                        row = ContentRow("rec", "Рекомендации", d.recommendations, hasMore = false),
                        settings = settings,
                        onItemClick = { onOpenDetail(it.mediaType, it.id) }
                    )
                }
            }
            if (d.similar.isNotEmpty()) {
                item("similar") {
                    MediaCarouselRow(
                        row = ContentRow("sim", "Похожие", d.similar, hasMore = false),
                        settings = settings,
                        onItemClick = { onOpenDetail(it.mediaType, it.id) }
                    )
                }
            }

            // CUB Comments
            item("comments") {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                    Text("Комментарии (${comments.size})", style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(8.dp))
                    if (account.isLoggedIn) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = commentDraft,
                                onValueChange = { commentDraft = it },
                                placeholder = { Text("Оставить комментарий...") },
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                                keyboardActions = KeyboardActions(onSend = { sendComment() }),
                                modifier = Modifier.weight(1f),
                                maxLines = 3
                            )
                            IconButton(
                                enabled = !sendingComment && commentDraft.isNotBlank(),
                                onClick = { sendComment() }
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Отправить")
                            }
                        }
                        commentError?.let { err ->
                            Text(err, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                        }
                        Spacer(Modifier.height(10.dp))
                    }
                    if (comments.isEmpty()) {
                        Text(
                            "Комментариев пока нет",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        comments.forEach { c ->
                            Card(
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp)
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(c.userName, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                                        Text(c.date, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Spacer(Modifier.height(4.dp))
                                    Text(c.text, style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showBookmarksSheet) {
        ModalBottomSheet(onDismissRequest = { showBookmarksSheet = false }) {
            Column(
                modifier = Modifier
                    .navigationBarsPadding()
                    .padding(bottom = 16.dp)
            ) {
                Text(
                    "Закладки и статус",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
                )
                BookmarkType.entries.filter { it != BookmarkType.HISTORY }.forEach { bType ->
                    val checked = bType in activeBookmarks
                    ListItem(
                        headlineContent = { Text(bType.labelRu) },
                        leadingContent = {
                            Icon(
                                if (checked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                                contentDescription = null,
                                tint = if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        },
                        modifier = Modifier.clickable {
                            scope.launch { container.repository.toggleBookmark(bType, d.item) }
                        }
                    )
                }
            }
        }
    }

    if (showReactionSheet) {
        val types = listOf("fire", "nice", "think", "bore", "shit")
        ModalBottomSheet(onDismissRequest = { showReactionSheet = false }) {
            Column(
                modifier = Modifier
                    .navigationBarsPadding()
                    .padding(bottom = 16.dp)
            ) {
                Text(
                    "Оценить реакцией",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
                )
                types.forEach { rType ->
                    ListItem(
                        headlineContent = { Text("${reactionEmoji(rType)}  ${reactionLabel(rType)}") },
                        modifier = Modifier.clickable {
                            showReactionSheet = false
                            scope.launch {
                                val ok = container.cubApi.addReaction(mediaType, id, rType)
                                if (ok) {
                                    container.settingsRepository.markReactionVoted(d.item.uniqueKey, rType)
                                    reactions = container.cubApi.loadReactions(mediaType, id)
                                    reactionMessage = "Реакция отправлена"
                                } else {
                                    reactionMessage = "Вы уже оставляли реакцию"
                                }
                            }
                        }
                    )
                }
            }
        }
    }

    var activeTrailerKey by remember { mutableStateOf<String?>(null) }
    var activeTrailerTitle by remember { mutableStateOf("") }

    if (showTrailersSheet) {
        ModalBottomSheet(onDismissRequest = { showTrailersSheet = false }) {
            Column(
                modifier = Modifier
                    .navigationBarsPadding()
                    .padding(bottom = 16.dp)
            ) {
                Text(
                    "Трейлеры",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
                )
                d.trailers.forEach { t ->
                    ListItem(
                        headlineContent = { Text(t.name) },
                        supportingContent = { Text(t.type) },
                        leadingContent = { Icon(Icons.Rounded.PlayArrow, contentDescription = null) },
                        modifier = Modifier.clickable {
                            showTrailersSheet = false
                            if (settings.openTrailersInYouTube) {
                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(t.youtubeUrl))
                                runCatching { context.startActivity(intent) }
                            } else {
                                activeTrailerTitle = t.name
                                activeTrailerKey = t.key
                            }
                        }
                    )
                }
            }
        }
    }

    activeTrailerKey?.let { ytKey ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { activeTrailerKey = null },
            title = { Text(activeTrailerTitle.ifBlank { "Трейлер" }, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            text = {
                androidx.compose.ui.viewinterop.AndroidView(
                    factory = { ctx ->
                        android.webkit.WebView(ctx).apply {
                            getSettings().apply {
                                javaScriptEnabled = true
                                domStorageEnabled = true
                                mediaPlaybackRequiresUserGesture = false
                            }
                            webChromeClient = android.webkit.WebChromeClient()
                            loadUrl("https://www.youtube-nocookie.com/embed/$ytKey?autoplay=1&rel=0")
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .clip(RoundedCornerShape(12.dp))
                )
            },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = { activeTrailerKey = null }) { Text("Закрыть") }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = {
                    val ytUrl = "https://www.youtube.com/watch?v=$ytKey"
                    activeTrailerKey = null
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(ytUrl))) }
                }) { Text("В YouTube") }
            }
        )
    }

    activePluginModal?.let { modal ->
        ModalBottomSheet(
            onDismissRequest = { container.pluginBridge.dismissModal(modal.modalId) }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(bottom = 20.dp)
            ) {
                Text(
                    modal.title,
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (modal.message.isNotBlank() && modal.options.isEmpty()) {
                    Text(
                        modal.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
                    )
                }
                if (modal.options.isNotEmpty()) {
                    androidx.compose.foundation.lazy.LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(360.dp)
                    ) {
                        items(modal.options, key = { "${modal.modalId}_${it.index}" }) { opt ->
                            if (opt.isSeparator) {
                                androidx.compose.material3.HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                            } else {
                                ListItem(
                                    headlineContent = {
                                        Text(
                                            opt.title,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    supportingContent = if (opt.subtitle.isNotBlank()) {
                                        { Text(opt.subtitle, maxLines = 2, overflow = TextOverflow.Ellipsis) }
                                    } else null,
                                    trailingContent = if (opt.selected) {
                                        {
                                            Icon(
                                                Icons.Rounded.CheckCircle,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    } else null,
                                    modifier = Modifier.clickable {
                                        container.pluginBridge.selectModalItem(modal.modalId, opt.index)
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDownloadPicker) {
        DownloadSourcePickerSheet(
            item = d.item,
            container = container,
            pluginActions = pluginActions,
            targetSeason = downloadTargetSeason,
            targetEpisode = downloadTargetEpisode,
            initialCapturedPluginPlay = capturedPluginDownload,
            onRequestPluginPick = { act ->
                showDownloadPicker = false
                container.pendingDownloadPluginRequest = { req ->
                    capturedPluginDownload = req
                    showDownloadPicker = true
                }
                container.pluginBridge.triggerAction(act.id)
            },
            onOpenDownloads = onOpenDownloads,
            onOpenSettings = onOpenSettings,
            onDismiss = {
                showDownloadPicker = false
                capturedPluginDownload = null
            }
        )
    }

    if (showPcCastDialog && detail != null) {
        val d = detail!!
        DetailPcCastDialog(
            container = container,
            item = d.item,
            onOpenTorrents = {
                showPcCastDialog = false
                onOpenTorrents(d.item.mediaType, d.item.id, d.item.title, d.item.originalTitle, d.item.year)
            },
            onDismiss = { showPcCastDialog = false }
        )
    }
}

@Composable
private fun DetailPcCastDialog(
    container: AppContainer,
    item: com.lampa.nativeapp.data.model.MediaItem,
    onOpenTorrents: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var scanning by remember { mutableStateOf(true) }
    var targets by remember { mutableStateOf<List<com.lampa.nativeapp.data.remote.LanDesktopTarget>>(emptyList()) }
    var matchingTorrents by remember { mutableStateOf<List<com.lampa.nativeapp.data.model.TorrServerTorrent>>(emptyList()) }
    var manualIp by remember { mutableStateOf("") }
    var selectedTargetIp by remember { mutableStateOf("") }
    var selectedTargetPort by remember { mutableIntStateOf(8195) }
    var sending by remember { mutableStateOf(false) }

    LaunchedEffect(item.id) {
        scanning = true
        targets = com.lampa.nativeapp.data.remote.LanCastClient.discoverDesktops()
        if (targets.isNotEmpty()) {
            selectedTargetIp = targets.first().ip
            selectedTargetPort = targets.first().port
        }
        val all = runCatching { container.torrServer.listTorrents() }.getOrDefault(emptyList())
        val titleLow = item.title.lowercase()
        val origLow = item.originalTitle.lowercase()
        val filtered = all.filter { t ->
            val low = t.title.lowercase()
            (titleLow.isNotBlank() && low.contains(titleLow)) || (origLow.isNotBlank() && low.contains(origLow))
        }
        matchingTorrents = filtered.ifEmpty { all.take(5) }
        scanning = false
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Отправить на ПК") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (scanning) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp))
                        Text("Поиск ПК и торрентов...")
                    }
                } else {
                    if (targets.isNotEmpty()) {
                        Text("Найденные ПК:", style = MaterialTheme.typography.labelMedium)
                        targets.forEach { t ->
                            FilterChip(
                                selected = selectedTargetIp == t.ip,
                                onClick = { selectedTargetIp = t.ip; selectedTargetPort = t.port },
                                label = { Text("${t.name} (${t.ip})") }
                            )
                        }
                    } else {
                        Text("ПК не найден автоматически. Введите IP вручную:", style = MaterialTheme.typography.bodySmall)
                    }

                    OutlinedTextField(
                        value = manualIp,
                        onValueChange = { manualIp = it },
                        label = { Text("IP-адрес ПК (если не найден)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (matchingTorrents.isEmpty()) {
                        Text(
                            "В TorrServer пока нет добавленных торрентов для этого фильма. Откройте «Торренты», выберите раздачу — и в плеере нажмите значок ПК.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    } else {
                        Text("Выберите файл для запуска на ПК:", style = MaterialTheme.typography.labelMedium)
                        matchingTorrents.take(3).forEach { torr ->
                            val firstFile = torr.files.firstOrNull()
                            if (firstFile != null) {
                                Button(
                                    enabled = !sending && (selectedTargetIp.isNotBlank() || manualIp.isNotBlank()),
                                    onClick = {
                                        val targetIp = manualIp.trim().ifBlank { selectedTargetIp }.substringBefore(':')
                                        val targetPort = manualIp.trim().substringAfter(':', "").toIntOrNull() ?: selectedTargetPort
                                        sending = true
                                        scope.launch {
                                            val url = container.torrServer.buildStreamUrl(torr.hash, firstFile)
                                            val ok = com.lampa.nativeapp.data.remote.LanCastClient.sendToDesktop(
                                                targetIp, targetPort, url,
                                                "${item.title} • ${firstFile.displayTitle}",
                                                item.id, item.mediaType, firstFile.season ?: 0, firstFile.episode ?: 0, torr.hash
                                            )
                                            sending = false
                                            if (ok) {
                                                Toast.makeText(context, "Запущено на ПК!", Toast.LENGTH_SHORT).show()
                                                onDismiss()
                                            } else {
                                                Toast.makeText(context, "Не удалось подключиться к $targetIp:$targetPort", Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Rounded.Computer, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(firstFile.displayTitle, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onOpenTorrents) { Text("Открыть торренты") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Закрыть") }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PersonDetailScreen(
    personId: Int,
    container: AppContainer,
    onBack: () -> Unit,
    onOpenDetail: (MediaType, Int) -> Unit
) {
    val settings by container.settingsRepository.settingsFlow.collectAsState(initial = AppSettings())
    var person by remember { mutableStateOf<PersonDetail?>(null) }
    var loading by remember { mutableStateOf(true) }

    LaunchedEffect(personId) {
        loading = true
        person = runCatching { container.tmdbApi.loadPersonDetail(personId) }.getOrNull()
        loading = false
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(person?.name ?: "Персона") },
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
            val p = person
            if (p == null) {
                Box(Modifier.padding(padding)) { EmptyOrErrorState("Информация не найдена") }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) {
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            AsyncImage(
                                model = TmdbApi.imageUrl(p.profilePath, "w300", settings),
                                contentDescription = p.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .width(110.dp)
                                    .aspectRatio(2f / 3f)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(p.name, style = MaterialTheme.typography.headlineMedium)
                                if (p.knownForDepartment.isNotBlank()) {
                                    Text(p.knownForDepartment, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                                }
                                if (p.birthday.isNotBlank()) {
                                    Text("Дата рождения: ${p.birthday}", style = MaterialTheme.typography.bodySmall)
                                }
                                if (p.placeOfBirth.isNotBlank()) {
                                    Text(p.placeOfBirth, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                    if (p.biography.isNotBlank()) {
                        item {
                            Text(
                                p.biography,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                            )
                        }
                    }
                    if (p.movieCredits.isNotEmpty()) {
                        item {
                            MediaCarouselRow(
                                row = ContentRow("pm", "Фильмы", p.movieCredits, hasMore = false),
                                settings = settings,
                                onItemClick = { onOpenDetail(it.mediaType, it.id) }
                            )
                        }
                    }
                    if (p.tvCredits.isNotEmpty()) {
                        item {
                            MediaCarouselRow(
                                row = ContentRow("ptv", "Сериалы", p.tvCredits, hasMore = false),
                                settings = settings,
                                onItemClick = { onOpenDetail(it.mediaType, it.id) }
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun reactionEmoji(type: String): String = when (type) {
    "fire" -> "🔥"
    "nice" -> "👍"
    "think" -> "🤔"
    "bore" -> "😴"
    "shit" -> "💩"
    else -> "⭐"
}

private fun reactionLabel(type: String): String = when (type) {
    "fire" -> "Огонь"
    "nice" -> "Круто"
    "think" -> "Задуматься"
    "bore" -> "Скучно"
    "shit" -> "Ужасно"
    else -> type
}
