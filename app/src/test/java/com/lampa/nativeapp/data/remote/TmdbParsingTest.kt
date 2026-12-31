package com.lampa.nativeapp.data.remote

import com.lampa.nativeapp.data.model.AppSettings
import com.lampa.nativeapp.data.model.MediaType
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TmdbParsingTest {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    @Test
    fun `imageUrl uses proxy when proxy_tmdb is enabled`() {
        val settings = AppSettings(
            useTmdbProxy = true,
            tmdbProxyImage = "https://proxy.example.com/"
        )
        val url = TmdbApi.imageUrl("/abc.jpg", "w500", settings)
        assertEquals("https://proxy.example.com/https://image.tmdb.org/t/p/w500/abc.jpg", url)
    }

    @Test
    fun `imageUrl returns direct tmdb url when proxy is disabled`() {
        val settings = AppSettings(useTmdbProxy = false)
        val url = TmdbApi.imageUrl("/abc.jpg", "w300", settings)
        assertEquals("https://image.tmdb.org/t/p/w300/abc.jpg", url)
    }

    @Test
    fun `parses tmdb movie array and filters unreleased when onlyReleased is true`() {
        val payload = """
            {
              "results": [
                {"id": 1, "title": "Released Movie", "release_date": "2020-05-01", "vote_average": 7.8},
                {"id": 2, "title": "Future Movie", "release_date": "2099-12-31", "vote_average": 0.0}
              ]
            }
        """.trimIndent()
        val obj = json.parseToJsonElement(payload).jsonObject
        val items = TmdbApi.parseResultsStatic(obj, MediaType.MOVIE, AppSettings(onlyReleased = true))
        assertEquals(1, items.size)
        assertEquals(1, items.first().id)
        assertEquals("Released Movie", items.first().title)
        assertTrue(items.first().voteAverage > 7.0)
    }
}
