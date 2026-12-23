package app.cinekano

import app.cinekano.core.CatalogSource
import app.cinekano.core.ContentIds
import app.cinekano.core.Models.Anime
import app.cinekano.core.Models.Detail
import app.cinekano.core.Models.Provider
import app.cinekano.core.SupplementalAnimeIds

/** Public models and the empty integration used when no playback service is configured. */
internal object AnimePlaybackCatalogue {
    private val linked = java.util.concurrent.ConcurrentHashMap<String, Int>()
    private val catalogueSeasons = mapOf(
        "34572" to ("black-clover" to 1),
        "61967" to ("black-clover" to 5),
        "14719" to ("jojos-bizarre-adventure" to 1),
        "20899" to ("jojos-bizarre-adventure" to 2),
        "26055" to ("jojos-bizarre-adventure" to 2),
        "31933" to ("jojos-bizarre-adventure" to 3),
        "37991" to ("jojos-bizarre-adventure" to 4),
        "48661" to ("jojos-bizarre-adventure" to 5),
        "51367" to ("jojos-bizarre-adventure" to 5),
        "53273" to ("jojos-bizarre-adventure" to 5),
        "61469" to ("jojos-bizarre-adventure" to 6),
        "1" to ("cowboy-bebop" to 1),
        "5" to ("cowboy-bebop" to 0),
        "52347" to ("shangri-la-frontier" to 1),
        "58572" to ("shangri-la-frontier" to 2),
        "61338" to ("shangri-la-frontier" to 3),
        "61240" to ("though-i-am-an-inept-villainess" to 1),
        "52211" to ("mashle-magic-and-muscles" to 1),
        "55813" to ("mashle-magic-and-muscles" to 2),
        "58934" to ("mashle-magic-and-muscles" to 3),
        "55339" to ("mashle-magic-and-muscles" to 0),
        "39535" to ("mushoku-tensei-jobless-reincarnation" to 1),
        "45576" to ("mushoku-tensei-jobless-reincarnation" to 1),
        "51179" to ("mushoku-tensei-jobless-reincarnation" to 2),
        "55888" to ("mushoku-tensei-jobless-reincarnation" to 2),
        "59193" to ("mushoku-tensei-jobless-reincarnation" to 3),
    )

    private val languages = mapOf(
        "en" to "english|eng", "de" to "deutsch|german|ger|deu", "fr" to "français|french|fra|fre",
        "it" to "italiano|italian|ita", "es" to "spanish|español|spa", "pt" to "portuguese|português|por",
        "ar" to "arabic|العربية|ara", "ru" to "russian|русский|rus", "pl" to "polish|polski|pol",
        "fil" to "filipino|tagalog", "id" to "indonesian|indonesia|bahasa indonesia|ind",
        "ja" to "japanese|日本語|jpn", "ko" to "korean|한국어|kor", "zh" to "chinese|中文|zho|chi",
        "tr" to "turkish|türkçe|tur", "vi" to "vietnamese|tiếng việt|vie", "th" to "thai|ไทย|tha",
        "nl" to "dutch|nederlands|nld", "hi" to "hindi|हिन्दी|hin", "ta" to "tamil|தமிழ்|tam",
        "te" to "telugu|తెలుగు|tel", "bn" to "bengali|bangla|ben", "ms" to "malay|bahasa melayu|msa",
        "uk" to "ukrainian|українська|ukr", "sv" to "swedish|svenska|swe", "cs" to "czech|čeština|ces",
        "ro" to "romanian|română|ron", "el" to "greek|ell", "he" to "hebrew|heb", "fa" to "persian|farsi|fas",
        "kn" to "kannada|ಕನ್ನಡ|kan", "ml" to "malayalam|mal", "da" to "danish|dansk|dan",
    ).flatMap { (code, names) -> (names.split('|') + code).map { it to code } }.toMap()

    fun captionCode(label: String): String? {
        val raw = label.trim().lowercase(java.util.Locale.ROOT).replace('_', '-')
        if (raw.startsWith("pt-br") || "brazil" in raw || "brasil" in raw) return "pt-BR"
        if (raw.startsWith("es-419") || raw.startsWith("es-la") || "latino" in raw || "latin america" in raw) return "es-419"
        val base = raw.substringBefore('(').substringBefore('[').substringBefore('-').trim()
        return languages[base] ?: languages[base.substringBefore(' ')]
    }

