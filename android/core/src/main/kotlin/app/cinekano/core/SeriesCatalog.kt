package app.cinekano.core

import app.cinekano.core.Models.AccountPage
import app.cinekano.core.Models.Anime
import app.cinekano.core.Models.Detail
import app.cinekano.core.Models.Episode
import app.cinekano.core.Models.EpisodePage
import app.cinekano.core.Models.Home
import app.cinekano.core.Models.Link
import app.cinekano.core.Models.Media
import app.cinekano.core.Models.Provider
import app.cinekano.core.Models.Shelf
import org.jsoup.Jsoup
import java.io.IOException
import java.util.Locale

/** Native catalogue, season and episode parsing with a separate public session. */
class SeriesCatalog(
    config: CatalogConfig,
    transport: HttpTransport
) : CatalogSource {
    private val http = CatalogHttp(config, transport)

    @Volatile
    private var cached: Home? = null

    @Volatile
    private var cachedAt: Long = 0L

    private var cachedCatalog: AccountPage? = null
    private var catalogAt: Long = 0L
    private var genreIndex: Map<String, List<Anime>>? = null

    override fun id(): String = "series"

    override fun url(candidate: String): String = http.url(candidate)

    @Synchronized
    @Throws(IOException::class)
    override fun home(force: Boolean): Home {
        if (force) {
            cachedCatalog = null
            catalogAt = 0L
        }
        val current = cached
        if (!force && current != null && System.currentTimeMillis() - cachedAt < 300_000L) {
            return current
        }
        val response = http.get("/")
        val doc = Jsoup.parse(response.body, response.url)
        val cards = CatalogMarkup.cards(doc, http, id())
        if (cards.isEmpty()) {
            throw IOException("Der Serienkatalog konnte nicht gelesen werden.")
        }
        val shelves = ArrayList<Shelf>()
        val trending = doc.selectFirst(".trending-widget")
        val recent = doc.selectFirst(".new-shows-slider")
        if (trending != null) {
            val items = CatalogMarkup.cards(trending, http, id())
            if (items.isNotEmpty()) shelves.add(Shelf("Angesagt", items))
        }
        if (recent != null) {
            val items = CatalogMarkup.cards(recent, http, id())
            if (items.isNotEmpty()) shelves.add(Shelf("Neu hinzugefügt", items))
        }
        if (shelves.isEmpty()) shelves.add(Shelf("Serien entdecken", cards))
        val result = Home(cards.take(6), shelves.toList())
        cached = result
        cachedAt = System.currentTimeMillis()
        return result
    }

    @Synchronized
    @Throws(IOException::class)
    override fun browse(query: String, next: String): AccountPage {
        val complete = query.isBlank() && next.isBlank()
        val age = System.currentTimeMillis() - catalogAt
        val currentCatalog = cachedCatalog
        if (complete && currentCatalog != null && age in 0 until 300_000L) {
            return currentCatalog
        }
        val target = when {
            next.isNotBlank() -> next
            query.isBlank() -> "/serien"
            else -> "/suche?term=${HttpTransport.encodeQuery(query)}"
        }
        val response = http.get(target)
        val doc = Jsoup.parse(response.body, response.url)
        val page = AccountPage(CatalogMarkup.cards(doc, http, id()), CatalogMarkup.next(doc, http))
        if (complete) {
            cachedCatalog = page
            catalogAt = System.currentTimeMillis()
        }
        return page
    }

    @Synchronized
    @Throws(IOException::class)
    override fun genres(): List<Link> {
        val response = http.get("/serien?by=genre")
        val parsed = GenreIndex.parse(response.body, response.url, ::url)
        genreIndex = parsed
        return GenreIndex.options(parsed)
    }

    @Synchronized
    @Throws(IOException::class)
    override fun browse(query: String, next: String, genre: String): AccountPage {
        if (genre.isBlank()) return browse(query, next)
        if (genreIndex == null) genres()
        return GenreIndex.search(genreIndex.orEmpty(), genre, query)
    }

    @Throws(IOException::class)
    override fun detail(url: String): Detail {
        val response = http.get(url)
        val doc = Jsoup.parse(response.body, response.url)
        val title = CatalogMarkup.text(doc, "h1")
        if (title.isBlank()) {
            throw IOException("Dieser Titel ist gerade nicht verfügbar.")
        }
        val root = ContentIds.rootUrl(response.url)
        var poster = ""
        for (img in doc.select("img[data-src],img[src]")) {
            val raw = if (img.hasAttr("data-src")) img.attr("data-src") else img.attr("src")
            if (raw.contains("/channel/")) {
                poster = CatalogMarkup.asset(response.url, raw)
                break
            }
        }
        val backdrop = CatalogMarkup.asset(response.url, CatalogMarkup.meta(doc, "og:image"))
        if (poster.isBlank()) poster = backdrop
        val anime = Anime(
            url = root,
            title = title,
            poster = poster,
            backdrop = backdrop,
            description = CatalogMarkup.text(doc, ".description-text"),
            label = CatalogMarkup.information(doc),
            aliases = title,
            seriesId = 0L
        )
        val seasons = LinkedHashMap<String, Link>()
        val seasonSuffix = Regex("/staffel-(\\d+)$")
        for (anchor in doc.select("a[href*=staffel-]")) {
            val seasonUrl = url(anchor.absUrl("href"))
            val match = seasonSuffix.find(seasonUrl)
            if (match != null && ContentIds.seriesKey(seasonUrl) == ContentIds.seriesKey(root)) {
                seasons[seasonUrl] = Link("Staffel ${match.groupValues[1]}", seasonUrl)
            }
        }
        val ordered = seasons.values.sortedBy { number(it.url, "staffel") }
        val episodes = ArrayList<Episode>()
        val seen = HashSet<String>()
        val onclickLocationRegex = Regex("(?:window\\.)?location(?:\\.href)?\\s*=\\s*['\"]([^'\"]+)['\"]")
        for (row in doc.select(".episode-row")) {
            var target = if (row.hasAttr("href")) row.absUrl("href") else ""
            if (target.isBlank()) {
                target = row.selectFirst("a[href*=episode-]")?.absUrl("href").orEmpty()
            }
            if (target.isBlank()) {
                target = onclickLocationRegex.find(row.attr("onclick"))?.groupValues?.get(1).orEmpty()
            }
            target = url(target)
            var epNum = CatalogMarkup.text(row, ".episode-number-cell,th")
            if (epNum.isBlank()) epNum = number(target, "episode").toString()
            var epTitle = CatalogMarkup.text(row, ".episode-title-ger")
            if (epTitle.isBlank()) epTitle = CatalogMarkup.text(row, ".episode-title-eng,.episode-title-cell")
            val key = target.ifBlank { epNum }
            if (!seen.add(key)) continue
            val available = target.isNotBlank() &&
                !row.hasClass("disabled") &&
                !row.hasClass("unavailable") &&
                !row.hasAttr("data-unavailable")
            var lang = if (row.select(".svg-flag-german").isEmpty()) "" else "🇩🇪"
            if (!row.select(".svg-flag-english").isEmpty()) lang += " 🇬🇧"
            episodes.add(
                Episode(
                    title = epTitle.ifBlank { "Episode $epNum" },
                    url = target,
                    number = epNum,
                    languages = lang.trim(),
                    available = available,
                    seen = false,
                    releasedAt = CatalogMarkup.releasedAt(row)
                )
            )
        }
        return Detail(anime, ordered, episodes.toList())
    }

    @Throws(IOException::class)
    override fun episode(url: String): EpisodePage {
        val response = http.get(url)
        val doc = Jsoup.parse(response.body, response.url)
        val offers = ArrayList<Provider>()
        for (element in doc.select("[data-play-url]")) {
            val target = url(element.attr("data-play-url"))
            if (target.isBlank()) continue
            val lang = element.attr("data-language-label")
            val lower = lang.lowercase(Locale.ROOT)
            var track = if (lower.contains("engl")) "en" else "de"
            if (lower.contains("untertitel")) {
                track = if (track == "en") "ja+en" else "ja+de"
            }
            offers.add(
                Provider(
                    name = element.attr("data-provider-name"),
                    language = lang,
                    url = target,
                    trackKey = track,
                    linkId = element.attr("data-link-id")
                )
            )
        }
        offers.sortBy { if (it.name.equals("VOE", ignoreCase = true)) 0 else 1 }
        return EpisodePage(
            title = CatalogMarkup.text(doc, "h1"),
            providers = offers.toList(),
            seriesId = 0L,
            episodeId = 0L,
            seasonNumber = number(response.url, "staffel"),
            episodeNumber = number(response.url, "episode")
        )
    }

    override fun acceptBrowserSession(origin: String, cookies: String) {
        http.acceptBrowserSession(origin, cookies)
    }

    @Throws(IOException::class)
    override fun resolve(offer: Provider): Media =
        StreamResolver(http.transport, http.cookies, http.config.hosts, http.url("/")).resolve(offer)

    companion object {
        fun number(url: String, field: String): Int =
            Regex("/$field-(\\d+)").find(url)?.groupValues?.get(1)?.toIntOrNull() ?: 0
    }
}
