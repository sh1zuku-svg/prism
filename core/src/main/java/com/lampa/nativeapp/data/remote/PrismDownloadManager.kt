package com.lampa.nativeapp.data.remote

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.MediaStore
import android.util.Base64
import androidx.core.app.NotificationCompat
import androidx.core.content.FileProvider
import com.lampa.nativeapp.data.local.DownloadDao
import com.lampa.nativeapp.data.local.DownloadEntity
import com.lampa.nativeapp.data.local.SettingsRepository
import com.lampa.nativeapp.data.model.AppSettings
import com.lampa.nativeapp.data.model.MediaType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.URI
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

object DownloadStatus {
    const val QUEUED = "QUEUED"
    const val DOWNLOADING = "DOWNLOADING"
    const val PAUSED = "PAUSED"
    const val WAITING_WIFI = "WAITING_WIFI"
    const val COMPLETED = "COMPLETED"
    const val FAILED = "FAILED"
    const val CANCELLED = "CANCELLED"
}

data class DownloadRequest(
    val url: String,
    val title: String,
    val headers: Map<String, String> = emptyMap(),
    val sourceType: String = "DIRECT", // TORRENT | ONLINE | DIRECT
    val cardId: Int = 0,
    val mediaType: MediaType = MediaType.MOVIE,
    val season: Int = 0,
    val episode: Int = 0,
    val posterPath: String? = null,
    val torrHash: String = "",
    val torrFileId: Int = -1
)

data class DownloadStorageStats(
    val usedBytes: Long,
    val availableBytes: Long,
    val completedCount: Int,
    val activeCount: Int
)

object HlsPlaylistParser {
    data class Segment(
        val url: String,
        val keyMethod: String? = null,
        val keyUri: String? = null,
        val ivHex: String? = null
    )

    fun isM3u8Url(url: String): Boolean {
        val path = url.substringBefore('?').substringBefore('#').lowercase()
        return path.endsWith(".m3u8") || ".m3u8" in path
    }

    fun resolveUrl(baseUrl: String, relative: String): String {
        val clean = relative.trim()
        if (clean.startsWith("http://", true) || clean.startsWith("https://", true)) return clean
        return runCatching { URI(baseUrl).resolve(clean).toString() }.getOrDefault(clean)
    }

    fun pickHighestBandwidthVariant(masterText: String, baseUrl: String): String? {
        val lines = masterText.lines()
        var bestUrl: String? = null
        var bestBw = -1L
        var i = 0
        while (i < lines.size) {
            val line = lines[i].trim()
            if (line.startsWith("#EXT-X-STREAM-INF:")) {
                val bw = Regex("""BANDWIDTH=(\d+)""").find(line)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
                var nextIdx = i + 1
                while (nextIdx < lines.size && (lines[nextIdx].isBlank() || lines[nextIdx].startsWith("#"))) {
                    nextIdx++
                }
                if (nextIdx < lines.size) {
                    val cand = resolveUrl(baseUrl, lines[nextIdx])
                    if (bw >= bestBw) {
                        bestBw = bw
                        bestUrl = cand
                    }
                }
                i = nextIdx
            }
            i++
        }
        return bestUrl
    }

