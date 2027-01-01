package com.lampa.nativeapp.data.remote

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.util.Base64
import com.lampa.nativeapp.data.model.AppSettings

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
            .ifBlank { "LampaVideo" }
            .take(80)

        val fileName = if (baseName.endsWith(".$ext", ignoreCase = true)) baseName else "$baseName.$ext"

        val request = DownloadManager.Request(uri).apply {
            setTitle(title.ifBlank { fileName })
            setDescription("Lampa Native • загрузка видео")
            setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, "Lampa/$fileName")
            addRequestHeader("User-Agent", TorrentParserClient.BROWSER_USER_AGENT)
            if (settings.torrserverAuthEnabled && settings.torrserverLogin.isNotBlank()) {
                val raw = "${settings.torrserverLogin}:${settings.torrserverPassword}"
                val enc = Base64.encodeToString(raw.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
                addRequestHeader("Authorization", "Basic $enc")
            }
        }

        val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        dm.enqueue(request)
    }
}
