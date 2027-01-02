package com.lampa.nativeapp.tv

import android.app.SearchManager
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.MovieFilter
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.tv.material3.Button
import androidx.tv.material3.DrawerValue
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.NavigationDrawer
import androidx.tv.material3.NavigationDrawerItem
import androidx.tv.material3.Text
import androidx.tv.material3.rememberDrawerState
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import com.lampa.nativeapp.ui.i18n.LocalStrings
import com.lampa.nativeapp.AppContainer
import com.lampa.nativeapp.PlaybackEpisodeItem
import com.lampa.nativeapp.PlaybackQueueContext
import com.lampa.nativeapp.data.model.AppSettings
import com.lampa.nativeapp.data.model.MediaType
import com.lampa.nativeapp.player.PrismExternalPlayer
import com.lampa.nativeapp.tv.remote.TvRemoteBus
import com.lampa.nativeapp.tv.ui.navigation.TvRoutes
import com.lampa.nativeapp.tv.ui.screens.TvAccountScreen
import com.lampa.nativeapp.tv.ui.screens.TvBookmarksScreen
import com.lampa.nativeapp.tv.ui.screens.TvCatalogScreen
import com.lampa.nativeapp.tv.ui.screens.TvDetailScreen
import com.lampa.nativeapp.tv.ui.screens.TvHistoryScreen
import com.lampa.nativeapp.tv.ui.screens.TvHomeScreen
import com.lampa.nativeapp.tv.ui.screens.TvPlayerScreen
import com.lampa.nativeapp.tv.ui.screens.TvSearchScreen
import com.lampa.nativeapp.tv.ui.screens.TvSettingsScreen
import com.lampa.nativeapp.tv.ui.screens.TvTimetableScreen
import com.lampa.nativeapp.tv.ui.screens.TvTorrentsScreen
import com.lampa.nativeapp.tv.ui.theme.PrismTvTheme
import kotlinx.coroutines.launch

private data class TvDrawerItem(
    val route: String,
    val label: String,
    val icon: ImageVector
)

private sealed interface TvIntentNavigation {
    data class OpenDetail(val mediaType: MediaType, val id: Int) : TvIntentNavigation
    data class OpenSearch(val query: String) : TvIntentNavigation
    data object OpenHome : TvIntentNavigation
}

private fun parseMediaType(raw: String?): MediaType =
    if (raw.equals(MediaType.TV.apiValue, ignoreCase = true)) MediaType.TV else MediaType.MOVIE

