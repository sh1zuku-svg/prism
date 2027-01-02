package com.lampa.nativeapp.tv.ui.screens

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Button
import androidx.tv.material3.FilterChip
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.OutlinedButton
import androidx.tv.material3.Surface
import androidx.tv.material3.SurfaceDefaults
import androidx.tv.material3.Text
import com.lampa.nativeapp.AppContainer
import com.lampa.nativeapp.data.local.WatchStatsSummary
import com.lampa.nativeapp.data.model.AccentPalette
import com.lampa.nativeapp.data.model.AppSettings
import com.lampa.nativeapp.data.model.CubAccount
import com.lampa.nativeapp.data.model.DeviceCodeSession
import com.lampa.nativeapp.data.model.LinkUseMode
import com.lampa.nativeapp.data.model.ParserType
import com.lampa.nativeapp.data.model.ResumeMode
import com.lampa.nativeapp.data.model.TorrentSort
import com.lampa.nativeapp.data.remote.InstallLaunchResult
import com.lampa.nativeapp.data.remote.PrismLanServer
import com.lampa.nativeapp.data.remote.TorrentParserClient
import com.lampa.nativeapp.data.remote.UpdateCheckResult
import com.lampa.nativeapp.player.PrismExternalPlayer
import com.lampa.nativeapp.tv.BuildConfig
import com.lampa.nativeapp.tv.channels.TvHomeChannelSync
import com.lampa.nativeapp.tv.remote.TvRemoteBus
import com.lampa.nativeapp.ui.i18n.LocalStrings
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TvAccountScreen(container: AppContainer) {
    val account by container.settingsRepository.accountFlow.collectAsState(initial = CubAccount())
    val settings by container.settingsRepository.settingsFlow.collectAsState(initial = AppSettings())
    val watchStats by container.repository.observeWatchStats().collectAsState(initial = WatchStatsSummary())
    val lanRunning by TvRemoteBus.serverRunning.collectAsState()
    val scope = rememberCoroutineScope()

    var deviceSession by remember { mutableStateOf<DeviceCodeSession?>(null) }
    var authBusy by remember { mutableStateOf(false) }
    var authStatus by remember { mutableStateOf<String?>(null) }
    var showCodeDialog by remember { mutableStateOf(false) }
    var manualCodeInput by remember { mutableStateOf("") }
    val localIps = remember { PrismLanServer.localIpv4Addresses() }

    LaunchedEffect(deviceSession) {
        val session = deviceSession ?: return@LaunchedEffect
        val intervalMs = (session.intervalSeconds.coerceAtLeast(3)) * 1000L
        while (isActive && deviceSession != null) {
            delay(intervalMs)
            val approved = container.cubApi.pollDeviceToken(session.deviceCode)
            if (approved != null) {
                deviceSession = null
                authStatus = "Вход выполнен: ${approved.email.ifBlank { approved.profile.name }}"
                break
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 40.dp, vertical = 28.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.AccountCircle,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "Аккаунт и синхронизация",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold
                )
                if (authBusy) {
                    CircularProgressIndicator(modifier = Modifier.padding(start = 8.dp))
                }
            }
        }

        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                colors = SurfaceDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = "CUB Аккаунт",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (account.isLoggedIn) {
                        Text(
                            text = "${account.profile.name.ifBlank { "Профиль" }} • ${account.email.ifBlank { "ID ${account.userId}" }}",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                        if (account.premiumDays > 0) {
                            Text(
                                text = "CUB Premium: ${account.premiumDays} дн.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color(0xFFFFD54F)
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Button(
                                onClick = {
                                    if (authBusy) return@Button
                                    scope.launch {
                                        authBusy = true
                                        val synced = container.cubApi.syncBookmarksFromServer()
                                        if (synced.isNotEmpty()) {
                                            container.repository.importExternalBookmarks(synced)
                                        }
                                        authBusy = false
                                        authStatus = "Закладки синхронизированы (${synced.size})"
                                    }
                                }
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Синхронизировать с CUB")
                            }
                            OutlinedButton(
                                onClick = {
                                    scope.launch {
                                        container.cubApi.logout()
                                        authStatus = "Вы вышли из CUB аккаунта"
                                    }
                                }
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Выйти")
                            }
                        }
                    } else {
                        Text(
                            text = "Авторизуйтесь для синхронизации закладок и истории между TV, телефоном и ПК.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        deviceSession?.let { session ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                colors = SurfaceDefaults.colors(containerColor = Color(0xFF151923))
                            ) {
                                Column(
                                    modifier = Modifier.padding(18.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = "Откройте ${session.verificationUrl} и введите код:",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = session.userCode,
                                        style = MaterialTheme.typography.displaySmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = "Ожидание подтверждения...",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = {
                                    if (authBusy) return@Button
                                    scope.launch {
                                        authBusy = true
                                        authStatus = null
                                        val session = container.cubApi.requestDeviceCode()
                                        deviceSession = session
                                        if (session == null) {
                                            authStatus = "Не удалось получить код устройства CUB"
                                        }
                                        authBusy = false
                                    }
                                }
                            ) {
                                Icon(Icons.Rounded.QrCode2, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text(if (deviceSession == null) "Получить TV-код CUB" else "Обновить TV-код")
                            }
                            OutlinedButton(onClick = { showCodeDialog = true }) {
                                Text("Ввести 6-значный код")
                            }
                            if (deviceSession != null) {
                                OutlinedButton(onClick = { deviceSession = null }) {
                                    Text("Отмена")
                                }
                            }
                        }
                    }

                    authStatus?.let { msg ->
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

        // Watch stats wrapped properly in a Column so title & tiles never overlap
        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Ваша статистика",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold
                )
                val totalHours = watchStats.totalWatchedMs / 3600000.0
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    TvStatTile(
                        title = "Время просмотра",
                        value = String.format(Locale.US, "%.1f ч", totalHours),
                        modifier = Modifier.weight(1f)
                    )
                    TvStatTile(
                        title = "Фильмов",
                        value = watchStats.completedMovies.toString(),
                        modifier = Modifier.weight(1f)
                    )
                    TvStatTile(
                        title = "Серий",
                        value = watchStats.completedEpisodes.toString(),
                        modifier = Modifier.weight(1f)
                    )
                    TvStatTile(
                        title = "В закладках",
                        value = watchStats.bookmarksCount.toString(),
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // LAN Sync & Phone Remote status card
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                colors = SurfaceDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Rounded.Wifi, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text(
                            text = "Пульт и Wi-Fi синхронизация с телефона",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    val ipText = if (localIps.isEmpty()) {
                        "localhost:${PrismLanServer.DEFAULT_HTTP_PORT}"
                    } else {
                        localIps.joinToString(", ") { "$it:${PrismLanServer.DEFAULT_HTTP_PORT}" }
                    }
                    val webRemoteUrl = localIps.firstOrNull()?.let {
                        "http://$it:${PrismLanServer.DEFAULT_HTTP_PORT}"
                    } ?: "http://<ip>:${PrismLanServer.DEFAULT_HTTP_PORT}"
                    Text(
                        text = if (lanRunning) {
                            "Сервер активен ($ipText). Откройте в Prism на телефоне «Отправить на ТВ» или «Пульт и Wi-Fi синхронизация» — телевизор появится автоматически."
                        } else {
                            "LAN-приёмник выключен. Включите его в Настройках для управления с телефона и передачи резервных копий."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (lanRunning) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "Веб-пульт в браузере: $webRemoteUrl",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = if (lanRunning) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Trackers summary
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                colors = SurfaceDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Трекеры (Trakt / Shikimori)",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Токены можно перенести с телефона или ПК через Wi-Fi синхронизацию.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        val traktStatus = if (settings.traktAccessToken.isNotBlank()) {
                            "Trakt: ${settings.traktUsername.ifBlank { "подключён" }}"
                        } else {
                            "Trakt: не подключён"
                        }
                        FilterChip(
                            selected = settings.traktAutoScrobble,
                            onClick = {
                                scope.launch {
                                    container.settingsRepository.updateSettings {
                                        it.copy(traktAutoScrobble = !it.traktAutoScrobble)
                                    }
                                }
                            }
                        ) {
                            Text("$traktStatus • Автоскробблинг: ${if (settings.traktAutoScrobble) "Вкл" else "Выкл"}")
                        }

                        val shikiStatus = if (settings.shikimoriAccessToken.isNotBlank()) {
                            "Shikimori: ${settings.shikimoriUsername.ifBlank { "подключён" }}"
                        } else {
                            "Shikimori: не подключён"
                        }
                        FilterChip(
                            selected = settings.shikimoriAutoScrobble,
                            onClick = {
                                scope.launch {
                                    container.settingsRepository.updateSettings {
                                        it.copy(shikimoriAutoScrobble = !it.shikimoriAutoScrobble)
                                    }
                                }
                            }
                        ) {
                            Text("$shikiStatus • Автоскробблинг: ${if (settings.shikimoriAutoScrobble) "Вкл" else "Выкл"}")
                        }
                    }
                }
            }
        }
    }

    if (showCodeDialog) {
        AlertDialog(
            onDismissRequest = { showCodeDialog = false },
            title = { androidx.compose.material3.Text("Вход по коду CUB") },
            text = {
                OutlinedTextField(
                    value = manualCodeInput,
                    onValueChange = { manualCodeInput = it },
                    label = { androidx.compose.material3.Text("6-значный код") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val code = manualCodeInput.trim()
                        if (code.isBlank()) return@TextButton
                        showCodeDialog = false
                        scope.launch {
                            authBusy = true
                            val signed = container.cubApi.signInWithCode(code)
                            authBusy = false
                            authStatus = if (signed != null) {
                                "Вход выполнен: ${signed.email.ifBlank { signed.profile.name }}"
                            } else {
                                "Код не принят или истёк"
                            }
                        }
                    }
                ) {
                    androidx.compose.material3.Text("Войти")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCodeDialog = false }) {
                    androidx.compose.material3.Text("Отмена")
                }
            }
        )
    }
}

@Composable
private fun TvStatTile(
    title: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        colors = SurfaceDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = title,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TvSettingsScreen(container: AppContainer) {
    val context = LocalContext.current
    val settings by container.settingsRepository.settingsFlow.collectAsState(initial = AppSettings())
    val lanRunning by TvRemoteBus.serverRunning.collectAsState()
    val strings = LocalStrings.current
    val scope = rememberCoroutineScope()

    var showTorrUrlDialog by remember { mutableStateOf(false) }
    var torrUrlInput by remember { mutableStateOf("") }

    var checkingUpdate by remember { mutableStateOf(false) }
    var updateResult by remember { mutableStateOf<UpdateCheckResult?>(null) }
    var updateMessage by remember { mutableStateOf<String?>(null) }
    var downloadingUpdate by remember { mutableStateOf(false) }
    var downloadProgress by remember { mutableFloatStateOf(0f) }
    var channelSyncMessage by remember { mutableStateOf<String?>(null) }

    val localIps = remember { PrismLanServer.localIpv4Addresses() }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 40.dp, vertical = 28.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Settings,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "Настройки Prism TV",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // Language & Theme Accent
        item {
            TvSettingsSection(title = "Интерфейс и язык") {
                Text("Язык приложения и TMDB", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("ru" to "Русский", "uk" to "Українська", "en" to "English").forEach { (code, label) ->
                        FilterChip(
                            selected = settings.appLanguage == code,
                            onClick = {
                                scope.launch {
                                    container.settingsRepository.updateSettings {
                                        it.copy(appLanguage = code, tmdbLanguage = code)
                                    }
                                }
                            }
                        ) {
                            Text(label)
                        }
                    }
                }

                Spacer(Modifier.height(6.dp))
                Text("Цветовой акцент", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    AccentPalette.entries.filter { it != AccentPalette.DYNAMIC }.forEach { palette ->
                        FilterChip(
                            selected = settings.accentPalette == palette,
                            onClick = {
                                scope.launch {
                                    container.settingsRepository.updateSettings {
                                        it.copy(accentPalette = palette)
                                    }
                                }
                            }
                        ) {
                            Text(palette.label)
                        }
                    }
                }

                Spacer(Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = settings.showCardQuality,
                        onClick = {
                            scope.launch {
                                container.settingsRepository.updateSettings { it.copy(showCardQuality = !it.showCardQuality) }
                            }
                        }
                    ) {
                        Text("Качество на постерах: ${if (settings.showCardQuality) "Вкл" else "Выкл"}")
                    }
                    FilterChip(
                        selected = settings.showAdultContent,
                        onClick = {
                            scope.launch {
                                container.settingsRepository.updateSettings { it.copy(showAdultContent = !it.showAdultContent) }
                            }
                        }
                    ) {
                        Text("Контент 18+: ${if (settings.showAdultContent) "Вкл" else "Выкл"}")
                    }
                }
            }
        }

        // Android TV Hardware & Player Features (Stage 4)
        item {
            TvSettingsSection(title = "Видео, звук и внешний плеер (Android TV)") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = settings.afrEnabled,
                        onClick = {
                            scope.launch {
                                container.settingsRepository.updateSettings { it.copy(afrEnabled = !it.afrEnabled) }
                            }
                        }
                    ) {
                        Text("Auto Frame Rate (AFR): ${if (settings.afrEnabled) "Вкл" else "Выкл"}")
                    }
                    FilterChip(
                        selected = settings.hdmiPassthroughEnabled,
                        onClick = {
                            scope.launch {
                                container.settingsRepository.updateSettings {
                                    it.copy(hdmiPassthroughEnabled = !it.hdmiPassthroughEnabled)
                                }
                            }
                        }
                    ) {
                        Text("HDMI Passthrough (AC-3/DTS): ${if (settings.hdmiPassthroughEnabled) "Вкл" else "Выкл"}")
                    }
                    FilterChip(
                        selected = settings.useExternalPlayer,
                        onClick = {
                            scope.launch {
                                container.settingsRepository.updateSettings {
                                    it.copy(useExternalPlayer = !it.useExternalPlayer)
                                }
                            }
                        }
                    ) {
                        Text("Всегда внешний плеер: ${if (settings.useExternalPlayer) "Вкл" else "Выкл"}")
                    }
                }

                Spacer(Modifier.height(4.dp))
                Text("Предпочитаемый внешний плеер", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PrismExternalPlayer.KNOWN_TV_PLAYERS.forEach { preset ->
                        FilterChip(
                            selected = settings.externalPlayerPackage == preset.packageName,
                            onClick = {
                                scope.launch {
                                    container.settingsRepository.updateSettings {
                                        it.copy(externalPlayerPackage = preset.packageName)
                                    }
                                }
                            }
                        ) {
                            Text(preset.label)
                        }
                    }
                }
            }
        }

        // TV Channels & LAN Receiver (Stage 4)
        item {
            TvSettingsSection(title = "Каналы Android TV и пульт с телефона") {
                val ipSummary = if (localIps.isEmpty()) {
                    "порт ${PrismLanServer.DEFAULT_HTTP_PORT}"
                } else {
                    localIps.joinToString(", ") { "$it:${PrismLanServer.DEFAULT_HTTP_PORT}" }
                }
                val webRemoteUrl = localIps.firstOrNull()?.let {
                    "http://$it:${PrismLanServer.DEFAULT_HTTP_PORT}"
                } ?: "http://<ip>:${PrismLanServer.DEFAULT_HTTP_PORT}"
                Text(
                    text = if (lanRunning) "LAN-приёмник активен: $ipSummary" else "LAN-приёмник остановлен",
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (lanRunning) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Веб-пульт в браузере: $webRemoteUrl",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = if (lanRunning) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = settings.tvLanReceiverEnabled,
                        onClick = {
                            scope.launch {
                                container.settingsRepository.updateSettings {
                                    it.copy(tvLanReceiverEnabled = !it.tvLanReceiverEnabled)
                                }
                            }
                        }
                    ) {
                        Text("LAN-приёмник (8195): ${if (settings.tvLanReceiverEnabled) "Вкл" else "Выкл"}")
                    }
                    FilterChip(
                        selected = settings.tvChannelSyncEnabled,
                        onClick = {
                            scope.launch {
                                container.settingsRepository.updateSettings {
                                    it.copy(tvChannelSyncEnabled = !it.tvChannelSyncEnabled)
                                }
                            }
                        }
                    ) {
                        Text("Канал «Продолжить» на ТВ: ${if (settings.tvChannelSyncEnabled) "Вкл" else "Выкл"}")
                    }
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                val ok = TvHomeChannelSync.sync(context, container)
                                channelSyncMessage = if (ok) {
                                    "Канал главного экрана Android TV обновлён"
                                } else {
                                    "Провайдер каналов Android TV не поддерживается на этом устройстве"
                                }
                            }
                        }
                    ) {
                        Icon(Icons.Rounded.Tv, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Обновить канал сейчас")
                    }
                }
                channelSyncMessage?.let { msg ->
                    Text(msg, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                }
            }
        }

        // TorrServer
        item {
            TvSettingsSection(title = "TorrServer") {
                Text(
                    text = "Текущий сервер: ${settings.activeTorrServerUrl.ifBlank { "не настроен" }}",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            torrUrlInput = settings.activeTorrServerUrl
                            showTorrUrlDialog = true
                        }
                    ) {
                        Text("Изменить URL TorrServer")
                    }
                    FilterChip(
                        selected = settings.torrserverPreload,
                        onClick = {
                            scope.launch {
                                container.settingsRepository.updateSettings {
                                    it.copy(torrserverPreload = !it.torrserverPreload)
                                }
                            }
                        }
                    ) {
                        Text("Предзагрузка буфера: ${if (settings.torrserverPreload) "Вкл" else "Выкл"}")
                    }
                }
                if (settings.torrserverProfiles.isNotEmpty()) {
                    Text("Профили TorrServer", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        settings.torrserverProfiles.forEach { profile ->
                            FilterChip(
                                selected = settings.activeTorrServerProfileId == profile.id,
                                onClick = {
                                    scope.launch {
                                        container.settingsRepository.updateSettings {
                                            it.copy(
                                                activeTorrServerProfileId = profile.id,
                                                torrserverUrl = profile.url,
                                                torrserverAuthEnabled = profile.authEnabled,
                                                torrserverLogin = profile.login,
                                                torrserverPassword = profile.password
                                            )
                                        }
                                    }
                                }
                            ) {
                                Text(profile.name)
                            }
                        }
                    }
                }
            }
        }

        // Torrent parser presets & filters
        item {
            TvSettingsSection(title = "Парсер торрентов (JacRed / Jackett)") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    TorrentParserClient.JACKETT_PRESETS.forEach { preset ->
                        val active = settings.parserType == ParserType.JACKETT &&
                            settings.jackettUrl.equals(preset.primaryUrl, ignoreCase = true)
                        FilterChip(
                            selected = active,
                            onClick = {
                                scope.launch {
                                    container.settingsRepository.updateSettings {
                                        it.copy(
                                            parserType = ParserType.JACKETT,
                                            jackettUrl = preset.primaryUrl,
                                            jackettKey = preset.primaryKey,
                                            jackettUrlTwo = preset.secondaryUrl,
                                            jackettKeyTwo = preset.secondaryKey,
                                            parserUseLink = preset.linkMode
                                        )
                                    }
                                }
                            }
                        ) {
                            Text(preset.title)
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text("Сортировка раздач по умолчанию", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    TorrentSort.entries.forEach { sort ->
                        FilterChip(
                            selected = settings.defaultTorrentSort == sort,
                            onClick = {
                                scope.launch {
                                    container.settingsRepository.updateSettings { it.copy(defaultTorrentSort = sort) }
                                }
                            }
                        ) {
                            Text(sort.label)
                        }
                    }
                    FilterChip(
                        selected = settings.hideCamRipTorrents,
                        onClick = {
                            scope.launch {
                                container.settingsRepository.updateSettings {
                                    it.copy(hideCamRipTorrents = !it.hideCamRipTorrents)
                                }
                            }
                        }
                    ) {
                        Text("Скрывать CAMRip: ${if (settings.hideCamRipTorrents) "Вкл" else "Выкл"}")
                    }
                }
            }
        }

        // Playback behavior & Subtitles
        item {
            TvSettingsSection(title = "Поведение плеера и субтитры") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = settings.nightModeAudio,
                        onClick = {
                            scope.launch {
                                container.settingsRepository.updateSettings { it.copy(nightModeAudio = !it.nightModeAudio) }
                            }
                        }
                    ) {
                        Text("Ночной звук (DRC): ${if (settings.nightModeAudio) "Вкл" else "Выкл"}")
                    }
                    FilterChip(
                        selected = settings.aniSkipEnabled,
                        onClick = {
                            scope.launch {
                                container.settingsRepository.updateSettings { it.copy(aniSkipEnabled = !it.aniSkipEnabled) }
                            }
                        }
                    ) {
                        Text("AniSkip опенинг: ${if (settings.aniSkipEnabled) "Вкл" else "Выкл"}")
                    }
                    FilterChip(
                        selected = settings.autoSkipIntro,
                        onClick = {
                            scope.launch {
                                container.settingsRepository.updateSettings { it.copy(autoSkipIntro = !it.autoSkipIntro) }
                            }
                        }
                    ) {
                        Text("Автопропуск интро: ${if (settings.autoSkipIntro) "Вкл" else "Выкл"}")
                    }
                    FilterChip(
                        selected = settings.autoPlayNextEpisode,
                        onClick = {
                            scope.launch {
                                container.settingsRepository.updateSettings { it.copy(autoPlayNextEpisode = !it.autoPlayNextEpisode) }
                            }
                        }
                    ) {
                        Text("Авто-следующая серия: ${if (settings.autoPlayNextEpisode) "Вкл" else "Выкл"}")
                    }
                    FilterChip(
                        selected = settings.subtitlesBackground,
                        onClick = {
                            scope.launch {
                                container.settingsRepository.updateSettings { it.copy(subtitlesBackground = !it.subtitlesBackground) }
                            }
                        }
                    ) {
                        Text("Подложка субтитров: ${if (settings.subtitlesBackground) "Вкл" else "Выкл"}")
                    }
                }

                Spacer(Modifier.height(6.dp))
                Text("Размер субтитров, перемотка и продолжение", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(16, 18, 22, 26).forEach { sp ->
                        FilterChip(
                            selected = settings.subtitlesSizeSp == sp,
                            onClick = {
                                scope.launch {
                                    container.settingsRepository.updateSettings { it.copy(subtitlesSizeSp = sp) }
                                }
                            }
                        ) {
                            Text("Шрифт ${sp}sp")
                        }
                    }
                    listOf(10, 15, 20, 30).forEach { sec ->
                        FilterChip(
                            selected = settings.rewindSeconds == sec,
                            onClick = {
                                scope.launch {
                                    container.settingsRepository.updateSettings { it.copy(rewindSeconds = sec) }
                                }
                            }
                        ) {
                            Text("Перемотка ${sec}с")
                        }
                    }
                    ResumeMode.entries.forEach { mode ->
                        FilterChip(
                            selected = settings.resumeMode == mode,
                            onClick = {
                                scope.launch {
                                    container.settingsRepository.updateSettings { it.copy(resumeMode = mode) }
                                }
                            }
                        ) {
                            Text(mode.label)
                        }
                    }
                }
            }
        }

        // Updates & About
        item {
            TvSettingsSection(title = "О приложении Prism TV") {
                Text(
                    text = "Версия: ${BuildConfig.VERSION_NAME}",
                    style = MaterialTheme.typography.bodyLarge
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Button(
                        onClick = {
                            if (checkingUpdate) return@Button
                            scope.launch {
                                checkingUpdate = true
                                updateMessage = null
                                val res = container.appUpdater.checkForUpdates()
                                checkingUpdate = false
                                res.onSuccess { check ->
                                    updateResult = check
                                    if (!check.isUpdateAvailable) {
                                        updateMessage = "Установлена последняя версия (${check.currentVersion})"
                                    }
                                }.onFailure { err ->
                                    updateMessage = err.localizedMessage ?: "Ошибка проверки обновлений"
                                }
                            }
                        }
                    ) {
                        Icon(Icons.Rounded.SystemUpdate, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(if (checkingUpdate) "Проверка..." else "Проверить обновления")
                    }
                    if (checkingUpdate) {
                        CircularProgressIndicator()
                    }
                }
                updateMessage?.let { msg ->
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }

    if (showTorrUrlDialog) {
        AlertDialog(
            onDismissRequest = { showTorrUrlDialog = false },
            title = { androidx.compose.material3.Text("URL TorrServer") },
            text = {
                OutlinedTextField(
                    value = torrUrlInput,
                    onValueChange = { torrUrlInput = it },
                    label = { androidx.compose.material3.Text("Например http://192.168.1.50:8090") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val cleaned = torrUrlInput.trim().trimEnd('/')
                        showTorrUrlDialog = false
                        scope.launch {
                            container.settingsRepository.updateSettings { cur ->
                                if (cur.torrserverUseLink == LinkUseMode.TWO) {
                                    cur.copy(torrserverUrlTwo = cleaned, activeTorrServerProfileId = "")
                                } else {
                                    cur.copy(torrserverUrl = cleaned, activeTorrServerProfileId = "")
                                }
                            }
                        }
                    }
                ) {
                    androidx.compose.material3.Text(strings.save)
                }
            },
            dismissButton = {
                TextButton(onClick = { showTorrUrlDialog = false }) {
                    androidx.compose.material3.Text(strings.cancel)
                }
            }
        )
    }

    updateResult?.takeIf { it.isUpdateAvailable && it.latestRelease != null }?.let { check ->
        val latest = check.latestRelease!!
        AlertDialog(
            onDismissRequest = { if (!downloadingUpdate) updateResult = null },
            title = { androidx.compose.material3.Text("Доступно обновление ${latest.tagName}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    androidx.compose.material3.Text(
                        text = latest.changelog.ifBlank { latest.title }.take(800)
                    )
                    if (downloadingUpdate) {
                        LinearProgressIndicator(
                            progress = { downloadProgress },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            },
            confirmButton = {
                val apkUrl = latest.apkDownloadUrl
                if (!apkUrl.isNullOrBlank()) {
                    TextButton(
                        enabled = !downloadingUpdate,
                        onClick = {
                            scope.launch {
                                downloadingUpdate = true
                                val name = latest.apkName ?: "prism-tv-${latest.tagName}.apk"
                                val dlRes = container.appUpdater.downloadApk(apkUrl, name) { done, total ->
                                    if (total > 0L) downloadProgress = (done.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                                }
                                downloadingUpdate = false
                                dlRes.onSuccess { file ->
                                    val launch = container.appUpdater.launchApkInstall(file)
                                    updateMessage = when (launch) {
                                        InstallLaunchResult.LaunchedInstaller -> "Установщик запущен"
                                        InstallLaunchResult.NeedsInstallPermission -> "Разрешите установку из неизвестных источников"
                                        is InstallLaunchResult.Error -> launch.message
                                    }
                                    updateResult = null
                                }.onFailure { err ->
                                    updateMessage = err.localizedMessage ?: "Ошибка загрузки APK"
                                    updateResult = null
                                }
                            }
                        }
                    ) {
                        Icon(Icons.Rounded.CloudDownload, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        androidx.compose.material3.Text(if (downloadingUpdate) "Скачивание..." else "Установить")
                    }
                } else {
                    TextButton(onClick = { updateResult = null }) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null)
                        androidx.compose.material3.Text("ОК")
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        if (!downloadingUpdate) updateResult = null
                    }
                ) {
                    androidx.compose.material3.Text(if (downloadingUpdate) "Фоново" else "Позже")
                }
            }
        )
    }
}

@Composable
private fun TvSettingsSection(
    title: String,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        colors = SurfaceDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold
            )
            content()
        }
    }
}
