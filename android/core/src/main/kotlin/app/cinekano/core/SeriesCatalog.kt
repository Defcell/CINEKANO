package app.cinekano.core

import app.cinekano.core.Models.AccountPage
import app.cinekano.core.Models.Anime
import app.cinekano.core.Models.CalendarEpisode
import app.cinekano.core.Models.Detail
import app.cinekano.core.Models.Episode
import app.cinekano.core.Models.EpisodePage
import app.cinekano.core.Models.Home
import app.cinekano.core.Models.Link
import app.cinekano.core.Models.Media
import app.cinekano.core.Models.Provider
import app.cinekano.core.Models.Shelf
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import java.io.IOException
import java.time.LocalDate
import java.util.Locale
import java.util.TreeMap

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

    @Throws(IOException::class)
    override fun calendar(): Map<String, List<CalendarEpisode>> {
        var lastError: IOException? = null
        try {
            val apiResponse = http.get("/api/calendar")
            val trimmed = apiResponse.body.trim()
            if (trimmed.startsWith("{")) {
                val parsed = parseCalendarJson(trimmed, apiResponse.url)
                if (parsed.isNotEmpty()) return parsed
            }
        } catch (error: IOException) {
            lastError = error
        } catch (_: RuntimeException) {
        }

        for (path in listOf("/serienkalender", "/kalender")) {
            try {
                val htmlResponse = http.get(path)
                val doc = Jsoup.parse(htmlResponse.body, htmlResponse.url)
                val parsed = parseCalendarHtml(doc, htmlResponse.url)
                if (parsed.isNotEmpty()) return parsed
            } catch (error: IOException) {
                lastError = error
            }
        }

        if (lastError != null) throw lastError
        return emptyMap()
    }

    private fun parseCalendarJson(raw: String, baseUrl: String): Map<String, List<CalendarEpisode>> {
        val data = JsonParser.parseString(raw).asJsonObject
        val days = TreeMap<String, List<CalendarEpisode>>()
        for ((dayKey, element) in data.entrySet()) {
            if (!element.isJsonArray) continue
            val entries = element.asJsonArray.mapNotNull { value ->
                if (!value.isJsonObject) return@mapNotNull null
                val e = value.asJsonObject
                val rawUrl = jsonString(e, "url")
                    .ifBlank { jsonString(e, "episode_url") }
                    .ifBlank { jsonString(e, "episodeUrl") }
                    .ifBlank { jsonString(e, "series_url") }
                    .ifBlank { jsonString(e, "seriesUrl") }
                    .ifBlank { jsonString(e, "link") }
                    .ifBlank { jsonString(e, "href") }
                    .ifBlank {
                        val slug = jsonString(e, "series_slug").ifBlank { jsonString(e, "slug") }
                        if (slug.isNotBlank()) "/serie/$slug" else ""
                    }
                val targetUrl = url(rawUrl)
                val title = jsonString(e, "title")
                if (title.isBlank() && targetUrl.isBlank()) return@mapNotNull null
                val posterRaw = jsonString(e, "cover_url").ifBlank { jsonString(e, "poster") }
                CalendarEpisode(
                    date = dayKey,
                    time = jsonString(e, "time"),
                    title = title,
                    url = targetUrl,
                    poster = CatalogMarkup.asset(baseUrl, posterRaw),
                    language = jsonString(e, "language").ifBlank { jsonString(e, "language_id") },
                    trackKey = CatalogMarkup.calendarTrack(e),
                    released = e.has("released") && !e.get("released").isJsonNull && e.get("released").asBoolean,
                )
            }
            if (entries.isNotEmpty()) days[dayKey] = entries
        }
        return days
    }

    private fun parseCalendarHtml(doc: Document, baseUrl: String): Map<String, List<CalendarEpisode>> {
        val days = TreeMap<String, List<CalendarEpisode>>()
        val isoDateRegex = Regex("\\b\\d{4}-\\d{2}-\\d{2}\\b")
        val timeRegex = Regex("\\b(\\d{1,2}:\\d{2})\\b")
        val containers = doc.select("[data-date], .calendar-day, section, .day-group")
        for (container in containers) {
            val rawDate = container.attr("data-date").ifBlank {
                isoDateRegex.find(container.selectFirst("h2,h3,.calendar-date")?.text().orEmpty())?.value.orEmpty()
            }
            val dayKey = try {
                if (rawDate.length >= 10) LocalDate.parse(rawDate.substring(0, 10)).toString() else ""
            } catch (_: Exception) {
                ""
            }
            if (dayKey.isBlank()) continue
            val items = ArrayList<CalendarEpisode>()
            val seen = HashSet<String>()
            for (anchor in container.select("a[href*='/serie/']")) {
                val targetUrl = url(anchor.absUrl("href"))
                if (targetUrl.isBlank()) continue
                val card = anchor.closest(".calendar-item,.episode-card,.v2-poster,.series-item,li,tr") ?: anchor
                val title = CatalogMarkup.title(anchor)
                    .ifBlank { CatalogMarkup.text(card, ".title,.series-title,h3,h4") }
                if (title.isBlank()) continue
                val time = CatalogMarkup.text(card, "time,.time,.calendar-time")
                    .ifBlank { timeRegex.find(card.text())?.groupValues?.get(1).orEmpty() }
                val langText = card.attr("data-language")
                    .ifBlank { CatalogMarkup.episodeLanguages(card, animeCatalog = false) }
                    .ifBlank { CatalogMarkup.text(card, ".language,.lang,.badge") }
                val poster = CatalogMarkup.image(card)
                val released = !card.hasClass("upcoming") &&
                    !card.hasClass("is-unreleased") &&
                    card.attr("data-released") != "0"
                val key = "$targetUrl#$time#$langText"
                if (seen.add(key)) {
                    items.add(
                        CalendarEpisode(
                            date = dayKey,
                            time = time,
                            title = title,
                            url = targetUrl,
                            poster = poster.ifBlank { CatalogMarkup.asset(baseUrl, "") },
                            language = langText,
                            released = released,
                        )
                    )
                }
            }
            if (items.isNotEmpty()) days[dayKey] = items
        }
        return days
    }

    private fun jsonString(obj: JsonObject, key: String): String {
        val element = obj.get(key)
        return if (element == null || element.isJsonNull) "" else element.asString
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
        val episodes = LinkedHashMap<String, Episode>()
        val onclickLocationRegex = Regex("(?:window\\.)?location(?:\\.href)?\\s*=\\s*['\"]([^'\"]+)['\"]")
        val upcomingLabel = Regex("""\b(?:demnächst|coming soon)\b""", RegexOption.IGNORE_CASE)
        val today = java.time.LocalDate.now()
        for (row in doc.select(".episode-row, tr.episode-unavailable, tr.is-unreleased, tr.upcoming")) {
            var target = if (row.hasAttr("href")) row.absUrl("href") else ""
            if (target.isBlank()) {
                target = row.selectFirst("a[href*=episode-]")?.absUrl("href").orEmpty()
            }
            if (target.isBlank()) {
                target = onclickLocationRegex.find(row.attr("onclick"))?.groupValues?.get(1).orEmpty()
            }
            target = url(target).takeIf { number(it, "episode") > 0 && ContentIds.seriesKey(it) == ContentIds.seriesKey(root) }.orEmpty()
            val epNum = CatalogMarkup.text(row, ".episode-number-cell,th")
                .ifBlank { row.attr("data-episode-number") }
                .ifBlank { number(target, "episode").takeIf { it > 0 }?.toString().orEmpty() }
            val key = epNum.toIntOrNull()?.toString() ?: epNum
            if (key.isBlank()) continue
            val epTitle = CatalogMarkup.text(row, ".episode-title-ger")
                .ifBlank { CatalogMarkup.text(row, ".episode-title-eng") }
            val releaseBadge = CatalogMarkup.text(row, ".badge-release")
            val releasedAt = CatalogMarkup.releasedAt(row).ifBlank { releaseBadge }
            val futureDate = releasedAt.takeIf { it.isNotBlank() }
                ?.let { runCatching { java.time.LocalDate.parse(it) }.getOrNull() }
                ?.isAfter(today) == true
            val available = target.isNotBlank() &&
                !row.`is`(".disabled,.unavailable,.episode-unavailable,.is-unreleased,.upcoming,[data-unavailable],[aria-disabled=true],[data-released=0],[data-released=false]") &&
                row.selectFirst(".episode-unavailable,.is-unreleased,.upcoming,.badge-upcoming,[aria-disabled=true]") == null &&
                !upcomingLabel.containsMatchIn(row.text()) &&
                !futureDate
            val episode = Episode(
                title = epTitle.ifBlank { "Episode $epNum" },
                url = target,
                number = epNum,
                languages = CatalogMarkup.episodeLanguages(row, animeCatalog = false),
                available = available,
                seen = false,
                releasedAt = releasedAt
            )
            if (episodes[key]?.available != true) episodes[key] = episode
        }
        return Detail(anime, ordered, episodes.values.toList())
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
            val track = ProviderLanguages.key(element.attr("data-track-key"))
                ?: ProviderLanguages.key(lang) ?: "und"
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
            providers = ProviderLanguages.merge(offers),
            seriesId = 0L,
            episodeId = 0L,
            seasonNumber = number(response.url, "staffel"),
            episodeNumber = number(response.url, "episode"),
            description = SiteParser.episodeDescription(doc)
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