    fun parseSegments(mediaText: String, baseUrl: String): List<Segment> {
        val segments = mutableListOf<Segment>()
        var currentMethod: String? = null
        var currentKeyUri: String? = null
        var currentIv: String? = null

        for (rawLine in mediaText.lines()) {
            val line = rawLine.trim()
            if (line.isBlank()) continue
            when {
                line.startsWith("#EXT-X-KEY:") -> {
                    currentMethod = Regex("""METHOD=([^,]+)""").find(line)?.groupValues?.get(1)?.trim()
                    val rawKeyUri = Regex("""URI="([^"]+)"""").find(line)?.groupValues?.get(1)
                    currentKeyUri = rawKeyUri?.let { resolveUrl(baseUrl, it) }
                    currentIv = Regex("""IV=0x([0-9a-fA-F]+)""").find(line)?.groupValues?.get(1)
                }
                line.startsWith("#EXT-X-MAP:") -> {
                    val mapUri = Regex("""URI="([^"]+)"""").find(line)?.groupValues?.get(1)
                    if (!mapUri.isNullOrBlank()) {
                        segments += Segment(
                            url = resolveUrl(baseUrl, mapUri),
                            keyMethod = currentMethod,
                            keyUri = currentKeyUri,
                            ivHex = currentIv
                        )
                    }
                }
                line.startsWith("#") -> Unit
                else -> {
                    segments += Segment(
                        url = resolveUrl(baseUrl, line),
                        keyMethod = currentMethod,
                        keyUri = currentKeyUri,
                        ivHex = currentIv
                    )
                }
            }
        }
        return segments
    }

    fun parseContentRangeTotal(contentRangeHeader: String?): Long? {
        if (contentRangeHeader.isNullOrBlank()) return null
        val totalStr = contentRangeHeader.substringAfterLast('/').trim()
        return if (totalStr == "*") null else totalStr.toLongOrNull()
    }
}

class PrismDownloadManager(
    private val context: Context,
    private val okHttpClient: OkHttpClient,
    private val downloadDao: DownloadDao,
    private val settingsRepository: SettingsRepository,
    private val json: Json,
    private val notificationSmallIconRes: Int = android.R.drawable.stat_sys_download_done,
    private val onEnsureForegroundService: () -> Unit = {}
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeJobs = ConcurrentHashMap<Long, Job>()
    private val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
    private val connectivityManager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    @Volatile
    private var isUnmeteredConnected: Boolean = computeUnmeteredState()

    private val downloadClient: OkHttpClient by lazy {
        okHttpClient.newBuilder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(35, TimeUnit.SECONDS)
            .writeTimeout(35, TimeUnit.SECONDS)
            .build()
    }

    private val schedulerLock = Any()

    init {
        ensureNotificationChannel()
        registerNetworkCallback()
        scope.launch {
            // Reset any interrupted DOWNLOADING entries from an unexpected process kill
            downloadDao.getAll().filter { it.status == DownloadStatus.DOWNLOADING }.forEach { stale ->
                downloadDao.updateStatus(stale.id, DownloadStatus.PAUSED, null)
            }
            combine(
                downloadDao.observeAll(),
                settingsRepository.settingsFlow.distinctUntilChanged { a, b ->
                    a.wifiOnlyDownloads == b.wifiOnlyDownloads &&
                        a.maxConcurrentDownloads == b.maxConcurrentDownloads
                }
            ) { list, settings -> list to settings }.collect { (list, settings) ->
                scheduleQueue(list, settings)
            }
        }
    }

    fun observeDownloads(): Flow<List<DownloadEntity>> = downloadDao.observeAll()

    fun observeForCard(cardId: Int): Flow<List<DownloadEntity>> = downloadDao.observeForCard(cardId)

    fun downloadsDir(): File {
        val base = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir
        return File(base, "Prism").apply { mkdirs() }
    }

    suspend fun enqueue(request: DownloadRequest): Result<Long> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanUrl = request.url.trim()
            require(cleanUrl.startsWith("http://", true) || cleanUrl.startsWith("https://", true)) {
                "Скачивание поддерживает только HTTP/HTTPS ссылки"
            }

            val existing = downloadDao.findByUrl(cleanUrl)
            if (existing != null) {
                when (existing.status) {
                    DownloadStatus.COMPLETED -> {
                        val file = File(existing.filePath)
                        if (file.exists() && file.length() > 0L) return@runCatching existing.id
                    }
                    DownloadStatus.PAUSED, DownloadStatus.FAILED, DownloadStatus.WAITING_WIFI -> {
                        downloadDao.updateStatus(existing.id, DownloadStatus.QUEUED, null)
                        return@runCatching existing.id
                    }
                    else -> return@runCatching existing.id
                }
            }

            val isHls = HlsPlaylistParser.isM3u8Url(cleanUrl)
            val ext = if (isHls) {
                "ts"
            } else {
                val seg = Uri.parse(cleanUrl).lastPathSegment?.substringAfterLast('/')?.trim().orEmpty()
                seg.substringAfterLast('.', "").lowercase()
                    .takeIf { it in SUPPORTED_EXTS } ?: "mp4"
            }

            val fileName = buildUniqueFileName(request.title, ext)
            val targetFile = File(downloadsDir(), fileName)
            val headersStr = runCatching { json.encodeToString(request.headers) }.getOrDefault("{}")

            val entity = DownloadEntity(
                title = request.title.ifBlank { fileName },
                url = cleanUrl,
                headersJson = headersStr,
                sourceType = request.sourceType,
                cardId = request.cardId,
                mediaType = if (request.mediaType == MediaType.TV) "tv" else "movie",
                season = request.season,
                episode = request.episode,
                posterPath = request.posterPath,
                torrHash = request.torrHash,
                torrFileId = request.torrFileId,
                filePath = targetFile.absolutePath,
                fileName = fileName,
                status = DownloadStatus.QUEUED,
                isHls = isHls
            )
            downloadDao.upsert(entity)
        }
    }

