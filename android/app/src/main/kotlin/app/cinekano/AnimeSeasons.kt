package app.cinekano

import app.cinekano.core.ContentIds
import app.cinekano.core.Models.Anime
import app.cinekano.core.SiteParser
import java.net.URLEncoder
import org.jsoup.Jsoup
import java.time.LocalDate

internal object AnimeSeasons {
    private val seasons = listOf("winter", "spring", "summer", "fall")
    private val german = listOf("Winter", "Frühling", "Sommer", "Herbst")
    private val countPattern = Regex("([0-9]+)\\s+eps?\\b")
    private val animePath = Regex("/anime/[0-9]+(?:/[^/]+)?")

    data class Season(val year: Int, val index: Int) {
        fun title(en: Boolean, upcoming: Boolean): String {
            val name = AppLanguage.text(german[index], seasons[index].replaceFirstChar(Char::uppercaseChar))
            return if (upcoming) {
                AppLanguage.text("Ab", "Coming") + " $name $year"
            } else "$name $year"
        }
    }

    private data class Cached(val fetched: Long, val items: List<Anime>)
    private val lock = Any()
    private val cache = mutableMapOf<Season, Cached>()

    fun current(today: LocalDate = LocalDate.now()) = Season(today.year, (today.monthValue - 1) / 3)
    fun next(season: Season) = if (season.index == 3) Season(season.year + 1, 0)
        else Season(season.year, season.index + 1)

    fun cached(season: Season) = synchronized(lock) { cache[season]?.items.orEmpty() }

    fun load(season: Season): List<Anime> {
        val now = System.currentTimeMillis()
        val previous = synchronized(lock) { cache[season] }
        if (previous != null && now - previous.fetched < 6 * 60 * 60 * 1000L) return previous.items
        val document = Jsoup.connect("https://myanimelist.net/anime/season/${season.year}/${seasons[season.index]}")
            .timeout(7500).maxBodySize(3_000_000).get()
        val items = parse(document, season)
        if (items.isEmpty()) return previous?.items.orEmpty()
        synchronized(lock) {
            if (cache.size >= 6) cache.keys.firstOrNull()?.let { cache.remove(it) }
            cache[season] = Cached(now, items)
        }
        return items
    }

    internal fun fullPoster(url: String): String {
        if (!url.startsWith("https://cdn.myanimelist.net/r/")) return url
        val match = Regex("""^https://cdn[.]myanimelist[.]net/r/\d+x\d+(/images/anime/[^?]+)""").find(url)
        return match?.let { "https://cdn.myanimelist.net" + it.groupValues[1] } ?: url
    }

    internal fun parse(document: org.jsoup.nodes.Document, season: Season): List<Anime> =
        document.select(".js-seasonal-anime").mapNotNull { card ->
            val link = card.selectFirst(".h2_anime_title a") ?: return@mapNotNull null
            val url = link.absUrl("href")
            val path = runCatching { java.net.URI(url) }.getOrNull()?.path.orEmpty()
            if (!animePath.matches(path)) return@mapNotNull null
            val title = link.text().trim()
            if (title.isBlank()) return@mapNotNull null
            val image = card.selectFirst(".image img")
            val poster = fullPoster(image?.absUrl("data-src")?.takeIf(String::isNotBlank) ?: image?.absUrl("src").orEmpty())
            val count = countPattern.find(card.select(".prodsrc .info").text())?.groupValues?.get(1)?.toIntOrNull() ?: 0
            val rating = card.selectFirst(".js-score")?.text()?.toDoubleOrNull()?.takeIf { it in 0.1..10.0 }
            val members = card.selectFirst(".js-members")?.text()?.toLongOrNull() ?: 0
            val releaseYear = card.selectFirst(".js-start_date")?.text()?.take(4)?.toIntOrNull()
                ?.takeIf { it > 0 } ?: 0
            members to Anime(url, title, poster, "", card.selectFirst(".synopsis p")?.text().orEmpty(), "",
                listedYear = releaseYear,
                listedEpisodes = maxOf(count, AnimePlaybackCatalogue.canonicalSlug(url)?.let(AnimePlaybackCatalogue::verifiedReleasedCount) ?: 0),
                listedRating = rating?.toString().orEmpty())
        }.sortedByDescending { it.first }.map { it.second }.distinctBy { it.url }

