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
import androidx.compose.foundation.layout.heightIn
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
import com.lampa.nativeapp.data.model.TorrServerProfile
import com.lampa.nativeapp.data.model.TorrentSort
import com.lampa.nativeapp.data.remote.TorrentTitleParser
import com.lampa.nativeapp.data.remote.UpdateCheckResult
import com.lampa.nativeapp.ui.components.AppUpdateDialog
import com.lampa.nativeapp.ui.components.PcRemoteControlDialog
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
    val strings = com.lampa.nativeapp.ui.i18n.LocalStrings.current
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
    var checkingParser by remember { mutableStateOf(false) }
    var parserStatusText by remember { mutableStateOf<String?>(null) }
    var showHomeOrderDialog by remember { mutableStateOf(false) }
    var showMenuOrderDialog by remember { mutableStateOf(false) }
    var showAddTorrProfileDialog by remember { mutableStateOf(false) }
    var showPcSyncDialog by remember { mutableStateOf(false) }

    val exportFileLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    val jsonText = container.repository.exportBackupJson()
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(jsonText.toByteArray(Charsets.UTF_8))
                    }
                }.onSuccess {
                    importStatus = "Бэкап сохранён в файл"
                }.onFailure {
                    importStatus = "Ошибка сохранения файла"
                }
            }
        }
    }

    val importFileLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val raw = runCatching {
                    context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                }.getOrNull()
                if (raw.isNullOrBlank()) {
                    importStatus = "Не удалось прочитать файл"
                } else {
                    val res = container.repository.importBackupJson(raw)
                    importStatus = res.fold(
                        onSuccess = { (b, t, p) -> "Восстановлено: закладок $b, таймкодов $t, плагинов $p" },
                        onFailure = { "Неверный формат JSON" }
                    )
                }
            }
        }
    }

    val notifPermissionLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
    ) { }

    fun update(block: (AppSettings) -> AppSettings) {
        scope.launch { container.settingsRepository.updateSettings(block) }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(strings.settingsTitle) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = strings.back)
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
                    Text(strings.appLanguageLabel, style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("ru" to "Русский", "uk" to "Українська", "en" to "English").forEach { (code, label) ->
                            FilterChip(
                                selected = settings.appLanguage == code,
                                onClick = { update { it.copy(appLanguage = code) } },
                                label = { Text(label) }
                            )
                        }
                    }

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

                    Text(strings.tmdbLanguageLabel, style = MaterialTheme.typography.labelLarge)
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
                    SettingsSwitch("Жесты в плеере", "Яркость слева, громкость справа, двойной тап", settings.playerGesturesEnabled) { v ->
                        update { it.copy(playerGesturesEnabled = v) }
                    }
                    SettingsSwitch("Авто-альбомный режим", "Поворачивать экран горизонтально в плеере", settings.playerAutoLandscape) { v ->
                        update { it.copy(playerAutoLandscape = v) }
                    }
                    SettingsSwitch("Картинка в картинке (PiP)", "Автоматически сворачивать видео в окно", settings.playerAutoPip) { v ->
                        update { it.copy(playerAutoPip = v) }
                    }
                    SettingsSwitch(strings.nightModeDrc, "Выравнивание тихой речи и громких взрывов", settings.nightModeAudio) { v ->
                        update { it.copy(nightModeAudio = v) }
                    }
                    Text("Пропуск заставки (сек)", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(60, 85, 90, 120).forEach { sec ->
                            FilterChip(
                                selected = settings.introSkipSeconds == sec,
                                onClick = { update { it.copy(introSkipSeconds = sec) } },
                                label = { Text("${sec}с") }
                            )
                        }
                    }
                    SettingsSwitch("AniSkip (Опенинги и эндинги)", "Определять тайминги OP/ED через AniSkip + Shikimori", settings.aniSkipEnabled) { v ->
                        update { it.copy(aniSkipEnabled = v) }
                    }
                    SettingsSwitch("Автопропуск OP/ED", "Перематывать опенинг/эндинг автоматически", settings.autoSkipIntro) { v ->
                        update { it.copy(autoSkipIntro = v) }
                    }
                    Text("Цвет субтитров", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            0xFFFFFFFFL to "Белый",
                            0xFFFFEB3BL to "Жёлтый",
                            0xFF80DEEAL to "Голубой"
                        ).forEach { (hex, label) ->
                            FilterChip(
                                selected = settings.subtitlesColorHex == hex,
                                onClick = { update { it.copy(subtitlesColorHex = hex) } },
                                label = { Text(label) }
                            )
                        }
                    }
                    Text("Отступ субтитров снизу", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(16, 24, 40, 64).forEach { dpVal ->
                            FilterChip(
                                selected = settings.subtitlesBottomPaddingDp == dpVal,
                                onClick = { update { it.copy(subtitlesBottomPaddingDp = dpVal) } },
                                label = { Text("${dpVal}dp") }
                            )
                        }
                    }
                    SettingsSwitch("Smart Downloads", "Автоскачивание следующей серии по Wi-Fi во время просмотра", settings.smartDownloadsEnabled) { v ->
                        update { it.copy(smartDownloadsEnabled = v) }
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
                    SettingsSwitch("Скрывать CAMRip / TS по умолчанию", "Исключать экранки в списке торрентов", settings.hideCamRipTorrents) { v ->
                        update { it.copy(hideCamRipTorrents = v) }
                    }
                    Text("Сортировка торрентов по умолчанию", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(TorrentSort.POPULAR, TorrentSort.SEEDERS, TorrentSort.SIZE, TorrentSort.DATE).forEach { ts ->
                            FilterChip(
                                selected = settings.defaultTorrentSort == ts,
                                onClick = { update { it.copy(defaultTorrentSort = ts) } },
                                label = { Text(ts.label) }
                            )
                        }
                    }
                    SettingsTextField(
                        label = "Любимые озвучки через запятую (например Дубляж, HDRezka, AniLibria)",
                        value = settings.preferredTorrentVoices.joinToString(", ")
                    ) { raw ->
                        val voices = raw.split(",").map { it.trim() }.filter { it.isNotBlank() }
                        update { it.copy(preferredTorrentVoices = voices) }
                    }
                    if (settings.parserType == ParserType.JACKETT) {
                        val settingsFocusManager = LocalFocusManager.current
                        Text("Готовые заготовки Jackett (1 нажатие)", style = MaterialTheme.typography.labelLarge)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            com.lampa.nativeapp.data.remote.TorrentParserClient.JACKETT_PRESETS.forEach { preset ->
                                val selected = settings.jackettUrl.equals(preset.primaryUrl, ignoreCase = true) &&
                                    settings.jackettUrlTwo.equals(preset.secondaryUrl, ignoreCase = true) &&
                                    settings.parserUseLink == preset.linkMode
                                FilterChip(
                                    selected = selected,
                                    onClick = {
                                        settingsFocusManager.clearFocus()
                                        parserStatusText = "Выбрано: ${preset.title}"
                                        update {
                                            it.copy(
                                                parserType = ParserType.JACKETT,
                                                jackettUrl = preset.primaryUrl,
                                                jackettKey = preset.primaryKey,
                                                jackettUrlTwo = preset.secondaryUrl,
                                                jackettKeyTwo = preset.secondaryKey,
                                                parserUseLink = preset.linkMode
                                            )
                                        }
                                    },
                                    label = { Text(preset.title) }
                                )
                            }
                        }
                        SettingsTextField(
                            label = "Jackett URL (основная, например https://jac-red.ru)",
                            value = settings.jackettUrl,
                            keyboardType = KeyboardType.Uri
                        ) { v -> update { it.copy(jackettUrl = v.trim()) } }
                        SettingsTextField(
                            label = "Jackett API Key (оставьте пустым для jac.red / jac-red.ru)",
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
                        SettingsSwitch(
                            "Только рабочие индексаторы",
                            "Использовать status:healthy вместо all (авто-откат если пусто)",
                            settings.jackettHealthyOnly
                        ) { v ->
                            update { it.copy(jackettHealthyOnly = v) }
                        }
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
                    OutlinedButton(
                        enabled = !checkingParser,
                        onClick = {
                            scope.launch {
                                checkingParser = true
                                parserStatusText = null
                                when (val res = container.torrentParser.search("Матрица")) {
                                    is com.lampa.nativeapp.data.remote.TorrentParserClient.SearchOutcome.Success -> {
                                        parserStatusText = "Работает! Найдено раздач: ${res.results.size}"
                                    }
                                    is com.lampa.nativeapp.data.remote.TorrentParserClient.SearchOutcome.Error -> {
                                        parserStatusText = res.message
                                    }
                                }
                                checkingParser = false
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(if (checkingParser) "Проверяем парсер..." else "Проверить парсер")
                    }
                    parserStatusText?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }

            // 6. TorrServer
            item {
                SettingsSection("TorrServer") {
                    Text("Профили TorrServer (Дом / VPS)", style = MaterialTheme.typography.labelLarge)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = settings.activeTorrServerProfileId.isBlank(),
                            onClick = { update { it.copy(activeTorrServerProfileId = "") } },
                            label = { Text("Основной") }
                        )
                        settings.torrserverProfiles.forEach { prof ->
                            FilterChip(
                                selected = settings.activeTorrServerProfileId == prof.id,
                                onClick = { update { it.copy(activeTorrServerProfileId = prof.id) } },
                                label = { Text(prof.name) }
                            )
                        }
                        FilterChip(
                            selected = false,
                            onClick = { showAddTorrProfileDialog = true },
                            label = { Text("+ Профиль") }
                        )
                    }
                    settings.activeTorrServerProfile?.let { activeProf ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "${activeProf.name}: ${activeProf.url}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                onClick = {
                                    update {
                                        it.copy(
                                            torrserverProfiles = it.torrserverProfiles.filterNot { p -> p.id == activeProf.id },
                                            activeTorrServerProfileId = ""
                                        )
                                    }
                                }
                            ) { Text("Удалить") }
                        }
                    }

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

            // 7. Backup & Wi-Fi Sync
            item {
                SettingsSection("Резервное копирование и Wi-Fi Sync") {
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
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(
                            onClick = { exportFileLauncher.launch("prism-backup.json") },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(strings.exportFile)
                        }
                        OutlinedButton(
                            onClick = { importFileLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(strings.importFile)
                        }
                    }
                    OutlinedButton(
                        onClick = { showPcSyncDialog = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(strings.wifiSyncTitle)
                    }
                    importStatus?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }

            // 8. Updates, Episode Alerts & Changelog
            item {
                SettingsSection("Обновления и уведомления") {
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
                    SettingsSwitch(
                        title = strings.episodeNotifyToggle,
                        subtitle = strings.episodeNotifySubtitle,
                        checked = settings.episodeNotificationsEnabled
                    ) { v ->
                        if (v && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                            notifPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                        }
                        update { it.copy(episodeNotificationsEnabled = v) }
                        com.lampa.nativeapp.worker.EpisodeCheckWorker.schedule(context, v)
                    }
                    OutlinedButton(
                        onClick = {
                            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                                notifPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                            }
                            com.lampa.nativeapp.worker.EpisodeCheckWorker.runOnceNow(context)
                            updateStatusText = "Проверка новых серий запущена в фоне"
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(strings.episodeNotifyCheckNow)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            enabled = !checkingUpdates,
                            onClick = {
                                scope.launch {
                                    checkingUpdates = true
                                    updateStatusText = null
                                    container.appUpdater.checkForUpdates().onSuccess { res ->
                                        val latestRel = res.latestRelease
                                        if (res.isUpdateAvailable && latestRel != null) {
                                            updateStatusText = "Найдено обновление ${latestRel.tagName}"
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

            // 9. Security & Personalization
            item {
                SettingsSection("Безопасность и персонализация") {
                    SettingsTextField(
                        label = "Родительский PIN-код (4 цифры, пусто — выкл.)",
                        value = settings.parentalPin,
                        keyboardType = KeyboardType.NumberPassword,
                        isPassword = true
                    ) { v ->
                        val digits = v.filter { it.isDigit() }.take(6)
                        update {
                            it.copy(
                                parentalPin = digits,
                                lockSettingsWithPin = if (digits.isBlank()) false else it.lockSettingsWithPin,
                                lockExtensionsWithPin = if (digits.isBlank()) false else it.lockExtensionsWithPin
                            )
                        }
                    }
                    if (settings.parentalPin.isNotBlank()) {
                        SettingsSwitch(
                            title = "Блокировать «Настройки» PIN-кодом",
                            subtitle = "Запрашивать PIN при входе в настройки",
                            checked = settings.lockSettingsWithPin
                        ) { v ->
                            update { it.copy(lockSettingsWithPin = v) }
                        }
                        SettingsSwitch(
                            title = "Блокировать «Расширения» PIN-кодом",
                            subtitle = "Запрашивать PIN при входе в плагины",
                            checked = settings.lockExtensionsWithPin
                        ) { v ->
                            update { it.copy(lockExtensionsWithPin = v) }
                        }
                    }
                    OutlinedButton(
                        onClick = { showHomeOrderDialog = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Порядок лент на главной")
                    }
                    OutlinedButton(
                        onClick = { showMenuOrderDialog = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Порядок и скрытие разделов меню (Ещё)")
                    }
                }
            }

            // 10. About Prism
            item {
                SettingsSection("О проекте Prism") {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        androidx.compose.foundation.Image(
                            painter = androidx.compose.ui.res.painterResource(com.lampa.nativeapp.R.drawable.ic_prism_logo),
                            contentDescription = "Prism",
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(12.dp))
                        )
                        Column {
                            Text(
                                "Prism • v${BuildConfig.VERSION_NAME}",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "Material You Android Client",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    Text(
                        "Prism — современное нативное Android-переосмысление платформы Lampa для смартфонов. Вместо веб-оболочки используется чистый стек Kotlin, Jetpack Compose, Material 3 (Material You) и Media3 ExoPlayer с FFmpeg-декодером, сохраняя совместимость с TMDB, CUB, TorrServer, Jackett/Prowlarr и JS-плагинами Lampa.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedButton(
                        onClick = {
                            val intent = Intent(
                                Intent.ACTION_VIEW,
                                android.net.Uri.parse("https://github.com/sh1zuku-svg/prism")
                            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            runCatching { context.startActivity(intent) }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Исходный код на GitHub (sh1zuku-svg/prism)")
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
                                runCatching { context.startActivity(Intent.createChooser(sendIntent, "Экспорт Prism")) }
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
                        importStatus = res.fold(
                            onSuccess = { (b, t, p) -> "Восстановлено: закладок $b, таймкодов $t, плагинов $p" },
                            onFailure = { "Ошибка формата JSON" }
                        )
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

    if (showAddTorrProfileDialog) {
        var profName by remember { mutableStateOf("") }
        var profUrl by remember { mutableStateOf("http://") }
        var profAuth by remember { mutableStateOf(false) }
        var profLogin by remember { mutableStateOf("") }
        var profPass by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddTorrProfileDialog = false },
            title = { Text("Новый профиль TorrServer") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = profName,
                        onValueChange = { profName = it },
                        label = { Text("Название (например Дом или VPS)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = profUrl,
                        onValueChange = { profUrl = it },
                        label = { Text("URL сервера") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    SettingsSwitch("Basic Auth", "", profAuth) { profAuth = it }
                    if (profAuth) {
                        OutlinedTextField(
                            value = profLogin,
                            onValueChange = { profLogin = it },
                            label = { Text("Логин") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = profPass,
                            onValueChange = { profPass = it },
                            label = { Text("Пароль") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = profName.isNotBlank() && profUrl.trim().startsWith("http"),
                    onClick = {
                        val id = "prof_${System.currentTimeMillis()}"
                        val profile = TorrServerProfile(
                            id = id,
                            name = profName.trim(),
                            url = profUrl.trim().trimEnd('/'),
                            authEnabled = profAuth,
                            login = profLogin.trim(),
                            password = profPass
                        )
                        update {
                            it.copy(
                                torrserverProfiles = it.torrserverProfiles + profile,
                                activeTorrServerProfileId = id
                            )
                        }
                        showAddTorrProfileDialog = false
                    }
                ) { Text(strings.save) }
            },
            dismissButton = {
                TextButton(onClick = { showAddTorrProfileDialog = false }) { Text(strings.cancel) }
            }
        )
    }

    if (showPcSyncDialog) {
        PcRemoteControlDialog(
            container = container,
            onDismiss = { showPcSyncDialog = false }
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

    if (showHomeOrderDialog) {
        val defaultRows = remember {
            listOf(
                "tmdb_trend_day" to "В тренде за день",
                "tmdb_trend_week" to "В тренде за неделю",
                "tmdb_upcoming" to "Скоро в кино",
                "tmdb_popular_movie" to "Популярные фильмы",
                "tmdb_popular_tv" to "Популярные сериалы",
                "tmdb_top_movie" to "Топ фильмов",
                "tmdb_top_tv" to "Топ сериалов",
                "tmdb_genre_28" to "Боевики",
                "tmdb_genre_35" to "Комедии",
                "tmdb_genre_878" to "Фантастика",
                "tmdb_kw_9882" to "Космос"
            )
        }
        val labelMap = remember(defaultRows) { defaultRows.toMap() }
        val orderedIds = remember(settings.homeRowOrder) {
            val base = defaultRows.map { it.first }
            val current = settings.homeRowOrder.filter { it in labelMap }
            val merged = (current + base.filter { it !in current }).toMutableList()
            merged
        }
        var draftOrder by remember(showHomeOrderDialog, orderedIds) { mutableStateOf(orderedIds) }

        AlertDialog(
            onDismissRequest = { showHomeOrderDialog = false },
            title = { Text("Порядок лент на главной") },
            text = {
                LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp)) {
                    items(draftOrder.size, key = { idx -> draftOrder[idx] }) { idx ->
                        val id = draftOrder[idx]
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                labelMap[id] ?: id,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f)
                            )
                            Row {
                                TextButton(
                                    enabled = idx > 0,
                                    onClick = {
                                        val next = draftOrder.toMutableList()
                                        val tmp = next[idx - 1]
                                        next[idx - 1] = next[idx]
                                        next[idx] = tmp
                                        draftOrder = next
                                    }
                                ) { Text("↑") }
                                TextButton(
                                    enabled = idx < draftOrder.lastIndex,
                                    onClick = {
                                        val next = draftOrder.toMutableList()
                                        val tmp = next[idx + 1]
                                        next[idx + 1] = next[idx]
                                        next[idx] = tmp
                                        draftOrder = next
                                    }
                                ) { Text("↓") }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val saved = draftOrder.toList()
                    showHomeOrderDialog = false
                    update { it.copy(homeRowOrder = saved) }
                }) { Text("Сохранить") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        showHomeOrderDialog = false
                        update { it.copy(homeRowOrder = emptyList()) }
                    }) { Text("Сбросить") }
                    TextButton(onClick = { showHomeOrderDialog = false }) { Text("Отмена") }
                }
            }
        )
    }

    if (showMenuOrderDialog) {
        val allMenuSpecs = remember {
            listOf(
                "account" to "Аккаунт CUB и профили",
                "extensions" to "Расширения и плагины",
                "settings" to "Настройки",
                "mytorrents" to "Мои торренты",
                "history" to "История просмотров",
                "timetable" to "Календарь серий",
                "subscribes" to "Подписки",
                "notices" to "Уведомления",
                "achievements" to "Достижения",
                "feed" to "Лента",
                "relise" to "Релизы",
                "catalog" to "Подборки",
                "myperson" to "Персоны",
                "filter" to "Фильтр"
            )
        }
        val titleMap = remember(allMenuSpecs) { allMenuSpecs.toMap() }
        val initialOrder = remember(settings.menuOrder) {
            val baseIds = allMenuSpecs.map { it.first }
            val existing = settings.menuOrder.filter { it in titleMap }
            existing + baseIds.filter { it !in existing }
        }
        var draftOrder by remember(showMenuOrderDialog, initialOrder) { mutableStateOf(initialOrder) }
        var draftHidden by remember(showMenuOrderDialog, settings.hiddenMenuIds) {
            mutableStateOf(settings.hiddenMenuIds.toSet())
        }

        AlertDialog(
            onDismissRequest = { showMenuOrderDialog = false },
            title = { Text("Разделы меню «Ещё»") },
            text = {
                LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp)) {
                    items(draftOrder.size, key = { idx -> draftOrder[idx] }) { idx ->
                        val id = draftOrder[idx]
                        val visible = id == "settings" || id !in draftHidden
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Switch(
                                checked = visible,
                                enabled = id != "settings",
                                onCheckedChange = { ch ->
                                    draftHidden = if (ch) draftHidden - id else draftHidden + id
                                }
                            )
                            Text(
                                titleMap[id] ?: id,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
                            )
                            Row {
                                TextButton(
                                    enabled = idx > 0,
                                    onClick = {
                                        val next = draftOrder.toMutableList()
                                        val tmp = next[idx - 1]
                                        next[idx - 1] = next[idx]
                                        next[idx] = tmp
                                        draftOrder = next
                                    }
                                ) { Text("↑") }
                                TextButton(
                                    enabled = idx < draftOrder.lastIndex,
                                    onClick = {
                                        val next = draftOrder.toMutableList()
                                        val tmp = next[idx + 1]
                                        next[idx + 1] = next[idx]
                                        next[idx] = tmp
                                        draftOrder = next
                                    }
                                ) { Text("↓") }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val savedOrder = draftOrder.toList()
                    val savedHidden = (draftHidden - "settings").toList()
                    showMenuOrderDialog = false
                    update { it.copy(menuOrder = savedOrder, hiddenMenuIds = savedHidden) }
                }) { Text("Сохранить") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        showMenuOrderDialog = false
                        update { it.copy(menuOrder = AppSettings.defaultMenuOrder(), hiddenMenuIds = emptyList()) }
                    }) { Text("Сбросить") }
                    TextButton(onClick = { showMenuOrderDialog = false }) { Text("Отмена") }
                }
            }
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