    suspend fun enqueueBatch(requests: List<DownloadRequest>): Result<List<Long>> = withContext(Dispatchers.IO) {
        runCatching {
            requests.map { req -> enqueue(req).getOrThrow() }
        }
    }

    suspend fun enqueueSmartNextIfEligible(request: DownloadRequest): Boolean = withContext(Dispatchers.IO) {
        val settings = settingsRepository.currentSettings()
        if (!settings.smartDownloadsEnabled) return@withContext false
        if (!computeUnmeteredState()) return@withContext false
        val cleanUrl = request.url.trim()
        if (cleanUrl.isBlank()) return@withContext false
        if (downloadDao.findByUrl(cleanUrl) != null) return@withContext false
        enqueue(request).isSuccess
    }

    suspend fun pause(id: Long) = withContext(Dispatchers.IO) {
        activeJobs.remove(id)?.cancel()
        downloadDao.updateStatus(id, DownloadStatus.PAUSED, null)
        notificationManager?.cancel(notifIdFor(id))
    }

    suspend fun resume(id: Long) = withContext(Dispatchers.IO) {
        downloadDao.updateStatus(id, DownloadStatus.QUEUED, null)
    }

    suspend fun retry(id: Long) = withContext(Dispatchers.IO) {
        downloadDao.updateStatus(id, DownloadStatus.QUEUED, null)
    }

    suspend fun pauseAll() = withContext(Dispatchers.IO) {
        downloadDao.getAll().filter {
            it.status == DownloadStatus.DOWNLOADING ||
                it.status == DownloadStatus.QUEUED ||
                it.status == DownloadStatus.WAITING_WIFI
        }.forEach { item ->
            activeJobs.remove(item.id)?.cancel()
            downloadDao.updateStatus(item.id, DownloadStatus.PAUSED, null)
            notificationManager?.cancel(notifIdFor(item.id))
        }
    }

    suspend fun resumeAll() = withContext(Dispatchers.IO) {
        downloadDao.getAll().filter {
            it.status == DownloadStatus.PAUSED ||
                it.status == DownloadStatus.WAITING_WIFI ||
                it.status == DownloadStatus.FAILED
        }.forEach { item ->
            downloadDao.updateStatus(item.id, DownloadStatus.QUEUED, null)
        }
    }

    suspend fun delete(id: Long, deleteFile: Boolean = true) = withContext(Dispatchers.IO) {
        activeJobs.remove(id)?.cancel()
        val item = downloadDao.getById(id)
        if (deleteFile && item != null && item.filePath.isNotBlank()) {
            runCatching { File(item.filePath).delete() }
        }
        downloadDao.deleteById(id)
        notificationManager?.cancel(notifIdFor(id))
    }

