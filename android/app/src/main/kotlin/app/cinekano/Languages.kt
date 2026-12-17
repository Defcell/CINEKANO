package app.cinekano

internal object Languages {
    fun label(key: String, fallback: String, en: Boolean): String = when (key) {
        "de" -> "🇩🇪 🎙️ " + if (en) "Dub" else "Synchron"
        "en" -> "🇬🇧 🎙️ " + if (en) "Dub" else "Synchron"
        "ja" -> "🇯🇵 🎙️ Original"
        "ja+de" -> "🇯🇵🇩🇪 💬 " + if (en) "Subtitles" else "Untertitel"
        "ja+en" -> "🇯🇵🇬🇧 💬 " + if (en) "Subtitles" else "Untertitel"
        else -> fallback
    }

    data class CalendarBadge(
        val text: String,
        val description: String,
    )

    fun calendarBadges(raw: String, en: Boolean): List<CalendarBadge> {
        val cleaned = raw.trim()
        if (cleaned.isBlank()) return emptyList()
        return cleaned
            .split(Regex("[,/|·•]+"))
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .map { formatCalendarLanguage(it, en) }
            .distinctBy { it.text }
    }

    private fun formatCalendarLanguage(token: String, en: Boolean): CalendarBadge {
        if (hasFlagEmoji(token)) return CalendarBadge(token, token)
        val lower = token.lowercase()
        val hasSub =
            lower.contains("sub") ||
                lower.contains("untertitel") ||
                lower.contains("omu")
        val flag =
            when {
                lower == "ja+de" ||
                    lower.contains("gersub") ||
                    lower.contains("de-sub") ||
                    lower.contains("de sub") ||
                    (lower.contains("deutsch") && hasSub) ||
                    (lower.contains("german") && hasSub) -> "🇯🇵🇩🇪"
                lower == "ja+en" ||
                    lower.contains("engsub") ||
                    lower.contains("en-sub") ||
                    lower.contains("en sub") ||
                    (lower.contains("engl") && hasSub) -> "🇯🇵🇬🇧"
                lower == "de" ||
                    lower.contains("gerdub") ||
                    lower.contains("ger-dub") ||
                    lower.contains("de-dub") ||
                    lower.contains("de dub") ||
                    lower.contains("deutsch") ||
                    lower.contains("german") -> "🇩🇪"
                lower == "en" ||
                    lower.contains("engdub") ||
                    lower.contains("eng-dub") ||
                    lower.contains("en-dub") ||
                    lower.contains("en dub") ||
                    lower.contains("engl") -> "🇬🇧"
                lower == "ja" ||
                    lower.contains("jap") ||
                    lower.contains("omu") ||
                    lower.contains("raw") ||
                    lower.contains("orig") -> "🇯🇵"
                lower == "fr" ||
                    lower.contains("frsub") ||
                    lower.contains("frdub") ||
                    lower.contains("french") ||
                    lower.contains("franz") -> if (hasSub) "🇯🇵🇫🇷" else "🇫🇷"
                lower == "es" ||
                    lower.contains("essub") ||
                    lower.contains("esdub") ||
                    lower.contains("span") -> if (hasSub) "🇯🇵🇪🇸" else "🇪🇸"
                lower == "it" ||
                    lower.contains("itsub") ||
                    lower.contains("itdub") ||
                    lower.contains("ital") -> if (hasSub) "🇯🇵🇮🇹" else "🇮🇹"
                lower == "ko" ||
                    lower.contains("korsub") ||
                    lower.contains("kordub") ||
                    lower.contains("kor") -> if (hasSub) "🇰🇷" else "🇰🇷"
                lower == "zh" ||
                    lower.contains("chnsub") ||
                    lower.contains("chndub") ||
                    lower.contains("chin") ||
                    lower.contains("mandarin") -> "🇨🇳"
                lower == "ru" ||
                    lower.contains("rusub") ||
                    lower.contains("rudub") ||
                    lower.contains("russ") -> if (hasSub) "🇯🇵🇷🇺" else "🇷🇺"
                lower == "pt" ||
                    lower.contains("ptsub") ||
                    lower.contains("ptdub") ||
                    lower.contains("portug") -> if (hasSub) "🇯🇵🇵🇹" else "🇵🇹"
                lower == "tr" ||
                    lower.contains("trsub") ||
                    lower.contains("trdub") ||
                    lower.contains("türk") ||
                    lower.contains("turk") -> if (hasSub) "🇯🇵🇹🇷" else "🇹🇷"
                lower == "pl" ||
                    lower.contains("plsub") ||
                    lower.contains("pldub") ||
                    lower.contains("pol") -> if (hasSub) "🇯🇵🇵🇱" else "🇵🇱"
                lower == "nl" ||
                    lower.contains("nlsub") ||
                    lower.contains("nldub") ||
                    lower.contains("nieder") ||
                    lower.contains("dutch") -> if (hasSub) "🇯🇵🇳🇱" else "🇳🇱"
                else -> "🌐"
            }
        val modeSymbol = if (hasSub) "💬" else "🎙️"
        val description =
            if (hasSub) {
                if (en) "$token subtitles" else "$token Untertitel"
            } else {
                if (en) "$token dub" else "$token Synchron"
            }
        return CalendarBadge(
            text = "$flag $modeSymbol",
            description = description,
        )
    }

    private fun hasFlagEmoji(text: String): Boolean {
        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            if (cp in 0x1F1E6..0x1F1FF) return true
            i += Character.charCount(cp)
        }
        return false
    }
}
