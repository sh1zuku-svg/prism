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
 * Transparent linear PCM gain processor with a smooth soft-knee peak limiter (tanh above 0.82 FS).
 * Replaces Android's LoudnessEnhancer so dialogue/volume boost remains flat, crisp, and natural
 * without compressor pumping or "tin can" metallic resonance.
 *
 * When [boostDb] <= 0f, buffers pass through bit-for-bit untouched.
 */
@OptIn(UnstableApi::class)
class CleanGainAudioProcessor : BaseAudioProcessor() {

    @Volatile
    var boostDb: Float = 0f

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        return when (inputAudioFormat.encoding) {
            C.ENCODING_PCM_16BIT,
            C.ENCODING_PCM_FLOAT,
            C.ENCODING_PCM_24BIT,
            C.ENCODING_PCM_32BIT -> inputAudioFormat
            else -> throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        }
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val out = replaceOutputBuffer(remaining)
        val db = boostDb
        if (db <= 0.05f) {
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
                    val shaped = softLimit(norm * gain)
                    val outSample = (shaped * 32767f).roundToInt().coerceIn(-32768, 32767).toShort()
                    out.putShort(outSample)
                }
            }
            C.ENCODING_PCM_FLOAT -> {
                while (inputBuffer.remaining() >= 4) {
                    val sample = inputBuffer.getFloat()
                    out.putFloat(softLimit(sample * gain))
                }
            }
            C.ENCODING_PCM_24BIT -> {
                while (inputBuffer.remaining() >= 3) {
                    val b0 = inputBuffer.get().toInt() and 0xFF
                    val b1 = inputBuffer.get().toInt() and 0xFF
                    val b2 = inputBuffer.get().toInt()
                    val signed24 = (b2 shl 16) or (b1 shl 8) or b0
                    val norm = signed24 / 8388608f
                    val shaped = softLimit(norm * gain)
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
                    val shaped = softLimit(norm * gain)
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