    suspend fun clearCompleted(deleteFiles: Boolean = false) = withContext(Dispatchers.IO) {
        val list = downloadDao.getAll().filter {
            it.status == DownloadStatus.COMPLETED ||
                it.status == DownloadStatus.FAILED ||
                it.status == DownloadStatus.CANCELLED
        }
        list.forEach { item ->
            if (deleteFiles && item.filePath.isNotBlank()) {
                runCatching { File(item.filePath).delete() }
            }
            notificationManager?.cancel(notifIdFor(item.id))
        }
        downloadDao.deleteFinishedAndFailed()
    }

    fun computeStorageStats(items: List<DownloadEntity>): DownloadStorageStats {
        val dir = downloadsDir()
        val used = dir.listFiles()?.sumOf { it.length() } ?: 0L
        val available = runCatching {
            StatFs(dir.absolutePath).availableBytes
        }.getOrDefault(0L)
        val completed = items.count { it.status == DownloadStatus.COMPLETED }
        val active = items.count {
            it.status == DownloadStatus.DOWNLOADING ||
                it.status == DownloadStatus.QUEUED ||
                it.status == DownloadStatus.WAITING_WIFI
        }
        return DownloadStorageStats(
            usedBytes = used,
            availableBytes = available,
            completedCount = completed,
            activeCount = active
        )
    }

    fun playableUriFor(entry: DownloadEntity): String {
        val f = File(entry.filePath)
        return if (f.exists()) Uri.fromFile(f).toString() else entry.url
    }

