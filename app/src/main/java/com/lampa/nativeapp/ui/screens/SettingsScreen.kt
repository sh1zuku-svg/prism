package com.lampa.nativeapp.ui.screens

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.lampa.nativeapp.AppContainer
import com.lampa.nativeapp.BuildConfig
import com.lampa.nativeapp.data.model.AccentPalette
import com.lampa.nativeapp.data.model.AppSettings
import com.lampa.nativeapp.data.model.LinkUseMode
import com.lampa.nativeapp.data.model.MirrorStatus
import com.lampa.nativeapp.data.model.ParserType
import com.lampa.nativeapp.data.model.ResumeMode
import com.lampa.nativeapp.data.model.StartPage
import com.lampa.nativeapp.data.model.ThemeMode
import com.lampa.nativeapp.data.remote.TorrentTitleParser
import com.lampa.nativeapp.data.remote.UpdateCheckResult
import com.lampa.nativeapp.ui.components.AppUpdateDialog
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    container: AppContainer,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val settings by container.settingsRepository.settingsFlow.collectAsState(initial = AppSettings())
    val scope = rememberCoroutineScope()

    var mirrorStatuses by remember { mutableStateOf<List<MirrorStatus>>(emptyList()) }
    var checkingMirrors by remember { mutableStateOf(false) }
    var checkingTorrServer by remember { mutableStateOf(false) }
    var torrStatusText by remember { mutableStateOf<String?>(null) }

    var backupJsonDialog by remember { mutableStateOf<String?>(null) }
    var importJsonDialog by remember { mutableStateOf(false) }
    var importDraft by remember { mutableStateOf("") }
    var importStatus by remember { mutableStateOf<String?>(null) }
    var checkingUpdates by remember { mutableStateOf(false) }
    var updateStatusText by remember { mutableStateOf<String?>(null) }
    var updateDialogResult by remember { mutableStateOf<UpdateCheckResult?>(null) }

    fun update(block: (AppSettings) -> AppSettings) {
        scope.launch { container.settingsRepository.updateSettings(block) }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Настройки") },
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
            // 1. Material You & Theme
            item {
                SettingsSection("Оформление и Material You") {
                    Text("Режим темы", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        ThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = settings.themeMode == mode,
                                onClick = { update { it.copy(themeMode = mode) } },
                                label = { Text(mode.label) }
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Material You (цвета обоев)", style = MaterialTheme.typography.bodyLarge)
                            Text("Динамическая палитра Android 12+", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = settings.useDynamicColor,
                            onCheckedChange = { checked ->
                                update {
                                    it.copy(
                                        useDynamicColor = checked,
                                        accentPalette = if (checked) AccentPalette.DYNAMIC else AccentPalette.LAMPA_AMBER
                                    )
                                }
                            }
                        )
                    }

                    Text("Палитра акцентов", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        AccentPalette.entries.forEach { pal ->
                            FilterChip(
                                selected = settings.accentPalette == pal,
                                onClick = {
                                    update {
                                        it.copy(
                                            accentPalette = pal,
                                            useDynamicColor = pal == AccentPalette.DYNAMIC
                                        )
                                    }
                                },
                                leadingIcon = {
                                    Box(
                                        modifier = Modifier
                                            .size(12.dp)
                                            .clip(CircleShape)
                                            .background(Color(pal.seedColorHex))
                                    )
                                },
                                label = { Text(pal.label) }
                            )
                        }
                    }
                }
            }

            // 2. Interface & Content Filters
            item {
                SettingsSection("Интерфейс и каталог") {
                    Text("Стартовый экран", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        StartPage.entries.forEach { sp ->
                            FilterChip(
                                selected = settings.startPage == sp,
                                onClick = { update { it.copy(startPage = sp) } },
                                label = { Text(sp.label) }
                            )
                        }
                    }

                    Text("Основной источник", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("tmdb" to "TMDB", "cub" to "CUB").forEach { (key, label) ->
                            FilterChip(
                                selected = settings.catalogSource == key,
                                onClick = { update { it.copy(catalogSource = key) } },
                                label = { Text(label) }
                            )
                        }
                    }

                    Text("Язык TMDB", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("ru" to "Русский", "uk" to "Українська", "en" to "English").forEach { (code, label) ->
                            FilterChip(
                                selected = settings.tmdbLanguage == code,
                                onClick = { update { it.copy(tmdbLanguage = code) } },
                                label = { Text(label) }
                            )
                        }
                    }

                    Text("Качество постеров", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("w200" to "Низкое", "w300" to "Среднее", "w500" to "Высокое").forEach { (sz, label) ->
                            FilterChip(
                                selected = settings.posterSize == sz,
                                onClick = { update { it.copy(posterSize = sz) } },
                                label = { Text(label) }
                            )
                        }
                    }

                    SettingsSwitch("Показывать только релизы", "Скрывать фильмы до выхода в цифре", settings.onlyReleased) { v ->
                        update { it.copy(onlyReleased = v) }
                    }
                    SettingsSwitch("Реакции на карточках", "Показывать реакции CUB", settings.showCardReactions) { v ->
                        update { it.copy(showCardReactions = v) }
                    }
                    SettingsSwitch("Значки качества на постерах", "Показывать 4K/FHD на релизах", settings.showCardQuality) { v ->
                        update { it.copy(showCardQuality = v) }
                    }
                    SettingsSwitch("Контент 18+", "Показывать материалы для взрослых без скрытия", settings.showAdultContent) { v ->
                        update { it.copy(showAdultContent = v) }
                    }
                }
            }

            // 3. CUB Mirrors & TMDB Proxy
            item {
                SettingsSection("Зеркала CUB и TMDB Прокси") {
                    Text("Текущее зеркало: ${settings.cubDomain}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                    OutlinedButton(
                        enabled = !checkingMirrors,
                        onClick = {
                            scope.launch {
                                checkingMirrors = true
                                try {
                                    mirrorStatuses = runCatching { container.mirrors.checkAllMirrors() }.getOrDefault(emptyList())
                                } finally {
                                    checkingMirrors = false
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(if (checkingMirrors) "Проверяем зеркала..." else "Проверить доступность зеркал CUB")
                    }
                    mirrorStatuses.forEach { m ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { update { it.copy(cubDomain = m.domain) } }
                                .padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("${m.domain} (оценка ${m.score}/4)")
                            Icon(
                                if (m.isAlive) Icons.Rounded.CheckCircle else Icons.Rounded.Error,
                                contentDescription = null,
                                tint = if (m.isAlive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                            )
                        }
                    }

                    SettingsSwitch("Проксировать TMDB", "Использовать кастомный прокси для API и картинок", settings.useTmdbProxy) { v ->
                        update { it.copy(useTmdbProxy = v) }
                    }
                    if (settings.useTmdbProxy) {
                        SettingsTextField(
                            label = "TMDB API Proxy URL",
                            value = settings.tmdbProxyApi,
                            keyboardType = KeyboardType.Uri
                        ) { v -> update { it.copy(tmdbProxyApi = v.trim()) } }
                        SettingsTextField(
                            label = "TMDB Image Proxy URL",
                            value = settings.tmdbProxyImage,
                            keyboardType = KeyboardType.Uri
                        ) { v -> update { it.copy(tmdbProxyImage = v.trim()) } }
                    }
                }
            }

            // 4. Player
            item {
                SettingsSection("Плеер") {
                    SettingsSwitch("Внешний плеер (Intent)", "Открывать потоки в VLC / MX / Nova", settings.useExternalPlayer) { v ->
                        update { it.copy(useExternalPlayer = v) }
                    }
                    if (settings.useExternalPlayer) {
                        SettingsTextField(
                            label = "Пакет плеера (опционально)",
                            value = settings.externalPlayerPackage
                        ) { v -> update { it.copy(externalPlayerPackage = v.trim()) } }
                    }
                    Text("Продолжение с таймкода", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ResumeMode.entries.forEach { m ->
                            FilterChip(
                                selected = settings.resumeMode == m,
                                onClick = { update { it.copy(resumeMode = m) } },
                                label = { Text(m.label) }
                            )
                        }
                    }
                    Text("Шаг перемотки (сек)", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(5, 10, 15, 20, 30, 60).forEach { sec ->
                            FilterChip(
                                selected = settings.rewindSeconds == sec,
                                onClick = { update { it.copy(rewindSeconds = sec) } },
                                label = { Text("${sec}с") }
                            )
                        }
                    }
                    SettingsSwitch("Авто-переход на следующую серию", "", settings.autoPlayNextEpisode) { v ->
                        update { it.copy(autoPlayNextEpisode = v) }
                    }
                }
            }

            // 5. Parser (Jackett / Prowlarr / TorrServer)
            item {
                SettingsSection("Парсер торрентов") {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ParserType.entries.forEach { pt ->
                            FilterChip(
                                selected = settings.parserType == pt,
                                onClick = { update { it.copy(parserType = pt) } },
                                label = { Text(pt.label) }
                            )
                        }
                    }
                    SettingsSwitch("Искать торренты в глобальном поиске", "", settings.parseInGlobalSearch) { v ->
                        update { it.copy(parseInGlobalSearch = v) }
                    }
                    if (settings.parserType == ParserType.JACKETT) {
                        SettingsTextField(
                            label = "Jackett URL (основная)",
                            value = settings.jackettUrl,
                            keyboardType = KeyboardType.Uri
                        ) { v -> update { it.copy(jackettUrl = v.trim()) } }
                        SettingsTextField(
                            label = "Jackett API Key",
                            value = settings.jackettKey
                        ) { v -> update { it.copy(jackettKey = v.trim()) } }
                        SettingsTextField(
                            label = "Jackett URL (резервная)",
                            value = settings.jackettUrlTwo,
                            keyboardType = KeyboardType.Uri
                        ) { v -> update { it.copy(jackettUrlTwo = v.trim()) } }
                        SettingsTextField(
                            label = "Jackett API Key 2",
                            value = settings.jackettKeyTwo
                        ) { v -> update { it.copy(jackettKeyTwo = v.trim()) } }
                    } else if (settings.parserType == ParserType.PROWLARR) {
                        SettingsTextField(
                            label = "Prowlarr URL (основная)",
                            value = settings.prowlarrUrl,
                            keyboardType = KeyboardType.Uri
                        ) { v -> update { it.copy(prowlarrUrl = v.trim()) } }
                        SettingsTextField(
                            label = "Prowlarr API Key",
                            value = settings.prowlarrKey
                        ) { v -> update { it.copy(prowlarrKey = v.trim()) } }
                        SettingsTextField(
                            label = "Prowlarr URL (резервная)",
                            value = settings.prowlarrUrlTwo,
                            keyboardType = KeyboardType.Uri
                        ) { v -> update { it.copy(prowlarrUrlTwo = v.trim()) } }
                        SettingsTextField(
                            label = "Prowlarr API Key 2",
                            value = settings.prowlarrKeyTwo
                        ) { v -> update { it.copy(prowlarrKeyTwo = v.trim()) } }
                    }
                    Text("Режим ссылок парсера", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        LinkUseMode.entries.forEach { lm ->
                            FilterChip(
                                selected = settings.parserUseLink == lm,
                                onClick = { update { it.copy(parserUseLink = lm) } },
                                label = { Text(lm.label) }
                            )
                        }
                    }
                }
            }

            // 6. TorrServer
            item {
                SettingsSection("TorrServer") {
                    SettingsSwitch("Внешнее приложение TorrServe", "Передавать magnet напрямую в приложение", settings.useExternalTorrServeApp) { v ->
                        update { it.copy(useExternalTorrServeApp = v) }
                    }
                    SettingsTextField(
                        label = "TorrServer URL (основной, например http://192.168.1.10:8090)",
                        value = settings.torrserverUrl,
                        keyboardType = KeyboardType.Uri
                    ) { v -> update { it.copy(torrserverUrl = v.trim()) } }
                    SettingsTextField(
                        label = "TorrServer URL 2",
                        value = settings.torrserverUrlTwo,
                        keyboardType = KeyboardType.Uri
                    ) { v -> update { it.copy(torrserverUrlTwo = v.trim()) } }

                    Text("Активная ссылка TorrServer", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(LinkUseMode.ONE, LinkUseMode.TWO).forEach { lm ->
                            FilterChip(
                                selected = settings.torrserverUseLink == lm,
                                onClick = { update { it.copy(torrserverUseLink = lm) } },
                                label = { Text(lm.label) }
                            )
                        }
                    }

                    SettingsSwitch("Авторизация Basic Auth", "", settings.torrserverAuthEnabled) { v ->
                        update { it.copy(torrserverAuthEnabled = v) }
                    }
                    if (settings.torrserverAuthEnabled) {
                        SettingsTextField(
                            label = "Логин",
                            value = settings.torrserverLogin
                        ) { v -> update { it.copy(torrserverLogin = v) } }
                        SettingsTextField(
                            label = "Пароль",
                            value = settings.torrserverPassword,
                            isPassword = true
                        ) { v -> update { it.copy(torrserverPassword = v) } }
                    }
                    SettingsSwitch("Предзагрузка буфера", "", settings.torrserverPreload) { v ->
                        update { it.copy(torrserverPreload = v) }
                    }
                    SettingsSwitch("Сохранять торренты в БД", "", settings.torrserverSaveToDb) { v ->
                        update { it.copy(torrserverSaveToDb = v) }
                    }
                    SettingsSwitch("Отслеживать таймкоды TorrServer", "", settings.torrserverTrackTimecode) { v ->
                        update { it.copy(torrserverTrackTimecode = v) }
                    }
                    OutlinedButton(
                        enabled = !checkingTorrServer,
                        onClick = {
                            scope.launch {
                                checkingTorrServer = true
                                try {
                                    val st = runCatching { container.torrServer.checkStatus() }
                                        .getOrElse {
                                            com.lampa.nativeapp.data.model.TorrServerStatus(
                                                connected = false,
                                                errorMessage = it.localizedMessage ?: "Ошибка подключения"
                                            )
                                        }
                                    torrStatusText = if (st.connected) {
                                        "Подключено! Кэш: ${TorrentTitleParser.formatBytes(st.cacheSizeBytes)} • GStreamer: ${if (st.gstreamerAvailable) "Да" else "Нет"}"
                                    } else {
                                        st.errorMessage
                                    }
                                } finally {
                                    checkingTorrServer = false
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(if (checkingTorrServer) "Проверяем подключение..." else "Проверить TorrServer")
                    }
                    torrStatusText?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }

            // 7. Backup & Parental Control
            item {
                SettingsSection("Резервное копирование") {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = {
                                scope.launch {
                                    backupJsonDialog = container.repository.exportBackupJson()
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Экспорт JSON")
                        }
                        OutlinedButton(
                            onClick = { importJsonDialog = true },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Импорт JSON")
                        }
                    }
                    importStatus?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }

            // 8. Updates & Changelog
            item {
                SettingsSection("Обновления (GitHub)") {
                    Text(
                        text = "Текущая версия: v${BuildConfig.VERSION_NAME} (сборка ${BuildConfig.VERSION_CODE})",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                    SettingsSwitch(
                        title = "Автопроверка обновлений",
                        subtitle = "Проверять новые релизы на GitHub при запуске",
                        checked = settings.autoCheckUpdates
                    ) { v ->
                        update { it.copy(autoCheckUpdates = v) }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            enabled = !checkingUpdates,
                            onClick = {
                                scope.launch {
                                    checkingUpdates = true
                                    updateStatusText = null
                                    container.appUpdater.checkForUpdates().onSuccess { res ->
                                        if (res.isUpdateAvailable && res.latestRelease != null) {
                                            updateStatusText = "Найдено обновление ${res.latestRelease.tagName}"
                                            updateDialogResult = res
                                        } else {
                                            updateStatusText = "Установлена актуальная версия v${res.currentVersion}"
                                        }
                                    }.onFailure { err ->
                                        updateStatusText = err.localizedMessage ?: "Не удалось проверить обновления"
                                    }
                                    checkingUpdates = false
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(if (checkingUpdates) "Проверка..." else "Проверить")
                        }
                        OutlinedButton(
                            enabled = !checkingUpdates,
                            onClick = {
                                scope.launch {
                                    checkingUpdates = true
                                    updateStatusText = null
                                    container.appUpdater.checkForUpdates().onSuccess { res ->
                                        if (res.combinedChangelog.isNotBlank()) {
                                            updateDialogResult = res
                                        } else {
                                            updateStatusText = "Список изменений пока пуст"
                                        }
                                    }.onFailure { err ->
                                        updateStatusText = err.localizedMessage ?: "Не удалось загрузить ченджлог"
                                    }
                                    checkingUpdates = false
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Ченджлог")
                        }
                    }
                    updateStatusText?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
    }

    backupJsonDialog?.let { jsonText ->
        AlertDialog(
            onDismissRequest = { backupJsonDialog = null },
            title = { Text("Резервная копия JSON") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = jsonText,
                        onValueChange = {},
                        readOnly = true,
                        maxLines = 8,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                clipboard.setText(AnnotatedString(jsonText))
                                importStatus = "JSON скопирован в буфер обмена"
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Text(" Копировать")
                        }
                        OutlinedButton(
                            onClick = {
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, jsonText)
                                }
                                runCatching { context.startActivity(Intent.createChooser(sendIntent, "Экспорт Lampa")) }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Text(" Поделиться")
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { backupJsonDialog = null }) { Text("Закрыть") }
            }
        )
    }

    if (importJsonDialog) {
        AlertDialog(
            onDismissRequest = {
                importJsonDialog = false
                importDraft = ""
            },
            title = { Text("Импорт резервной копии") },
            text = {
                OutlinedTextField(
                    value = importDraft,
                    onValueChange = { importDraft = it },
                    label = { Text("Вставьте JSON") },
                    maxLines = 8,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    val draft = importDraft
                    importJsonDialog = false
                    importDraft = ""
                    scope.launch {
                        val res = container.repository.importBackupJson(draft)
                        importStatus = if (res.isSuccess) "Данные импортированы" else "Ошибка формата JSON"
                    }
                }) { Text("Импортировать") }
            },
            dismissButton = {
                TextButton(onClick = {
                    importJsonDialog = false
                    importDraft = ""
                }) { Text("Отмена") }
            }
        )
    }

    updateDialogResult?.let { res ->
        AppUpdateDialog(
            result = res,
            updater = container.appUpdater,
            allowSkipVersion = false,
            onSkipVersion = { tag ->
                updateDialogResult = null
                update { it.copy(skippedUpdateTag = tag) }
            },
            onDismiss = { updateDialogResult = null }
        )
    }
}

@Composable
private fun SettingsSection(
    title: String,
    content: @Composable () -> Unit
) {
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            content()
        }
    }
}

@Composable
private fun SettingsSwitch(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle.isNotBlank()) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

/**
 * Keeps synchronous local state for Compose IME composition so fast typing or
 * predictive keyboards never lose/scramble characters while DataStore saves asynchronously.
 */
@Composable
private fun SettingsTextField(
    label: String,
    value: String,
    keyboardType: KeyboardType = KeyboardType.Text,
    isPassword: Boolean = false,
    onValueChange: (String) -> Unit
) {
    val focusManager = LocalFocusManager.current
    var text by rememberSaveable { mutableStateOf(value) }
    var isFocused by remember { mutableStateOf(false) }

    LaunchedEffect(value) {
        if (!isFocused && value != text) {
            text = value
        }
    }

    LaunchedEffect(text) {
        if (text != value) {
            delay(350L)
            onValueChange(text)
        }
    }

    OutlinedTextField(
        value = text,
        onValueChange = { text = it },
        label = { Text(label) },
        singleLine = true,
        visualTransformation = if (isPassword) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
        keyboardOptions = KeyboardOptions(
            keyboardType = if (isPassword) KeyboardType.Password else keyboardType,
            autoCorrectEnabled = false,
            imeAction = ImeAction.Done
        ),
        keyboardActions = KeyboardActions(
            onDone = {
                onValueChange(text)
                focusManager.clearFocus()
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .onFocusChanged { state ->
                val wasFocused = isFocused
                isFocused = state.isFocused
                if (wasFocused && !state.isFocused && text != value) {
                    onValueChange(text)
                }
            }
    )
}
