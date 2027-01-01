package com.lampa.nativeapp.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BookmarkAdded
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.DynamicFeed
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lampa.nativeapp.AppContainer
import com.lampa.nativeapp.data.local.WatchStatsSummary
import com.lampa.nativeapp.data.model.AppSettings
import com.lampa.nativeapp.data.model.CubAccount
import com.lampa.nativeapp.data.model.CubExtension
import com.lampa.nativeapp.data.model.CubProfile
import com.lampa.nativeapp.data.model.DeviceCodeSession
import com.lampa.nativeapp.ui.components.EmptyOrErrorState
import com.lampa.nativeapp.ui.components.LoadingCenter
import com.lampa.nativeapp.ui.components.PcRemoteControlDialog
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MoreMenuScreen(
    container: AppContainer,
    onOpenFeed: () -> Unit,
    onOpenReleases: () -> Unit,
    onOpenCollections: () -> Unit,
    onOpenPersons: () -> Unit,
    onOpenFilter: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenSubscribes: () -> Unit,
    onOpenTimetable: () -> Unit,
    onOpenNotices: () -> Unit,
    onOpenAchievements: () -> Unit,
    onOpenMyTorrents: () -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenAccount: () -> Unit,
    onOpenExtensions: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val strings = com.lampa.nativeapp.ui.i18n.LocalStrings.current
    val settings by container.settingsRepository.settingsFlow.collectAsState(initial = AppSettings())
    val watchStats by container.repository.observeWatchStats().collectAsState(initial = WatchStatsSummary())
    var showPcRemoteDialog by remember { mutableStateOf(false) }

    val allEntries = listOf(
        MenuEntry("account", strings.menuAccount, "CUB, Trakt.tv, Shikimori", Icons.Rounded.AccountCircle, onOpenAccount),
        MenuEntry("extensions", strings.menuExtensions, "Каталог плагинов CUB и свои JS-скрипты", Icons.Rounded.Extension, onOpenExtensions),
        MenuEntry("downloads", strings.menuDownloads, strings.downloadsSubtitle, Icons.Rounded.DownloadDone, onOpenDownloads),
        MenuEntry("settings", strings.menuSettings, "Material You, TMDB, Парсер, TorrServer, Плеер", Icons.Rounded.Settings, onOpenSettings),
        MenuEntry("mytorrents", strings.menuMyTorrents, "Торренты на TorrServer", Icons.Rounded.CloudDownload, onOpenMyTorrents),
        MenuEntry("history", strings.menuHistory, "Просмотренные фильмы и сериалы", Icons.Rounded.History, onOpenHistory),
        MenuEntry("timetable", strings.menuTimetable, "Расписание выхода новых эпизодов", Icons.Rounded.CalendarMonth, onOpenTimetable),
        MenuEntry("subscribes", strings.menuSubscribes, "Отслеживаемые сериалы и озвучки", Icons.Rounded.BookmarkAdded, onOpenSubscribes),
        MenuEntry("notices", strings.menuNotices, "События и релизы", Icons.Rounded.Notifications, onOpenNotices),
        MenuEntry("achievements", strings.menuAchievements, "Прогресс аккаунта CUB", Icons.Rounded.EmojiEvents, onOpenAchievements),
        MenuEntry("feed", strings.menuFeed, "Новые серии, трейлеры и топы", Icons.Rounded.DynamicFeed, onOpenFeed),
        MenuEntry("relise", strings.menuReleases, "Новые цифровые релизы", Icons.Rounded.HighQuality, onOpenReleases),
        MenuEntry("catalog", strings.menuCollections, "Коллекции CUB", Icons.Rounded.AutoAwesome, onOpenCollections),
        MenuEntry("myperson", strings.menuPersons, "Популярные актёры и режиссёры", Icons.Rounded.People, onOpenPersons),
        MenuEntry("filter", strings.menuFilter, "Расширенный поиск по параметрам", Icons.Rounded.FilterList, onOpenFilter)
    )
    val hiddenSet = settings.hiddenMenuIds.toSet() - "settings"
    val orderRank = settings.menuOrder.withIndex().associate { it.value to it.index }
    val entries = allEntries
        .filter { it.id !in hiddenSet }
        .sortedBy { orderRank[it.id] ?: Int.MAX_VALUE }

    Scaffold(
        topBar = { TopAppBar(title = { Text(strings.menuTitle) }) }
    ) { padding ->
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            item("stats_card") {
                val totalMin = (watchStats.totalWatchedMs / 60_000L).coerceAtLeast(0L)
                val hours = totalMin / 60L
                val mins = totalMin % 60L
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            strings.watchStatsTitle,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Text(
                            "${hours}ч ${mins}м • Фильмов: ${watchStats.completedMovies} • Серий: ${watchStats.completedEpisodes} • Закладок: ${watchStats.bookmarksCount}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f)
                        )
                    }
                }
            }

            item("pc_remote_card") {
                Card(
                    onClick = { showPcRemoteDialog = true },
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                ) {
                    ListItem(
                        headlineContent = { Text(strings.pcRemoteTitle, fontWeight = FontWeight.SemiBold) },
                        supportingContent = { Text(strings.pcRemoteSubtitle) },
                        leadingContent = {
                            Icon(Icons.Rounded.Computer, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                        }
                    )
                }
            }

            items(entries, key = { it.id }) { item ->
                Card(
                    onClick = item.onClick,
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
                ) {
                    ListItem(
                        headlineContent = { Text(item.title, fontWeight = FontWeight.Medium) },
                        supportingContent = { Text(item.subtitle) },
                        leadingContent = {
                            Icon(item.icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        }
                    )
                }
            }
        }
    }

    if (showPcRemoteDialog) {
        PcRemoteControlDialog(
            container = container,
            onDismiss = { showPcRemoteDialog = false }
        )
    }
}

