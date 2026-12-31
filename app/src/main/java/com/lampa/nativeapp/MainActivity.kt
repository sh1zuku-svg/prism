package com.lampa.nativeapp

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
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
import com.lampa.nativeapp.ui.navigation.LampaRoutes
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
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as LampaApplication).container

        setContent {
            val settings by container.settingsRepository.settingsFlow.collectAsState(initial = AppSettings())

            LampaTheme(
                themeMode = settings.themeMode,
                useDynamicColor = settings.useDynamicColor,
                accentPalette = settings.accentPalette
            ) {
                LampaRootApp(container = container, settings = settings)
            }
        }
    }
}

@Composable
private fun LampaRootApp(
    container: AppContainer,
    settings: AppSettings
) {
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route ?: LampaRoutes.HOME

    // Sync enabled JS plugins into headless PluginBridge on launch
    val installedPlugins by container.repository.observePlugins().collectAsState(initial = emptyList())
    LaunchedEffect(installedPlugins) {
        container.pluginBridge.syncPlugins(installedPlugins.filter { it.enabled }.map { it.url })
    }

    // Intercept play requests coming from JS plugins
    LaunchedEffect(Unit) {
        container.pluginBridge.playRequests.collect { req ->
            navController.navigate(
                LampaRoutes.player(req.url, req.title)
            )
        }
    }

    val topLevelTabs = listOf(
        Triple(LampaRoutes.HOME, "Главная", Icons.Rounded.Home),
        Triple(LampaRoutes.CATALOG, "Каталог", Icons.Rounded.GridView),
        Triple(LampaRoutes.SEARCH, "Поиск", Icons.Rounded.Search),
        Triple(LampaRoutes.BOOKMARKS, "Закладки", Icons.Rounded.Bookmark),
        Triple(LampaRoutes.MORE, "Ещё", Icons.Rounded.Menu)
    )

    val showBottomBar = currentRoute in topLevelTabs.map { it.first }

    val startDestination = when (settings.startPage) {
        StartPage.BOOKMARKS -> LampaRoutes.BOOKMARKS
        else -> LampaRoutes.HOME
    }

    Scaffold(
        bottomBar = {
            if (showBottomBar) {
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
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = if (showBottomBar) padding.calculateBottomPadding() else 0.dp)
        ) {
            NavHost(
                navController = navController,
                startDestination = startDestination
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
                        onOpenAccount = { navController.navigate(LampaRoutes.ACCOUNT) },
                        onOpenExtensions = { navController.navigate(LampaRoutes.EXTENSIONS) },
                        onOpenSettings = { navController.navigate(LampaRoutes.SETTINGS) }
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
                    val cid = Uri.decode(entry.arguments?.getString("id").orEmpty())
                    val title = Uri.decode(entry.arguments?.getString("title").orEmpty())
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
                    val cat = Uri.decode(entry.arguments?.getString("category").orEmpty())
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
                    val src = Uri.decode(entry.arguments?.getString("source").orEmpty())
                    val path = Uri.decode(entry.arguments?.getString("path").orEmpty())
                    val title = Uri.decode(entry.arguments?.getString("title").orEmpty())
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
                    val t = Uri.decode(entry.arguments?.getString("title").orEmpty())
                    val ot = Uri.decode(entry.arguments?.getString("originalTitle").orEmpty())
                    val y = Uri.decode(entry.arguments?.getString("year").orEmpty())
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
                            navController.navigate(LampaRoutes.player(streamUrl, playTitle, cId, mType, s, e))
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
                    val streamUrl = Uri.decode(entry.arguments?.getString("url").orEmpty())
                    val title = Uri.decode(entry.arguments?.getString("title").orEmpty())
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
                    NoticesScreen(container = container, onBack = { navController.popBackStack() })
                }

                composable(LampaRoutes.ACHIEVEMENTS) {
                    AchievementsScreen(container = container, onBack = { navController.popBackStack() })
                }

                composable(LampaRoutes.MY_TORRENTS) {
                    MyTorrentsScreen(
                        container = container,
                        onBack = { navController.popBackStack() },
                        onOpenSettings = { navController.navigate(LampaRoutes.SETTINGS) },
                        onPlayStream = { url, title, cId, mt, s, e ->
                            navController.navigate(LampaRoutes.player(url, title, cId, mt, s, e))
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
