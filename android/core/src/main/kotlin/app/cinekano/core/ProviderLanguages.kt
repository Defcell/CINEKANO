package app.cinekano.core

import app.cinekano.core.Models.Provider
import java.util.Locale

/** Merge offers for one title only, preserving existing mirrors and separating dub and sub. */
object ProviderLanguages {
    private val known = setOf("de", "en", "ja", "ja+de", "ja+en")

    fun key(raw: String): String? {
        val value = raw.trim().lowercase(Locale.ROOT).replace(Regex("^([a-z]{2})[-_][a-z]{2}$"), "$1")
        if (value in known) return value
        val compact = value.replace(Regex("[\\s_()-]"), "")
        val sub = compact.contains("sub") || compact.contains("untertitel")
        val audio = compact.removeSuffix("dub").removeSuffix("sub").removeSuffix("subbed")
            .removeSuffix("untertitel").removeSuffix("dubbed")
        return when (audio) {
            "de", "deu", "ger", "german", "deutsch", "🇩🇪" -> if (sub) "ja+de" else "de"
            "en", "eng", "englisch", "english", "🇬🇧", "🇺🇸" -> if (sub) "ja+en" else "en"
            "ja", "jp", "jpn", "japanisch", "japanese", "🇯🇵" -> if (sub) null else "ja"
            "fr", "🇫🇷", "fra", "fre", "french", "französisch", "français" -> if (sub) null else "fr"
            "es", "🇪🇸", "spa", "spanish", "spanisch", "español", "castellano" -> if (sub) null else "es"
            "hi", "🇮🇳", "hin", "hindi", "indisch" -> if (sub) null else "hi"
            "it", "🇮🇹", "ita", "italian", "italienisch", "italiano" -> if (sub) null else "it"
            "tr", "🇹🇷", "tur", "turkish", "türkisch", "türkçe" -> if (sub) null else "tr"
            "pt", "🇵🇹", "por", "portuguese", "portugiesisch", "português" -> if (sub) null else "pt"
            "ko", "🇰🇷", "kor", "korean", "koreanisch" -> if (sub) null else "ko"
            "ru", "🇷🇺", "rus", "russian", "russisch" -> if (sub) null else "ru"
            "pl", "🇵🇱", "pol", "polish", "polnisch" -> if (sub) null else "pl"
            "ar", "🇸🇦", "ara", "arabic", "arabisch" -> if (sub) null else "ar"
            "zh", "🇨🇳", "zho", "chi", "chinese", "chinesisch" -> if (sub) null else "zh"
            "nl", "🇳🇱", "nld", "dut", "dutch", "niederländisch" -> if (sub) null else "nl"
            "ta", "🇮🇳", "tam", "tamil" -> if (sub) null else "ta"
            "te", "🇮🇳", "tel", "telugu" -> if (sub) null else "te"
            else -> null
        }
    }

    private fun additional(p: Provider) = p.name.trim().let {
        it.equals("Byse", true) || it.equals("Dodostream", true)
    }

    fun merge(offers: List<Provider>): List<Provider> {
        val (extra, existing) = offers.partition(::additional)
        val result = existing.toMutableList()
        val used = existing.mapTo(mutableSetOf()) { key(it.trackKey) ?: key(it.language) ?: it.trackKey }
        for (offer in extra) {
            val track = key(offer.trackKey) ?: key(offer.language) ?: continue
            if (used.add(track)) result.add(offer.copy(trackKey = track))
        }
        return result
    }
}
