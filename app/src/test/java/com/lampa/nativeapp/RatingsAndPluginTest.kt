package com.lampa.nativeapp

import com.lampa.nativeapp.data.remote.RatingsApi
import com.lampa.nativeapp.plugin.PluginBridgeParser
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RatingsAndPluginTest {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    @Test
    fun parseKinopoiskXml_extractsKpAndImdbRatings() {
        val xml = """
            <?xml version="1.0" encoding="WINDOWS-1251" standalone="yes"?>
            <rating>
              <kp_rating num_vote="1118203">9.08</kp_rating>
              <imdb_rating num_vote="1605126">8.6</imdb_rating>
            </rating>
        """.trimIndent()

        val (kp, imdb) = RatingsApi.parseKinopoiskRatingXml(xml)
        assertEquals("9.1", kp)
        assertEquals("8.6", imdb)
    }

    @Test
    fun parseKinopoiskXml_ignoresZeroOrInvalidRatings() {
        val xml = "<rating><kp_rating>0</kp_rating><imdb_rating>0.0</imdb_rating></rating>"
        val (kp, imdb) = RatingsApi.parseKinopoiskRatingXml(xml)
        assertNull(kp)
        assertNull(imdb)
    }

    @Test
    fun extractWikidataIds_readsP2603AndP345() {
        val payload = """
            {
              "entities": {
                "Q208263": {
                  "claims": {
                    "P2603": [{ "mainsnak": { "datavalue": { "value": "435" } } }],
                    "P345": [{ "mainsnak": { "datavalue": { "value": "tt0120689" } } }]
                  }
                }
              }
            }
        """.trimIndent()

        val (kpId, imdbId) = RatingsApi.extractWikidataIds(payload, "Q208263", json)
        assertEquals("435", kpId)
        assertEquals("tt0120689", imdbId)
    }

    @Test
    fun pluginBridgeParser_parsesActionsModalOptionsAndPlaylist() {
        val actions = PluginBridgeParser.parseActions(
            "movie_435",
            """[{"id":"act_1","title":"Онлайн"},{"id":"act_2","title":"Онлайн"},{"id":"act_3","title":"Торренты"}]""",
            json
        )
        assertEquals(2, actions.size)
        assertEquals("act_1", actions[0].id)
        assertEquals("Торренты", actions[1].title)

        val options = PluginBridgeParser.parseModalOptions(
            """[{"index":0,"title":"Озвучка HDRezka","subtitle":"1080p","selected":true},{"index":1,"title":"","separator":true},{"index":2,"title":"LostFilm"}]""",
            json
        )
        assertEquals(3, options.size)
        assertTrue(options[0].selected)
        assertTrue(options[1].isSeparator)
        assertEquals("LostFilm", options[2].title)

        val playlist = PluginBridgeParser.parsePlaylist(
            """[{"title":"Серия 1","url":"https://cdn.example/1.m3u8","season":1,"episode":1},{"title":"Битая","url":""}]""",
            json
        )
        assertEquals(1, playlist.size)
        assertEquals("Серия 1", playlist[0].title)
        assertEquals(1, playlist[0].episode)
    }

    @Test
    fun pluginBridgeParser_parsesSettingsAndContentRowsAndStrings() {
        val settings = PluginBridgeParser.parseSettings(
            """[{
                "id":"online_mod",
                "name":"Онлайн",
                "params":[
                    {"name":"online_balanser","title":"Балансер","description":"Источник","type":"select","value":"rezka","values":{"rezka":"HDRezka","kodik":"Kodik"}},
                    {"name":"online_hls","title":"HLS","type":"toggle","value":"true"}
                ]
            }]""",
            json
        )
        assertEquals(1, settings.size)
        assertEquals(2, settings[0].params.size)
        assertEquals("HDRezka", settings[0].params[0].values["rezka"])
        assertEquals("true", settings[0].params[1].value)

        val rows = PluginBridgeParser.parseContentRows(
            """[{"id":"top_custom","title":"Выбор плагина","items":[{"id":435,"title":"Зелёная миля","vote_average":8.6,"type":"movie"}]}]""",
            json
        )
        assertEquals(1, rows.size)
        assertEquals("plugin_top_custom", rows[0].id)
        assertEquals("Зелёная миля", rows[0].items[0].title)

        assertEquals("Головна", com.lampa.nativeapp.ui.i18n.stringsFor("uk").navHome)
        assertEquals("Home", com.lampa.nativeapp.ui.i18n.stringsFor("en").navHome)
        assertEquals("Главная", com.lampa.nativeapp.ui.i18n.stringsFor("ru").navHome)
    }

    @Test
    fun torrServerLiveStats_parsesProgressAndStatString() {
        val raw = """
            {
              "download_speed": 12582912.5,
              "active_peers": 14,
              "total_peers": 38,
              "connected_seeders": 9,
              "preloaded_bytes": 16777216,
              "preload_size": 33554432,
              "stat_string": "Torrent preload",
              "stat": 2
            }
        """.trimIndent()
        val obj = json.parseToJsonElement(raw) as kotlinx.serialization.json.JsonObject
        val stats = com.lampa.nativeapp.data.remote.TorrServerClient.parseLiveStats(obj)
        assertEquals(12582912L, stats.downloadSpeedBytesPerSec)
        assertEquals(14, stats.activePeers)
        assertEquals(38, stats.totalPeers)
        assertEquals(9, stats.connectedSeeders)
        assertEquals(16777216L, stats.preloadedBytes)
        assertEquals(33554432L, stats.preloadSize)
        assertEquals("Torrent preload", stats.statString)
        assertEquals(2, stats.statCode)
        assertEquals(50, stats.preloadPercent)
        assertEquals(0.5f, stats.preloadFraction, 0.001f)
    }
}
