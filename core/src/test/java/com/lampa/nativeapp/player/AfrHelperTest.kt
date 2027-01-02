package com.lampa.nativeapp.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AfrHelperTest {

    private val tvModes = listOf(
        DisplayModeCandidate(modeId = 1, width = 3840, height = 2160, refreshRate = 60.0f),
        DisplayModeCandidate(modeId = 2, width = 3840, height = 2160, refreshRate = 59.94f),
        DisplayModeCandidate(modeId = 3, width = 3840, height = 2160, refreshRate = 50.0f),
        DisplayModeCandidate(modeId = 4, width = 3840, height = 2160, refreshRate = 24.0f),
        DisplayModeCandidate(modeId = 5, width = 3840, height = 2160, refreshRate = 23.976f),
        DisplayModeCandidate(modeId = 6, width = 1920, height = 1080, refreshRate = 23.976f)
    )

    @Test
    fun `picks exact 23_976 Hz 4K mode instead of staying on 60 Hz`() {
        val matched = AfrHelper.findBestDisplayMode(23.976f, tvModes, currentModeId = 1)
        assertEquals(5, matched?.modeId)
        assertEquals(3840, matched?.width)
    }

    @Test
    fun `picks 24 Hz for true 24fps cinema content`() {
        val matched = AfrHelper.findBestDisplayMode(24.0f, tvModes, currentModeId = 1)
        assertEquals(4, matched?.modeId)
    }

    @Test
    fun `picks 50 Hz 2x integer multiple for 25fps PAL content`() {
        val matched = AfrHelper.findBestDisplayMode(25.0f, tvModes, currentModeId = 1)
        assertEquals(3, matched?.modeId)
    }

    @Test
    fun `avoids 3_2 pulldown judder on displays lacking 24Hz`() {
        val modesWithout24 = listOf(
            DisplayModeCandidate(modeId = 1, width = 3840, height = 2160, refreshRate = 60.0f),
            DisplayModeCandidate(modeId = 2, width = 3840, height = 2160, refreshRate = 59.94f)
        )
        assertNull(AfrHelper.findBestDisplayMode(23.976f, modesWithout24, currentModeId = 1))
    }

    @Test
    fun `returns null when already on matching mode or invalid fps`() {
        assertNull(AfrHelper.findBestDisplayMode(23.976f, tvModes, currentModeId = 5))
        assertNull(AfrHelper.findBestDisplayMode(0f, tvModes, currentModeId = 1))
        assertNull(AfrHelper.findBestDisplayMode(Float.NaN, tvModes, currentModeId = 1))
    }
}
