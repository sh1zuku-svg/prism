package com.lampa.nativeapp.data.remote

import com.lampa.nativeapp.data.model.AppSettings
import com.lampa.nativeapp.data.model.MediaType
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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

    @Test
    fun `null name field does not misclassify movie as TV and JsonNull fields do not crash`() {
        val payload = """
            {
              "results": [
                {
                  "id": 42,
                  "title": "Movie With Nulls",
                  "name": null,
                  "first_air_date": null,
                  "overview": null,
                  "genre_ids": null,
                  "poster_path": null,
                  "vote_average": 8.2
                }
              ]
            }
        """.trimIndent()
        val obj = json.parseToJsonElement(payload).jsonObject
        val items = TmdbApi.parseResultsStatic(obj, MediaType.MOVIE, AppSettings())
        assertEquals(1, items.size)
        assertEquals(MediaType.MOVIE, items.first().mediaType)
        assertEquals("", items.first().overview)
        assertNull(items.first().posterPath)
    }

    @Test
    fun `json helpers safely handle JsonNull and escaping`() {
        val obj = json.parseToJsonElement("""{"a": null, "b": "hello", "arr": null}""").jsonObject
        assertNull(obj["a"].asStringOrNull())
        assertNull(obj["arr"].asArrayOrNull())
        assertEquals("hello", obj["b"].asStringOrNull())
        assertEquals("line1\\nline2\\\"quote\\\"", "line1\nline2\"quote\"".escapeJson())
    }
}
