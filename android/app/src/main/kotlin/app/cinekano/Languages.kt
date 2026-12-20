package app.cinekano

import java.util.Locale

internal object Languages {
    private val modeOnlyWordRegex = Regex(
        "^\\(?(?:sub|subs|subbed|subtitle|subtitles|untertitel|omu|dub|dubbed|synchro|orig|original|raw)\\)?$",
        RegexOption.IGNORE_CASE,
    )

    private val flags = mapOf(
        "fr" to "🇫🇷",
        "es" to "🇪🇸",
        "hi" to "🇮🇳",
        "it" to "🇮🇹",
        "tr" to "🇹🇷",
        "pt" to "🇵🇹",
        "ko" to "🇰🇷",
        "ru" to "🇷🇺",
        "pl" to "🇵🇱",
        "ar" to "🇸🇦",
        "zh" to "🇨🇳",
        "nl" to "🇳🇱",
        "ta" to "🇮🇳",
        "te" to "🇮🇳",
    )

    fun label(key: String, fallback: String, en: Boolean): String = when (key) {
        "de" -> "🇩🇪 Dub"
        "en" -> "🇬🇧 Dub"
        "und" -> if (en) "Audio unknown" else "Tonspur unbekannt"
        "ja" -> "🇯🇵 Original"
        "ja+de" -> "🇩🇪 Sub"
        "ja+en" -> "🇬🇧 Sub"
        in flags -> "${flags[key]} ${Locale.forLanguageTag(key).getDisplayLanguage(if (en) Locale.ENGLISH else Locale.GERMAN)}"
        else ->
            formatCalendarLanguage(fallback, en, defaultJapaneseOrigin = true)?.text
                ?.ifBlank { fallback.replace("🌐", "").trim() }
                ?: fallback.replace("🌐", "").trim()
    }

    data class CalendarBadge(
        val text: String,
        val description: String,
        val trackKey: String,
    )

    // A calendar entry represents one release. Keep "Deutsch · Untertitel" together.
    fun calendarBadge(raw: String, trackKey: String, en: Boolean, anime: Boolean): CalendarBadge? {
        val token = raw.trim()
        val key = trackKey.ifBlank {
            when {
                token == "2" && !anime -> "en"
                token.matches(Regex("[a-z]{2}[+][a-z]{2}")) -> token
                else -> trackKeyForLanguage(token, "")
            }
        }
        val code = key.substringAfter('+')
        val flag = when (code) {
            "de" -> "🇩🇪"
            "en" -> "🇺🇸"
            "ja" -> "🇯🇵"
            else -> flags[code]
        }
        if (flag == null) {
            val parsed = formatCalendarLanguage(token, en, anime) ?: return null
            return parsed.takeIf { extractFlags(it.text).isNotEmpty() }
        }
        val mode = when {
            '+' in key -> "Sub"
            key == "ja" || token.contains("original", ignoreCase = true) -> "Original"
            else -> "Dub"
        }
        val language = Locale.forLanguageTag(code).getDisplayLanguage(if (en) Locale.ENGLISH else Locale.GERMAN)
        return CalendarBadge("$flag $mode", "$language $mode", key)
    }

    private fun episodeBadges(
        raw: String,
        en: Boolean,
        defaultJapaneseOrigin: Boolean = true,
    ): List<CalendarBadge> {
        val cleaned = raw.replace("🌐", "").trim()
        if (cleaned.isBlank()) return emptyList()
        return splitLanguageTokens(cleaned)
            .mapNotNull { formatCalendarLanguage(it, en, defaultJapaneseOrigin) }
            .distinctBy { it.text }
    }

    fun formatEpisodeLanguages(
        raw: String,
        en: Boolean,
        defaultJapaneseOrigin: Boolean,
    ): String {
        val badges = episodeBadges(raw, en, defaultJapaneseOrigin)
        return badges.joinToString(" · ") { it.text }
    }

