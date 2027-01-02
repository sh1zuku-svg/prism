package com.lampa.nativeapp.data.remote

import com.lampa.nativeapp.data.model.ParsedTorrentInfo

object TorrentTitleParser {
    private val KNOWN_VOICES = listOf(
        "Дубляж", "MVO", "DVO", "AVO", "Original", "Оригинал",
        "LostFilm", "HDRezka", "Red Head Sound", "RHS", "RHS Studio",
        "Кубик в кубе", "Kubik", "AlexFilm", "NewStudio", "Jaskier",
        "Kerob", "BaibaKo", "ColdFilm", "TVShows", "Pazl Voice",
        "Flarrow Films", "Novamedia", "Пифагор", "Мосфильм", "Невафильм",
        "AniLibria", "AniDUB", "SHIZA", "StudioBand", "Dream Cast",
        "Укр", "Цікава Ідея", "НеЗупиняйПродакшн", "DniproFilm"
    )

    fun parse(title: String): ParsedTorrentInfo {
        val lower = title.lowercase()

        val quality = when {
            Regex("""\b(2160p|4k|uhd)\b""").containsMatchIn(lower) -> "4k"
            Regex("""\b(1080p|1080i|fhd|bdremux|bluray)\b""").containsMatchIn(lower) -> "1080p"
            Regex("""\b(720p|hdrip|hdtv)\b""").containsMatchIn(lower) -> "720p"
            else -> ""
        }

        val hdr = Regex("""\bhdr(10\+?)?\b""").containsMatchIn(lower)
        val dv = when {
            Regex("""\b(dovi|dolby\s*vision|dv)\b.*?\b(tv|mp4|profile\s*[58])\b""").containsMatchIn(lower) -> "Dolby Vision TV"
            Regex("""\b(dovi|dolby\s*vision|dv)\b""").containsMatchIn(lower) -> "Dolby Vision"
            else -> ""
        }
        val is3d = Regex("""\b(3d|bd3d|hsbs|hou)\b""").containsMatchIn(lower)
        val hasSubs = Regex("""\b(sub|subs|субтитры)\b""").containsMatchIn(lower)

        val voices = KNOWN_VOICES.filter { v -> lower.contains(v.lowercase()) }

        val languages = buildList {
            if (Regex("""\b(rus|ru|рус|дубляж|лицензия)\b""").containsMatchIn(lower)) add("Русский")
            if (Regex("""\b(ukr|ua|укр)\b""").containsMatchIn(lower)) add("Украинский")
            if (Regex("""\b(eng|en|original|оригинал)\b""").containsMatchIn(lower)) add("Английский")
            if (Regex("""\b(jpn|jap|ja)\b""").containsMatchIn(lower)) add("Японский")
        }

        val seasons = parseSeasons(lower)
        val year = Regex("""\b(19\d{2}|20[0-3]\d)\b""").find(lower)?.value.orEmpty()
        val isCamRip = Regex("""\b(hdcamrip|camrip|hdcam|cam|telesync|hdts|tsrip|ts|telecine|tc|dvdscr|scr|экранка)\b""").containsMatchIn(lower)

        return ParsedTorrentInfo(
            quality = quality,
            hdr = hdr,
            dolbyVision = dv,
            is3d = is3d,
            hasSubtitles = hasSubs,
            voices = voices,
            languages = languages,
            seasons = seasons,
            year = year,
            isCamRip = isCamRip
        )
    }

    private fun parseSeasons(lower: String): List<Int> {
        val out = mutableSetOf<Int>()
        Regex("""\bs(\d{1,2})(?:-s?(\d{1,2}))?\b""").findAll(lower).forEach { m ->
            val start = m.groupValues[1].toIntOrNull() ?: return@forEach
            val end = m.groupValues[2].toIntOrNull() ?: start
            if (start in 1..40 && end in start..40) {
                for (s in start..end) out.add(s)
            }
        }
        Regex("""(?:сезон|season)\s*[:\-]?\s*(\d{1,2})(?:\s*[-–]\s*(\d{1,2}))?""").findAll(lower).forEach { m ->
            val start = m.groupValues[1].toIntOrNull() ?: return@forEach
            val end = m.groupValues[2].toIntOrNull() ?: start
            if (start in 1..40 && end in start..40) {
                for (s in start..end) out.add(s)
            }
        }
        return out.sorted()
    }

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "0 B"
        val units = arrayOf("B", "KB", "MB", "GB", "TB")
        var value = bytes.toDouble()
        var idx = 0
        while (value >= 1024.0 && idx < units.lastIndex) {
            value /= 1024.0
            idx++
        }
        return if (idx <= 1) "${value.toInt()} ${units[idx]}" else String.format(java.util.Locale.US, "%.2f %s", value, units[idx])
    }

    fun parseSizeToBytes(sizeText: String): Long {
        val trimmed = sizeText.trim()
        trimmed.toLongOrNull()?.let { return it }
        val clean = trimmed
            .replace("GCiB", "GB", ignoreCase = true)
            .replace("GiB", "GB", ignoreCase = true)
            .replace("MCiB", "MB", ignoreCase = true)
            .replace("MiB", "MB", ignoreCase = true)
            .replace("KCiB", "KB", ignoreCase = true)
            .replace("KiB", "KB", ignoreCase = true)
            .replace("TCiB", "TB", ignoreCase = true)
            .replace("TiB", "TB", ignoreCase = true)
        val match = Regex("""([\d.,]+)\s*(TB|GB|MB|KB|B|ТБ|ГБ|МБ|КБ)""", RegexOption.IGNORE_CASE).find(clean)
            ?: return 0L
        val number = match.groupValues[1].replace(',', '.').toDoubleOrNull() ?: return 0L
        val mult = when (match.groupValues[2].uppercase()) {
            "TB", "ТБ" -> 1024.0 * 1024 * 1024 * 1024
            "GB", "ГБ" -> 1024.0 * 1024 * 1024
            "MB", "МБ" -> 1024.0 * 1024
            "KB", "КБ" -> 1024.0
            else -> 1.0
        }
        return (number * mult).toLong()
    }
}
