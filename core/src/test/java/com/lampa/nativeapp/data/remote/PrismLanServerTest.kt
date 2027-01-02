package com.lampa.nativeapp.data.remote

import com.lampa.nativeapp.data.model.MediaType
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.util.concurrent.CopyOnWriteArrayList

class PrismLanServerTest {

    @Test
    fun `http endpoints and udp discovery match LanCastClient protocol`() {
        val played = CopyOnWriteArrayList<LanPlayPayload>()
        val commands = CopyOnWriteArrayList<Pair<String, Long>>()

        val server = PrismLanServer(
            deviceName = "Test TV",
            httpPort = 0,
            discoveryPort = 0,
            handler = object : PrismLanHandler {
                override fun getStatus(): LanRemoteStatus = LanRemoteStatus(
                    active = true,
                    playing = true,
                    paused = false,
                    title = "Interstellar",
                    positionMs = 12_000L,
                    durationMs = 600_000L,
                    volume = 80
                )

                override fun onPlay(payload: LanPlayPayload) {
                    played += payload
                }

                override fun onRemoteCommand(action: String, value: Long) {
                    commands += action to value
                }

                override suspend fun onSyncExport(): String = """{"version":2,"bookmarks":[]}"""

                override suspend fun onSyncImport(backupJson: String): Triple<Int, Int, Int> =
                    Triple(5, 3, 1)
            }
        )

        try {
            server.start()
            val port = server.actualHttpPort
            val udpPort = server.actualDiscoveryPort
            assertTrue(server.isRunning)
            assertTrue(port > 0)

            val client = OkHttpClient()
            val baseUrl = "http://127.0.0.1:$port"

            // 1. GET /ping
            client.newCall(Request.Builder().url("$baseUrl/ping").get().build()).execute().use { resp ->
                assertEquals(200, resp.code)
                val obj = Json.parseToJsonElement(resp.body!!.string()).jsonObject
                assertEquals("PrismDesktop", obj["app"]?.jsonPrimitive?.content)
                assertEquals("Test TV", obj["name"]?.jsonPrimitive?.content)
                assertEquals(port, obj["port"]?.jsonPrimitive?.intOrNull)
            }

            // 2. GET /status
            client.newCall(Request.Builder().url("$baseUrl/status").get().build()).execute().use { resp ->
                assertEquals(200, resp.code)
                val obj = Json.parseToJsonElement(resp.body!!.string()).jsonObject
                assertTrue(obj["active"]?.jsonPrimitive?.booleanOrNull == true)
                assertEquals("Interstellar", obj["title"]?.jsonPrimitive?.content)
                assertEquals(80, obj["volume"]?.jsonPrimitive?.intOrNull)
            }

            // 3. POST /play
            val playBody = """{"url":"http://10.0.0.5:8090/stream","title":"Dune","cardId":42,"mediaType":"tv","season":1,"episode":2,"torrHash":"abc"}"""
                .toRequestBody("application/json; charset=utf-8".toMediaType())
            client.newCall(Request.Builder().url("$baseUrl/play").post(playBody).build()).execute().use { resp ->
                assertEquals(200, resp.code)
            }
            assertEquals(1, played.size)
            assertEquals("Dune", played[0].title)
            assertEquals(MediaType.TV, played[0].mediaType)
            assertEquals(2, played[0].episode)
            assertEquals("abc", played[0].torrHash)

            // 4. POST /remote
            val remoteBody = """{"action":"seek","value":-15000}"""
                .toRequestBody("application/json; charset=utf-8".toMediaType())
            client.newCall(Request.Builder().url("$baseUrl/remote").post(remoteBody).build()).execute().use { resp ->
                assertEquals(200, resp.code)
            }
            assertEquals("seek" to -15000L, commands[0])

            // 5. GET /sync/export & POST /sync/import
            client.newCall(Request.Builder().url("$baseUrl/sync/export").get().build()).execute().use { resp ->
                assertEquals(200, resp.code)
                assertTrue(resp.body!!.string().contains("bookmarks"))
            }
            val syncBody = """{"version":2}""".toRequestBody("application/json; charset=utf-8".toMediaType())
            client.newCall(Request.Builder().url("$baseUrl/sync/import").post(syncBody).build()).execute().use { resp ->
                assertEquals(200, resp.code)
                val obj = Json.parseToJsonElement(resp.body!!.string()).jsonObject
                assertTrue(obj["ok"]?.jsonPrimitive?.booleanOrNull == true)
                assertEquals(5, obj["bookmarks"]?.jsonPrimitive?.intOrNull)
                assertEquals(3, obj["timelines"]?.jsonPrimitive?.intOrNull)
                assertEquals(1, obj["plugins"]?.jsonPrimitive?.intOrNull)
            }

            // 6. UDP PRISM_DISCOVER
            DatagramSocket().use { udpClient ->
                udpClient.soTimeout = 1500
                val probe = "PRISM_DISCOVER".toByteArray(Charsets.UTF_8)
                udpClient.send(
                    DatagramPacket(probe, probe.size, InetAddress.getByName("127.0.0.1"), udpPort)
                )
                val buf = ByteArray(1024)
                val reply = DatagramPacket(buf, buf.size)
                udpClient.receive(reply)
                val obj = Json.parseToJsonElement(String(reply.data, 0, reply.length, Charsets.UTF_8)).jsonObject
                assertEquals("PrismDesktop", obj["app"]?.jsonPrimitive?.content)
                assertEquals(port, obj["port"]?.jsonPrimitive?.intOrNull)
            }
        } finally {
            server.stop()
        }
    }

    @Test
    fun `web remote root and index return html containing PRISM and remote endpoint`() {
        val server = PrismLanServer(
            deviceName = "Living Room TV",
            httpPort = 0,
            discoveryPort = -1,
            handler = object : PrismLanHandler {
                override fun getStatus(): LanRemoteStatus = LanRemoteStatus()
                override fun onPlay(payload: LanPlayPayload) {}
                override fun onRemoteCommand(action: String, value: Long) {}
                override suspend fun onSyncExport(): String = "{}"
                override suspend fun onSyncImport(backupJson: String): Triple<Int, Int, Int> = Triple(0, 0, 0)
            }
        )

        try {
            server.start()
            val port = server.actualHttpPort
            val client = OkHttpClient()
            val baseUrl = "http://127.0.0.1:$port"

            listOf("/", "/index.html").forEach { path ->
                client.newCall(Request.Builder().url("$baseUrl$path").get().build()).execute().use { resp ->
                    assertEquals(200, resp.code)
                    val contentType = resp.header("Content-Type").orEmpty()
                    assertTrue("Expected text/html for $path, got $contentType", contentType.startsWith("text/html"))
                    val html = resp.body!!.string()
                    assertTrue(html.contains("PRISM"))
                    assertTrue(html.contains("/remote"))
                    assertTrue(html.contains("Living Room TV"))
                }
            }
        } finally {
            server.stop()
        }
    }
}
