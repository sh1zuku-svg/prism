package com.lampa.nativeapp

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import com.lampa.nativeapp.data.local.BookmarkEntity
import com.lampa.nativeapp.data.local.PluginEntity
import com.lampa.nativeapp.data.local.PrismBackupCodec
import com.lampa.nativeapp.data.local.TimelineEntity
import com.lampa.nativeapp.data.model.AppSettings
import com.lampa.nativeapp.data.model.TorrServerProfile
import com.lampa.nativeapp.data.remote.DlnaCastClient
import com.lampa.nativeapp.data.remote.TorrentTitleParser
import com.lampa.nativeapp.data.remote.TrackerSyncClient
import com.lampa.nativeapp.player.CleanGainAudioProcessor
import com.lampa.nativeapp.player.SubtitleSyncHelper
import com.lampa.nativeapp.ui.i18n.stringsFor
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class PrismV160FeaturesTest {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    @Test
    fun nightModeDrc_liftsQuietDialogueAndSoftLimitsPeaks() {
        val processor = CleanGainAudioProcessor()
        processor.configure(AudioProcessor.AudioFormat(48000, 1, C.ENCODING_PCM_16BIT))
        processor.flush()
        processor.boostDb = 0f
        processor.nightModeEnabled = true

        // Feed quiet 0.05 FS speech samples so envelope ramps up
        val samples = 200
        val input = ByteBuffer.allocateDirect(samples * 2).order(ByteOrder.nativeOrder())
        repeat(samples) {
            input.putShort(1600)
        }
        input.flip()

        processor.queueInput(input)
        val out = processor.getOutput().order(ByteOrder.nativeOrder())
        var lastSample = 0
        while (out.hasRemaining()) {
            lastSample = out.getShort().toInt()
        }
        assertTrue("Expected DRC night mode to lift quiet dialogue above 1600, got $lastSample", lastSample > 1900)
    }

    @Test
    fun subtitleSyncHelper_shiftsSrtAndVttTimestampsAccurately() {
        val srt = """
            1
            00:00:02,500 --> 00:00:05,000
            Привет, мир!

            2
            00:01:00,000 --> 00:01:02,100
            Вторая строка
        """.trimIndent()

        val plus = SubtitleSyncHelper.shiftSubtitleText(srt, 1500L)
        assertTrue(plus.contains("00:00:04,000 --> 00:00:06,500"))
        assertTrue(plus.contains("00:01:01,500 --> 00:01:03,600"))

        val clamped = SubtitleSyncHelper.shiftSubtitleText(srt, -5000L)
        assertTrue(clamped.contains("00:00:00,000 --> 00:00:00,000"))
        assertTrue(clamped.contains("00:00:55,000 --> 00:00:57,100"))

        val vtt = "WEBVTT\n\n00:05.250 --> 00:08.500\nLine"
        val shiftedVtt = SubtitleSyncHelper.shiftSubtitleText(vtt, 500L)
        assertTrue(shiftedVtt.contains("00:05.750 --> 00:09.000"))
    }

    @Test
    fun prismBackupCodec_parsesDesktopPascalCaseAndComputesStats() {
        val desktopJson = """
            {
              "Version": 1,
              "SourcePlatform": "desktop",
              "Bookmarks": [
                { "CardId": 435, "BookmarkType": "book", "MediaType": "movie", "Title": "Green Mile" }
              ],
              "Timelines": [
                { "TimelineKey": "movie_435", "CardId": 435, "MediaType": "movie", "Season": 0, "Episode": 0, "PositionMs": 5400000, "DurationMs": 6000000, "Percent": 90, "UpdatedAt": 1700000000000 },
                { "TimelineKey": "tv_100_s1_e1", "CardId": 100, "MediaType": "tv", "Season": 1, "Episode": 1, "PositionMs": 2400000, "DurationMs": 2500000, "Percent": 96, "UpdatedAt": 1700000001000 }
              ],
              "Plugins": [
                { "Url": "https://example.com/plugin.js", "Name": "TestPlugin", "Enabled": true }
              ],
              "SearchHistory": ["Интерстеллар"]
            }
        """.trimIndent()

        val parsed = PrismBackupCodec.parseFlexible(desktopJson, json)
        assertEquals("desktop", parsed.sourcePlatform)
        assertEquals(1, parsed.bookmarks.size)
        assertEquals("Green Mile", parsed.bookmarks[0].title)
        assertEquals(2, parsed.timelines.size)
        assertEquals(1, parsed.plugins.size)
        assertEquals("TestPlugin", parsed.plugins[0].name)
        assertEquals(listOf("Интерстеллар"), parsed.searchHistory)

        val roundtrip = PrismBackupCodec.encodeUnifiedJson(
            settings = AppSettings(),
            plugins = listOf(PluginEntity("https://example.com/plugin.js", "TestPlugin", true)),
            bookmarks = parsed.bookmarks,
            timelines = parsed.timelines,
            searchHistory = parsed.searchHistory,
            json = json
        )
        val parsedBack = PrismBackupCodec.parseFlexible(roundtrip, json)
        assertEquals("android", parsedBack.sourcePlatform)
        assertEquals(1, parsedBack.bookmarks.size)
        assertEquals(2, parsedBack.timelines.size)

        val stats = PrismBackupCodec.computeStats(parsed.bookmarks, parsed.timelines)
        assertEquals(7_800_000L, stats.totalWatchedMs)
        assertEquals(1, stats.completedMovies)
        assertEquals(1, stats.completedEpisodes)
        assertEquals(1, stats.bookmarksCount)
    }

    @Test
    fun aniSkipAndDlnaAndCamRipAndProfiles_workAsExpected() {
        val aniJson = """
            {"found":true,"results":[{"skipType":"op","interval":{"startTime":84.5,"endTime":174.0}},{"skipType":"ed","interval":{"startTime":1300.0,"endTime":1390.0}}]}
        """.trimIndent()
        val intervals = TrackerSyncClient.parseAniSkipJson(aniJson, json)
        assertEquals(2, intervals.size)
        assertEquals(84500L, intervals[0].startMs)
        assertEquals("OP", intervals[0].labelKey)

        val dlnaXml = """
            <root><device><friendlyName>LG OLED C3</friendlyName><serviceList>
              <service><serviceType>urn:schemas-upnp-org:service:AVTransport:1</serviceType><controlURL>/upnp/control/AVTransport</controlURL></service>
            </serviceList></device></root>
        """.trimIndent()
        val dev = DlnaCastClient.parseDeviceXml("http://192.168.1.50:1901/desc.xml", dlnaXml)
        assertNotNull(dev)
        assertEquals("LG OLED C3", dev?.friendlyName)
        assertEquals("http://192.168.1.50:1901/upnp/control/AVTransport", dev?.controlUrl)

        assertTrue(TorrentTitleParser.parse("Movie 2026 HDCAMRip 720p").isCamRip)
        assertFalse(TorrentTitleParser.parse("Movie 2026 1080p BluRay Дубляж").isCamRip)

        val s = AppSettings(
            torrserverUrl = "http://127.0.0.1:8090",
            torrserverProfiles = listOf(TorrServerProfile("vps", "VPS", "http://10.0.0.5:8090/", true, "u", "p")),
            activeTorrServerProfileId = "vps"
        )
        assertEquals("http://10.0.0.5:8090", s.activeTorrServerUrl)
        assertEquals(Triple(true, "u", "p"), s.effectiveTorrServerAuth())

        assertEquals("Таймер сна", stringsFor("ru").sleepTimerTitle)
        assertEquals("Таймер сну", stringsFor("uk").sleepTimerTitle)
        assertEquals("Sleep Timer", stringsFor("en").sleepTimerTitle)
    }

    @Test
    fun stage2SharedFilterAndPlayerHelpers_workCorrectly() {
        val cam = com.lampa.nativeapp.data.model.TorrentResult(
            title = "Film 2026 HDCAMRip",
            tracker = "Rutor",
            sizeBytes = 2_000_000_000L,
            sizeFormatted = "2 GB",
            seeders = 150,
            peers = 20,
            magnetUri = "magnet:?xt=urn:btih:111",
            hash = "111",
            parsed = TorrentTitleParser.parse("Film 2026 HDCAMRip")
        )
        val regular = com.lampa.nativeapp.data.model.TorrentResult(
            title = "Film 2026 1080p Дубляж",
            tracker = "Rutor",
            sizeBytes = 6_000_000_000L,
            sizeFormatted = "6 GB",
            seeders = 80,
            peers = 10,
            magnetUri = "magnet:?xt=urn:btih:222",
            hash = "222",
            parsed = com.lampa.nativeapp.data.model.ParsedTorrentInfo(
                quality = "1080p",
                voices = listOf("Дубляж"),
                languages = listOf("RU")
            )
        )
        val preferred = com.lampa.nativeapp.data.model.TorrentResult(
            title = "Film 2026 1080p LostFilm",
            tracker = "RuTracker",
            sizeBytes = 5_000_000_000L,
            sizeFormatted = "5 GB",
            seeders = 30,
            peers = 5,
            magnetUri = "magnet:?xt=urn:btih:333",
            hash = "333",
            parsed = com.lampa.nativeapp.data.model.ParsedTorrentInfo(
                quality = "1080p",
                voices = listOf("LostFilm"),
                languages = listOf("RU")
            )
        )

        val filtered = com.lampa.nativeapp.ui.state.TorrentFilterEngine.filterAndSort(
            results = listOf(cam, regular, preferred),
            filterState = com.lampa.nativeapp.data.model.TorrentFilterState(
                hideCamRip = true,
                sort = com.lampa.nativeapp.data.model.TorrentSort.POPULAR
            ),
            preferredTorrentVoices = listOf("LostFilm")
        )
        assertEquals(2, filtered.size)
        assertEquals("333", filtered[0].hash)
        assertEquals("222", filtered[1].hash)
        assertEquals(listOf("Дубляж", "LostFilm"), com.lampa.nativeapp.ui.state.TorrentFilterEngine.availableVoices(listOf(cam, regular, preferred)))
        assertEquals(listOf("RU"), com.lampa.nativeapp.ui.state.TorrentFilterEngine.availableLanguages(listOf(cam, regular, preferred)))

        assertEquals("02:05", com.lampa.nativeapp.player.PrismPlayerHelpers.formatDurationMs(125_000L))
        assertEquals("1:01:05", com.lampa.nativeapp.player.PrismPlayerHelpers.formatDurationMs(3_665_000L))
    }
}
