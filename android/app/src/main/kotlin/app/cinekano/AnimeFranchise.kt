package app.cinekano

import app.cinekano.core.ContentIds
import app.cinekano.core.Models.Anime
import app.cinekano.core.Models.Episode
import app.cinekano.core.SiteClient
import app.cinekano.core.SupplementalAnimeIds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import java.util.Locale

internal object AnimeFranchise {
    enum class Group { SEASON, EXTRA, FILM }
    data class Edition(val anime: Anime, val episodes: List<Episode>, val group: Group)
    internal data class Relation(val anime: Anime, val type: String, val format: String)
    private data class Cached(val values: List<Relation>, val time: Long)
    private val cache = LinkedHashMap<Int, Cached>()
    private val parents = LinkedHashMap<Int, Anime>()
    private val slots = Semaphore(2)
    private val parentTypes = setOf("parent story", "full story")
    private val editionTypes = setOf("side story", "summary", "sequel", "prequel", "spin-off")
    private val knownRootIds = mapOf("cowboy-bebop" to 1)
    private val alternativeNames = mapOf(
        5 to listOf("Cowboy Bebop: Der Film", "Cowboy Bebop: The Movie"),
        55339 to listOf("Mash Burnedead and the Mysterious Letter"),
    )

    private fun load(id: Int): List<Relation> {
        val now = System.currentTimeMillis()
        synchronized(cache) { cache[id]?.takeIf { now - it.time < 60 * 60 * 1000L }?.let { return it.values } }
        val html = Jsoup.connect(SupplementalAnimeIds.series(id))
            .timeout(3200).maxBodySize(1_800_000).get()
        val values = parse(html)
        synchronized(cache) {
            if (cache.size >= 96) cache.remove(cache.keys.first())
            cache[id] = Cached(values, now)
        }
        return values
    }

    internal fun parse(document: Document): List<Relation> {
        fun relation(link: org.jsoup.nodes.Element, type: String, format: String): Relation? {
            val id = SupplementalAnimeIds.malId(link.absUrl("href")) ?: return null
            val title = link.text().trim()
            if (title.isBlank()) return null
            return Relation(
                Anime(SupplementalAnimeIds.series(id), title, "", "", "", ""),
                type.lowercase(Locale.ROOT).trim().removeSuffix(":"),
                format.lowercase(Locale.ROOT).trim(),
            )
        }

        val tiles = document.select(".entries-tile .entry").mapNotNull { item ->
            val link = item.selectFirst(".title a") ?: return@mapNotNull null
            val label = item.selectFirst(".relation")?.text().orEmpty()
            relation(link, label.substringBeforeLast('('), label.substringAfterLast('(', "").substringBefore(')'))
        }
        val table = document.select(".entries-table tr").flatMap { row ->
            val type = row.selectFirst("td")?.text().orEmpty()
            row.select("li").mapNotNull { entry ->
                val link = entry.selectFirst("a[href]") ?: return@mapNotNull null
                val format = entry.ownText().substringAfterLast('(', "").substringBefore(')')
                relation(link, type, format)
            }
        }
        return (tiles + table).distinctBy { it.anime.url to it.type }
    }

    fun cachedParent(url: String): Anime? = synchronized(parents) { parents[SupplementalAnimeIds.malId(url)] }

    fun rememberParent(child: Anime, parent: Anime) {
        val id = SupplementalAnimeIds.malId(child.url) ?: return
        if (ContentIds.seriesKey(child.url) == ContentIds.seriesKey(parent.url)) return
        synchronized(parents) {
            if (parents.size >= 128) parents.remove(parents.keys.first())
            parents[id] = parent
        }
    }

    fun parent(item: Anime, tvOnly: Boolean = false): Anime? {
        var current = item
        val visited = mutableSetOf<Int>()
        for (step in 1..3) {
            val id = SupplementalAnimeIds.malId(current.url) ?: break
            if (!visited.add(id)) break
            val links = load(id)
            val direct = if (tvOnly) null else links.filter { it.type in parentTypes && it.format == "tv" }
                .map { it.anime }.distinctBy { it.url }.singleOrNull()
            if (direct != null) return direct
            val previous = links.filter { it.type == "prequel" && it.format == "tv" }
                .map { it.anime }.distinctBy { it.url }.singleOrNull() ?: break
            if (SupplementalAnimeIds.malId(previous.url) in visited) break
            current = previous
        }
        return current.takeUnless { it.url == item.url }
    }