    fun buildShareOrOpenIntent(entry: DownloadEntity): Intent? {
        val f = File(entry.filePath)
        if (!f.exists()) return null
        val contentUri = runCatching {
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", f)
        }.getOrNull() ?: return null
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(contentUri, "video/*")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    suspend fun exportToPublicDownloads(entry: DownloadEntity): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val src = File(entry.filePath)
            require(src.exists() && src.length() > 0L) { "Файл не найден на диске" }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, entry.fileName.ifBlank { src.name })
                    put(MediaStore.Downloads.MIME_TYPE, "video/mp4")
                    put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/Prism")
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val destUri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: error("Не удалось создать файл в Загрузках")
                resolver.openOutputStream(destUri)?.use { out ->
                    FileInputStream(src).use { input ->
                        input.copyTo(out, 64 * 1024)
                    }
                } ?: error("Не удалось открыть поток записи")
                values.clear()
                values.put(MediaStore.Downloads.IS_PENDING, 0)
                resolver.update(destUri, values, null, null)
                "Downloads/Prism/${entry.fileName.ifBlank { src.name }}"
            } else {
                @Suppress("DEPRECATION")
                val pubDir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "Prism")
                    .apply { mkdirs() }
                val dest = File(pubDir, entry.fileName.ifBlank { src.name })
                src.copyTo(dest, overwrite = true)
                dest.absolutePath
            }
        }
    }

    private suspend fun scheduleQueue(list: List<DownloadEntity>, settings: AppSettings) {
        isUnmeteredConnected = computeUnmeteredState()
        if (settings.wifiOnlyDownloads && !isUnmeteredConnected) {
            list.filter {
                it.status == DownloadStatus.DOWNLOADING || it.status == DownloadStatus.QUEUED
            }.forEach { item ->
                activeJobs.remove(item.id)?.cancel()
                downloadDao.updateStatus(item.id, DownloadStatus.WAITING_WIFI, null)
            }
            return
        }

        if (!settings.wifiOnlyDownloads || isUnmeteredConnected) {
            list.filter { it.status == DownloadStatus.WAITING_WIFI }.forEach { waiting ->
                downloadDao.updateStatus(waiting.id, DownloadStatus.QUEUED, null)
            }
        }

        val maxConcurrent = settings.maxConcurrentDownloads.coerceIn(1, 4)
        synchronized(schedulerLock) {
            val runningCount = activeJobs.entries.count { it.value.isActive }
            val slots = (maxConcurrent - runningCount).coerceAtLeast(0)
            if (slots == 0) return

            val candidates = list.filter {
                it.status == DownloadStatus.QUEUED && activeJobs[it.id]?.isActive != true
            }.sortedBy { it.createdAt }.take(slots)

            for (item in candidates) {
                val job = scope.launch {
                    try {
                        executeDownload(item)
                    } finally {
                        activeJobs.remove(item.id)
                    }
                }
                activeJobs[item.id] = job
            }
            if (activeJobs.isNotEmpty()) {
                onEnsureForegroundService()
            }
        }
    }

    private suspend fun executeDownload(initial: DownloadEntity) {
        val current = downloadDao.getById(initial.id) ?: return
        if (current.status != DownloadStatus.QUEUED) return
        downloadDao.updateStatus(current.id, DownloadStatus.DOWNLOADING, null)

        try {
            val settings = settingsRepository.currentSettings()
            val customHeaders = runCatching {
                json.decodeFromString<Map<String, String>>(current.headersJson)
            }.getOrDefault(emptyMap())

            if (current.isHls || HlsPlaylistParser.isM3u8Url(current.url)) {
                downloadHlsStream(current, settings, customHeaders)
            } else {
                downloadDirectHttp(current, settings, customHeaders)
            }

            val latest = downloadDao.getById(current.id)
            if (latest?.status == DownloadStatus.DOWNLOADING) {
                downloadDao.updateStatus(current.id, DownloadStatus.COMPLETED, null)
                showCompletedNotification(current.id, current.title)
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            val latest = downloadDao.getById(current.id)
            if (latest != null && latest.status == DownloadStatus.DOWNLOADING) {
                val msg = t.localizedMessage ?: t.javaClass.simpleName
                downloadDao.updateStatus(current.id, DownloadStatus.FAILED, msg)
                notificationManager?.cancel(notifIdFor(current.id))
            }
        }
    }

    private suspend fun downloadDirectHttp(
        item: DownloadEntity,
        settings: AppSettings,
        customHeaders: Map<String, String>
    ) {
        val targetFile = File(item.filePath).apply { parentFile?.mkdirs() }
        var existingBytes = if (targetFile.exists()) targetFile.length() else 0L

        val reqBuilder = buildAuthorizedRequest(item.url, settings, customHeaders)
        if (existingBytes > 0L) {
            reqBuilder.header("Range", "bytes=$existingBytes-")
        }

        val call = downloadClient.newCall(reqBuilder.build())
        call.execute().use { resp ->
            if (resp.code == 416 && existingBytes > 0L) {
                val remoteTotal = HlsPlaylistParser.parseContentRangeTotal(resp.header("Content-Range"))
                if (remoteTotal != null && existingBytes >= remoteTotal) {
                    downloadDao.updateProgress(item.id, existingBytes, remoteTotal, 0L)
                    return
                }
                // Stale range; restart clean
                targetFile.delete()
                existingBytes = 0L
                val cleanResp = downloadClient.newCall(
                    buildAuthorizedRequest(item.url, settings, customHeaders).build()
                ).execute()
                cleanResp.use { cr ->
                    if (!cr.isSuccessful) error("HTTP ${cr.code}")
                    streamBodyToFile(item, cr, targetFile, append = false, startOffset = 0L)
                }
                return
            }

            if (!resp.isSuccessful) error("HTTP ${resp.code}")

            val ct = resp.header("Content-Type").orEmpty().lowercase()
            if ("mpegurl" in ct) {
                val text = resp.body?.string().orEmpty()
                downloadHlsFromText(item, item.url, text, settings, customHeaders)
                return
            }

            val isPartial = resp.code == 206
            val startOffset = if (isPartial) existingBytes else 0L
            streamBodyToFile(item, resp, targetFile, append = isPartial, startOffset = startOffset)
        }
    }

    private suspend fun streamBodyToFile(
        item: DownloadEntity,
        resp: okhttp3.Response,
        targetFile: File,
        append: Boolean,
        startOffset: Long
    ) {
        val body = resp.body ?: error("Пустой ответ сервера")
        val contentLength = body.contentLength()
        val totalBytes = if (append) {
            HlsPlaylistParser.parseContentRangeTotal(resp.header("Content-Range"))
                ?: if (contentLength > 0L) startOffset + contentLength else -1L
        } else {
            contentLength
        }

        var downloaded = startOffset
        var lastTickTime = System.currentTimeMillis()
        var lastTickBytes = downloaded
        var smoothedSpeed = 0L

        body.byteStream().use { input ->
            FileOutputStream(targetFile, append).use { output ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read == -1) break
                    output.write(buffer, 0, read)
                    downloaded += read

                    val now = System.currentTimeMillis()
                    val dt = now - lastTickTime
                    if (dt >= 450L) {
                        val deltaBytes = downloaded - lastTickBytes
                        val instantSpeed = (deltaBytes * 1000L) / dt.coerceAtLeast(1L)
                        smoothedSpeed = if (smoothedSpeed == 0L) instantSpeed else ((smoothedSpeed * 3 + instantSpeed) / 4)
                        lastTickTime = now
                        lastTickBytes = downloaded

                        val effTotal = if (totalBytes > 0L) totalBytes else -1L
                        downloadDao.updateProgress(item.id, downloaded, effTotal, smoothedSpeed)
                        updateProgressNotification(item.id, item.title, downloaded, effTotal, smoothedSpeed)
                    }
                }
                output.flush()
            }
        }
        val finalTotal = if (totalBytes > 0L) totalBytes else downloaded
        downloadDao.updateProgress(item.id, downloaded, finalTotal, 0L)
    }

    private suspend fun downloadHlsStream(
        item: DownloadEntity,
        settings: AppSettings,
        customHeaders: Map<String, String>
    ) {
        val req = buildAuthorizedRequest(item.url, settings, customHeaders).build()
        val playlistText = downloadClient.newCall(req).execute().use { r ->
            if (!r.isSuccessful) error("HTTP ${r.code}")
            r.body?.string().orEmpty()
        }
        downloadHlsFromText(item, item.url, playlistText, settings, customHeaders)
    }

    private suspend fun downloadHlsFromText(
        item: DownloadEntity,
        playlistUrl: String,
        initialText: String,
        settings: AppSettings,
        customHeaders: Map<String, String>
    ) {
        var resolvedUrl = playlistUrl
        var mediaText = initialText
        if ("#EXT-X-STREAM-INF" in mediaText) {
            val variant = HlsPlaylistParser.pickHighestBandwidthVariant(mediaText, playlistUrl)
                ?: error("Не найден поток в HLS-плейлисте")
            resolvedUrl = variant
            mediaText = downloadClient.newCall(
                buildAuthorizedRequest(variant, settings, customHeaders).build()
            ).execute().use { r ->
                if (!r.isSuccessful) error("HTTP ${r.code}")
                r.body?.string().orEmpty()
            }
        }

        val segments = HlsPlaylistParser.parseSegments(mediaText, resolvedUrl)
        if (segments.isEmpty()) error("HLS-плейлист не содержит сегментов")

        val targetFile = File(item.filePath).apply { parentFile?.mkdirs() }
        val resumeIndex = if (targetFile.exists() && item.hlsSegmentsDone > 0 && item.hlsSegmentsDone < segments.size) {
            item.hlsSegmentsDone
        } else {
            if (item.hlsSegmentsDone == 0 && targetFile.exists()) targetFile.delete()
            0
        }

        var totalBytesWritten = if (targetFile.exists() && resumeIndex > 0) targetFile.length() else 0L
        var lastTickTime = System.currentTimeMillis()
        var lastTickBytes = totalBytesWritten
        var smoothedSpeed = 0L
        val keyCache = mutableMapOf<String, ByteArray>()

        FileOutputStream(targetFile, resumeIndex > 0).use { out ->
            for (idx in resumeIndex until segments.size) {
                val seg = segments[idx]
                val segBytes = downloadClient.newCall(
                    buildAuthorizedRequest(seg.url, settings, customHeaders).build()
                ).execute().use { sr ->
                    if (!sr.isSuccessful) error("HLS segment HTTP ${sr.code}")
                    sr.body?.bytes() ?: ByteArray(0)
                }

                val plainBytes = when (seg.keyMethod?.uppercase()) {
                    null, "NONE" -> segBytes
                    "AES-128" -> {
                        val keyUri = seg.keyUri ?: error("HLS AES-128 без URI ключа")
                        val keyBytes = keyCache.getOrPut(keyUri) {
                            downloadClient.newCall(
                                buildAuthorizedRequest(keyUri, settings, customHeaders).build()
                            ).execute().use { kr ->
                                if (!kr.isSuccessful) error("HLS key HTTP ${kr.code}")
                                kr.body?.bytes() ?: error("Пустой ключ HLS")
                            }
                        }
                        decryptAes128(segBytes, keyBytes, seg.ivHex, idx)
                    }
                    else -> error("DRM шифрование ${seg.keyMethod} не поддерживается для офлайн-скачивания")
                }

                out.write(plainBytes)
                totalBytesWritten += plainBytes.size

                val doneCount = idx + 1
                val avgSegSize = totalBytesWritten.toDouble() / doneCount.coerceAtLeast(1)
                val estTotal = (avgSegSize * segments.size).toLong()

                val now = System.currentTimeMillis()
                val dt = now - lastTickTime
                if (dt >= 400L || doneCount == segments.size) {
                    val deltaBytes = totalBytesWritten - lastTickBytes
                    val instantSpeed = if (dt > 0L) (deltaBytes * 1000L) / dt else 0L
                    smoothedSpeed = if (smoothedSpeed == 0L) instantSpeed else ((smoothedSpeed * 3 + instantSpeed) / 4)
                    lastTickTime = now
                    lastTickBytes = totalBytesWritten

                    downloadDao.updateHlsProgress(
                        id = item.id,
                        bytes = totalBytesWritten,
                        total = estTotal,
                        speed = smoothedSpeed,
                        segDone = doneCount,
                        segTotal = segments.size
                    )
                    updateProgressNotification(item.id, item.title, totalBytesWritten, estTotal, smoothedSpeed)
                }
            }
            out.flush()
        }
        downloadDao.updateHlsProgress(item.id, totalBytesWritten, totalBytesWritten, 0L, segments.size, segments.size)
    }

    private fun decryptAes128(data: ByteArray, key: ByteArray, ivHex: String?, seqIndex: Int): ByteArray {
        val ivBytes = ByteArray(16)
        if (!ivHex.isNullOrBlank()) {
            val padded = ivHex.padStart(32, '0').takeLast(32)
            for (i in 0 until 16) {
                ivBytes[i] = padded.substring(i * 2, i * 2 + 2).toInt(16).toByte()
            }
        } else {
            ivBytes[12] = ((seqIndex shr 24) and 0xFF).toByte()
            ivBytes[13] = ((seqIndex shr 16) and 0xFF).toByte()
            ivBytes[14] = ((seqIndex shr 8) and 0xFF).toByte()
            ivBytes[15] = (seqIndex and 0xFF).toByte()
        }
        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), IvParameterSpec(ivBytes))
        return cipher.doFinal(data)
    }

    private fun buildAuthorizedRequest(
        url: String,
        settings: AppSettings,
        customHeaders: Map<String, String>
    ): Request.Builder {
        val builder = Request.Builder().url(url).get()
        var hasUa = false
        customHeaders.forEach { (k, v) ->
            if (k.equals("User-Agent", ignoreCase = true)) hasUa = true
            builder.header(k, v)
        }
        if (!hasUa) {
            builder.header("User-Agent", TorrentParserClient.BROWSER_USER_AGENT)
        }
        val torrBase = normalizeBaseUrl(settings.activeTorrServerUrl)
        val (authEnabled, authLogin, authPass) = settings.effectiveTorrServerAuth()
        if (authEnabled &&
            authLogin.isNotBlank() &&
            torrBase.isNotBlank() &&
            url.startsWith(torrBase, ignoreCase = true)
        ) {
            val raw = "$authLogin:$authPass"
            val enc = Base64.encodeToString(raw.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
            builder.header("Authorization", "Basic $enc")
        }
        return builder
    }

    private fun buildUniqueFileName(title: String, ext: String): String {
        val clean = title
            .replace(Regex("""[\\/:*?"<>|]"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .ifBlank { "PrismVideo" }
            .take(80)
        val dir = downloadsDir()
        var candidate = if (clean.endsWith(".$ext", ignoreCase = true)) clean else "$clean.$ext"
        var index = 1
        while (File(dir, candidate).exists()) {
            val stem = clean.removeSuffix(".$ext")
            candidate = "$stem ($index).$ext"
            index++
        }
        return candidate
    }

    private fun computeUnmeteredState(): Boolean {
        val cm = connectivityManager ?: return true
        val net = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(net) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }

    private fun registerNetworkCallback() {
        val cm = connectivityManager ?: return
        runCatching {
            val req = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            cm.registerNetworkCallback(req, object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    refreshNetworkAndKick()
                }

                override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                    refreshNetworkAndKick()
                }

                override fun onLost(network: Network) {
                    refreshNetworkAndKick()
                }
            })
        }
    }

    private fun refreshNetworkAndKick() {
        isUnmeteredConnected = computeUnmeteredState()
        scope.launch {
            val list = downloadDao.getAll()
            val settings = settingsRepository.currentSettings()
            scheduleQueue(list, settings)
        }
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(
                CHANNEL_ID,
                "Загрузки видео",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Прогресс и завершение загрузок Prism"
                setSound(null, null)
            }
            notificationManager?.createNotificationChannel(ch)
        }
    }

    private fun notifIdFor(id: Long): Int = 41000 + (id % 10000).toInt()

    private fun updateProgressNotification(
        id: Long,
        title: String,
        bytes: Long,
        total: Long,
        speed: Long
    ) {
        val nm = notificationManager ?: return
        val progress = if (total > 0L) ((bytes * 100L) / total).toInt().coerceIn(0, 100) else 0
        val indeterminate = total <= 0L
        val text = buildString {
            append(TorrentTitleParser.formatBytes(bytes))
            if (total > 0L) append(" / ${TorrentTitleParser.formatBytes(total)}")
            if (speed > 0L) append(" • ↓ ${TorrentTitleParser.formatBytes(speed)}/с")
        }
        val notif = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(notificationSmallIconRes)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(100, progress, indeterminate)
            .build()
        runCatching { nm.notify(notifIdFor(id), notif) }
    }

    private fun showCompletedNotification(id: Long, title: String) {
        val nm = notificationManager ?: return
        val notif = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(notificationSmallIconRes)
            .setContentTitle(title)
            .setContentText("Загрузка завершена")
            .setAutoCancel(true)
            .build()
        runCatching { nm.notify(notifIdFor(id), notif) }
    }

    companion object {
        private const val CHANNEL_ID = "prism_downloads"
        private val SUPPORTED_EXTS = setOf("mp4", "mkv", "avi", "mov", "ts", "m4v", "webm")
    }
}