    fun trackKeyForLanguage(raw: String, fallback: String): String {
        val lower = raw.lowercase(Locale.ROOT).trim()
        if (lower == "1") return "de"
        if (lower == "2") return "ja+en"
        if (lower == "3") return "ja+de"
        val hasSub =
            lower.contains("sub") ||
                lower.contains("untertitel") ||
                Regex("\\bomu\\b").containsMatchIn(lower)
        val isGerman =
            lower == "de" ||
                lower == "ger" ||
                lower == "deu" ||
                lower.contains("gersub") ||
                lower.contains("gerdub") ||
                lower.contains("ger-sub") ||
                lower.contains("ger_sub") ||
                lower.contains("ger-dub") ||
                lower.contains("ger_dub") ||
                lower.contains("de-sub") ||
                lower.contains("de_sub") ||
                lower.contains("de sub") ||
                lower.contains("de-dub") ||
                lower.contains("de_dub") ||
                lower.contains("de dub") ||
                lower.contains("🇩🇪") ||
                lower.contains("deutsch") ||
                lower.contains("german")
        val isEnglish =
            lower == "en" ||
                lower == "eng" ||
                lower == "us" ||
                lower == "gb" ||
                lower == "uk" ||
                lower.contains("engsub") ||
                lower.contains("engdub") ||
                lower.contains("eng-sub") ||
                lower.contains("eng_sub") ||
                lower.contains("eng-dub") ||
                lower.contains("eng_dub") ||
                lower.contains("en-sub") ||
                lower.contains("en_sub") ||
                lower.contains("en sub") ||
                lower.contains("en-dub") ||
                lower.contains("en_dub") ||
                lower.contains("en dub") ||
                lower.contains("🇬🇧") ||
                lower.contains("🇺🇸") ||
                lower.contains("engl")
        return when {
            lower == "ja+de" || lower.contains("🇯🇵🇩🇪") || (isGerman && hasSub) -> "ja+de"
            lower == "ja+en" || lower.contains("🇯🇵🇬🇧") || (isEnglish && hasSub) -> "ja+en"
            isGerman -> "de"
            isEnglish -> "en"
            lower == "ja" ||
                lower == "jp" ||
                lower == "jpn" ||
                lower.contains("jap") ||
                lower.contains("🇯🇵") ||
                lower.contains("omu") ||
                lower.contains("raw") ||
                lower.contains("orig") -> "ja"
            else -> fallback
        }
    }

    private fun splitLanguageTokens(cleaned: String): List<String> {
        val result = ArrayList<String>()
        for (segment in cleaned.split(Regex("[,/|·•+]+"))) {
            val trimmed = segment.trim()
            if (trimmed.isEmpty()) continue
            val words = trimmed.split(Regex("\\s+")).filter { it.isNotBlank() }
            if (words.size <= 1) {
                result.add(trimmed)
                continue
            }
            val current = StringBuilder(words[0])
            for (i in 1 until words.size) {
                val word = words[i]
                if (modeOnlyWordRegex.matches(word)) {
                    current.append(' ').append(word)
                } else {
                    result.add(current.toString())
                    current.clear()
                    current.append(word)
                }
            }
            if (current.isNotEmpty()) {
                result.add(current.toString())
            }
        }
        return result
    }