    private fun rootId(anime: Anime): Int? {
        SupplementalAnimeIds.malId(anime.url)?.let { return it }
        AnimePlaybackCatalogue.rootMalId(anime.url)?.let { return it }
        val slug = ContentIds.seriesKey(anime.url).substringAfterLast('/')
        knownRootIds[slug]?.let { return it }
        val hits = AnimeSeasons.search(anime.title).filter { AnimeSeasons.match(it, listOf(anime)) != null }
        return hits.mapNotNull { SupplementalAnimeIds.malId(it.url) }.distinct().singleOrNull()
    }

    private fun key(value: String): String = java.text.Normalizer.normalize(value, java.text.Normalizer.Form.NFKC)
        .lowercase(Locale.ROOT).filter(Char::isLetterOrDigit)

    internal fun alreadyListed(related: Anime, episodes: List<Episode>): Boolean {
        val id = SupplementalAnimeIds.malId(related.url)
        val titles = (listOfNotNull(related.title, SeasonEnglishTitle.matchAlias(related)) + alternativeNames[id].orEmpty())
            .map(::key).filter(String::isNotBlank).toSet()
        return episodes.any { key(it.title) in titles }
    }

    suspend fun editions(anime: Anime, site: SiteClient, listedSeasons: List<String>): List<Edition> = coroutineScope {
        val root = ContentIds.rootUrl(anime.url)
        val isLocalTitle = !AnimeSeasons.isSeasonItem(anime)
        val own = async(Dispatchers.IO) {
            if (!isLocalTitle || listedSeasons.none { it.endsWith("/staffel-0") }) emptyList()
            else runCatching { site.detail("$root/staffel-0").episodes }.getOrDefault(emptyList())
        }
        val links = async(Dispatchers.IO) {
            val id = runCatching { rootId(anime) }.getOrNull() ?: return@async emptyList()
            val all = ArrayList<Relation>()
            val visited = mutableSetOf<Int>()
            var current = id
            // Follow confirmed TV sequels to discover films and specials attached to later seasons.
            for (step in 1..6) {
                if (!visited.add(current)) break
                val relations = runCatching { load(current) }.getOrDefault(emptyList())
                all.addAll(relations.filter {
                    it.type in editionTypes && it.format in setOf("movie", "tv", "special", "ova", "ona", "tv special")
                })
                val next = relations.filter { it.type == "sequel" && it.format == "tv" }
                    .mapNotNull { SupplementalAnimeIds.malId(it.anime.url) }.distinct().singleOrNull()
                current = next ?: break
            }
            all.filter { SupplementalAnimeIds.malId(it.anime.url) != id }.distinctBy { it.anime.url }
        }
        val ownEpisodes = own.await()
        val local = ownEpisodes.groupBy { episode ->
            if (episode.title.contains("film", true) || episode.title.contains("movie", true)) Group.FILM else Group.EXTRA
        }.map { (group, entries) -> Edition(anime, entries, group) }
        val extra = links.await().map { relation ->
            async {
                val related = relation.anime
                val known = AnimePlaybackCatalogue.localSeasonForMal(related.url)
                val tv = relation.format == "tv" && relation.type in setOf("sequel", "prequel")
                if (known != null && isLocalTitle && root.endsWith("/${known.first}") &&
                    listedSeasons.any { it.endsWith("/staffel-${known.second}") }) return@async null
                if (tv && isLocalTitle && known == null &&
                    listedSeasons.count { !it.endsWith("/staffel-0") } > 1) return@async null
                val owned = ownEpisodes.filter { it.available }
                if (alreadyListed(related, owned)) {
                    rememberParent(related, anime)
                    return@async null
                }
                val detail = slots.withPermit {
                    try {
                        withContext(Dispatchers.IO) { AnimePlaybackCatalogue.supplementalDetail(related) }
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        null
                    }
                } ?: return@async null
                rememberParent(related, anime)
                val group = when {
                    relation.format == "movie" -> Group.FILM
                    tv -> Group.SEASON
                    else -> Group.EXTRA
                }
                Edition(detail.anime, detail.episodes, group)
            }
        }.awaitAll().filterNotNull()
        local + extra
    }
}