    private val searchCache = LinkedHashMap<String, Cached>()
    private val titleSeparators = Regex("""[\s:・—–-]+""")

    fun search(query: String): List<Anime> {
        val term = query.trim()
        if (term.length < 3) return emptyList()
        val key = term.lowercase(java.util.Locale.ROOT)
        val now = System.currentTimeMillis()
        synchronized(lock) {
            searchCache[key]?.takeIf { now - it.fetched < 10 * 60 * 1000L }?.let { return it.items }
        }
        val url = "https://myanimelist.net/anime.php?cat=anime&q=" + URLEncoder.encode(term.take(150), "UTF-8")
        val document = Jsoup.connect(url).timeout(5000).maxBodySize(1_500_000).get()
        val items = parseSearch(document)
        synchronized(lock) {
            if (searchCache.size >= 24) searchCache.remove(searchCache.keys.first())
            searchCache[key] = Cached(now, items)
        }
        return items
    }

    internal fun parseSearch(document: org.jsoup.nodes.Document): List<Anime> =
        document.select("a[data-l-module-id=anime-search-result][data-l-content-type=anime]:has(strong)")
            .take(25)
            .mapNotNull { link ->
                val uri = runCatching { java.net.URI(link.absUrl("href")) }.getOrNull()
                    ?.takeIf { it.scheme == "https" && it.host == "myanimelist.net" } ?: return@mapNotNull null
                val path = uri.path ?: return@mapNotNull null
                if (!animePath.matches(path)) return@mapNotNull null
                val title = link.selectFirst("strong")?.text().orEmpty()
                if (title.isBlank()) return@mapNotNull null
                val row = link.closest("tr") ?: return@mapNotNull null
                val image = row.selectFirst(".picSurround img")
                val columns = row.select("td.ac")
                Anime(
                    url = "https://myanimelist.net/anime/" + path.split('/')[2],
                    title = title,
                    poster = fullPoster(image?.absUrl("data-src").orEmpty().ifBlank { image?.absUrl("src").orEmpty() }),
                    backdrop = "",
                    description = row.selectFirst(".pt4")?.text()?.removeSuffix("read more.")?.trim().orEmpty(),
                    label = "",
                    listedEpisodes = columns.getOrNull(1)?.text()?.toIntOrNull() ?: 0,
                    listedRating = columns.getOrNull(2)?.text()?.toDoubleOrNull()
                        ?.takeIf { it in 0.1..10.0 }?.toString().orEmpty(),
                )
            }.distinctBy { it.url }

    private val prequelCache = LinkedHashMap<String, List<Anime>>()

    fun televisionPrequels(item: Anime): List<Anime> {
        val id = malKey(item).takeIf { it.toIntOrNull()?.let { number -> number > 0 } == true } ?: return emptyList()
        synchronized(lock) { prequelCache[id]?.let { return it } }
        val url = "https://myanimelist.net/anime/$id"
        val document = Jsoup.connect(url).timeout(3000).maxBodySize(1_500_000).get()
        val previous = parseTelevisionPrequels(document)
        synchronized(lock) {
            if (prequelCache.size >= 64) prequelCache.remove(prequelCache.keys.first())
            prequelCache[id] = previous
        }
        return previous
    }

    internal fun parseTelevisionPrequels(document: org.jsoup.nodes.Document): List<Anime> =
        document.select(".entries-tile .entry").mapNotNull { entry ->
            val relation = entry.selectFirst(".relation")?.text().orEmpty()
            if (relation != "Prequel (TV)") return@mapNotNull null
            val link = entry.selectFirst(".title a") ?: return@mapNotNull null
            val uri = runCatching { java.net.URI(link.absUrl("href")) }.getOrNull()
                ?.takeIf { it.scheme == "https" && it.host == "myanimelist.net" } ?: return@mapNotNull null
            val path = uri.path ?: return@mapNotNull null
            val title = link.text()
            if (!animePath.matches(path) || title.isBlank()) return@mapNotNull null
            Anime("https://myanimelist.net/anime/" + path.split('/')[2], title, "", "", "", "")
        }.distinctBy { it.url }

    private fun malKey(item: Anime): String =
        item.url.removePrefix("https://myanimelist.net/anime/").substringBefore('/')

