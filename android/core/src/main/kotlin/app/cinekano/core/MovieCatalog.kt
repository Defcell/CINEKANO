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
import org.jsoup.nodes.Document
import java.io.IOException
import java.net.URI
import java.util.Locale

class MovieCatalog(
    config: CatalogConfig,
    transport: HttpTransport
) : CatalogSource {
    private val http = CatalogHttp(config, transport)

    @Volatile
    private var cached: Home? = null

    @Volatile
    private var cachedAt: Long = 0L

    private val genreUrls = LinkedHashMap<String, String>()

    override fun id(): String = "movies"

    override fun url(candidate: String): String = http.url(candidate)

    @Throws(IOException::class)
    override fun home(force: Boolean): Home {
        val current = cached
        if (!force && current != null && System.currentTimeMillis() - cachedAt < 300_000L) {
            return current
        }
        val response = http.get("/")
        val doc = Jsoup.parse(response.body, response.url)
        val cards = CatalogMarkup.cards(doc, http, id())
        if (cards.isEmpty()) {
            throw IOException("Der Filmkatalog konnte nicht gelesen werden.")
        }
        val shelves = ArrayList<Shelf>()
        val popular = LinkedHashMap<String, Anime>()
        for (top in doc.select("a.top[href]")) {
            for (item in CatalogMarkup.cards(top, http, id())) {
                popular.putIfAbsent(ContentIds.seriesKey(item.url), item)
            }
        }
        if (popular.isNotEmpty()) {
            shelves.add(Shelf("Angesagt", popular.values.toList()))
        }
        val recent = doc.selectFirst(".homeList")
        val fresh = if (recent == null) cards else CatalogMarkup.cards(recent, http, id())
        shelves.add(Shelf("Neu hinzugefügt", fresh.ifEmpty { cards }))
        val featured = if (popular.isEmpty()) cards.take(6) else popular.values.take(6)
        val result = Home(featured, shelves.toList())
        cached = result
        cachedAt = System.currentTimeMillis()
        return result
    }

    @Throws(IOException::class)
    override fun browse(query: String, next: String): AccountPage {
        val initial = if (query.isBlank()) {
            "/films/"
        } else {
            "/index.php?do=search&subaction=search&story=${HttpTransport.encodeQuery(query)}"
        }
        val response = http.get(next.ifBlank { initial })
        val doc = Jsoup.parse(response.body, response.url)
        return AccountPage(CatalogMarkup.cards(doc, http, id()), CatalogMarkup.next(doc, http))
    }

    @Synchronized
    @Throws(IOException::class)
    override fun genres(): List<Link> {
        val response = http.get("/films/")
        val doc = Jsoup.parse(response.body, response.url)
        genreUrls.clear()
        for (block in doc.select(".side-block")) {
            if (CatalogMarkup.text(block, ".side-block__title").equals("Genres", ignoreCase = true)) {
                for (anchor in block.select("a[href]")) {
                    val u = http.url(anchor.absUrl("href"))
                    if (u.isNotBlank()) genreUrls[anchor.text()] = u
                }
            }
        }
        return genreUrls.keys.map { Link(it, it) }
    }

    @Synchronized
    @Throws(IOException::class)
    override fun browse(query: String, next: String, genre: String): AccountPage {
        if (genre.isBlank()) return browse(query, next)
        if (genreUrls.isEmpty()) genres()
        val initial = genreUrls[genre] ?: throw IOException("Dieses Genre ist nicht verfügbar.")
        val response = http.get(next.ifBlank { initial })
        val doc = Jsoup.parse(response.body, response.url)
        val cards = CatalogMarkup.cards(doc, http, id())
        return AccountPage(
            items = if (query.isBlank()) cards else SiteParser.search(cards, query),
            nextUrl = CatalogMarkup.next(doc, http)
        )
    }

    @Throws(IOException::class)
    override fun detail(url: String): Detail {
        val response = http.get(url)
        val doc = Jsoup.parse(response.body, response.url)
        val title = CatalogMarkup.text(doc, "h1")
        if (title.isBlank()) throw IOException("Dieser Film ist gerade nicht verfügbar.")
        val poster = CatalogMarkup.asset(response.url, CatalogMarkup.meta(doc, "og:image"))
        var description = CatalogMarkup.text(
            doc,
            ".full__desc,.full-text,.fdesc,.full-desc,.text[itemprop=description],[itemprop=description]"
        )
        if (description.isBlank()) description = CatalogMarkup.meta(doc, "description")
        val item = Anime(
            url = ContentIds.rootUrl(response.url),
            title = title,
            poster = poster,
            backdrop = poster,
            description = description,
            label = CatalogMarkup.information(doc),
            aliases = title,
            seriesId = 0L
        )
        return Detail(
            anime = item,
            seasons = emptyList(),
            episodes = listOf(
                Episode(
                    title = title,
                    url = response.url,
                    number = "1",
                    languages = "",
                    available = offers(doc).isNotEmpty(),
                    seen = false
                )
            )
        )
    }

    private fun offers(doc: Document): List<Provider> {
        val result = ArrayList<Provider>()
        val seen = HashSet<String>()
        for (frame in doc.select(".tabs-block__content iframe[src],.tabs-block__content iframe[data-src]")) {
            val raw = if (frame.hasAttr("data-src")) frame.attr("data-src") else frame.attr("src")
            val target = CatalogMarkup.asset(doc.baseUri(), raw)
            if (target.isBlank() || !seen.add(target)) continue
            val host = URI.create(target).host.lowercase(Locale.ROOT)
            if (host.contains("youtube") || host.contains("youtu.be")) continue
            val name = if (host == "voe.sx" || host.endsWith(".voe.sx")) "VOE" else "Video"
            result.add(Provider(name, "Deutsch", target, "de", ""))
        }
        result.sortBy { if (it.name == "VOE") 0 else 1 }
        return result.toList()
    }

    @Throws(IOException::class)
    override fun episode(url: String): EpisodePage {
        val response = http.get(url)
        val doc = Jsoup.parse(response.body, response.url)
        return EpisodePage(CatalogMarkup.text(doc, "h1"), offers(doc))
    }

    @Throws(IOException::class)
    override fun resolve(offer: Provider): Media =
        StreamResolver(http.transport, http.cookies, http.config.hosts, http.url("/")).resolve(offer)
}
