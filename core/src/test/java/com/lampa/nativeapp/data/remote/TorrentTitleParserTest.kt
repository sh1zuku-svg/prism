package com.lampa.nativeapp.data.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TorrentTitleParserTest {

    @Test
    fun `parses 4k hdr dolby vision and voices`() {
        val info = TorrentTitleParser.parse(
            "Dune Part Two (2024) 2160p BDRemux HDR10+ Dolby Vision [Дубляж / Red Head Sound, Sub]"
        )
        assertEquals("4k", info.quality)
        assertTrue(info.hdr)
        assertEquals("Dolby Vision", info.dolbyVision)
        assertTrue(info.hasSubtitles)
        assertTrue("Дубляж" in info.voices)
        assertTrue("Red Head Sound" in info.voices)
        assertEquals("2024", info.year)
    }

    @Test
    fun `parses seasons and 1080p quality`() {
        val info = TorrentTitleParser.parse("Breaking Bad S01-S03 1080p WEB-DL LostFilm Ukr")
        assertEquals("1080p", info.quality)
        assertEquals(listOf(1, 2, 3), info.seasons)
        assertTrue("LostFilm" in info.voices)
        assertTrue("Украинский" in info.languages)
        assertFalse(info.hdr)
    }

    @Test
    fun `formats and parses byte sizes accurately`() {
        val bytes = TorrentTitleParser.parseSizeToBytes("14.5 GCiB")
        assertTrue(bytes > 15_000_000_000L)
        val formatted = TorrentTitleParser.formatBytes(1024L * 1024L * 1024L * 2L)
        assertEquals("2.00 GB", formatted)
    }
}
