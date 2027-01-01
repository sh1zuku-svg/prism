package com.lampa.nativeapp.data.remote

import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TorrentParserClientTest {

    @Test
    fun `normalizeBaseUrl defaults public domains to https and local IPs or ports to http`() {
        assertEquals("https://jac.red", normalizeBaseUrl("jac.red"))
        assertEquals("https://jac-red.ru", normalizeBaseUrl("jac-red.ru/"))
        assertEquals("https://jac.red", normalizeBaseUrl("jacred.xyz"))
        assertEquals("http://192.168.1.10:9117", normalizeBaseUrl("192.168.1.10:9117"))
        assertEquals("http://localhost:8090", normalizeBaseUrl("localhost:8090/"))
        assertEquals("http://jac.red", normalizeBaseUrl("http://jac.red/"))
    }

    @Test
    fun `toggleSchemeFallback swaps http and https for remote domains but skips local hosts`() {
        assertEquals("https://jac.red", TorrentParserClient.toggleSchemeFallback("http://jac.red"))
        assertEquals("http://jac.red", TorrentParserClient.toggleSchemeFallback("https://jac.red"))
        assertNull(TorrentParserClient.toggleSchemeFallback("http://192.168.1.5:9117"))
        assertNull(TorrentParserClient.toggleSchemeFallback("http://localhost:9117"))
    }

    @Test
    fun `buildJackettUrl omits title and category filters during manual clarification`() {
        val movie = com.lampa.nativeapp.data.model.MediaItem(
            id = 603,
            title = "Матрица",
            originalTitle = "The Matrix",
            releaseDate = "1999-03-30",
            mediaType = com.lampa.nativeapp.data.model.MediaType.MOVIE
        )
        val regular = TorrentParserClient.buildJackettUrl("https://jac.red", "all", "", "Матрица", movie, clarification = false)
        assertTrue(regular.contains("&title="))
        assertTrue(regular.contains("&year=1999"))
        assertTrue(regular.contains("&Category[]=2000"))

        val clarified = TorrentParserClient.buildJackettUrl("https://jac.red", "all", "", "Матрица 4K", movie, clarification = true)
        assertFalse(clarified.contains("&title="))
        assertFalse(clarified.contains("&Category[]="))
        assertTrue(clarified.contains("Query=%D0%9C%D0%B0%D1%82%D1%80%D0%B8%D1%86%D0%B0+4K"))
    }

    @Test
    fun `jackett presets include verified public servers with valid URLs`() {
        assertTrue(TorrentParserClient.JACKETT_PRESETS.size >= 5)
        val combo = TorrentParserClient.JACKETT_PRESETS.first()
        assertEquals("https://jac-red.ru", combo.primaryUrl)
        assertEquals("https://jac.red", combo.secondaryUrl)
    }

    @Test
    fun `mockwebserver verifies Jackett browser User-Agent and JSON Results parsing`() {
        val server = MockWebServer()
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(
                    """
                    {
                      "Results": [
                        {
                          "Title": "The Matrix 1999 2160p UHD BDRemux HDR",
                          "Tracker": "rutor",
                          "Size": 53687091200,
                          "Seeders": 42,
                          "Peers": 7,
                          "MagnetUri": "magnet:?xt=urn:btih:0123456789abcdef0123456789abcdef01234567",
                          "PublishDate": "2026-01-01T00:00:00Z"
                        }
                      ]
                    }
                    """.trimIndent()
                )
        )
        server.start()
        try {
            val client = OkHttpClient()
            val req = okhttp3.Request.Builder()
                .url(server.url("/api/v2.0/indexers/all/results?apikey=&Query=Matrix"))
                .header("User-Agent", TorrentParserClient.BROWSER_USER_AGENT)
                .build()
            val body = client.newCall(req).execute().use { it.body!!.string() }
            val recorded = server.takeRequest()
            assertTrue(recorded.getHeader("User-Agent")!!.contains("Chrome/"))

            val json = Json { ignoreUnknownKeys = true; isLenient = true }
            val obj = json.parseToJsonElement(body).asObjectOrNull()!!
            val results = obj["Results"].asArrayOrNull()!!
            assertEquals(1, results.size)
            assertEquals("rutor", results[0].asObjectOrNull()?.get("Tracker").asStringOrNull())
        } finally {
            server.shutdown()
        }
    }
}