private data class MenuEntry(
    val id: String,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val onClick: () -> Unit
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountScreen(
    container: AppContainer,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val account by container.settingsRepository.accountFlow.collectAsState(initial = CubAccount())
    val scope = rememberCoroutineScope()

    var email by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var sixDigitCode by rememberSaveable { mutableStateOf("") }
    var statusText by remember { mutableStateOf<String?>(null) }
    var authBusy by remember { mutableStateOf(false) }
    var profiles by remember { mutableStateOf<List<CubProfile>>(emptyList()) }
    var deviceSession by remember { mutableStateOf<DeviceCodeSession?>(null) }

    LaunchedEffect(account.isLoggedIn) {
        if (account.isLoggedIn) {
            profiles = runCatching { container.cubApi.loadProfiles() }.getOrDefault(emptyList())
        } else {
            profiles = emptyList()
        }
    }

    LaunchedEffect(deviceSession) {
        val session = deviceSession ?: return@LaunchedEffect
        val deadline = System.currentTimeMillis() + session.expiresInSeconds * 1000L
        while (System.currentTimeMillis() < deadline && deviceSession != null) {
            delay(session.intervalSeconds * 1000L)
            val approved = container.cubApi.pollDeviceToken(session.deviceCode)
            if (approved != null) {
                deviceSession = null
                statusText = "Вход выполнен: ${approved.email}"
                container.repository.syncBookmarksWithCub()
                return@LaunchedEffect
            }
        }
        if (deviceSession != null) {
            deviceSession = null
            statusText = "Время действия кода истекло, запросите новый"
        }
    }

    fun signInEmail() {
        if (authBusy) return
        focusManager.clearFocus()
        scope.launch {
            authBusy = true
            try {
                val (acc, err) = container.cubApi.signInWithEmailPassword(email, password)
                if (acc != null) {
                    statusText = "Вход выполнен: ${acc.email}"
                    container.repository.syncBookmarksWithCub()
                } else {
                    statusText = err ?: "Ошибка входа"
                }
            } finally {
                authBusy = false
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Аккаунт CUB") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Назад")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .navigationBarsPadding()
                .imePadding()
        ) {
            statusText?.let { msg ->
                item("status") {
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
                    ) {
                        Text(
                            msg,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }

            if (account.isLoggedIn) {
                item {
                    Card(
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(account.email.ifBlank { "Аккаунт подключён" }, style = MaterialTheme.typography.titleLarge)
                            Text("Активный профиль: ${account.profile.name}", style = MaterialTheme.typography.bodyMedium)
                            Spacer(Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(
                                    enabled = !authBusy,
                                    onClick = {
                                        scope.launch {
                                            authBusy = true
                                            try {
                                                container.repository.syncBookmarksWithCub()
                                                statusText = "Закладки синхронизированы"
                                            } finally {
                                                authBusy = false
                                            }
                                        }
                                    }
                                ) {
                                    Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Синхронизировать")
                                }
                                OutlinedButton(
                                    enabled = !authBusy,
                                    onClick = {
                                        scope.launch {
                                            authBusy = true
                                            try {
                                                container.cubApi.logout()
                                                statusText = "Вышли из аккаунта"
                                            } finally {
                                                authBusy = false
                                            }
                                        }
                                    }
                                ) {
                                    Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Выйти")
                                }
                            }
                        }
                    }
                }

                if (profiles.isNotEmpty()) {
                    item {
                        Text("Профили", style = MaterialTheme.typography.titleMedium)
                    }
                    items(profiles, key = { it.id }) { p ->
                        Card(
                            onClick = {
                                scope.launch {
                                    container.cubApi.selectProfile(p)
                                    statusText = "Выбран профиль: ${p.name}"
                                }
                            },
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = if (p.id == account.profile.id) {
                                    MaterialTheme.colorScheme.secondaryContainer
                                } else MaterialTheme.colorScheme.surfaceContainer
                            )
                        ) {
                            ListItem(
                                headlineContent = { Text(p.name) },
                                supportingContent = { Text(if (p.child) "Детский профиль (${p.age}+)" else "Взрослый профиль") },
                                leadingContent = { Icon(Icons.Rounded.AccountCircle, contentDescription = null) }
                            )
                        }
                    }
                }
            } else {
                item {
                    Card(
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text("Вход по Email и паролю", style = MaterialTheme.typography.titleMedium)
                            OutlinedTextField(
                                value = email,
                                onValueChange = { email = it },
                                label = { Text("Email") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Email,
                                    autoCorrectEnabled = false,
                                    imeAction = ImeAction.Next
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = password,
                                onValueChange = { password = it },
                                label = { Text("Пароль") },
                                singleLine = true,
                                visualTransformation = PasswordVisualTransformation(),
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Password,
                                    autoCorrectEnabled = false,
                                    imeAction = ImeAction.Done
                                ),
                                keyboardActions = KeyboardActions(onDone = { signInEmail() }),
                                modifier = Modifier.fillMaxWidth()
                            )
                            Button(
                                enabled = !authBusy && email.isNotBlank() && password.isNotBlank(),
                                onClick = { signInEmail() },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(if (authBusy) "Входим..." else "Войти")
                            }
                        }
                    }
                }

                item {
                    Card(
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text("Вход по коду устройства", style = MaterialTheme.typography.titleMedium)
                            val session = deviceSession
                            if (session == null) {
                                OutlinedButton(
                                    enabled = !authBusy,
                                    onClick = {
                                        scope.launch {
                                            authBusy = true
                                            try {
                                                deviceSession = container.cubApi.requestDeviceCode()
                                                if (deviceSession == null) statusText = "Не удалось получить код"
                                            } finally {
                                                authBusy = false
                                            }
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("Получить код активации")
                                }
                            } else {
                                Text(
                                    "Код: ${session.userCode}",
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text("Подтвердите вход на сайте CUB и дождитесь синхронизации.", style = MaterialTheme.typography.bodySmall)
                                Button(
                                    onClick = {
                                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(session.verificationUrl))
                                        runCatching { context.startActivity(intent) }
                                            .onFailure { statusText = "Не найден браузер для открытия ссылки" }
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Rounded.OpenInBrowser, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Открыть страницу подтверждения")
                                }
                            }

                            Spacer(Modifier.height(4.dp))
                            OutlinedTextField(
                                value = sixDigitCode,
                                onValueChange = { input ->
                                    sixDigitCode = input.filter { it.isDigit() }.take(6)
                                },
                                label = { Text("Или введите 6-значный код с cub.best/add") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Number,
                                    imeAction = ImeAction.Done
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedButton(
                                enabled = !authBusy && sixDigitCode.length == 6,
                                onClick = {
                                    focusManager.clearFocus()
                                    scope.launch {
                                        authBusy = true
                                        try {
                                            val acc = container.cubApi.signInWithCode(sixDigitCode)
                                            if (acc != null) {
                                                statusText = "Устройство привязано: ${acc.email}"
                                                container.repository.syncBookmarksWithCub()
                                            } else {
                                                statusText = "Неверный или устаревший код"
                                            }
                                        } finally {
                                            authBusy = false
                                        }
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Привязать по 6-значному коду")
                            }
                        }
                    }
                }
            }

            item("trakt_sync_card") {
                val appSettings by container.settingsRepository.settingsFlow.collectAsState(initial = AppSettings())
                var traktClientId by remember(appSettings.traktClientId) { mutableStateOf(appSettings.traktClientId) }
                var traktClientSecret by remember(appSettings.traktClientSecret) { mutableStateOf(appSettings.traktClientSecret) }
                var traktToken by remember(appSettings.traktAccessToken) { mutableStateOf(appSettings.traktAccessToken) }
                var traktDeviceSession by remember { mutableStateOf<com.lampa.nativeapp.data.remote.TraktDeviceCodeSession?>(null) }
                var traktStatus by remember { mutableStateOf<String?>(null) }
                var traktBusy by remember { mutableStateOf(false) }

                LaunchedEffect(traktDeviceSession) {
                    val sess = traktDeviceSession ?: return@LaunchedEffect
                    val deadline = System.currentTimeMillis() + sess.expiresInSec * 1000L
                    while (System.currentTimeMillis() < deadline && traktDeviceSession != null) {
                        delay(sess.intervalSec * 1000L)
                        val tok = container.trackerSync.pollTraktDeviceToken(traktClientId, traktClientSecret, sess.deviceCode)
                        if (tok != null) {
                            traktDeviceSession = null
                            container.settingsRepository.updateSettings {
                                it.copy(
                                    traktClientId = traktClientId.trim(),
                                    traktClientSecret = traktClientSecret.trim(),
                                    traktAccessToken = tok.accessToken,
                                    traktRefreshToken = tok.refreshToken,
                                    traktUsername = tok.username
                                )
                            }
                            traktStatus = "Trakt подключён: ${tok.username.ifBlank { "OK" }}"
                            return@LaunchedEffect
                        }
                    }
                    traktDeviceSession = null
                }

                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Trakt.tv", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        if (appSettings.traktAccessToken.isNotBlank()) {
                            Text(
                                "Подключён${appSettings.traktUsername.takeIf { it.isNotBlank() }?.let { ": @$it" } ?: ""}",
                                color = MaterialTheme.colorScheme.primary,
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Авто-скробблинг из плеера", style = MaterialTheme.typography.bodyMedium)
                                Switch(
                                    checked = appSettings.traktAutoScrobble,
                                    onCheckedChange = { v ->
                                        scope.launch { container.settingsRepository.updateSettings { it.copy(traktAutoScrobble = v) } }
                                    }
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    enabled = !traktBusy,
                                    onClick = {
                                        traktBusy = true
                                        scope.launch {
                                            container.trackerSync.fetchTraktWatchlist(appSettings.traktClientId, appSettings.traktAccessToken)
                                                .onSuccess { list ->
                                                    container.repository.importExternalBookmarks(list)
                                                    traktStatus = "Импортировано в закладки: ${list.size}"
                                                }
                                                .onFailure { traktStatus = it.localizedMessage }
                                            traktBusy = false
                                        }
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Импорт Watchlist")
                                }
                                OutlinedButton(
                                    onClick = {
                                        scope.launch {
                                            container.settingsRepository.updateSettings {
                                                it.copy(traktAccessToken = "", traktRefreshToken = "", traktUsername = "")
                                            }
                                            traktStatus = "Trakt отключён"
                                        }
                                    }
                                ) { Text("Выйти") }
                            }
                        } else {
                            OutlinedTextField(
                                value = traktClientId,
                                onValueChange = { traktClientId = it },
                                label = { Text("Trakt Client ID") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = traktClientSecret,
                                onValueChange = { traktClientSecret = it },
                                label = { Text("Trakt Client Secret") },
                                singleLine = true,
                                visualTransformation = PasswordVisualTransformation(),
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = traktToken,
                                onValueChange = { traktToken = it },
                                label = { Text("Или вставьте Access Token") },
                                singleLine = true,
                                visualTransformation = PasswordVisualTransformation(),
                                modifier = Modifier.fillMaxWidth()
                            )
                            traktDeviceSession?.let { sess ->
                                Text(
                                    "Код активации: ${sess.userCode}",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                OutlinedButton(
                                    onClick = {
                                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(sess.verificationUrl))) }
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) { Text("Открыть trakt.tv/activate") }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    enabled = !traktBusy && traktClientId.isNotBlank() && traktClientSecret.isNotBlank(),
                                    onClick = {
                                        traktBusy = true
                                        scope.launch {
                                            container.trackerSync.requestTraktDeviceCode(traktClientId)
                                                .onSuccess { traktDeviceSession = it }
                                                .onFailure { traktStatus = it.localizedMessage }
                                            traktBusy = false
                                        }
                                    },
                                    modifier = Modifier.weight(1f)
                                ) { Text("Код входа") }
                                OutlinedButton(
                                    enabled = traktClientId.isNotBlank() && traktToken.isNotBlank(),
                                    onClick = {
                                        scope.launch {
                                            val name = container.trackerSync.fetchTraktUsername(traktClientId, traktToken).orEmpty()
                                            container.settingsRepository.updateSettings {
                                                it.copy(
                                                    traktClientId = traktClientId.trim(),
                                                    traktClientSecret = traktClientSecret.trim(),
                                                    traktAccessToken = traktToken.trim(),
                                                    traktUsername = name
                                                )
                                            }
                                            traktStatus = "Токен сохранён${if (name.isNotBlank()) " (@$name)" else ""}"
                                        }
                                    }
                                ) { Text("Сохранить") }
                            }
                        }
                        traktStatus?.let {
                            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }

            item("shikimori_sync_card") {
                val appSettings by container.settingsRepository.settingsFlow.collectAsState(initial = AppSettings())
                var shikiToken by remember(appSettings.shikimoriAccessToken) { mutableStateOf(appSettings.shikimoriAccessToken) }
                var shikiUser by remember(appSettings.shikimoriUsername) { mutableStateOf(appSettings.shikimoriUsername) }

                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Shikimori (Аниме)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        OutlinedTextField(
                            value = shikiUser,
                            onValueChange = { shikiUser = it },
                            label = { Text("Никнейм (опционально)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = shikiToken,
                            onValueChange = { shikiToken = it },
                            label = { Text("Bearer Access Token (для отметки серий)") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Авто-отметка аниме серий", style = MaterialTheme.typography.bodyMedium)
                            Switch(
                                checked = appSettings.shikimoriAutoScrobble,
                                onCheckedChange = { v ->
                                    scope.launch { container.settingsRepository.updateSettings { it.copy(shikimoriAutoScrobble = v) } }
                                }
                            )
                        }
                        Button(
                            onClick = {
                                scope.launch {
                                    container.settingsRepository.updateSettings {
                                        it.copy(
                                            shikimoriUsername = shikiUser.trim(),
                                            shikimoriAccessToken = shikiToken.trim()
                                        )
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Сохранить Shikimori")
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExtensionsScreen(
    container: AppContainer,
    onBack: () -> Unit
) {
    val strings = com.lampa.nativeapp.ui.i18n.LocalStrings.current
    val installed by container.repository.observePlugins().collectAsState(initial = emptyList())
    val loadedCount by container.pluginBridge.loadedPluginCount.collectAsState()
    val pluginLogs by container.pluginBridge.pluginLogs.collectAsState()
    val pluginSettings by container.pluginBridge.pluginSettings.collectAsState()
    val scope = rememberCoroutineScope()

    var storeCategories by remember { mutableStateOf<Map<String, List<CubExtension>>>(emptyMap()) }
    var loadingStore by remember { mutableStateOf(true) }
    var storeError by remember { mutableStateOf<String?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }
    var newPluginUrl by remember { mutableStateOf("") }
    var pluginQuery by rememberSaveable { mutableStateOf("") }
    var showLogs by remember { mutableStateOf(false) }
    var editingSelectParam by remember { mutableStateOf<com.lampa.nativeapp.plugin.PluginSettingParam?>(null) }
    var editingInputParam by remember { mutableStateOf<com.lampa.nativeapp.plugin.PluginSettingParam?>(null) }
    var inputParamDraft by remember { mutableStateOf("") }

    suspend fun loadStore() {
        loadingStore = true
        storeError = null
        container.cubApi.loadExtensionsStore()
            .onSuccess { storeCategories = it }
            .onFailure { storeError = it.localizedMessage ?: "Ошибка загрузки магазина" }
        loadingStore = false
    }

    LaunchedEffect(Unit) { loadStore() }

    LaunchedEffect(installed) {
        container.pluginBridge.syncPlugins(installed.filter { it.enabled }.map { it.url })
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(strings.extensionsTitle) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = strings.back)
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { showAddDialog = true }) {
                Icon(Icons.Rounded.Add, contentDescription = strings.addPluginUrl)
            }
        }
    ) { padding ->
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 88.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .navigationBarsPadding()
        ) {
            item("runtime_status") {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.Rounded.Extension,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            Text(
                                "JS-рантайм Prism • Активно скриптов: $loadedCount",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                        Text(
                            "Кнопки плагинов появляются на странице фильма и открывают нативные меню выбора, озвучек и потоков.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f)
                        )
                        if (pluginLogs.isNotEmpty()) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(onClick = { showLogs = !showLogs }) {
                                    Text(if (showLogs) "Скрыть журнал" else "Журнал (${pluginLogs.size})")
                                }
                                TextButton(onClick = { container.pluginBridge.clearLogs() }) {
                                    Text("Очистить")
                                }
                            }
                            if (showLogs) {
                                Text(
                                    pluginLogs.takeLast(12).joinToString("\n"),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                        }
                    }
                }
            }
            if (pluginSettings.isNotEmpty()) {
                item("plugin_settings_header") {
                    Spacer(Modifier.height(4.dp))
                    Text(strings.pluginSettingsTitle, style = MaterialTheme.typography.titleLarge)
                }
                pluginSettings.forEach { comp ->
                    item("ps_comp_${comp.id}") {
                        Text(
                            comp.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    items(comp.params, key = { "ps_${comp.id}_${it.name}" }) { param ->
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
                        ) {
                            when (param.type) {
                                "toggle" -> {
                                    val checked = param.value == "true" || param.value == "1"
                                    ListItem(
                                        headlineContent = { Text(param.title) },
                                        supportingContent = if (param.description.isNotBlank()) {
                                            { Text(param.description, maxLines = 2, overflow = TextOverflow.Ellipsis) }
                                        } else null,
                                        trailingContent = {
                                            Switch(
                                                checked = checked,
                                                onCheckedChange = { next ->
                                                    container.pluginBridge.updatePluginSetting(param.name, next.toString())
                                                }
                                            )
                                        }
                                    )
                                }
                                "select" -> {
                                    val displayVal = param.values[param.value] ?: param.value
                                    ListItem(
                                        headlineContent = { Text(param.title) },
                                        supportingContent = {
                                            Text(
                                                if (param.description.isNotBlank()) "$displayVal • ${param.description}" else displayVal,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        },
                                        modifier = Modifier.clickable { editingSelectParam = param }
                                    )
                                }
                                else -> {
                                    ListItem(
                                        headlineContent = { Text(param.title) },
                                        supportingContent = {
                                            Text(
                                                param.value.ifBlank { param.description.ifBlank { "—" } },
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        },
                                        modifier = Modifier.clickable {
                                            inputParamDraft = param.value
                                            editingInputParam = param
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
            item {
                Text("${strings.installedPlugins} (${installed.size})", style = MaterialTheme.typography.titleLarge)
            }
            if (installed.isEmpty()) {
                item {
                    Text(
                        "Нет установленных плагинов. Нажмите + чтобы добавить URL плагина Lampa или выберите из магазина CUB ниже.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                items(installed, key = { it.url }) { plugin ->
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
                    ) {
                        ListItem(
                            headlineContent = { Text(plugin.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            supportingContent = { Text(plugin.url, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            trailingContent = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Switch(
                                        checked = plugin.enabled,
                                        onCheckedChange = { enabled ->
                                            scope.launch { container.repository.setPluginEnabled(plugin.url, enabled) }
                                        }
                                    )
                                    IconButton(onClick = {
                                        scope.launch { container.repository.removePlugin(plugin.url) }
                                    }) {
                                        Icon(Icons.Rounded.Delete, contentDescription = "Удалить")
                                    }
                                }
                            }
                        )
                    }
                }
            }

            item {
                Spacer(Modifier.height(10.dp))
                Text("Магазин расширений CUB", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = pluginQuery,
                    onValueChange = { pluginQuery = it },
                    placeholder = { Text("Поиск по плагинам...") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    trailingIcon = {
                        if (pluginQuery.isNotEmpty()) {
                            IconButton(onClick = { pluginQuery = "" }) {
                                Icon(Icons.Rounded.Clear, contentDescription = "Очистить")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(22.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            when {
                loadingStore -> item { Box(Modifier.height(120.dp)) { LoadingCenter("Загружаем магазин CUB...") } }
                storeError != null -> item {
                    Box(Modifier.height(180.dp)) {
                        EmptyOrErrorState(
                            title = "Не удалось загрузить магазин",
                            subtitle = storeError.orEmpty(),
                            isError = true,
                            onRetry = { scope.launch { loadStore() } }
                        )
                    }
                }
                else -> {
                    val q = pluginQuery.trim()
                    storeCategories.forEach { (categoryTitle, list) ->
                        val filteredList = if (q.isBlank()) list else list.filter {
                            it.name.contains(q, ignoreCase = true) ||
                                it.description.contains(q, ignoreCase = true) ||
                                it.author.contains(q, ignoreCase = true)
                        }
                        if (filteredList.isEmpty()) return@forEach
                        item("cat_$categoryTitle") {
                            Text(categoryTitle, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                        }
                        items(filteredList, key = { "${categoryTitle}_${it.id}" }) { ext ->
                            val isInstalled = installed.any { it.url == ext.url }
                            Card(
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
                            ) {
                                ListItem(
                                    headlineContent = { Text(ext.name) },
                                    supportingContent = {
                                        Text(
                                            buildString {
                                                if (ext.author.isNotBlank()) append("Автор: ${ext.author} • ")
                                                append(ext.description)
                                            },
                                            maxLines = 3,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    trailingContent = {
                                        if (isInstalled) {
                                            TextButton(onClick = {
                                                scope.launch { container.repository.removePlugin(ext.url) }
                                            }) { Text("Удалить") }
                                        } else {
                                            Button(onClick = {
                                                scope.launch { container.repository.addPlugin(ext.url, ext.name, isFromCub = true) }
                                            }) { Text("Установить") }
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        AlertDialog(
            onDismissRequest = {
                showAddDialog = false
                newPluginUrl = ""
            },
            title = { Text("Добавить плагин по URL") },
            text = {
                OutlinedTextField(
                    value = newPluginUrl,
                    onValueChange = { newPluginUrl = it },
                    label = { Text("https://example.com/plugin.js") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Uri,
                        autoCorrectEnabled = false,
                        imeAction = ImeAction.Done
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    val u = newPluginUrl.trim()
                    if (u.isNotBlank()) {
                        scope.launch { container.repository.addPlugin(u) }
                    }
                    newPluginUrl = ""
                    showAddDialog = false
                }) { Text("Добавить") }
            },
            dismissButton = {
                TextButton(onClick = {
                    showAddDialog = false
                    newPluginUrl = ""
                }) { Text(strings.cancel) }
            }
        )
    }

    editingSelectParam?.let { param ->
        AlertDialog(
            onDismissRequest = { editingSelectParam = null },
            title = { Text(param.title) },
            text = {
                LazyColumn(modifier = Modifier.height(280.dp)) {
                    val entries = param.values.entries.toList()
                    items(entries, key = { it.key }) { (k, label) ->
                        ListItem(
                            headlineContent = { Text(label) },
                            trailingContent = if (k == param.value) {
                                {
                                    Icon(
                                        Icons.Rounded.CheckCircle,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            } else null,
                            modifier = Modifier.clickable {
                                container.pluginBridge.updatePluginSetting(param.name, k)
                                editingSelectParam = null
                            }
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { editingSelectParam = null }) { Text(strings.close) }
            }
        )
    }

    editingInputParam?.let { param ->
        AlertDialog(
            onDismissRequest = { editingInputParam = null },
            title = { Text(param.title) },
            text = {
                OutlinedTextField(
                    value = inputParamDraft,
                    onValueChange = { inputParamDraft = it },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    container.pluginBridge.updatePluginSetting(param.name, inputParamDraft.trim())
                    editingInputParam = null
                }) { Text(strings.save) }
            },
            dismissButton = {
                TextButton(onClick = { editingInputParam = null }) { Text(strings.cancel) }
            }
        )
    }
}
