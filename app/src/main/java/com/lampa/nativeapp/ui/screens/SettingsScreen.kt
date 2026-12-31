package com.lampa.nativeapp.ui.screens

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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.lampa.nativeapp.AppContainer
import com.lampa.nativeapp.data.model.AccentPalette
import com.lampa.nativeapp.data.model.AppSettings
import com.lampa.nativeapp.data.model.LinkUseMode
import com.lampa.nativeapp.data.model.MirrorStatus
import com.lampa.nativeapp.data.model.ParserType
import com.lampa.nativeapp.data.model.ResumeMode
import com.lampa.nativeapp.data.model.ThemeMode
import com.lampa.nativeapp.data.remote.TorrentTitleParser
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    container: AppContainer,
    onBack: () -> Unit
) {
    val settings by container.settingsRepository.settingsFlow.collectAsState(initial = AppSettings())
    val scope = rememberCoroutineScope()

    var mirrorStatuses by remember { mutableStateOf<List<MirrorStatus>>(emptyList()) }
    var checkingMirrors by remember { mutableStateOf(false) }
    var torrStatusText by remember { mutableStateOf<String?>(null) }

    var backupJsonDialog by remember { mutableStateOf<String?>(null) }
    var importJsonDialog by remember { mutableStateOf(false) }
    var importDraft by remember { mutableStateOf("") }
    var importStatus by remember { mutableStateOf<String?>(null) }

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
                        onClick = {
                            scope.launch {
                                checkingMirrors = true
                                mirrorStatuses = container.mirrors.checkAllMirrors()
                                checkingMirrors = false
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
                        SettingsTextField("TMDB API Proxy URL", settings.tmdbProxyApi) { v ->
                            update { it.copy(tmdbProxyApi = v) }
                        }
                        SettingsTextField("TMDB Image Proxy URL", settings.tmdbProxyImage) { v ->
                            update { it.copy(tmdbProxyImage = v) }
                        }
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
                        SettingsTextField("Пакет плеера (опционально)", settings.externalPlayerPackage) { v ->
                            update { it.copy(externalPlayerPackage = v) }
                        }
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
                        SettingsTextField("Jackett URL (основная)", settings.jackettUrl) { v ->
                            update { it.copy(jackettUrl = v) }
                        }
                        SettingsTextField("Jackett API Key", settings.jackettKey) { v ->
                            update { it.copy(jackettKey = v) }
                        }
                        SettingsTextField("Jackett URL (резервная)", settings.jackettUrlTwo) { v ->
                            update { it.copy(jackettUrlTwo = v) }
                        }
                        SettingsTextField("Jackett API Key 2", settings.jackettKeyTwo) { v ->
                            update { it.copy(jackettKeyTwo = v) }
                        }
                    } else if (settings.parserType == ParserType.PROWLARR) {
                        SettingsTextField("Prowlarr URL", settings.prowlarrUrl) { v ->
                            update { it.copy(prowlarrUrl = v) }
                        }
                        SettingsTextField("Prowlarr API Key", settings.prowlarrKey) { v ->
                            update { it.copy(prowlarrKey = v) }
                        }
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
                    SettingsTextField("TorrServer URL (основной, например http://192.168.1.10:8090)", settings.torrserverUrl) { v ->
                        update { it.copy(torrserverUrl = v) }
                    }
                    SettingsTextField("TorrServer URL 2", settings.torrserverUrlTwo) { v ->
                        update { it.copy(torrserverUrlTwo = v) }
                    }
                    SettingsSwitch("Авторизация Basic Auth", "", settings.torrserverAuthEnabled) { v ->
                        update { it.copy(torrserverAuthEnabled = v) }
                    }
                    if (settings.torrserverAuthEnabled) {
                        SettingsTextField("Логин", settings.torrserverLogin) { v ->
                            update { it.copy(torrserverLogin = v) }
                        }
                        SettingsTextField("Пароль", settings.torrserverPassword) { v ->
                            update { it.copy(torrserverPassword = v) }
                        }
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
                        onClick = {
                            scope.launch {
                                val st = container.torrServer.checkStatus()
                                torrStatusText = if (st.connected) {
                                    "Подключено! Кэш: ${TorrentTitleParser.formatBytes(st.cacheSizeBytes)} • GStreamer: ${if (st.gstreamerAvailable) "Да" else "Нет"}"
                                } else {
                                    st.errorMessage
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Проверить TorrServer")
                    }
                    torrStatusText?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }

            // 7. Backup & Parental Control
            item {
                SettingsSection("Резервное копирование и безопасность") {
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
        }
    }

    backupJsonDialog?.let { jsonText ->
        AlertDialog(
            onDismissRequest = { backupJsonDialog = null },
            title = { Text("Резервная копия JSON") },
            text = {
                OutlinedTextField(
                    value = jsonText,
                    onValueChange = {},
                    readOnly = true,
                    maxLines = 10,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(onClick = { backupJsonDialog = null }) { Text("Закрыть") }
            }
        )
    }

    if (importJsonDialog) {
        AlertDialog(
            onDismissRequest = { importJsonDialog = false },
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
                    scope.launch {
                        val res = container.repository.importBackupJson(importDraft)
                        importStatus = if (res.isSuccess) "Данные импортированы" else "Ошибка формата JSON"
                        importJsonDialog = false
                        importDraft = ""
                    }
                }) { Text("Импортировать") }
            },
            dismissButton = {
                TextButton(onClick = { importJsonDialog = false }) { Text("Отмена") }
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

@Composable
private fun SettingsTextField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )
}
