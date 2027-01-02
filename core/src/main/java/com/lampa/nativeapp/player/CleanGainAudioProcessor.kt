package com.lampa.nativeapp.player

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.tanh

/**
 * Transparent linear PCM gain processor with optional Night Mode DRC (gentle speech lift + peak smoothing)
 * and a smooth soft-knee peak limiter (tanh above 0.82 FS).
 *
 * When [boostDb] <= 0.05f and ![nightModeEnabled], buffers pass through bit-for-bit untouched.
 */
@OptIn(UnstableApi::class)
class CleanGainAudioProcessor : BaseAudioProcessor() {

    @Volatile
    var boostDb: Float = 0f

    @Volatile
    var nightModeEnabled: Boolean = false

    private var drcEnvelope: Float = 0f
    private var drcSmoothedGain: Float = 1f

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        return when (inputAudioFormat.encoding) {
            C.ENCODING_PCM_16BIT,
            C.ENCODING_PCM_FLOAT,
            C.ENCODING_PCM_24BIT,
            C.ENCODING_PCM_32BIT -> inputAudioFormat
            else -> throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        }
    }

    override fun onFlush() {
        drcEnvelope = 0f
        drcSmoothedGain = 1f
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val out = replaceOutputBuffer(remaining)
        val db = boostDb
        val drc = nightModeEnabled
        if (db <= 0.05f && !drc) {
            out.put(inputBuffer)
            out.flip()
            return
        }

        val gain = 10.0.pow(db / 20.0).toFloat()
        when (inputAudioFormat.encoding) {
            C.ENCODING_PCM_16BIT -> {
                while (inputBuffer.remaining() >= 2) {
                    val sample = inputBuffer.getShort()
                    val norm = sample / 32768f
                    val shaped = processSample(norm, gain, drc)
                    val outSample = (shaped * 32767f).roundToInt().coerceIn(-32768, 32767).toShort()
                    out.putShort(outSample)
                }
            }
            C.ENCODING_PCM_FLOAT -> {
                while (inputBuffer.remaining() >= 4) {
                    val sample = inputBuffer.getFloat()
                    out.putFloat(processSample(sample, gain, drc))
                }
            }
            C.ENCODING_PCM_24BIT -> {
                while (inputBuffer.remaining() >= 3) {
                    val b0 = inputBuffer.get().toInt() and 0xFF
                    val b1 = inputBuffer.get().toInt() and 0xFF
                    val b2 = inputBuffer.get().toInt()
                    val signed24 = (b2 shl 16) or (b1 shl 8) or b0
                    val norm = signed24 / 8388608f
                    val shaped = processSample(norm, gain, drc)
                    val outInt = (shaped * 8388607f).roundToInt().coerceIn(-8388608, 8388607)
                    out.put((outInt and 0xFF).toByte())
                    out.put(((outInt shr 8) and 0xFF).toByte())
                    out.put(((outInt shr 16) and 0xFF).toByte())
                }
            }
            C.ENCODING_PCM_32BIT -> {
                while (inputBuffer.remaining() >= 4) {
                    val sample = inputBuffer.getInt()
                    val norm = (sample.toDouble() / 2147483648.0).toFloat()
                    val shaped = processSample(norm, gain, drc)
                    val outInt = (shaped.toDouble() * 2147483647.0).roundToInt()
                        .coerceIn(Int.MIN_VALUE, Int.MAX_VALUE)
                    out.putInt(outInt)
                }
            }
            else -> {
                out.put(inputBuffer)
            }
        }
        if (inputBuffer.hasRemaining()) {
            out.put(inputBuffer)
        }
        out.flip()
    }

    private fun processSample(norm: Float, baseGain: Float, drc: Boolean): Float {
        if (!drc) return softLimit(norm * baseGain)
        val absVal = abs(norm)
        // Fast attack / smooth release envelope follower
        val attackCoeff = 0.015f
        val releaseCoeff = 0.0008f
        val coeff = if (absVal > drcEnvelope) attackCoeff else releaseCoeff
        drcEnvelope += coeff * (absVal - drcEnvelope)

        // Night Mode DRC: lift quiet dialogue (< 0.14 FS) up to ~2.0x (+6 dB), tame loud peaks > 0.35 FS
        val targetDrcGain = when {
            drcEnvelope < 0.004f -> 1.0f // avoid boosting pure noise floor
            drcEnvelope < 0.14f -> 1.0f + ((0.14f - drcEnvelope) / 0.14f) * 1.0f
            drcEnvelope > 0.35f -> (0.35f / drcEnvelope).coerceAtLeast(0.45f)
            else -> 1.0f
        }
        drcSmoothedGain += 0.002f * (targetDrcGain - drcSmoothedGain)
        return softLimit(norm * baseGain * drcSmoothedGain)
    }

    companion object {
        private const val KNEE_START = 0.82f
        private const val KNEE_HEADROOM = 1.0f - KNEE_START

        fun softLimit(scaled: Float): Float {
            val absVal = abs(scaled)
            if (absVal <= KNEE_START) return scaled
            val sign = if (scaled >= 0f) 1f else -1f
            val over = (absVal - KNEE_START) / KNEE_HEADROOM
            return sign * (KNEE_START + KNEE_HEADROOM * tanh(over.toDouble()).toFloat())
        }
    }
}
