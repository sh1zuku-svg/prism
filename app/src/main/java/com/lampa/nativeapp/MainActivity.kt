package com.lampa.nativeapp

import android.app.PictureInPictureParams
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.lampa.nativeapp.data.model.AppSettings
import com.lampa.nativeapp.data.model.MediaType
import com.lampa.nativeapp.data.model.StartPage
import com.lampa.nativeapp.data.remote.UpdateCheckResult
import com.lampa.nativeapp.ui.components.AppUpdateDialog
import com.lampa.nativeapp.ui.components.LoadingCenter
import com.lampa.nativeapp.ui.navigation.LampaRoutes
import kotlinx.coroutines.launch
import com.lampa.nativeapp.ui.screens.AccountScreen
import com.lampa.nativeapp.ui.screens.AchievementsScreen
import com.lampa.nativeapp.ui.screens.BookmarksScreen
import com.lampa.nativeapp.ui.screens.CatalogHubScreen
import com.lampa.nativeapp.ui.screens.CategoryScreen
import com.lampa.nativeapp.ui.screens.CollectionsScreen
import com.lampa.nativeapp.ui.screens.DetailScreen
import com.lampa.nativeapp.ui.screens.ExtensionsScreen
import com.lampa.nativeapp.ui.screens.FeedScreen
import com.lampa.nativeapp.ui.screens.FilterScreen
import com.lampa.nativeapp.ui.screens.HistoryScreen
import com.lampa.nativeapp.ui.screens.HomeScreen
import com.lampa.nativeapp.ui.screens.MoreMenuScreen
import com.lampa.nativeapp.ui.screens.MyTorrentsScreen
import com.lampa.nativeapp.ui.screens.NoticesScreen
import com.lampa.nativeapp.ui.screens.PagedListScreen
import com.lampa.nativeapp.ui.screens.PersonDetailScreen
import com.lampa.nativeapp.ui.screens.PersonsListScreen
import com.lampa.nativeapp.ui.screens.PlayerScreen
import com.lampa.nativeapp.ui.screens.SearchScreen
import com.lampa.nativeapp.ui.screens.SettingsScreen
import com.lampa.nativeapp.ui.screens.SubscribesScreen
import com.lampa.nativeapp.ui.screens.TimetableScreen
import com.lampa.nativeapp.ui.screens.TorrentsScreen
import com.lampa.nativeapp.ui.theme.LampaTheme

class MainActivity : ComponentActivity() {
    private var latestAutoPip = true
    private val deepLinkRouteState = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        enableHighRefreshRate()
        val container = (application as LampaApplication).container
        deepLinkRouteState.value = extractDeepLinkRoute(intent)

        setContent {
            val initialSettings by produceState<AppSettings?>(initialValue = null) {
                value = container.settingsRepository.currentSettings()
            }
            val liveSettings by container.settingsRepository.settingsFlow.collectAsState(
                initial = initialSettings ?: AppSettings()
            )
            val effectiveSettings = initialSettings?.let { liveSettings }
            if (effectiveSettings != null) {
                latestAutoPip = effectiveSettings.playerAutoPip
            }

            if (effectiveSettings == null) {
                LampaTheme(
                    themeMode = AppSettings().themeMode,
                    useDynamicColor = AppSettings().useDynamicColor,
                    accentPalette = AppSettings().accentPalette,
                    appLanguage = AppSettings().appLanguage
                ) {
                    LoadingCenter()
                }
            } else {
                LampaTheme(
                    themeMode = effectiveSettings.themeMode,
                    useDynamicColor = effectiveSettings.useDynamicColor,
                    accentPalette = effectiveSettings.accentPalette,
                    appLanguage = effectiveSettings.appLanguage
                ) {
                    LampaRootApp(
                        container = container,
                        settings = effectiveSettings,
                        initialStartPage = initialSettings!!.startPage,
                        deepLinkRoute = deepLinkRouteState.value,
                        onDeepLinkConsumed = { deepLinkRouteState.value = null }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractDeepLinkRoute(intent)?.let { deepLinkRouteState.value = it }
    }

    override fun onResume() {
        super.onResume()
        (application as LampaApplication).container.suppressAutoPipOnce = false
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        val container = (application as LampaApplication).container
        if (container.suppressAutoPipOnce) {
            container.suppressAutoPipOnce = false
            return
        }
        if (latestAutoPip &&
            container.isInPlayerScreen &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)
        ) {
            val params = PictureInPictureParams.Builder()
                .setAspectRatio(Rational(16, 9))
                .build()
            runCatching { enterPictureInPictureMode(params) }
        }
    }

    private fun enableHighRefreshRate() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return
        runCatching {
            val display = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                display ?: windowManager.defaultDisplay
            } else {
                @Suppress("DEPRECATION")
                windowManager.defaultDisplay
            } ?: return
            val currentMode = display.mode
            val bestMode = display.supportedModes
                .filter {
                    it.physicalWidth == currentMode.physicalWidth &&
                        it.physicalHeight == currentMode.physicalHeight
                }
                .maxByOrNull { it.refreshRate }
            if (bestMode != null && bestMode.modeId != currentMode.modeId) {
                val attrs = window.attributes
                attrs.preferredDisplayModeId = bestMode.modeId
                window.attributes = attrs
            }
        }
    }

