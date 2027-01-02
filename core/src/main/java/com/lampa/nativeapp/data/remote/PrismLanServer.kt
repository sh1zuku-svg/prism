package com.lampa.nativeapp.data.remote

import com.lampa.nativeapp.data.model.MediaType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.Executors

data class LanPlayPayload(
    val url: String,
    val title: String,
    val cardId: Int = 0,
    val mediaType: MediaType = MediaType.MOVIE,
    val season: Int = 0,
    val episode: Int = 0,
    val torrHash: String = ""
)

interface PrismLanHandler {
    fun getStatus(): LanRemoteStatus
    fun onPlay(payload: LanPlayPayload)
    fun onRemoteCommand(action: String, value: Long)
    suspend fun onSyncExport(): String
    suspend fun onSyncImport(backupJson: String): Triple<Int, Int, Int>
}

/**
 * Lightweight embedded LAN HTTP/1.1 + UDP Discovery receiver (ports 8195/8196)
 * implementing the exact protocol consumed by [LanCastClient].
 */
class PrismLanServer(
    private val deviceName: String,
    private val handler: PrismLanHandler,
    private val httpPort: Int = DEFAULT_HTTP_PORT,
    private val discoveryPort: Int = DEFAULT_DISCOVERY_PORT,
    private val json: Json = Json { ignoreUnknownKeys = true; isLenient = true }
) {
    @Volatile
    private var serverSocket: ServerSocket? = null

    @Volatile
    private var discoverySocket: DatagramSocket? = null

    @Volatile
    private var scope: CoroutineScope? = null

    private var httpJob: Job? = null
    private var udpJob: Job? = null
    private val clientPool = Executors.newCachedThreadPool()

    var actualHttpPort: Int = httpPort
        private set

    var actualDiscoveryPort: Int = discoveryPort
        private set

    val isRunning: Boolean
        get() = serverSocket?.isClosed == false

    fun start() {
        if (isRunning) return
        val srv = ServerSocket(httpPort)
        serverSocket = srv
        actualHttpPort = srv.localPort

        val newScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        scope = newScope

        httpJob = newScope.launch {
            while (isActive && !srv.isClosed) {
                val client = runCatching { srv.accept() }.getOrNull() ?: break
                clientPool.execute { handleHttpClient(client) }
            }
        }

        if (discoveryPort >= 0) {
            runCatching {
                val udp = DatagramSocket(discoveryPort).apply {
                    broadcast = true
                    reuseAddress = true
                }
                discoverySocket = udp
                actualDiscoveryPort = udp.localPort
                udpJob = newScope.launch {
                    val buf = ByteArray(1024)
                    while (isActive && !udp.isClosed) {
                        val packet = DatagramPacket(buf, buf.size)
                        val received = runCatching { udp.receive(packet) }.isSuccess
                        if (!received) break
                        val msg = String(packet.data, 0, packet.length, Charsets.UTF_8).trim()
                        if (msg == "PRISM_DISCOVER") {
                            val reply = buildJsonObject {
                                put("app", "PrismDesktop")
                                put("name", deviceName)
                                put("port", actualHttpPort)
                                put("platform", "android_tv")
                            }.toString().toByteArray(Charsets.UTF_8)
                            val respPacket = DatagramPacket(
                                reply,
                                reply.size,
                                packet.address,
                                packet.port
                            )
                            runCatching { udp.send(respPacket) }
                        }
                    }
                }
            }
        }
    }

    fun stop() {
        runCatching { serverSocket?.close() }
        runCatching { discoverySocket?.close() }
        serverSocket = null
        discoverySocket = null
        httpJob?.cancel()
        udpJob?.cancel()
        scope?.cancel()
        scope = null
    }

    private fun handleHttpClient(socket: Socket) {
        socket.use { sock ->
            sock.soTimeout = 10_000
            val input = BufferedInputStream(sock.getInputStream())
            val output = sock.getOutputStream()

            val headerBytes = readUntilHeaderEnd(input) ?: return
            val headerText = headerBytes.toString(Charsets.UTF_8)
            val lines = headerText.split("\r\n")
            val requestLine = lines.firstOrNull().orEmpty().trim()
            if (requestLine.isBlank()) return

            val parts = requestLine.split(" ")
            val method = parts.getOrNull(0)?.uppercase().orEmpty()
            val rawPath = parts.getOrNull(1).orEmpty()
            val path = rawPath.substringBefore('?')

            val headers = mutableMapOf<String, String>()
            for (i in 1 until lines.size) {
                val line = lines[i]
                val colon = line.indexOf(':')
                if (colon > 0) {
                    headers[line.substring(0, colon).trim().lowercase()] =
                        line.substring(colon + 1).trim()
                }
            }

            val contentLength = headers["content-length"]?.toIntOrNull()?.coerceIn(0, MAX_BODY_BYTES) ?: 0
            val bodyBytes = ByteArray(contentLength)
            var readTotal = 0
            while (readTotal < contentLength) {
                val n = input.read(bodyBytes, readTotal, contentLength - readTotal)
                if (n <= 0) break
                readTotal += n
            }
            val body = String(bodyBytes, 0, readTotal, Charsets.UTF_8)

            val (statusCode, responseBody) = dispatch(method, path, body)
            val respBytes = responseBody.toByteArray(Charsets.UTF_8)
            val statusReason = when (statusCode) {
                200 -> "OK"
                400 -> "Bad Request"
                404 -> "Not Found"
                else -> "Internal Server Error"
            }
            val respHeaders = buildString {
                append("HTTP/1.1 ").append(statusCode).append(' ').append(statusReason).append("\r\n")
                append("Content-Type: application/json; charset=utf-8\r\n")
                append("Content-Length: ").append(respBytes.size).append("\r\n")
                append("Connection: close\r\n")
                append("\r\n")
            }.toByteArray(Charsets.UTF_8)

            output.write(respHeaders)
            output.write(respBytes)
            output.flush()
        }
    }

    private fun readUntilHeaderEnd(input: BufferedInputStream): ByteArray? {
        val out = ByteArrayOutputStream()
        var matched = 0
        while (out.size() < 32_768) {
            val b = input.read()
            if (b == -1) return null
            out.write(b)
            matched = when {
                matched == 0 && b == '\r'.code -> 1
                matched == 1 && b == '\n'.code -> 2
                matched == 2 && b == '\r'.code -> 3
                matched == 3 && b == '\n'.code -> 4
                b == '\r'.code -> 1
                else -> 0
            }
            if (matched == 4) break
        }
        return out.toByteArray()
    }

    private fun dispatch(method: String, path: String, body: String): Pair<Int, String> {
        return runCatching {
            when {
                method == "GET" && path == "/ping" -> {
                    200 to buildJsonObject {
                        put("app", "PrismDesktop")
                        put("port", actualHttpPort)
                        put("name", deviceName)
                        put("platform", "android_tv")
                    }.toString()
                }

                method == "GET" && path == "/status" -> {
                    val s = handler.getStatus()
                    200 to buildJsonObject {
                        put("active", s.active)
                        put("playing", s.playing)
                        put("paused", s.paused)
                        put("title", s.title)
                        put("positionMs", s.positionMs)
                        put("durationMs", s.durationMs)
                        put("volume", s.volume)
                    }.toString()
                }

                method == "POST" && path == "/play" -> {
                    val obj: JsonObject = json.parseToJsonElement(body).jsonObject
                    val url = obj["url"]?.jsonPrimitive?.content.orEmpty().trim()
                    if (url.isBlank()) {
                        return@runCatching 400 to """{"ok":false,"error":"Missing url"}"""
                    }
                    val typeStr = obj["mediaType"]?.jsonPrimitive?.content.orEmpty()
                    val mType = if (typeStr.equals(MediaType.TV.apiValue, ignoreCase = true)) {
                        MediaType.TV
                    } else {
                        MediaType.MOVIE
                    }
                    val payload = LanPlayPayload(
                        url = url,
                        title = obj["title"]?.jsonPrimitive?.content.orEmpty().ifBlank { "Видео" },
                        cardId = obj["cardId"]?.jsonPrimitive?.intOrNull ?: 0,
                        mediaType = mType,
                        season = obj["season"]?.jsonPrimitive?.intOrNull ?: 0,
                        episode = obj["episode"]?.jsonPrimitive?.intOrNull ?: 0,
                        torrHash = obj["torrHash"]?.jsonPrimitive?.content.orEmpty()
                    )
                    handler.onPlay(payload)
                    200 to """{"ok":true}"""
                }

                method == "POST" && path == "/remote" -> {
                    val obj = json.parseToJsonElement(body).jsonObject
                    val action = obj["action"]?.jsonPrimitive?.content.orEmpty().trim()
                    if (action.isBlank()) {
                        return@runCatching 400 to """{"ok":false,"error":"Missing action"}"""
                    }
                    val value = obj["value"]?.jsonPrimitive?.longOrNull ?: 0L
                    handler.onRemoteCommand(action, value)
                    200 to """{"ok":true}"""
                }

                method == "GET" && path == "/sync/export" -> {
                    val backup = runBlocking { handler.onSyncExport() }
                    200 to backup
                }

                method == "POST" && path == "/sync/import" -> {
                    if (body.isBlank()) {
                        return@runCatching 400 to """{"ok":false,"error":"Empty backup"}"""
                    }
                    val (b, t, p) = runBlocking { handler.onSyncImport(body) }
                    200 to buildJsonObject {
                        put("ok", true)
                        put("bookmarks", b)
                        put("timelines", t)
                        put("plugins", p)
                    }.toString()
                }

                else -> 404 to """{"ok":false,"error":"Not found"}"""
            }
        }.getOrElse { err ->
            500 to buildJsonObject {
                put("ok", false)
                put("error", err.localizedMessage ?: "Server error")
            }.toString()
        }
    }

    companion object {
        const val DEFAULT_HTTP_PORT = 8195
        const val DEFAULT_DISCOVERY_PORT = 8196
        private const val MAX_BODY_BYTES = 8 * 1024 * 1024

        fun localIpv4Addresses(): List<String> = runCatching {
            NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
                .filter { !it.isLoopback && it.isUp }
                .flatMap { it.inetAddresses.toList() }
                .filterIsInstance<Inet4Address>()
                .mapNotNull { it.hostAddress }
                .distinct()
        }.getOrDefault(emptyList())
    }
}
