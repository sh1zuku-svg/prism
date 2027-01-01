package com.lampa.nativeapp.data.remote

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.util.Base64
import androidx.compose.runtime.Immutable
import com.lampa.nativeapp.data.model.AppSettings

@Immutable
data class DownloadEntry(
    val id: Long,
    val title: String,
    val status: Int,
    val bytesDownloaded: Long,
    val totalBytes: Long,
    val localUri: String,
    val lastModifiedMs: Long
) {
    val isFinished: Boolean get() = status == DownloadManager.STATUS_SUCCESSFUL
    val isFailed: Boolean get() = status == DownloadManager.STATUS_FAILED
    val isActive: Boolean
        get() = status == DownloadManager.STATUS_RUNNING ||
            status == DownloadManager.STATUS_PENDING ||
            status == DownloadManager.STATUS_PAUSED

    val progressFraction: Float?
        get() = if (totalBytes > 0L) (bytesDownloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else null
}

object MediaDownloadHelper {
    fun enqueueDownload(
        context: Context,
        streamUrl: String,
        title: String,
        settings: AppSettings
    ): Result<Long> = runCatching {
        val cleanUrl = streamUrl.trim()
        require(cleanUrl.startsWith("http://", ignoreCase = true) || cleanUrl.startsWith("https://", ignoreCase = true)) {
            "Скачивание поддерживает только HTTP/HTTPS ссылки"
        }

        val uri = Uri.parse(cleanUrl)
        val rawSeg = uri.lastPathSegment?.substringAfterLast('/')?.trim().orEmpty()
        val ext = rawSeg.substringAfterLast('.', "").lowercase()
            .takeIf { it in setOf("mp4", "mkv", "avi", "mov", "ts", "m4v", "webm") }
            ?: "mp4"

        val baseName = title
            .replace(Regex("""[\\/:*?"<>|]"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .ifBlank { "PrismVideo" }
            .take(80)

        val fileName = if (baseName.endsWith(".$ext", ignoreCase = true)) baseName else "$baseName.$ext"

        val request = DownloadManager.Request(uri).apply {
            setTitle(title.ifBlank { fileName })
            setDescription("Prism • загрузка видео")
            setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, "Prism/$fileName")
            addRequestHeader("User-Agent", TorrentParserClient.BROWSER_USER_AGENT)
            val (authEnabled, authLogin, authPass) = settings.effectiveTorrServerAuth()
            if (authEnabled && authLogin.isNotBlank()) {
                val raw = "$authLogin:$authPass"
                val enc = Base64.encodeToString(raw.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
                addRequestHeader("Authorization", "Basic $enc")
            }
        }

        val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        dm.enqueue(request)
    }

    fun queryPrismDownloads(context: Context): List<DownloadEntry> {
        val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager ?: return emptyList()
        val list = mutableListOf<DownloadEntry>()
        runCatching {
            val query = DownloadManager.Query()
            dm.query(query)?.use { c ->
                val idxId = c.getColumnIndex(DownloadManager.COLUMN_ID)
                val idxTitle = c.getColumnIndex(DownloadManager.COLUMN_TITLE)
                val idxDesc = c.getColumnIndex(DownloadManager.COLUMN_DESCRIPTION)
                val idxStatus = c.getColumnIndex(DownloadManager.COLUMN_STATUS)
                val idxDl = c.getColumnIndex(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)
                val idxTot = c.getColumnIndex(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)
                val idxUri = c.getColumnIndex(DownloadManager.COLUMN_LOCAL_URI)
                val idxMod = c.getColumnIndex(DownloadManager.COLUMN_LAST_MODIFIED_TIMESTAMP)

                while (c.moveToNext()) {
                    val desc = if (idxDesc >= 0) c.getString(idxDesc).orEmpty() else ""
                    val localUri = if (idxUri >= 0) c.getString(idxUri).orEmpty() else ""
                    if (!desc.startsWith("Prism") && !localUri.contains("/Prism/")) continue

                    list += DownloadEntry(
                        id = if (idxId >= 0) c.getLong(idxId) else 0L,
                        title = if (idxTitle >= 0) c.getString(idxTitle).orEmpty().ifBlank { "Видео" } else "Видео",
                        status = if (idxStatus >= 0) c.getInt(idxStatus) else DownloadManager.STATUS_PENDING,
                        bytesDownloaded = if (idxDl >= 0) c.getLong(idxDl).coerceAtLeast(0L) else 0L,
                        totalBytes = if (idxTot >= 0) c.getLong(idxTot).coerceAtLeast(-1L) else -1L,
                        localUri = localUri,
                        lastModifiedMs = if (idxMod >= 0) c.getLong(idxMod) else 0L
                    )
                }
            }
        }
        return list.sortedByDescending { it.lastModifiedMs }
    }

    fun removeDownload(context: Context, downloadId: Long) {
        val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager ?: return
        runCatching { dm.remove(downloadId) }
    }
}