    fun sameMalEntry(first: Anime, second: Anime): Boolean =
        isSeasonItem(first) && isSeasonItem(second) && malKey(first) == malKey(second)

    private fun titles(item: Anime): List<String> {
        val official = if (isSeasonItem(item)) SeasonEnglishTitle.matchAlias(item) else null
        return (listOfNotNull(item.title, item.aliases, official) + item.aliases.split("|", ";", " / ", ","))
            .map(::key).filter(String::isNotBlank).distinct()
    }

    fun combine(localItems: List<Anime>, myAnimeList: List<Anime>, query: String): List<Anime> {
        val primary = localItems.distinctBy { ContentIds.seriesKey(it.url).ifBlank { it.url } }
        if (myAnimeList.isEmpty()) return if (query.isBlank()) primary else SiteParser.search(primary, query)

        val byTitle = HashMap<String, MutableList<Anime>>()
        for (item in primary) for (title in titles(item)) {
            byTitle.getOrPut(title) { mutableListOf() }.add(item)
        }

        val primaryBySlug = primary.associateBy { ContentIds.seriesKey(it.url).substringAfterLast('/') }
        val linked = LinkedHashMap<String, Anime>()
        val extra = ArrayList<Anime>()
        for (item in myAnimeList.distinctBy(::malKey)) {
            val candidates = titles(item).flatMap { byTitle[it].orEmpty() }.distinctBy { it.url }
            val known = AnimePlaybackCatalogue.localSeasonForMal(item.url)
            val slug = AnimePlaybackCatalogue.canonicalSlug(item.url)
            val match = slug?.let(primaryBySlug::get) ?: match(item, candidates)
            if (match == null) {
                extra.add(item)
                continue
            }
            val previous = linked[match.url] ?: match
            val aliases = listOf(previous.aliases, item.title, item.aliases).filter(String::isNotBlank)
            if (slug != null && known?.second != 1) {
                linked[match.url] = previous.copy(
                    aliases = aliases.distinct().joinToString("|"),
                    listedRating = previous.listedRating.ifBlank { item.listedRating },
                    listedEpisodes = maxOf(previous.listedEpisodes, AnimePlaybackCatalogue.verifiedReleasedCount(slug)),
                )
                continue
            }
            linked[match.url] = previous.copy(
                poster = previous.poster.ifBlank { item.poster },
                description = previous.description.ifBlank { item.description },
                aliases = aliases.distinct().joinToString("|"),
                listedYear = previous.listedYear.takeIf { it > 0 } ?: item.listedYear,
                listedEpisodes = maxOf(previous.listedEpisodes, item.listedEpisodes,
                    slug?.let(AnimePlaybackCatalogue::verifiedReleasedCount) ?: 0),
                listedRating = previous.listedRating.ifBlank { item.listedRating },
            )
        }

        val enriched = primary.map { linked[it.url] ?: it }
        val result = if (query.isBlank()) enriched else SiteParser.search(enriched, query)
        // The metadata search also matches aliases that are absent from our local card data.
        return (result + linked.values + extra).distinctBy { it.url }
    }

    private val apostrophes = Regex("['’‘ʼ`]")
    private fun key(title: String) = java.text.Normalizer.normalize(title, java.text.Normalizer.Form.NFKC)
        .lowercase(java.util.Locale.ROOT).replace(apostrophes, "").replace(titleSeparators, " ").trim()

    fun match(item: Anime, catalog: List<Anime>): Anime? {
        val wanted = titles(item).toSet()
        if (wanted.isEmpty()) return null
        val candidates = catalog.filter { candidate ->
            !isSeasonItem(candidate) && candidate.url.isNotBlank() &&
                (candidate.listedYear == 0 || item.listedYear == 0 || candidate.listedYear == item.listedYear)
        }.distinctBy { ContentIds.seriesKey(it.url).ifBlank { it.url } }
        val exact = candidates.filter { key(it.title) == key(item.title) }
        if (exact.isNotEmpty()) return exact.singleOrNull()
        return candidates.filter { candidate -> titles(candidate).any { it in wanted } }.singleOrNull()
    }

    fun isSeasonItem(item: Anime): Boolean = item.url.startsWith("https://myanimelist.net/anime/")
}