class TvActivity : ComponentActivity() {
    private var pendingIntentNav by mutableStateOf<TvIntentNavigation?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleIncomingIntent(intent)
        val container = (application as TvApplication).container
        setContent {
            val settings by container.settingsRepository.settingsFlow.collectAsState(initial = AppSettings())
            PrismTvTheme(
                accentPalette = settings.accentPalette,
                appLanguage = settings.appLanguage
            ) {
                PrismTvApp(
                    container = container,
                    pendingIntentNav = pendingIntentNav,
                    onConsumeIntentNav = { pendingIntentNav = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        intent ?: return
        if (intent.action == Intent.ACTION_SEARCH) {
            val q = intent.getStringExtra(SearchManager.QUERY)?.trim().orEmpty()
            if (q.isNotBlank()) {
                pendingIntentNav = TvIntentNavigation.OpenSearch(q)
                return
            }
        }
        val uri = intent.data ?: return
        if (uri.scheme == "prismtv") {
            val segs = uri.pathSegments.orEmpty()
            when (uri.host) {
                "detail" -> {
                    val mType = parseMediaType(segs.getOrNull(0))
                    val id = segs.getOrNull(1)?.toIntOrNull() ?: 0
                    if (id > 0) pendingIntentNav = TvIntentNavigation.OpenDetail(mType, id)
                }
                "search" -> {
                    val q = uri.getQueryParameter("q").orEmpty()
                    pendingIntentNav = TvIntentNavigation.OpenSearch(q)
                }
                "home" -> pendingIntentNav = TvIntentNavigation.OpenHome
            }
        }
    }
}

@Composable
private fun PrismTvApp(
    container: AppContainer,
    pendingIntentNav: TvIntentNavigation?,
    onConsumeIntentNav: () -> Unit
) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: TvRoutes.HOME
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()

    val settings by container.settingsRepository.settingsFlow.collectAsState(initial = AppSettings())
    val installedPlugins by container.repository.observePlugins().collectAsState(initial = emptyList())
    val activeModal by container.pluginBridge.activeModal.collectAsState()
    var pendingSearchQuery by remember { mutableStateOf("") }

    // Sync enabled Lampa JS plugins into PluginBridge on TV
    LaunchedEffect(installedPlugins) {
        container.pluginBridge.syncPlugins(installedPlugins.filter { it.enabled }.map { it.url })
    }

    // Listen to LAN /play requests from mobile & plugin notifications
    LaunchedEffect(Unit) {
        launch {
            TvRemoteBus.playRequests.collect { payload ->
                container.activePlaybackQueue = PlaybackQueueContext(
                    torrHash = payload.torrHash,
                    items = listOf(
                        PlaybackEpisodeItem(
                            title = payload.title,
                            streamUrl = payload.url,
                            season = payload.season,
                            episode = payload.episode
                        )
                    ),
                    currentIndex = 0
                )
                if (settings.useExternalPlayer) {
                    PrismExternalPlayer.launch(context, payload.url, payload.title, settings)
                } else {
                    TvRoutes.player(
                        streamUrl = payload.url,
                        title = payload.title,
                        cardId = payload.cardId,
                        mediaType = payload.mediaType,
                        season = payload.season,
                        episode = payload.episode
                    )?.let { route ->
                        navController.navigate(route) {
                            launchSingleTop = true
                        }
                    }
                }
            }
        }
        launch {
            container.pluginBridge.notifications.collect { msg ->
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            }
        }
    }

    // Handle Android TV Home Channel & Voice Search deep links
    LaunchedEffect(pendingIntentNav) {
        val nav = pendingIntentNav ?: return@LaunchedEffect
        onConsumeIntentNav()
        when (nav) {
            is TvIntentNavigation.OpenDetail -> {
                navController.navigate(TvRoutes.detail(nav.mediaType, nav.id))
            }
            is TvIntentNavigation.OpenSearch -> {
                pendingSearchQuery = nav.query
                navController.navigate(TvRoutes.SEARCH) {
                    popUpTo(TvRoutes.HOME) { saveState = true }
                    launchSingleTop = true
                }
            }
            TvIntentNavigation.OpenHome -> {
                navController.navigate(TvRoutes.HOME) {
                    popUpTo(TvRoutes.HOME) { inclusive = false }
                    launchSingleTop = true
                }
            }
        }
    }

    val strings = LocalStrings.current
    val topLevelItems = listOf(
        TvDrawerItem(TvRoutes.HOME, strings.navHome, Icons.Rounded.Home),
        TvDrawerItem(TvRoutes.SEARCH, strings.navSearch, Icons.Rounded.Search),
        TvDrawerItem(TvRoutes.CATALOG, strings.navCatalog, Icons.Rounded.MovieFilter),
        TvDrawerItem(TvRoutes.TIMETABLE, strings.timetableTitle, Icons.Rounded.CalendarMonth),
        TvDrawerItem(TvRoutes.BOOKMARKS, strings.navBookmarks, Icons.Rounded.Bookmark),
        TvDrawerItem(TvRoutes.HISTORY, "История", Icons.Rounded.History),
        TvDrawerItem(TvRoutes.ACCOUNT, "Аккаунт", Icons.Rounded.AccountCircle),
        TvDrawerItem(TvRoutes.SETTINGS, "Настройки", Icons.Rounded.Settings)
    )
    val showDrawer = topLevelItems.any { it.route == currentRoute }

    BackHandler(enabled = showDrawer && drawerState.currentValue == DrawerValue.Open) {
        scope.launch { drawerState.setValue(DrawerValue.Closed) }
    }

    val navigateToTopLevel: (String) -> Unit = { route ->
        scope.launch { drawerState.setValue(DrawerValue.Closed) }
        navController.navigate(route) {
            popUpTo(TvRoutes.HOME) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    val navContent: @Composable () -> Unit = {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
        ) {
            NavHost(
                navController = navController,
                startDestination = TvRoutes.HOME,
                modifier = Modifier.fillMaxSize()
            ) {
                composable(TvRoutes.HOME) {
                    TvHomeScreen(
                        container = container,
                        onOpenDetail = { mType, itemId ->
                            navController.navigate(TvRoutes.detail(mType, itemId))
                        }
                    )
                }
                composable(TvRoutes.SEARCH) {
                    TvSearchScreen(
                        container = container,
                        initialQuery = pendingSearchQuery,
                        onConsumeInitialQuery = { pendingSearchQuery = "" },
                        onOpenDetail = { mType, itemId ->
                            navController.navigate(TvRoutes.detail(mType, itemId))
                        },
                        onOpenTorrents = { mType, itemId, t, orig, yr ->
                            navController.navigate(TvRoutes.torrents(mType, itemId, t, orig, yr))
                        }
                    )
                }
                composable(TvRoutes.CATALOG) {
                    TvCatalogScreen(
                        container = container,
                        onOpenDetail = { mType, itemId ->
                            navController.navigate(TvRoutes.detail(mType, itemId))
                        }
                    )
                }
                composable(TvRoutes.TIMETABLE) {
                    TvTimetableScreen(
                        container = container,
                        onOpenDetail = { mType, itemId ->
                            navController.navigate(TvRoutes.detail(mType, itemId))
                        }
                    )
                }
                composable(TvRoutes.BOOKMARKS) {
                    TvBookmarksScreen(
                        container = container,
                        onOpenDetail = { mType, itemId ->
                            navController.navigate(TvRoutes.detail(mType, itemId))
                        }
                    )
                }
                composable(TvRoutes.HISTORY) {
                    TvHistoryScreen(
                        container = container,
                        onOpenDetail = { mType, itemId ->
                            navController.navigate(TvRoutes.detail(mType, itemId))
                        }
                    )
                }
                composable(TvRoutes.ACCOUNT) {
                    TvAccountScreen(container = container)
                }
                composable(TvRoutes.SETTINGS) {
                    TvSettingsScreen(container = container)
                }

                composable(
                    route = TvRoutes.DETAIL,
                    arguments = listOf(
                        navArgument("mediaType") { type = NavType.StringType },
                        navArgument("id") { type = NavType.IntType }
                    )
                ) { entry ->
                    val mediaType = parseMediaType(entry.arguments?.getString("mediaType"))
                    val id = entry.arguments?.getInt("id") ?: 0
                    TvDetailScreen(
                        mediaType = mediaType,
                        id = id,
                        container = container,
                        onBack = { navController.popBackStack() },
                        onOpenDetail = { mType, itemId ->
                            navController.navigate(TvRoutes.detail(mType, itemId))
                        },
                        onOpenTorrents = { mType, itemId, t, orig, yr, s, e ->
                            navController.navigate(TvRoutes.torrents(mType, itemId, t, orig, yr, s, e))
                        },
                        onPlayStream = { streamUrl, playTitle, cId, mType, s, e ->
                            if (settings.useExternalPlayer) {
                                PrismExternalPlayer.launch(context, streamUrl, playTitle, settings)
                            } else {
                                TvRoutes.player(streamUrl, playTitle, cId, mType, s, e)?.let { route ->
                                    navController.navigate(route)
                                }
                            }
                        }
                    )
                }

                composable(
                    route = TvRoutes.TORRENTS,
                    arguments = listOf(
                        navArgument("mediaType") { type = NavType.StringType },
                        navArgument("id") { type = NavType.IntType },
                        navArgument("title") { type = NavType.StringType },
                        navArgument("originalTitle") { type = NavType.StringType },
                        navArgument("year") { type = NavType.StringType },
                        navArgument("season") { type = NavType.IntType; defaultValue = 0 },
                        navArgument("episode") { type = NavType.IntType; defaultValue = 0 }
                    )
                ) { entry ->
                    val mediaType = parseMediaType(entry.arguments?.getString("mediaType"))
                    val id = entry.arguments?.getInt("id") ?: 0
                    val title = entry.arguments?.getString("title").orEmpty().trim()
                    val originalTitle = entry.arguments?.getString("originalTitle").orEmpty().trim()
                    val year = entry.arguments?.getString("year").orEmpty().trim()
                    val targetSeason = entry.arguments?.getInt("season") ?: 0
                    val targetEpisode = entry.arguments?.getInt("episode") ?: 0
                    TvTorrentsScreen(
                        mediaType = mediaType,
                        cardId = id,
                        title = title,
                        originalTitle = originalTitle,
                        year = year,
                        targetSeason = targetSeason,
                        targetEpisode = targetEpisode,
                        container = container,
                        onBack = { navController.popBackStack() },
                        onPlayStream = { streamUrl, playTitle, cId, mType, s, e ->
                            TvRoutes.player(streamUrl, playTitle, cId, mType, s, e)?.let { route ->
                                navController.navigate(route)
                            }
                        }
                    )
                }

                composable(
                    route = TvRoutes.PLAYER,
                    arguments = listOf(
                        navArgument("url") { type = NavType.StringType },
                        navArgument("title") { type = NavType.StringType },
                        navArgument("cardId") { type = NavType.IntType },
                        navArgument("mediaType") { type = NavType.StringType },
                        navArgument("season") { type = NavType.IntType },
                        navArgument("episode") { type = NavType.IntType }
                    )
                ) { entry ->
                    val url = entry.arguments?.getString("url").orEmpty()
                    val epTitle = entry.arguments?.getString("title").orEmpty()
                    val cardId = entry.arguments?.getInt("cardId") ?: 0
                    val mediaType = parseMediaType(entry.arguments?.getString("mediaType"))
                    val season = entry.arguments?.getInt("season") ?: 0
                    val episode = entry.arguments?.getInt("episode") ?: 0
                    TvPlayerScreen(
                        container = container,
                        streamUrl = url,
                        title = epTitle,
                        cardId = cardId,
                        mediaType = mediaType,
                        season = season,
                        episode = episode,
                        onBack = { navController.popBackStack() }
                    )
                }
            }
        }
    }

    if (showDrawer) {
        NavigationDrawer(
            drawerState = drawerState,
            drawerContent = { drawerValue ->
                Column(
                    modifier = Modifier
                        .fillMaxHeight()
                        .background(Color(0xFF0E1016))
                        .padding(horizontal = 12.dp, vertical = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_prism_logo),
                            contentDescription = "Prism TV",
                            modifier = Modifier
                                .size(28.dp)
                                .clip(RoundedCornerShape(7.dp))
                        )
                        if (drawerValue == DrawerValue.Open) {
                            Text(
                                text = "PRISM TV",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    topLevelItems.forEach { item ->
                        NavigationDrawerItem(
                            selected = currentRoute == item.route,
                            onClick = { navigateToTopLevel(item.route) },
                            leadingContent = {
                                Icon(imageVector = item.icon, contentDescription = item.label)
                            }
                        ) {
                            Text(
                                text = item.label,
                                modifier = Modifier.width(140.dp)
                            )
                        }
                    }
                }
            },
            content = navContent
        )
    } else {
        navContent()
    }

    activeModal?.let { modal ->
        AlertDialog(
            onDismissRequest = { container.pluginBridge.dismissModal(modal.modalId) },
            title = { androidx.compose.material3.Text(modal.title) },
            text = {
                LazyColumn(
                    modifier = Modifier.heightIn(max = 340.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (modal.message.isNotBlank()) {
                        item { androidx.compose.material3.Text(modal.message) }
                    }
                    items(modal.options.filter { !it.isSeparator }) { opt ->
                        Button(
                            onClick = { container.pluginBridge.selectModalItem(modal.modalId, opt.index) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                if (opt.subtitle.isNotBlank()) "${opt.title} • ${opt.subtitle}" else opt.title
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { container.pluginBridge.dismissModal(modal.modalId) }) {
                    androidx.compose.material3.Text("Закрыть")
                }
            }
        )
    }
}
