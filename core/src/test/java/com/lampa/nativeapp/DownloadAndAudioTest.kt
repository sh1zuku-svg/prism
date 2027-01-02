package com.lampa.nativeapp

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import com.lampa.nativeapp.data.remote.HlsPlaylistParser
import com.lampa.nativeapp.player.CleanGainAudioProcessor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs

class DownloadAndAudioTest {

    @Test
    fun cleanGainAudioProcessor_passesThroughUntouchedWhenBoostIsZero() {
        val processor = CleanGainAudioProcessor()
        processor.configure(AudioProcessor.AudioFormat(48000, 2, C.ENCODING_PCM_16BIT))
        processor.flush()
        processor.boostDb = 0f

        val input = ByteBuffer.allocateDirect(8).order(ByteOrder.nativeOrder())
        input.putShort(1000)
        input.putShort(-2500)
        input.putShort(16000)
        input.putShort(-32000)
        input.flip()

        processor.queueInput(input)
        val out = processor.getOutput().order(ByteOrder.nativeOrder())
        assertEquals(8, out.remaining())
        assertEquals(1000.toShort(), out.getShort())
        assertEquals((-2500).toShort(), out.getShort())
        assertEquals(16000.toShort(), out.getShort())
        assertEquals((-32000).toShort(), out.getShort())
    }

    @Test
    fun cleanGainAudioProcessor_appliesCleanGainAndSoftLimitsPeaksWithoutClipping() {
        val processor = CleanGainAudioProcessor()
        processor.configure(AudioProcessor.AudioFormat(48000, 1, C.ENCODING_PCM_16BIT))
        processor.flush()
        processor.boostDb = 6f // ~2.0x gain

        val input = ByteBuffer.allocateDirect(6).order(ByteOrder.nativeOrder())
        // Quiet sample (~0.15 FS -> should scale ~2x linearly without distortion)
        input.putShort(5000)
        // Loud sample (~0.91 FS -> 1.82x would overflow without limiter; soft-limiter clamps smoothly < 32767)
        input.putShort(30000)
        input.putShort((-30000).toShort())
        input.flip()

        processor.queueInput(input)
        val out = processor.getOutput().order(ByteOrder.nativeOrder())
        val quietOut = out.getShort().toInt()
        val loudPosOut = out.getShort().toInt()
        val loudNegOut = out.getShort().toInt()

        assertTrue("Expected ~2x gain on quiet signal, got $quietOut", quietOut in 9700..10200)
        assertTrue("Expected soft-limited peak below max positive Short, got $loudPosOut", loudPosOut in 28500..32767)
        assertTrue("Expected symmetric negative limiting, got $loudNegOut", abs(loudPosOut + loudNegOut) <= 2)
    }

    @Test
    fun hlsPlaylistParser_parsesMasterAndMediaPlaylistsAndContentRange() {
        assertTrue(HlsPlaylistParser.isM3u8Url("https://cdn.example/video/master.m3u8?token=abc"))
        assertFalse(HlsPlaylistParser.isM3u8Url("https://cdn.example/video/movie.mkv"))

        val master = """
            #EXTM3U
            #EXT-X-STREAM-INF:BANDWIDTH=1200000,RESOLUTION=1280x720
            720p/index.m3u8
            #EXT-X-STREAM-INF:BANDWIDTH=4500000,RESOLUTION=1920x1080
            1080p/index.m3u8
        """.trimIndent()
        val best = HlsPlaylistParser.pickHighestBandwidthVariant(master, "https://cdn.example/film/master.m3u8")
        assertEquals("https://cdn.example/film/1080p/index.m3u8", best)

        val media = """
            #EXTM3U
            #EXT-X-TARGETDURATION:10
            #EXT-X-KEY:METHOD=AES-128,URI="/keys/k1.key",IV=0x00000000000000000000000000000001
            #EXTINF:6.0,
            seg1.ts
            #EXTINF:6.0,
            seg2.ts
        """.trimIndent()
        val segs = HlsPlaylistParser.parseSegments(media, "https://cdn.example/film/1080p/index.m3u8")
        assertEquals(2, segs.size)
        assertEquals("https://cdn.example/film/1080p/seg1.ts", segs[0].url)
        assertEquals("AES-128", segs[0].keyMethod)
        assertEquals("https://cdn.example/keys/k1.key", segs[0].keyUri)
        assertEquals("00000000000000000000000000000001", segs[0].ivHex)

        assertEquals(1048576L, HlsPlaylistParser.parseContentRangeTotal("bytes 524288-1048575/1048576"))
        assertEquals(null, HlsPlaylistParser.parseContentRangeTotal("bytes 0-100/*"))
    }
}