    private fun formatCalendarLanguage(
        token: String,
        en: Boolean,
        defaultJapaneseOrigin: Boolean,
    ): CalendarBadge? {
        val sanitized = token
            .replace("🌐", "")
            .replace("🎙️", "")
            .replace("💬", "")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (sanitized.isBlank()) return null

        val track = trackKeyForLanguage(sanitized, "")
        val lower = sanitized.lowercase(Locale.ROOT)
        val hasSub =
            lower.contains("sub") ||
                lower.contains("untertitel") ||
                Regex("\\bomu\\b").containsMatchIn(lower)
        val hasDub =
            lower.contains("dub") ||
                lower.contains("synchro")
        val isOriginalOnly =
            lower == "ja" ||
                lower == "jp" ||
                lower == "jpn" ||
                lower.contains("jap") ||
                lower.contains("raw") ||
                lower.contains("orig") ||
                lower.contains("omu")

        // If the backend/HTML already supplied flag emojis, normalize to a single flag + mode.
        val existingFlags = extractFlags(sanitized).filter { it != "🌐" }
        val nonJapanFlag = existingFlags.firstOrNull { it != "🇯🇵" }
        val flagFromExisting = nonJapanFlag ?: existingFlags.firstOrNull()

        val flag =
            flagFromExisting ?: when {
                lower == "1" || lower == "3" -> "🇩🇪"
                lower == "2" -> "🇬🇧"
                lower == "ja+de" ||
                    lower == "de" ||
                    lower == "ger" ||
                    lower == "deu" ||
                    lower.contains("gersub") ||
                    lower.contains("gerdub") ||
                    lower.contains("ger-sub") ||
                    lower.contains("ger_sub") ||
                    lower.contains("ger-dub") ||
                    lower.contains("ger_dub") ||
                    lower.contains("de-sub") ||
                    lower.contains("de_sub") ||
                    lower.contains("de sub") ||
                    lower.contains("de-dub") ||
                    lower.contains("de_dub") ||
                    lower.contains("de dub") ||
                    lower.contains("deutsch") ||
                    lower.contains("german") -> "🇩🇪"
                lower == "ja+en" ||
                    lower == "en" ||
                    lower == "eng" ||
                    lower == "gb" ||
                    lower == "us" ||
                    lower == "uk" ||
                    lower.contains("engsub") ||
                    lower.contains("engdub") ||
                    lower.contains("eng-sub") ||
                    lower.contains("eng_sub") ||
                    lower.contains("eng-dub") ||
                    lower.contains("eng_dub") ||
                    lower.contains("en-sub") ||
                    lower.contains("en_sub") ||
                    lower.contains("en sub") ||
                    lower.contains("en-dub") ||
                    lower.contains("en_dub") ||
                    lower.contains("en dub") ||
                    lower.contains("engl") -> "🇬🇧"
                isOriginalOnly -> "🇯🇵"
                lower == "fr" ||
                    lower.contains("frsub") ||
                    lower.contains("frdub") ||
                    lower.contains("french") ||
                    lower.contains("franz") -> "🇫🇷"
                lower == "es" ||
                    lower.contains("essub") ||
                    lower.contains("esdub") ||
                    lower.contains("span") -> "🇪🇸"
                lower == "it" ||
                    lower.contains("itsub") ||
                    lower.contains("itdub") ||
                    lower.contains("ital") -> "🇮🇹"
                lower == "ko" ||
                    lower == "kr" ||
                    lower.contains("korsub") ||
                    lower.contains("kordub") ||
                    lower.contains("kor") -> "🇰🇷"
                lower == "zh" ||
                    lower == "cn" ||
                    lower.contains("chnsub") ||
                    lower.contains("chndub") ||
                    lower.contains("chin") ||
                    lower.contains("mandarin") -> "🇨🇳"
                lower == "ru" ||
                    lower.contains("rusub") ||
                    lower.contains("rudub") ||
                    lower.contains("russ") -> "🇷🇺"
                lower == "pt" ||
                    lower.contains("ptsub") ||
                    lower.contains("ptdub") ||
                    lower.contains("portug") -> "🇵🇹"
                lower == "tr" ||
                    lower.contains("trsub") ||
                    lower.contains("trdub") ||
                    lower.contains("türk") ||
                    lower.contains("turk") -> "🇹🇷"
                lower == "pl" ||
                    lower.contains("plsub") ||
                    lower.contains("pldub") ||
                    lower.contains("pol") -> "🇵🇱"
                lower == "nl" ||
                    lower.contains("nlsub") ||
                    lower.contains("nldub") ||
                    lower.contains("nieder") ||
                    lower.contains("dutch") -> "🇳🇱"
                else -> ""
            }

        val resolvedSub =
            hasSub ||
                lower == "3" ||
                (lower == "2" && defaultJapaneseOrigin) ||
                lower.contains("ja+de") ||
                lower.contains("ja+en")

        val modeLabel =
            when {
                flag == "🇯🇵" && !hasDub && !lower.contains("sub") -> "Original"
                isOriginalOnly && !hasDub && flag.isBlank() -> "Original"
                resolvedSub -> "Sub"
                hasDub || flag.isNotBlank() -> "Dub"
                else -> return null
            }

        val displayText = if (flag.isNotBlank()) "$flag $modeLabel" else modeLabel
        val effectiveTrack =
            track.ifBlank {
                when {
                    lower == "2" && !defaultJapaneseOrigin -> "en"
                    else -> ""
                }
            }
        val description = if (en) "$sanitized $modeLabel" else "$sanitized $modeLabel"
        return CalendarBadge(
            text = displayText,
            description = description.trim(),
            trackKey = effectiveTrack,
        )
    }

    private fun extractFlags(text: String): List<String> {
        val flags = ArrayList<String>()
        var i = 0
        while (i < text.length) {
            val cp1 = text.codePointAt(i)
            val len1 = Character.charCount(cp1)
            if (cp1 in 0x1F1E6..0x1F1FF && i + len1 < text.length) {
                val cp2 = text.codePointAt(i + len1)
                val len2 = Character.charCount(cp2)
                if (cp2 in 0x1F1E6..0x1F1FF) {
                    flags.add(text.substring(i, i + len1 + len2))
                    i += len1 + len2
                    continue
                }
            }
            i += len1
        }
        return flags
    }
}
