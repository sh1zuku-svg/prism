package com.lampa.nativeapp.player

import android.app.Activity
import android.content.Context
import android.hardware.display.DisplayManager
import android.os.Build
import android.view.Surface
import kotlin.math.abs

data class DisplayModeCandidate(
    val modeId: Int,
    val width: Int,
    val height: Int,
    val refreshRate: Float
)

object AfrHelper {

    /**
     * Picks the cleanest Display.Mode matching [videoFps] (1x, 2x, or 3x..5x integer cadence)
     * preserving the current display resolution when possible.
     * Returns null when AFR cannot improve cadence or no suitable mode exists.
     */
    fun findBestDisplayMode(
        videoFps: Float,
        candidates: List<DisplayModeCandidate>,
        currentModeId: Int
    ): DisplayModeCandidate? {
        if (!videoFps.isFinite() || videoFps < 10f || candidates.isEmpty()) return null

        val currentMode = candidates.firstOrNull { it.modeId == currentModeId }
        val sameResolution = if (currentMode != null) {
            candidates.filter { it.width == currentMode.width && it.height == currentMode.height }
        } else {
            candidates
        }
        val pool = sameResolution.ifEmpty { candidates }

        data class ScoredMode(val mode: DisplayModeCandidate, val multiplier: Int, val diff: Float)

        val matches = pool.mapNotNull { candidate ->
            val rate = candidate.refreshRate
            if (!rate.isFinite() || rate < 10f) return@mapNotNull null
            var bestMult: Int? = null
            var bestDiff = Float.MAX_VALUE
            for (mult in 1..5) {
                val target = videoFps * mult
                val tolerance = 0.08f * mult
                val d = abs(rate - target)
                if (d <= tolerance && d < bestDiff) {
                    bestDiff = d
                    bestMult = mult
                }
            }
            bestMult?.let { ScoredMode(candidate, it, bestDiff) }
        }

        val best = matches.minWithOrNull(
            compareBy<ScoredMode> { it.diff > 0.05f * it.multiplier }
                .thenBy { it.multiplier }
                .thenBy { it.diff }
        )?.mode ?: return null

        if (currentMode != null && best.modeId == currentMode.modeId) return null
        return best
    }

    @Suppress("DEPRECATION")
    fun applyAfrForActivity(
        activity: Activity?,
        surface: Surface?,
        videoFps: Float,
        enabled: Boolean
    ): DisplayModeCandidate? {
        if (!enabled || !videoFps.isFinite() || videoFps < 10f) return null

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && surface != null && surface.isValid) {
            runCatching {
                surface.setFrameRate(
                    videoFps,
                    Surface.FRAME_RATE_COMPATIBILITY_FIXED_SOURCE,
                    Surface.CHANGE_FRAME_RATE_ONLY_IF_SEAMLESS
                )
            }
        }

        val act = activity ?: return null
        val display = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            act.display
        } else {
            (act.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager)?.getDisplay(0)
                ?: act.windowManager.defaultDisplay
        } ?: return null

        val current = display.mode ?: return null
        val candidates = display.supportedModes.map {
            DisplayModeCandidate(
                modeId = it.modeId,
                width = it.physicalWidth,
                height = it.physicalHeight,
                refreshRate = it.refreshRate
            )
        }
        val best = findBestDisplayMode(videoFps, candidates, current.modeId) ?: return null

        runCatching {
            val lp = act.window.attributes
            if (lp.preferredDisplayModeId != best.modeId) {
                lp.preferredDisplayModeId = best.modeId
                act.window.attributes = lp
            }
        }
        return best
    }

    fun restoreDefaultDisplayMode(activity: Activity?, surface: Surface? = null) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && surface != null && surface.isValid) {
            runCatching {
                surface.setFrameRate(
                    0f,
                    Surface.FRAME_RATE_COMPATIBILITY_DEFAULT,
                    Surface.CHANGE_FRAME_RATE_ONLY_IF_SEAMLESS
                )
            }
        }
        val act = activity ?: return
        runCatching {
            val lp = act.window.attributes
            if (lp.preferredDisplayModeId != 0) {
                lp.preferredDisplayModeId = 0
                act.window.attributes = lp
            }
        }
    }
}
