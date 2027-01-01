package com.lampa.nativeapp.data.remote

import com.lampa.nativeapp.data.model.MediaType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.SocketTimeoutException
import java.util.concurrent.TimeUnit

data class LanDesktopTarget(
    val ip: String,
    val port: Int,
    val name: String
)

data class LanRemoteStatus(
    val active: Boolean = false,
    val playing: Boolean = false,
    val paused: Boolean = false,
    val title: String = "",
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val volume: Int = 100
)

data class LanSyncResult(
    val ok: Boolean,
    val importedBookmarks: Int = 0,
    val importedTimelines: Int = 0,
    val importedPlugins: Int = 0,
    val error: String = ""
)

object LanCastClient {
    private const val DISCOVERY_PORT = 8196

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(3, TimeUnit.SECONDS)
            .writeTimeout(5, TimeUnit.SECONDS)
            .readTimeout(6, TimeUnit.SECONDS)
            .build()
    }

    suspend fun discoverDesktops(timeoutMs: Int = 1400): List<LanDesktopTarget> = withContext(Dispatchers.IO) {
        val found = linkedMapOf<String, LanDesktopTarget>()
        var socket: DatagramSocket? = null
        try {
            socket = DatagramSocket().apply {
                broadcast = true
                soTimeout = 350
            }
            val probe = "PRISM_DISCOVER".toByteArray(Charsets.UTF_8)
            val broadcastAddr = InetAddress.getByName("255.255.255.255")
            socket.send(DatagramPacket(probe, probe.size, broadcastAddr, DISCOVERY_PORT))

            val deadline = System.currentTimeMillis() + timeoutMs
            val buf = ByteArray(1024)
            while (System.currentTimeMillis() < deadline) {
                try {
                    val resp = DatagramPacket(buf, buf.size)
                    socket.receive(resp)
                    val text = String(resp.data, 0, resp.length, Charsets.UTF_8).trim()
                    val obj = Json.parseToJsonElement(text).jsonObject
                    if (obj["app"]?.jsonPrimitive?.content == "PrismDesktop") {
                        val ip = resp.address.hostAddress ?: continue
                        val name = obj["name"]?.jsonPrimitive?.content ?: ip
                        val port = obj["port"]?.jsonPrimitive?.intOrNull ?: 8195
                        found[ip] = LanDesktopTarget(ip, port, name)
                    }
                } catch (_: SocketTimeoutException) {
                }
            }
        } catch (_: Throwable) {
        } finally {
            runCatching { socket?.close() }
        }
        found.values.toList()
    }

    suspend fun pingDesktop(ip: String, port: Int = 8195): LanDesktopTarget? = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder().url("http://$ip:$port/ping").get().build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val obj = Json.parseToJsonElement(resp.body?.string().orEmpty()).jsonObject
                if (obj["app"]?.jsonPrimitive?.content != "PrismDesktop") return@use null
                LanDesktopTarget(
                    ip = ip,
                    port = obj["port"]?.jsonPrimitive?.intOrNull ?: port,
                    name = obj["name"]?.jsonPrimitive?.content ?: ip
                )
            }
        }.getOrNull()
    }

    suspend fun sendToDesktop(
        ip: String,
        port: Int,
        url: String,
        title: String,
        cardId: Int,
        mediaType: MediaType,
        season: Int,
        episode: Int,
        torrHash: String
    ): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val jsonBody = JSONObject().apply {
                put("url", url)
                put("title", title)
                put("cardId", cardId)
                put("mediaType", mediaType.apiValue)
                put("season", season)
                put("episode", episode)
                put("torrHash", torrHash)
            }.toString()
            val req = Request.Builder()
                .url("http://$ip:$port/play")
                .post(jsonBody.toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()
            client.newCall(req).execute().use { it.isSuccessful }
        }.getOrDefault(false)
    }

    suspend fun fetchRemoteStatus(ip: String, port: Int): LanRemoteStatus? = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder().url("http://$ip:$port/status").get().build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val obj = Json.parseToJsonElement(resp.body?.string().orEmpty()).jsonObject
                LanRemoteStatus(
                    active = obj["active"]?.jsonPrimitive?.booleanOrNull ?: false,
                    playing = obj["playing"]?.jsonPrimitive?.booleanOrNull ?: false,
                    paused = obj["paused"]?.jsonPrimitive?.booleanOrNull ?: false,
                    title = obj["title"]?.jsonPrimitive?.content.orEmpty(),
                    positionMs = obj["positionMs"]?.jsonPrimitive?.longOrNull ?: 0L,
                    durationMs = obj["durationMs"]?.jsonPrimitive?.longOrNull ?: 0L,
                    volume = obj["volume"]?.jsonPrimitive?.intOrNull ?: 100
                )
            }
        }.getOrNull()
    }

    suspend fun sendRemoteCommand(
        ip: String,
        port: Int,
        action: String,
        value: Long = 0L
    ): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val jsonBody = JSONObject().apply {
                put("action", action)
                put("value", value)
            }.toString()
            val req = Request.Builder()
                .url("http://$ip:$port/remote")
                .post(jsonBody.toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()
            client.newCall(req).execute().use { it.isSuccessful }
        }.getOrDefault(false)
    }

    suspend fun pullBackupFromDesktop(ip: String, port: Int): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder().url("http://$ip:$port/sync/export").get().build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("Desktop HTTP ${resp.code}")
                resp.body?.string()?.takeIf { it.isNotBlank() } ?: error("Пустой ответ от ПК")
            }
        }
    }

    suspend fun pushBackupToDesktop(ip: String, port: Int, backupJson: String): LanSyncResult = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder()
                .url("http://$ip:$port/sync/import")
                .post(backupJson.toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()
            client.newCall(req).execute().use { resp ->
                val text = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return@use LanSyncResult(ok = false, error = "Desktop HTTP ${resp.code}")
                }
                val obj = runCatching { Json.parseToJsonElement(text).jsonObject }.getOrNull()
                LanSyncResult(
                    ok = obj?.get("ok")?.jsonPrimitive?.booleanOrNull ?: true,
                    importedBookmarks = obj?.get("bookmarks")?.jsonPrimitive?.intOrNull ?: 0,
                    importedTimelines = obj?.get("timelines")?.jsonPrimitive?.intOrNull ?: 0,
                    importedPlugins = obj?.get("plugins")?.jsonPrimitive?.intOrNull ?: 0
                )
            }
        }.getOrElse { LanSyncResult(ok = false, error = it.localizedMessage ?: "Ошибка сети") }
    }
}
