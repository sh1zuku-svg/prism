package com.lampa.nativeapp.player

import android.content.Context
import android.net.Uri
import java.io.File
import java.util.Locale

/**
 * Pure Kotlin SRT/VTT subtitle timestamp shifter so users can fix subtitle desync (+/- ms)
 * directly inside the player without external editors.
 */
object SubtitleSyncHelper {

    private val TIME_REGEX = Regex("""(?:(\d{1,2}):)?(\d{2}):(\d{2})[,.](\d{3})""")

    fun shiftSubtitleText(content: String, offsetMs: Long): String {
        if (offsetMs == 0L) return content
        return content.lineSequence().joinToString("\n") { line ->
            if (!line.contains("-->")) {
                line
            } else {
                TIME_REGEX.replace(line) { match ->
                    val hasHours = match.groupValues[1].isNotEmpty()
                    val h = match.groupValues[1].toLongOrNull() ?: 0L
                    val m = match.groupValues[2].toLong()
                    val s = match.groupValues[3].toLong()
                    val ms = match.groupValues[4].toLong()
                    val origTotal = (((h * 60L + m) * 60L) + s) * 1000L + ms
                    val shifted = (origTotal + offsetMs).coerceAtLeast(0L)
                    val newH = shifted / 3_600_000L
                    val newM = (shifted % 3_600_000L) / 60_000L
                    val newS = (shifted % 60_000L) / 1000L
                    val newMs = shifted % 1000L
                    val sep = if (match.value.contains(',')) ',' else '.'
                    if (hasHours || newH > 0L) {
                        String.format(Locale.US, "%02d:%02d:%02d%c%03d", newH, newM, newS, sep, newMs)
                    } else {
                        String.format(Locale.US, "%02d:%02d%c%03d", newM, newS, sep, newMs)
                    }
                }
            }
        }
    }

    fun createShiftedSubtitleFile(context: Context, sourceUri: Uri, offsetMs: Long): Uri? {
        return runCatching {
            val rawText = context.contentResolver.openInputStream(sourceUri)?.use { input ->
                input.bufferedReader().readText()
            } ?: return null
            val pathLower = sourceUri.toString().lowercase(Locale.US)
            val ext = when {
                ".vtt" in pathLower -> "vtt"
                else -> "srt"
            }
            val dir = File(context.cacheDir, "subtitles").apply { mkdirs() }
            val outFile = File(dir, "shifted_${System.currentTimeMillis()}.$ext")
            outFile.writeText(shiftSubtitleText(rawText, offsetMs))
            Uri.fromFile(outFile)
        }.getOrNull()
    }
}