    fun flag(code: String): String = when (code) {
        "en" -> "🇬🇧"
        "de" -> "🇩🇪"
        "fr" -> "🇫🇷"
        "it" -> "🇮🇹"
        "es" -> "🇪🇸"
        "es-419" -> "🌎"
        "pt-BR" -> "🇧🇷"
        "pt" -> "🇵🇹"
        "ar" -> "🇸🇦"
        "ru" -> "🇷🇺"
        "pl" -> "🇵🇱"
        "fil" -> "🇵🇭"
        "id" -> "🇮🇩"
        "ja" -> "🇯🇵"
        "ko" -> "🇰🇷"
        "zh" -> "🇨🇳"
        "vi" -> "🇻🇳"
        "tr" -> "🇹🇷"
        "th" -> "🇹🇭"
        "nl" -> "🇳🇱"
        "hi", "ta", "te", "kn", "ml" -> "🇮🇳"
        "uk" -> "🇺🇦"
        "sv" -> "🇸🇪"
        else -> ""
    }

    fun captionName(code: String, en: Boolean): String =
        (flag(code) + " " + java.util.Locale.forLanguageTag(code)
            .getDisplayName(AppLanguage.locale)).trim()

    fun options(primary: List<Provider>, alternatives: List<Offer>): Pair<List<String>, List<String>> {
        val dubs = (primary + alternatives.map { it.provider }).map { it.trackKey }
            .filter { it !in setOf("ja", "und") && '+' !in it }.distinct()
        val subs = primary.map { it.trackKey }.filter { it.startsWith("ja+") }.map { it.substringAfter('+') } +
            alternatives.filter { it.provider.trackKey == "ja" }.flatMap { it.captions }
                .mapNotNull { captionCode(it.label) }
        return dubs to subs.distinct()
    }
    data class Caption(val url: String, val label: String, val mime: String)
    data class Offer(val provider: Provider, val captions: List<Caption>)

    fun canonicalSlug(url: String): String? {
        return when (seasonId(url)) {
            "65032" -> "though-i-am-an-inept-villainess"
            "56791", "57834" -> "shangri-la-frontier"
            else -> localSeasonForMal(url)?.first
        }
    }

    fun verifiedReleasedCount(slug: String): Int = when (slug) {
        "mashle-magic-and-muscles" -> 24
        "shangri-la-frontier" -> 50
        "though-i-am-an-inept-villainess" -> 12
        else -> 0
    }


    fun localSeasonForMal(url: String): Pair<String, Int>? =
        SupplementalAnimeIds.malId(url)?.toString()?.let(catalogueSeasons::get)

    fun rootMalId(url: String): Int? {
        val root = ContentIds.rootUrl(url)
        val slug = root.substringAfterLast('/')
        return catalogueSeasons.entries.firstOrNull { (_, entry) ->
            entry.first == slug && entry.second == 1
        }?.key?.toIntOrNull() ?: linked[root]
    }

    private fun seasonId(url: String) = SupplementalAnimeIds.malId(url)?.toString()

    fun bindSeason(url: String, seasonUrl: String, title: String) {
        SupplementalAnimeIds.malId(seasonUrl)?.let { linked[ContentIds.rootUrl(url)] = it }
    }

    fun catalogueTotal(url: String, names: List<String>): Int = 0

    fun findForEpisode(names: List<String>, url: String): List<Offer> = emptyList()

    fun supplementalDetail(item: Anime): Detail? = null
    fun cachedSupplementalAnime(id: Int): Anime? = null
    fun cachedSupplementalDetail(item: Anime): Detail? = null
    fun supplementalOffers(item: Anime, url: String): List<Offer> = emptyList()
    fun supplementalSource(primary: CatalogSource, item: Anime): CatalogSource = primary

    fun playableCaptions(offer: Offer, wanted: String? = null): List<Caption> =
        offer.captions.filter { wanted == null || captionCode(it.label) == wanted }
}
