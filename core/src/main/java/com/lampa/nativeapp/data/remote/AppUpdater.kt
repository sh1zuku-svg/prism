package com.lampa.nativeapp.data.remote

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream

data class GitHubReleaseInfo(
    val tagName: String,
    val title: String,
    val changelog: String,
    val htmlUrl: String,
    val publishedAt: String,
    val apkDownloadUrl: String?,
    val apkName: String?,
    val apkSizeBytes: Long
)

data class UpdateCheckResult(
    val currentVersion: String,
    val latestRelease: GitHubReleaseInfo?,
    val combinedChangelog: String,
    val recentReleases: List<GitHubReleaseInfo>,
    val isUpdateAvailable: Boolean
)

sealed interface InstallLaunchResult {
    data object LaunchedInstaller : InstallLaunchResult
    data object NeedsInstallPermission : InstallLaunchResult
    data class Error(val message: String) : InstallLaunchResult
}

class AppUpdater(
    private val context: Context,
    private val client: OkHttpClient,
    private val json: Json,
    private val currentVersionName: String = "1.6.0",
    private val assetPrefix: String = ""
) {
    suspend fun checkForUpdates(
        currentVersion: String = currentVersionName
    ): Result<UpdateCheckResult> = withContext(Dispatchers.IO) {
        runCatching {
            val request = Request.Builder()
                .url(RELEASES_API_URL)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "Prism/$currentVersion")
                .build()

            val rawBody = client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    error("GitHub API вернул HTTP ${response.code}")
                }
                response.body?.string().orEmpty()
            }

            val releases = parseReleasesJson(rawBody, json, assetPrefix)
            buildUpdateCheckResult(currentVersion, releases)
        }
    }

    suspend fun downloadApk(
        downloadUrl: String,
        fileName: String,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
            updatesDir.listFiles()?.forEach { old ->
                if (old.isFile && old.name != fileName) {
                    old.delete()
                }
            }

            val safeName = fileName.replace(Regex("[^A-Za-z0-9._-]"), "_")
                .ifBlank { "prism-update.apk" }
            val targetFile = File(updatesDir, safeName)
            val tempFile = File(updatesDir, "$safeName.part")

            val request = Request.Builder()
                .url(downloadUrl)
                .header("Accept", "application/octet-stream")
                .header("User-Agent", "Prism/$currentVersionName")
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    error("Ошибка загрузки APK: HTTP ${response.code}")
                }
                val body = response.body ?: error("Пустой ответ при загрузке APK")
                val totalBytes = body.contentLength()
                var downloaded = 0L
                var lastReportMs = 0L

                body.byteStream().use { input ->
                    FileOutputStream(tempFile).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            val now = System.currentTimeMillis()
                            if (now - lastReportMs >= 80L || (totalBytes > 0 && downloaded >= totalBytes)) {
                                lastReportMs = now
                                onProgress(downloaded, totalBytes)
                            }
                        }
                        output.flush()
                    }
                }
            }

            if (targetFile.exists()) targetFile.delete()
            if (!tempFile.renameTo(targetFile)) {
                tempFile.copyTo(targetFile, overwrite = true)
                tempFile.delete()
            }
            targetFile
        }
    }

    fun launchApkInstall(apkFile: File): InstallLaunchResult {
        if (!apkFile.exists() || apkFile.length() == 0L) {
            return InstallLaunchResult.Error("Файл обновления не найден или повреждён")
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            val permissionIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(permissionIntent) }
            return InstallLaunchResult.NeedsInstallPermission
        }

        return runCatching {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile
            )
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(installIntent)
            InstallLaunchResult.LaunchedInstaller
        }.getOrElse { err ->
            InstallLaunchResult.Error(err.localizedMessage ?: "Не удалось запустить установщик Android")
        }
    }

    companion object {
        const val GITHUB_OWNER = "sh1zuku-svg"
        const val GITHUB_REPO = "prism"
        const val RELEASES_API_URL =
            "https://api.github.com/repos/$GITHUB_OWNER/$GITHUB_REPO/releases?per_page=10"
        const val RELEASES_WEB_URL =
            "https://github.com/$GITHUB_OWNER/$GITHUB_REPO/releases"

        fun parseReleasesJson(
            rawJson: String,
            json: Json,
            assetPrefix: String = ""
        ): List<GitHubReleaseInfo> {
            val root = runCatching { json.parseToJsonElement(rawJson) }.getOrNull() ?: return emptyList()
            val items = root.asArrayOrNull() ?: root.asObjectOrNull()?.let { listOf(it) } ?: return emptyList()

            return items.mapNotNull { elem ->
                val obj = elem.asObjectOrNull() ?: return@mapNotNull null
                val draft = obj["draft"].asBooleanOrNull() ?: false
                val prerelease = obj["prerelease"].asBooleanOrNull() ?: false
                if (draft || prerelease) return@mapNotNull null

                val tag = obj["tag_name"].asStringOrNull()?.trim().orEmpty()
                if (tag.isBlank()) return@mapNotNull null

                val title = obj["name"].asStringOrNull()?.trim().orEmpty().ifBlank { tag }
                val body = obj["body"].asStringOrNull()?.trim().orEmpty()
                val htmlUrl = obj["html_url"].asStringOrNull()?.trim().orEmpty()
                    .ifBlank { "$RELEASES_WEB_URL/tag/$tag" }
                val publishedAt = obj["published_at"].asStringOrNull()?.trim().orEmpty()

                val assets = obj["assets"].asArrayOrNull().orEmpty().mapNotNull { it.asObjectOrNull() }
                val apkAssets = assets.filter { asset ->
                    asset["name"].asStringOrNull().orEmpty().endsWith(".apk", ignoreCase = true)
                }
                val apkAsset = if (assetPrefix.isNotBlank()) {
                    apkAssets.firstOrNull {
                        matchesApkAssetPrefix(it["name"].asStringOrNull().orEmpty(), assetPrefix)
                    } ?: apkAssets.firstOrNull()
                } else {
                    apkAssets.firstOrNull()
                }

                GitHubReleaseInfo(
                    tagName = tag,
                    title = title,
                    changelog = body,
                    htmlUrl = htmlUrl,
                    publishedAt = publishedAt,
                    apkDownloadUrl = apkAsset?.get("browser_download_url").asStringOrNull(),
                    apkName = apkAsset?.get("name").asStringOrNull(),
                    apkSizeBytes = apkAsset?.get("size").asLongOrNull() ?: 0L
                )
            }
        }

        fun buildUpdateCheckResult(
            currentVersion: String,
            releases: List<GitHubReleaseInfo>
        ): UpdateCheckResult {
            val sorted = releases.sortedWith { a, b -> compareVersions(b.tagName, a.tagName) }
            val latest = sorted.firstOrNull()
            val hasUpdate = latest != null && compareVersions(latest.tagName, currentVersion) > 0

            val newerReleases = sorted.filter { compareVersions(it.tagName, currentVersion) > 0 }
            val changelogSource = if (newerReleases.isNotEmpty()) newerReleases else sorted.take(5)

            val combined = changelogSource.joinToString("\n\n") { rel ->
                val datePart = rel.publishedAt.take(10).takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty()
                val header = "## ${rel.tagName}$datePart"
                val notes = rel.changelog.ifBlank { "Без описания изменений." }
                "$header\n$notes"
            }

            return UpdateCheckResult(
                currentVersion = currentVersion,
                latestRelease = latest,
                combinedChangelog = combined,
                recentReleases = sorted,
                isUpdateAvailable = hasUpdate
            )
        }

        /**
         * Compares semantic versions like "v1.0.10" and "1.0.2".
         * Returns > 0 if a > b, < 0 if a < b, 0 if equal.
         */
        fun compareVersions(a: String, b: String): Int {
            val partsA = normalizeVersionParts(a)
            val partsB = normalizeVersionParts(b)
            val maxLen = maxOf(partsA.size, partsB.size)
            for (i in 0 until maxLen) {
                val va = partsA.getOrElse(i) { 0 }
                val vb = partsB.getOrElse(i) { 0 }
                if (va != vb) return va.compareTo(vb)
            }
            return 0
        }

        fun matchesApkAssetPrefix(assetName: String, assetPrefix: String): Boolean {
            if (assetPrefix.isBlank()) return true
            if (assetPrefix.equals("prism-", ignoreCase = true)) {
                return assetName.startsWith("prism-", ignoreCase = true) &&
                    !assetName.startsWith("prism-tv-", ignoreCase = true)
            }
            return assetName.startsWith(assetPrefix, ignoreCase = true)
        }

        private fun normalizeVersionParts(version: String): List<Int> {
            val clean = version.trim()
                .removePrefix("v")
                .removePrefix("V")
                .substringBefore('-')
                .substringBefore('+')
            if (clean.isBlank()) return listOf(0)
            return clean.split('.').map { segment ->
                segment.filter { it.isDigit() }.toIntOrNull() ?: 0
            }
        }
    }
}
