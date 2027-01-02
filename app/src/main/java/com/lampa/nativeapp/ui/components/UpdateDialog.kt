package com.lampa.nativeapp.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.lampa.nativeapp.data.remote.AppUpdater
import com.lampa.nativeapp.data.remote.InstallLaunchResult
import com.lampa.nativeapp.data.remote.TorrentTitleParser
import com.lampa.nativeapp.data.remote.UpdateCheckResult
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun AppUpdateDialog(
    result: UpdateCheckResult,
    updater: AppUpdater,
    allowSkipVersion: Boolean,
    onSkipVersion: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val release = result.latestRelease

    var isDownloading by remember { mutableStateOf(false) }
    var downloadedBytes by remember { mutableLongStateOf(0L) }
    var totalBytes by remember { mutableLongStateOf(release?.apkSizeBytes ?: 0L) }
    var downloadedApk by remember { mutableStateOf<File?>(null) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    fun triggerInstall(apkFile: File) {
        when (val installRes = updater.launchApkInstall(apkFile)) {
            InstallLaunchResult.LaunchedInstaller -> {
                statusMessage = "Установщик Android открыт"
                errorMessage = null
            }
            InstallLaunchResult.NeedsInstallPermission -> {
                statusMessage = "Разрешите установку из этого источника в открывшихся настройках, затем нажмите «Установить»"
                errorMessage = null
            }
            is InstallLaunchResult.Error -> {
                errorMessage = installRes.message
            }
        }
    }

    AlertDialog(
        onDismissRequest = { if (!isDownloading) onDismiss() },
        icon = {
            Icon(
                imageVector = if (result.isUpdateAvailable) Icons.Rounded.SystemUpdate else Icons.Rounded.NewReleases,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = if (result.isUpdateAvailable && release != null) {
                        "Доступно обновление ${release.tagName}"
                    } else {
                        "История изменений"
                    },
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = if (result.isUpdateAvailable && release != null) {
                        val sizePart = if (release.apkSizeBytes > 0L) {
                            " • ${TorrentTitleParser.formatBytes(release.apkSizeBytes)}"
                        } else {
                            ""
                        }
                        "Текущая: v${result.currentVersion} → ${release.tagName}$sizePart"
                    } else {
                        "Установлена актуальная версия v${result.currentVersion}"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 90.dp, max = 280.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .verticalScroll(rememberScrollState())
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ChangelogMarkdownBlock(result.combinedChangelog)
                    }
                }

                if (isDownloading) {
                    val progress = if (totalBytes > 0L) {
                        (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                    } else {
                        0f
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (totalBytes > 0L) {
                            LinearProgressIndicator(
                                progress = { progress },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Text(
                                text = "Загрузка: ${(progress * 100).toInt()}% (${TorrentTitleParser.formatBytes(downloadedBytes)} / ${TorrentTitleParser.formatBytes(totalBytes)})",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        } else {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            Text(
                                text = "Загрузка: ${TorrentTitleParser.formatBytes(downloadedBytes)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                statusMessage?.let { msg ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(msg, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                    }
                }

                errorMessage?.let { err ->
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                if (release != null) {
                    OutlinedButton(
                        enabled = !isDownloading,
                        onClick = {
                            runCatching {
                                context.startActivity(
                                    Intent(Intent.ACTION_VIEW, Uri.parse(release.htmlUrl)).apply {
                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    }
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.OpenInBrowser, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Открыть релиз на GitHub")
                    }
                }
            }
        },
        confirmButton = {
            if (result.isUpdateAvailable && release != null) {
                val existingApk = downloadedApk
                when {
                    existingApk != null && existingApk.exists() -> {
                        Button(onClick = { triggerInstall(existingApk) }) {
                            Text("Установить APK")
                        }
                    }
                    !release.apkDownloadUrl.isNullOrBlank() -> {
                        Button(
                            enabled = !isDownloading,
                            onClick = {
                                scope.launch {
                                    isDownloading = true
                                    errorMessage = null
                                    statusMessage = null
                                    downloadedBytes = 0L
                                    totalBytes = release.apkSizeBytes
                                    val dlUrl = release.apkDownloadUrl ?: return@launch
                                    val downloadRes = updater.downloadApk(
                                        downloadUrl = dlUrl,
                                        fileName = release.apkName ?: "prism-${release.tagName}.apk",
                                        onProgress = { dl, tot ->
                                            downloadedBytes = dl
                                            if (tot > 0L) totalBytes = tot
                                        }
                                    )
                                    isDownloading = false
                                    downloadRes.onSuccess { file ->
                                        downloadedApk = file
                                        triggerInstall(file)
                                    }.onFailure { err ->
                                        errorMessage = err.localizedMessage ?: "Не удалось скачать APK"
                                    }
                                }
                            }
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (isDownloading) "Загрузка..." else "Скачать и обновить")
                        }
                    }
                    else -> {
                        Button(
                            onClick = {
                                runCatching {
                                    context.startActivity(
                                        Intent(Intent.ACTION_VIEW, Uri.parse(release.htmlUrl)).apply {
                                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        }
                                    )
                                }
                            }
                        ) {
                            Text("Скачать на GitHub")
                        }
                    }
                }
            } else {
                Button(onClick = onDismiss) {
                    Text("Закрыть")
                }
            }
        },
        dismissButton = {
            if (!isDownloading) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (allowSkipVersion && result.isUpdateAvailable && release != null) {
                        TextButton(onClick = { onSkipVersion(release.tagName) }) {
                            Text("Пропустить")
                        }
                    }
                    if (result.isUpdateAvailable) {
                        TextButton(onClick = onDismiss) {
                            Text("Позже")
                        }
                    }
                }
            }
        }
    )
}

@Composable
private fun ChangelogMarkdownBlock(markdown: String) {
    val lines = remember(markdown) { markdown.lines() }
    lines.forEach { rawLine ->
        val line = rawLine.trim()
        when {
            line.isBlank() -> Spacer(Modifier.height(2.dp))
            line.startsWith("## ") -> {
                Text(
                    text = formatInlineBold(line.removePrefix("## ").trim()),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            line.startsWith("### ") -> {
                Text(
                    text = formatInlineBold(line.removePrefix("### ").trim()),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            line.startsWith("- ") || line.startsWith("* ") -> {
                Row(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "• ",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = formatInlineBold(line.drop(2).trim()),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            else -> {
                Text(
                    text = formatInlineBold(line),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

private fun formatInlineBold(text: String): AnnotatedString = buildAnnotatedString {
    var cursor = 0
    while (cursor < text.length) {
        val start = text.indexOf("**", cursor)
        if (start == -1) {
            append(text.substring(cursor).replace("`", ""))
            break
        }
        if (start > cursor) {
            append(text.substring(cursor, start).replace("`", ""))
        }
        val end = text.indexOf("**", start + 2)
        if (end == -1) {
            append(text.substring(start).replace("`", ""))
            break
        }
        withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) {
            append(text.substring(start + 2, end).replace("`", ""))
        }
        cursor = end + 2
    }
}
