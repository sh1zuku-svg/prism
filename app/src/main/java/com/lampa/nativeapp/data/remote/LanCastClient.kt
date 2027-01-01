package com.lampa.nativeapp.data.remote

import com.lampa.nativeapp.data.model.MediaType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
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

object LanCastClient {
    private const val DISCOVERY_PORT = 8196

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
                    // keep waiting until deadline
                }
            }
        } catch (_: Throwable) {
        } finally {
            runCatching { socket?.close() }
        }
        found.values.toList()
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
            val client = OkHttpClient.Builder()
                .connectTimeout(3, TimeUnit.SECONDS)
                .writeTimeout(3, TimeUnit.SECONDS)
                .readTimeout(4, TimeUnit.SECONDS)
                .build()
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
}