    companion object {
        fun extractDeepLinkRoute(intent: Intent?): String? {
            if (intent == null) return null
            val shortcutRoute = intent.getStringExtra("extra_shortcut_route")
            if (!shortcutRoute.isNullOrBlank()) {
                return when (shortcutRoute) {
                    LampaRoutes.SEARCH,
                    LampaRoutes.DOWNLOADS,
                    LampaRoutes.BOOKMARKS,
                    LampaRoutes.HISTORY -> shortcutRoute
                    else -> null
                }
            }
            val widgetType = intent.getStringExtra("extra_media_type")
            val widgetId = intent.getIntExtra("extra_card_id", 0)
            if (widgetId > 0) {
                val mt = if (widgetType == "tv") MediaType.TV else MediaType.MOVIE
                return LampaRoutes.detail(mt, widgetId)
            }
            val uri = intent.data ?: return null
            val host = uri.host.orEmpty().lowercase()
            val segments = uri.pathSegments.orEmpty()
            return when {
                host == "themoviedb.org" || host == "www.themoviedb.org" -> {
                    val kind = segments.getOrNull(0)
                    val idRaw = segments.getOrNull(1)?.substringBefore('-')?.toIntOrNull()
                    if (idRaw != null && (kind == "movie" || kind == "tv")) {
                        LampaRoutes.detail(if (kind == "tv") MediaType.TV else MediaType.MOVIE, idRaw)
                    } else null
                }
                host == "lampa.mx" -> {
                    val cardId = uri.getQueryParameter("card")?.toIntOrNull()
                        ?: Regex("""card=(\d+)""").find(uri.fragment.orEmpty())?.groupValues?.get(1)?.toIntOrNull()
                    val isTv = uri.getQueryParameter("media") == "tv" ||
                        uri.fragment.orEmpty().contains("tv", ignoreCase = true)
                    if (cardId != null) {
                        LampaRoutes.detail(if (isTv) MediaType.TV else MediaType.MOVIE, cardId)
                    } else null
                }
                uri.scheme == "lampa" && host == "detail" -> {
                    val mt = if (segments.getOrNull(0) == "tv") MediaType.TV else MediaType.MOVIE
                    val id = segments.getOrNull(1)?.toIntOrNull()
                    id?.let { LampaRoutes.detail(mt, it) }
                }
                else -> null
            }
        }
    }
}

@Composable
private fun LampaRootApp(
    container: AppContainer,
    settings: AppSettings,
    initialStartPage: StartPage,
    deepLinkRoute: String?,
    onDeepLinkConsumed: () -> Unit
) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route ?: LampaRoutes.HOME
    val scope = rememberCoroutineScope()
    var startupUpdatePrompt by remember { mutableStateOf<UpdateCheckResult?>(null) }
    var pendingProtectedRoute by remember { mutableStateOf<String?>(null) }
    var pinEntry by remember { mutableStateOf("") }
    var pinError by remember { mutableStateOf(false) }

    fun navigateProtected(route: String) {
        val pin = settings.parentalPin
        val locked = pin.isNotBlank() && (
            (route == LampaRoutes.SETTINGS && settings.lockSettingsWithPin) ||
                (route == LampaRoutes.EXTENSIONS && settings.lockExtensionsWithPin)
            )
        if (locked) {
            pinEntry = ""
            pinError = false
            pendingProtectedRoute = route
        } else {
            navController.navigate(route)
        }
    }

    LaunchedEffect(deepLinkRoute) {
        val route = deepLinkRoute ?: return@LaunchedEffect
        navController.navigate(route)
        onDeepLinkConsumed()
    }

    // Auto-check GitHub Releases once on launch when enabled
    LaunchedEffect(Unit) {
        if (settings.autoCheckUpdates) {
            container.appUpdater.checkForUpdates().onSuccess { result ->
                val release = result.latestRelease
                if (result.isUpdateAvailable &&
                    release != null &&
                    release.tagName != settings.skippedUpdateTag
                ) {
                    startupUpdatePrompt = result
                }
            }
        }
    }

    // Sync enabled JS plugins into headless PluginBridge on launch
    val installedPlugins by container.repository.observePlugins().collectAsState(initial = emptyList())
    LaunchedEffect(installedPlugins) {
        container.pluginBridge.syncPlugins(installedPlugins.filter { it.enabled }.map { it.url })
    }

    // Intercept play requests and notifications coming from JS plugins
    LaunchedEffect(Unit) {
        launch {
            container.pluginBridge.playRequests.collect { req ->
                val downloadHook = container.pendingDownloadPluginRequest
                if (downloadHook != null) {
                    container.pendingDownloadPluginRequest = null
                    downloadHook(req)
                    return@collect
                }
                if (req.playlist.isNotEmpty()) {
                    val idx = req.playlist.indexOfFirst { it.streamUrl == req.url }.coerceAtLeast(0)
                    container.activePlaybackQueue = PlaybackQueueContext(
                        torrHash = "",
                        items = req.playlist,
                        currentIndex = idx
                    )
                }
                if (settings.useExternalPlayer) {
                    val intent = Intent(Intent.ACTION_VIEW).apply {
                        setDataAndType(Uri.parse(req.url), "video/*")
                        if (settings.externalPlayerPackage.isNotBlank()) {
                            setPackage(settings.externalPlayerPackage)
                        }
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    runCatching { context.startActivity(intent) }
                } else {
                    LampaRoutes.player(req.url, req.title)?.let { route ->
                        navController.navigate(route)
                    }
                }
            }
        }
        launch {
            container.pluginBridge.notifications.collect { msg ->
                android.widget.Toast.makeText(context, msg, android.widget.Toast.LENGTH_SHORT).show()
            }
        }
    }

    val strings = com.lampa.nativeapp.ui.i18n.LocalStrings.current
    val isExpandedScreen = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp >= 700
    val topLevelTabs = remember(strings) {
        listOf(
            Triple(LampaRoutes.HOME, strings.navHome, Icons.Rounded.Home),
            Triple(LampaRoutes.CATALOG, strings.navCatalog, Icons.Rounded.GridView),
            Triple(LampaRoutes.SEARCH, strings.navSearch, Icons.Rounded.Search),
            Triple(LampaRoutes.BOOKMARKS, strings.navBookmarks, Icons.Rounded.Bookmark),
            Triple(LampaRoutes.MORE, strings.navMore, Icons.Rounded.Menu)
        )
    }

    val showBottomBar = remember(currentRoute) {
        topLevelTabs.any { it.first == currentRoute }
    }

    val startDestination = remember(initialStartPage) {
        when (initialStartPage) {
            StartPage.FEED -> LampaRoutes.FEED
            StartPage.BOOKMARKS -> LampaRoutes.BOOKMARKS
            StartPage.HISTORY -> LampaRoutes.HISTORY
            StartPage.MY_TORRENTS -> LampaRoutes.MY_TORRENTS
            StartPage.MAIN -> LampaRoutes.HOME
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            if (showBottomBar && !isExpandedScreen) {
                NavigationBar {
                    topLevelTabs.forEach { (route, label, icon) ->
                        NavigationBarItem(
                            selected = currentRoute == route,
                            onClick = {
                                navController.navigate(route) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(icon, contentDescription = label) },
                            label = { Text(label) }
                        )
                    }
                }
            }
        }
    ) { padding ->
        val bottomPad = padding.calculateBottomPadding()
        androidx.compose.foundation.layout.Row(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (showBottomBar && !isExpandedScreen) {
                        Modifier
                            .padding(bottom = bottomPad)
                            .consumeWindowInsets(WindowInsets(bottom = bottomPad))
                    } else {
                        Modifier
                    }
                )
        ) {
            if (showBottomBar && isExpandedScreen) {
                androidx.compose.material3.NavigationRail {
                    topLevelTabs.forEach { (route, label, icon) ->
                        androidx.compose.material3.NavigationRailItem(
                            selected = currentRoute == route,
                            onClick = {
                                navController.navigate(route) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(icon, contentDescription = label) },
                            label = { Text(label) }
                        )
                    }
                }
            }
            Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                NavHost(
                    navController = navController,
                    startDestination = startDestination,
                    enterTransition = { androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(180)) },
                    exitTransition = { androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(150)) }
                ) {
                composable(LampaRoutes.HOME) {
                    HomeScreen(
                        container = container,
                        onOpenDetail = { mt, id -> navController.navigate(LampaRoutes.detail(mt, id)) },
                        onOpenMoreList = { src, path, title, mt -> navController.navigate(LampaRoutes.list(src, path, title, mt)) },
                        onOpenCategory = { cat -> navController.navigate(LampaRoutes.category(cat)) },
                        onOpenFeed = { navController.navigate(LampaRoutes.FEED) },
                        onOpenReleases = { navController.navigate(LampaRoutes.RELEASES) },
                        onOpenFilter = { navController.navigate(LampaRoutes.FILTER) },
                        onOpenNotices = { navController.navigate(LampaRoutes.NOTICES) },
                        onOpenAccount = { navController.navigate(LampaRoutes.ACCOUNT) }
                    )
                }

                composable(LampaRoutes.CATALOG) {
                    CatalogHubScreen(
                        onOpenCategory = { cat -> navController.navigate(LampaRoutes.category(cat)) },
                        onOpenFeed = { navController.navigate(LampaRoutes.FEED) },
                        onOpenReleases = { navController.navigate(LampaRoutes.RELEASES) },
                        onOpenPersons = { navController.navigate(LampaRoutes.PERSONS) },
                        onOpenCollections = { navController.navigate(LampaRoutes.COLLECTIONS) },
                        onOpenFilter = { navController.navigate(LampaRoutes.FILTER) }
                    )
                }

                composable(LampaRoutes.SEARCH) {
                    SearchScreen(
                        container = container,
                        onOpenDetail = { mt, id -> navController.navigate(LampaRoutes.detail(mt, id)) },
                        onOpenPerson = { pid -> navController.navigate(LampaRoutes.person(pid)) },
                        onOpenMoreList = { src, path, title, mt -> navController.navigate(LampaRoutes.list(src, path, title, mt)) },
                        onOpenTorrentSearch = { mt, id, t, ot, y -> navController.navigate(LampaRoutes.torrents(mt, id, t, ot, y)) }
                    )
                }

                composable(LampaRoutes.BOOKMARKS) {
                    BookmarksScreen(
                        container = container,
                        onOpenDetail = { mt, id -> navController.navigate(LampaRoutes.detail(mt, id)) }
                    )
                }

                composable(LampaRoutes.MORE) {
                    MoreMenuScreen(
                        container = container,
                        onOpenFeed = { navController.navigate(LampaRoutes.FEED) },
                        onOpenReleases = { navController.navigate(LampaRoutes.RELEASES) },
                        onOpenCollections = { navController.navigate(LampaRoutes.COLLECTIONS) },
                        onOpenPersons = { navController.navigate(LampaRoutes.PERSONS) },
                        onOpenFilter = { navController.navigate(LampaRoutes.FILTER) },
                        onOpenHistory = { navController.navigate(LampaRoutes.HISTORY) },
                        onOpenSubscribes = { navController.navigate(LampaRoutes.SUBSCRIBES) },
                        onOpenTimetable = { navController.navigate(LampaRoutes.TIMETABLE) },
                        onOpenNotices = { navController.navigate(LampaRoutes.NOTICES) },
                        onOpenAchievements = { navController.navigate(LampaRoutes.ACHIEVEMENTS) },
                        onOpenMyTorrents = { navController.navigate(LampaRoutes.MY_TORRENTS) },
                        onOpenDownloads = { navController.navigate(LampaRoutes.DOWNLOADS) },
                        onOpenAccount = { navController.navigate(LampaRoutes.ACCOUNT) },
                        onOpenExtensions = { navigateProtected(LampaRoutes.EXTENSIONS) },
                        onOpenSettings = { navigateProtected(LampaRoutes.SETTINGS) }
                    )
                }

                composable(LampaRoutes.DOWNLOADS) {
                    com.lampa.nativeapp.ui.screens.DownloadsScreen(
                        container = container,
                        onBack = { navController.popBackStack() },
                        onOpenDetail = { mType, id -> navController.navigate(LampaRoutes.detail(mType, id)) },
                        onPlayLocal = { uri, title, cardId, mType, s, e ->
                            LampaRoutes.player(uri, title, cardId, mType, s, e)?.let { route ->
                                navController.navigate(route)
                            }
                        }
                    )
                }

                composable(LampaRoutes.FEED) {
                    FeedScreen(
                        container = container,
                        onBack = { navController.popBackStack() },
                        onOpenDetail = { mt, id -> navController.navigate(LampaRoutes.detail(mt, id)) }
                    )
                }

                composable(LampaRoutes.RELEASES) {
                    PagedListScreen(
                        title = "Релизы",
                        source = "cub",
                        path = "releases",
                        mediaType = MediaType.MOVIE,
                        container = container,
                        onBack = { navController.popBackStack() },
                        onOpenDetail = { mt, id -> navController.navigate(LampaRoutes.detail(mt, id)) }
                    )
                }

                composable(LampaRoutes.COLLECTIONS) {
                    CollectionsScreen(
                        container = container,
                        onBack = { navController.popBackStack() },
                        onOpenCollection = { cid, title -> navController.navigate(LampaRoutes.collectionItems(cid, title)) }
                    )
                }

                composable(
                    route = LampaRoutes.COLLECTION_ITEMS,
                    arguments = listOf(
                        navArgument("id") { type = NavType.StringType },
                        navArgument("title") { type = NavType.StringType }
                    )
                ) { entry ->
                    val cid = entry.arguments?.getString("id").orEmpty()
                    val title = entry.arguments?.getString("title").orEmpty()
                    PagedListScreen(
                        title = title,
                        source = "cub",
                        path = "collection:$cid",
                        mediaType = MediaType.MOVIE,
                        container = container,
                        onBack = { navController.popBackStack() },
                        onOpenDetail = { mt, id -> navController.navigate(LampaRoutes.detail(mt, id)) }
                    )
                }

                composable(LampaRoutes.PERSONS) {
                    PersonsListScreen(
                        container = container,
                        onBack = { navController.popBackStack() },
                        onOpenPerson = { pid -> navController.navigate(LampaRoutes.person(pid)) }
                    )
                }

                composable(LampaRoutes.FILTER) {
                    FilterScreen(
                        container = container,
                        onBack = { navController.popBackStack() },
                        onOpenDetail = { mt, id -> navController.navigate(LampaRoutes.detail(mt, id)) }
                    )
                }

                composable(
                    route = LampaRoutes.CATEGORY,
                    arguments = listOf(navArgument("category") { type = NavType.StringType })
                ) { entry ->
                    val cat = entry.arguments?.getString("category").orEmpty()
                    CategoryScreen(
                        category = cat,
                        container = container,
                        onBack = { navController.popBackStack() },
                        onOpenDetail = { mt, id -> navController.navigate(LampaRoutes.detail(mt, id)) },
                        onOpenMoreList = { src, path, title, mt -> navController.navigate(LampaRoutes.list(src, path, title, mt)) }
                    )
                }

                composable(
                    route = LampaRoutes.LIST,
                    arguments = listOf(
                        navArgument("source") { type = NavType.StringType },
                        navArgument("path") { type = NavType.StringType },
                        navArgument("title") { type = NavType.StringType },
                        navArgument("mediaType") { type = NavType.StringType }
                    )
                ) { entry ->
                    val src = entry.arguments?.getString("source").orEmpty()
                    val path = entry.arguments?.getString("path").orEmpty()
                    val title = entry.arguments?.getString("title").orEmpty()
                    val mt = if (entry.arguments?.getString("mediaType") == "tv") MediaType.TV else MediaType.MOVIE
                    PagedListScreen(
                        title = title,
                        source = src,
                        path = path,
                        mediaType = mt,
                        container = container,
                        onBack = { navController.popBackStack() },
                        onOpenDetail = { mType, id -> navController.navigate(LampaRoutes.detail(mType, id)) }
                    )
                }

                composable(
                    route = LampaRoutes.DETAIL,
                    arguments = listOf(
                        navArgument("mediaType") { type = NavType.StringType },
                        navArgument("id") { type = NavType.IntType }
                    )
                ) { entry ->
                    val mt = if (entry.arguments?.getString("mediaType") == "tv") MediaType.TV else MediaType.MOVIE
                    val id = entry.arguments?.getInt("id") ?: 0
                    DetailScreen(
                        mediaType = mt,
                        id = id,
                        container = container,
                        onBack = { navController.popBackStack() },
                        onOpenDetail = { mType, mId -> navController.navigate(LampaRoutes.detail(mType, mId)) },
                        onOpenPerson = { pid -> navController.navigate(LampaRoutes.person(pid)) },
                        onOpenTorrents = { mType, mId, t, ot, y ->
                            navController.navigate(LampaRoutes.torrents(mType, mId, t, ot, y))
                        },
                        onOpenDownloads = { navController.navigate(LampaRoutes.DOWNLOADS) },
                        onOpenSettings = { navigateProtected(LampaRoutes.SETTINGS) },
                        onPlayLocal = { streamUrl, playTitle, cId, mType, s, e ->
                            LampaRoutes.player(streamUrl, playTitle, cId, mType, s, e)?.let { route ->
                                navController.navigate(route)
                            }
                        }
                    )
                }

                composable(
                    route = LampaRoutes.PERSON,
                    arguments = listOf(navArgument("id") { type = NavType.IntType })
                ) { entry ->
                    val pid = entry.arguments?.getInt("id") ?: 0
                    PersonDetailScreen(
                        personId = pid,
                        container = container,
                        onBack = { navController.popBackStack() },
                        onOpenDetail = { mt, id -> navController.navigate(LampaRoutes.detail(mt, id)) }
                    )
                }

                composable(
                    route = LampaRoutes.TORRENTS,
                    arguments = listOf(
                        navArgument("mediaType") { type = NavType.StringType },
                        navArgument("id") { type = NavType.IntType },
                        navArgument("title") { type = NavType.StringType },
                        navArgument("originalTitle") { type = NavType.StringType },
                        navArgument("year") { type = NavType.StringType }
                    )
                ) { entry ->
                    val mt = if (entry.arguments?.getString("mediaType") == "tv") MediaType.TV else MediaType.MOVIE
                    val id = entry.arguments?.getInt("id") ?: 0
                    val t = entry.arguments?.getString("title").orEmpty()
                    val ot = entry.arguments?.getString("originalTitle").orEmpty()
                    val y = entry.arguments?.getString("year").orEmpty()
                    TorrentsScreen(
                        mediaType = mt,
                        cardId = id,
                        title = t,
                        originalTitle = ot,
                        year = y,
                        container = container,
                        onBack = { navController.popBackStack() },
                        onOpenSettings = { navController.navigate(LampaRoutes.SETTINGS) },
                        onPlayStream = { streamUrl, playTitle, cId, mType, s, e ->
                            LampaRoutes.player(streamUrl, playTitle, cId, mType, s, e)?.let { route ->
                                navController.navigate(route)
                            }
                        }
                    )
                }

                composable(
                    route = LampaRoutes.PLAYER,
                    arguments = listOf(
                        navArgument("url") { type = NavType.StringType },
                        navArgument("title") { type = NavType.StringType },
                        navArgument("cardId") { type = NavType.IntType },
                        navArgument("mediaType") { type = NavType.StringType },
                        navArgument("season") { type = NavType.IntType },
                        navArgument("episode") { type = NavType.IntType }
                    )
                ) { entry ->
                    val streamUrl = entry.arguments?.getString("url").orEmpty()
                    val title = entry.arguments?.getString("title").orEmpty()
                    val cardId = entry.arguments?.getInt("cardId") ?: 0
                    val mt = if (entry.arguments?.getString("mediaType") == "tv") MediaType.TV else MediaType.MOVIE
                    val season = entry.arguments?.getInt("season") ?: 0
                    val episode = entry.arguments?.getInt("episode") ?: 0
                    PlayerScreen(
                        streamUrl = streamUrl,
                        title = title,
                        cardId = cardId,
                        mediaType = mt,
                        season = season,
                        episode = episode,
                        container = container,
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(LampaRoutes.HISTORY) {
                    HistoryScreen(
                        container = container,
                        onBack = { navController.popBackStack() },
                        onOpenDetail = { mt, id -> navController.navigate(LampaRoutes.detail(mt, id)) }
                    )
                }

                composable(LampaRoutes.SUBSCRIBES) {
                    SubscribesScreen(
                        container = container,
                        onBack = { navController.popBackStack() },
                        onOpenDetail = { mt, id -> navController.navigate(LampaRoutes.detail(mt, id)) }
                    )
                }

                composable(LampaRoutes.TIMETABLE) {
                    TimetableScreen(
                        container = container,
                        onBack = { navController.popBackStack() },
                        onOpenDetail = { mt, id -> navController.navigate(LampaRoutes.detail(mt, id)) }
                    )
                }

                composable(LampaRoutes.NOTICES) {
                    NoticesScreen(
                        container = container,
                        onBack = { navController.popBackStack() },
                        onOpenDetail = { mt, id -> navController.navigate(LampaRoutes.detail(mt, id)) }
                    )
                }

                composable(LampaRoutes.ACHIEVEMENTS) {
                    AchievementsScreen(container = container, onBack = { navController.popBackStack() })
                }

                composable(LampaRoutes.MY_TORRENTS) {
                    MyTorrentsScreen(
                        container = container,
                        onBack = { navController.popBackStack() },
                        onOpenSettings = { navigateProtected(LampaRoutes.SETTINGS) },
                        onPlayStream = { url, title, cId, mt, s, e ->
                            LampaRoutes.player(url, title, cId, mt, s, e)?.let { route ->
                                navController.navigate(route)
                            }
                        }
                    )
                }

                composable(LampaRoutes.ACCOUNT) {
                    AccountScreen(container = container, onBack = { navController.popBackStack() })
                }

                composable(LampaRoutes.EXTENSIONS) {
                    ExtensionsScreen(container = container, onBack = { navController.popBackStack() })
                }

                composable(LampaRoutes.SETTINGS) {
                    SettingsScreen(container = container, onBack = { navController.popBackStack() })
                }
            }
            }
        }
    }

    pendingProtectedRoute?.let { targetRoute ->
        AlertDialog(
            onDismissRequest = { pendingProtectedRoute = null },
            title = { Text("Введите PIN-код") },
            text = {
                OutlinedTextField(
                    value = pinEntry,
                    onValueChange = {
                        pinEntry = it.filter { ch -> ch.isDigit() }.take(6)
                        pinError = false
                    },
                    label = { Text("PIN-код") },
                    singleLine = true,
                    isError = pinError,
                    supportingText = if (pinError) {
                        { Text("Неверный PIN-код", color = MaterialTheme.colorScheme.error) }
                    } else null,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    if (pinEntry == settings.parentalPin) {
                        pendingProtectedRoute = null
                        navController.navigate(targetRoute)
                    } else {
                        pinError = true
                    }
                }) { Text("Открыть") }
            },
            dismissButton = {
                TextButton(onClick = { pendingProtectedRoute = null }) { Text("Отмена") }
            }
        )
    }

    startupUpdatePrompt?.let { result ->
        AppUpdateDialog(
            result = result,
            updater = container.appUpdater,
            allowSkipVersion = true,
            onSkipVersion = { tag ->
                startupUpdatePrompt = null
                scope.launch {
                    container.settingsRepository.updateSettings { it.copy(skippedUpdateTag = tag) }
                }
            },
            onDismiss = { startupUpdatePrompt = null }
        )
    }
}
