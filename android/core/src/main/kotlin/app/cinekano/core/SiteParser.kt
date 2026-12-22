package app.cinekano.core

import app.cinekano.core.Models.AccountPage
import app.cinekano.core.Models.Anime
import app.cinekano.core.Models.Detail
import app.cinekano.core.Models.Episode
import app.cinekano.core.Models.EpisodePage
import app.cinekano.core.Models.Home
import app.cinekano.core.Models.Link
import app.cinekano.core.Models.LoginForm
import app.cinekano.core.Models.Provider
import app.cinekano.core.Models.Shelf
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import java.net.URI
import java.text.Normalizer
import java.util.Locale
import java.util.TreeMap

/** Parses public HTML as data; never executes site scripts, ads or page layouts. */
object SiteParser {
    const val BASE = "https://aniworld.to"
    private val SERIES = Regex("^/(?:anime/|anime/stream/)[^/]+/?$")
    private val seriesKeyRegex = Regex("^(https://aniworld\\.to/anime/(?:stream/)?[^/?#]+)")
    private val avifFormatRegex = Regex("([?&]format=)avif(?=&|$)")
    private val whitespaceRegex = Regex("\\s+")
    private val seriesIdRegex = Regex("[\"']seriesId[\"']\\s*:\\s*(\\d+)")
    private val episodeIdRegex = Regex("[\"']episodeId[\"']\\s*:\\s*(\\d+)")
    private val seasonRegex = Regex("/staffel-(\\d+)(?:/|$)")
    private val seasonNumberRegex = Regex("/staffel-(\\d+)")
    private val episodeNumbersRegex = Regex("/staffel-(\\d+)/episode-(\\d+)")
    private val quoteRegex = Regex("['\"]([^'\"]+)['\"]")
    private val seasonOneTextRegex = Regex("(?i)(staffel |season )?1")
    private val nextLinkTextRegex = Regex("(?i)(next|weiter|nächste|›|»)")
    private val actionLabelRegex = Regex(
        "(?i)(open|öffnen|ansehen|anschauen|jetzt anschauen|watch|view|play|details|mehr|more|serie ansehen|view series|remove|entfernen)"
    )

    fun siteUrl(value: String?): String {
        if (value.isNullOrBlank()) return ""
        return try {
            val uri = URI.create("$BASE/").resolve(value.trim())
            if (
                !"https".equals(uri.scheme, ignoreCase = true) ||
                !"aniworld.to".equals(uri.host, ignoreCase = true) ||
                uri.rawUserInfo != null ||
                (uri.port != -1 && uri.port != 443)
            ) {
                ""
            } else {
                uri.toString()
            }
        } catch (_: IllegalArgumentException) {
            ""
        }
    }

    private fun doc(html: String, url: String): Document =
        Jsoup.parse(html, url).apply {
            select("script,style,noscript,.visually-hidden,.sr-only").remove()
        }

    private fun text(element: Element, selector: String): String =
        element.selectFirst(selector)?.text()?.trim().orEmpty()

    /** AniWorld publishes the same media in WebP for older Android decoders. */
    fun compatibleArtworkUrl(value: String?): String {
        val url = siteUrl(value)
        if (!url.startsWith("$BASE/media/")) return url
        return avifFormatRegex.replace(url, "$1webp")
    }

    private fun largestImage(element: Element, selector: String): String {
        var best = ""
        var bestSize = 0.0
        for (source in element.select(selector)) {
            if (source.attr("type").equals("image/avif", ignoreCase = true)) continue
            for (attr in listOf("srcset", "data-srcset")) {
                for (candidate in source.attr(attr).split(',')) {
                    val parts = candidate.trim().split(whitespaceRegex)
                    val url = compatibleArtworkUrl(parts.firstOrNull().orEmpty())
                    if (url.isBlank()) continue
                    var size = 1.0
                    if (parts.size > 1) {
                        val descriptor = parts[1]
                        size = try {
                            when {
                                descriptor.endsWith("w") -> descriptor.dropLast(1).toDouble()
                                descriptor.endsWith("x") -> 1000.0 * descriptor.dropLast(1).toDouble()
                                else -> 1.0
                            }
                        } catch (_: NumberFormatException) {
                            continue
                        }
                    }
                    if (size > bestSize) {
                        bestSize = size
                        best = url
                    }
                }
            }
        }
        return best
    }

    private fun image(element: Element): String {
        val largest = largestImage(element, "picture source, img")
        if (largest.isNotBlank()) return largest
        val image = element.selectFirst("img") ?: return ""
        for (attr in listOf("data-src", "src")) {
            val url = compatibleArtworkUrl(image.attr(attr))
            if (url.isNotEmpty()) return url
        }
        return ""
    }

    private fun backdrop(element: Element): String {
        val wide = largestImage(element, "source[media*=min-width]")
        return wide.ifBlank { image(element) }
    }

    private fun card(anchor: Element): Anime {
        var cardTitle = text(anchor, ".v2-poster__title,.home-hero-title,h3,h2")
        if (cardTitle.isEmpty()) cardTitle = anchor.attr("title")
        if (cardTitle.isEmpty()) cardTitle = anchor.selectFirst("img")?.attr("alt").orEmpty()
        if (cardTitle.isEmpty()) cardTitle = anchor.text()
        val item = anchor.closest(".series-item")
        val aliases = item?.attr("data-search") ?: cardTitle
        return Anime(
            url = siteUrl(anchor.attr("href")),
            title = cardTitle,
            poster = image(anchor),
            backdrop = "",
            description = "",
            label = "",
            aliases = aliases,
            seriesId = 0L
        )
    }

    fun home(html: String): Home {
        val document = doc(html, BASE)
        val featured = ArrayList<Anime>()
        for (anchor in document.select("a.home-hero-overlay")) {
            val slide = anchor.parent() ?: continue
            val heroTitle = text(anchor, ".home-hero-title")
            featured.add(
                Anime(
                    url = siteUrl(anchor.attr("href")),
                    title = heroTitle,
                    poster = "",
                    backdrop = backdrop(slide),
                    description = "",
                    label = text(anchor, ".home-hero-subtitle"),
                    aliases = heroTitle,
                    seriesId = 0L,
                    portraitBackdrop = image(slide)
                )
            )
        }
        val shelves = ArrayList<Shelf>()
        for (section in document.select("section.v2-section")) {
            val cards = LinkedHashMap<String, Anime>()
            val pane = section.selectFirst(".tab-pane.active")
            for (anchor in (pane ?: section).select("a.v2-poster")) {
                val item = card(anchor)
                if (item.url.isNotEmpty() && item.title.isNotEmpty()) {
                    cards.putIfAbsent(item.url, item)
                }
            }
            if (cards.isNotEmpty()) {
                shelves.add(Shelf(text(section, "h2"), cards.values.toList()))
            }
        }
        if (shelves.isEmpty()) {
            val fallback = catalog(html)
            if (fallback.isNotEmpty()) {
                shelves.add(Shelf("Entdecken", fallback.take(30)))
            }
        }
        if (featured.isEmpty() && shelves.isNotEmpty()) {
            featured.addAll(shelves.first().items.take(5))
        }
        return Home(featured.toList(), shelves.toList())
    }

    fun catalog(html: String): List<Anime> {
        val document = doc(html, BASE)
        val result = LinkedHashMap<String, Anime>()
        for (anchor in document.select("a[href]")) {
            val url = siteUrl(anchor.attr("href"))
            if (url.isEmpty() || !SERIES.matches(URI.create(url).path ?: "")) continue
            val item = card(anchor)
            if (item.title.isNotEmpty() && item.title != "Jetzt anschauen") {
                result.putIfAbsent(url, item)
            }
        }
        return result.values.toList()
    }

    fun search(items: List<Anime>, query: String): List<Anime> {
        val normalized = Normalizer.normalize(query, Normalizer.Form.NFKC)
            .lowercase(Locale.ROOT)
            .trim()
        if (normalized.isEmpty()) return emptyList()
        return items.filter { anime ->
            Normalizer.normalize("${anime.title} ${anime.aliases}", Normalizer.Form.NFKC)
                .lowercase(Locale.ROOT)
                .contains(normalized)
        }
    }

    fun detail(html: String, url: String): Detail {
        val document = doc(html, url)
        val title = text(document, ".series-hero__title,h1")
        val cover = document.selectFirst(".series-hero__poster,.seriesCoverBox")
        val bg = document.selectFirst(".series-backdrop,.backdrop-picture")
        var description = text(document, "[data-desc-text],.series-desc,.seri_des")
        if (description.isEmpty()) {
            description = document.selectFirst("meta[name=description]")?.attr("content").orEmpty()
        }
        val poster = if (cover == null) "" else image(cover)
        val seriesId = seriesIdRegex.find(html)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
        val seriesRoot = seriesKey(url)
        val anime = Anime(
            url = seriesRoot,
            title = title,
            poster = poster,
            backdrop = if (bg == null) poster else backdrop(bg),
            description = description,
            label = text(document, ".series-hero__meta"),
            aliases = title,
            seriesId = seriesId
        )
        val seasonMap = TreeMap<Int, Link>()
        for (anchor in document.select(
            "#season-nav a[href],select[name=season] option[value],select[id*=season] option[value],[data-season-url]"
        )) {
            val raw = when {
                anchor.hasAttr("data-season-url") -> anchor.attr("data-season-url")
                anchor.tagName() == "option" -> anchor.`val`()
                else -> anchor.attr("href")
            }
            val seasonUrl = siteUrl(raw)
            if (seasonUrl.isBlank() || seriesKey(seasonUrl) != seriesRoot) continue
            val match = seasonRegex.find(URI.create(seasonUrl).path ?: "")
            val n = when {
                match != null -> match.groupValues[1].toInt()
                seasonOneTextRegex.matches(anchor.text().trim()) -> 1
                else -> continue
            }
            seasonMap.putIfAbsent(
                n,
                Link(
                    title = if (n == 0) "Filme & Specials" else "Staffel $n",
                    url = "$seriesRoot/staffel-$n"
                )
            )
        }
        if (seasonMap.isEmpty()) {
            val match = seasonNumberRegex.find(url)
            if (match != null) {
                val n = match.groupValues[1].toInt()
                seasonMap[n] = Link(
                    title = if (n == 0) "Filme & Specials" else "Staffel $n",
                    url = "$seriesRoot/staffel-$n"
                )
            }
        }
        val episodes = ArrayList<Episode>()
        for (row in document.select("tr.episode-row")) {
            var link = quoteRegex.find(row.attr("onclick"))?.let { siteUrl(it.groupValues[1]) }.orEmpty()
            if (link.isEmpty()) {
                link = row.selectFirst("a[href]")?.let { siteUrl(it.attr("href")) }.orEmpty()
            }
            val number = text(row, ".episode-number-cell")
            var name = text(row, ".episode-title-ger")
            if (name.isEmpty()) name = text(row, ".episode-title-eng")
            val available = link.isNotEmpty() &&
                !row.hasClass("disabled") &&
                !row.hasClass("is-unreleased") &&
                !row.hasClass("upcoming") &&
                row.attr("data-released") != "0" &&
                row.selectFirst(".episode-unavailable,[aria-disabled=true]") == null
            val seen = row.selectFirst("[data-seen],[data-watched],.is-seen,.is-watched,.seen-eye.active")
            val watched = seen != null && (
                seen.hasClass("is-seen") ||
                    seen.hasClass("is-watched") ||
                    seen.hasClass("active") ||
                    seen.attr("data-seen") == "1" ||
                    seen.attr("data-seen") == "true" ||
                    seen.attr("data-watched") == "1"
                )
            episodes.add(
                Episode(
                    title = name.ifEmpty { "Episode $number" },
                    url = link,
                    number = number,
                    languages = CatalogMarkup.episodeLanguages(row, animeCatalog = true),
                    available = available,
                    seen = watched,
                    releasedAt = CatalogMarkup.releasedAt(row)
                )
            )
        }
        if (episodes.isEmpty()) {
            for (anchor in document.select("#episode-nav a[href]")) {
                val epUrl = siteUrl(anchor.attr("href"))
                if (epUrl.isNotEmpty()) {
                    episodes.add(Episode("Episode ${anchor.text()}", epUrl, anchor.text(), ""))
                }
            }
        }
        return Detail(anime, seasonMap.values.toList(), episodes.toList())
    }

    fun episode(html: String, url: String): EpisodePage {
        val document = doc(html, url)
        val providers = LinkedHashMap<String, Provider>()
        for (element in document.select("[data-play-url]")) {
            val u = siteUrl(element.attr("data-play-url"))
            val key = element.attr("data-link-id")
            var track = element.attr("data-track-key")
            if (track.isBlank()) track = element.attr("data-language-label")
            track = ProviderLanguages.key(track) ?: ProviderLanguages.key(element.attr("data-language-label")) ?: track
            if (u.isNotEmpty()) {
                providers.putIfAbsent(
                    "${key.ifBlank { u }}#$track",
                    Provider(
                        name = element.attr("data-provider-name"),
                        language = element.attr("data-language-label"),
                        url = u,
                        trackKey = track,
                        linkId = key
                    )
                )
            }
        }
        val result = providers.values.sortedBy {
            when {
                it.name.equals("VOE", ignoreCase = true) -> 0
                it.name.equals("Vidmoly", ignoreCase = true) -> 1
                else -> 2
            }
        }
        val seriesId = seriesIdRegex.find(html)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
        val episodeId = episodeIdRegex.find(html)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
        val numbers = episodeNumbersRegex.find(url)
        val season = numbers?.groupValues?.get(1)?.toIntOrNull() ?: 0
        val episodeNumber = numbers?.groupValues?.get(2)?.toIntOrNull() ?: 0
        return EpisodePage(
            title = text(document, ".episode-title,h1"),
            providers = ProviderLanguages.merge(result),
            seriesId = seriesId,
            episodeId = episodeId,
            seasonNumber = season,
            episodeNumber = episodeNumber,
            description = episodeDescription(document)
        )
    }

    /** Summary in the collapsible "Beschreibung anzeigen" block of an episode page, if the site has one. */
    fun episodeDescription(document: Element): String =
        document.selectFirst("div.collapse[id^=desc-] > div")?.text()?.trim().orEmpty()

    fun loginForm(html: String): LoginForm {
        val document = doc(html, "$BASE/login")
        val form = document.selectFirst("form[action='/login'],form[action='https://aniworld.to/login']")
            ?: throw IllegalArgumentException("Anmeldeformular nicht verfügbar.")
        val token = form.selectFirst("input[name=_token]")
        if (token == null || token.`val`().isBlank()) {
            throw IllegalArgumentException("Anmeldeschutz nicht verfügbar.")
        }
        return LoginForm(siteUrl(form.attr("action")), token.`val`())
    }

    fun authenticated(html: String): Boolean {
        val document = doc(html, BASE)
        return document.selectFirst(
            "[data-auth='1'],form[action='/logout'],form[action='https://aniworld.to/logout']"
        ) != null
    }

    internal fun loginRejectedCredentials(html: String): Boolean {
        val document = doc(html, BASE)
        val form = document.selectFirst("form:has(input[name=email]):has(input[name=password])") ?: return false
        if (form.selectFirst("input[name=email].is-invalid,input[name=password].is-invalid") != null) return true
        val error = text(document, ".invalid-feedback,.alert-danger,[role=alert]").lowercase()
        return listOf(
            "credentials do not match", "incorrect password", "invalid credentials",
            "falsches passwort", "ungültige zugangsdaten", "zugangsdaten stimmen",
        ).any(error::contains)
    }

    fun csrf(html: String): String {
        val parsed = Jsoup.parse(html)
        val meta = parsed.selectFirst("meta[name=csrf-token]")
        if (meta != null && meta.attr("content").isNotBlank()) return meta.attr("content")
        return parsed.selectFirst("input[name=_token]")?.`val`().orEmpty()
    }

    fun seriesKey(value: String?): String {
        val url = siteUrl(value)
        if (url.isBlank()) return ""
        return seriesKeyRegex.find(url)?.groupValues?.get(1) ?: url
    }

    fun accountProfile(html: String): String {
        val document = Jsoup.parse(html, BASE)
        val nav = document.selectFirst("header,nav")
        return (nav ?: document).selectFirst("a[href^=/user/]")?.attr("href").orEmpty()
    }

    fun accountList(html: String, url: String): AccountPage {
        val document = doc(html, url)
        val main = document.selectFirst("main,.account-content,#content") ?: document.body()
        val items = LinkedHashMap<String, Anime>()
        for (anchor in main.select("a[href]")) {
            val u = siteUrl(anchor.attr("href"))
            if (u.isBlank() || !SERIES.matches(URI.create(u).path ?: "")) continue
            val anime = accountCard(anchor, main)
            val key = seriesKey(u)
            val previous = items[key]
            if (previous == null || accountScore(anime) > accountScore(previous)) {
                items[key] = anime
            }
        }
        var next = ""
        var nextAnchor = main.selectFirst("a[rel=next]")
        if (nextAnchor == null) {
            nextAnchor = main.select("a[href]").firstOrNull { nextLinkTextRegex.matches(it.text().trim()) }
        }
        if (nextAnchor != null) {
            val candidate = siteUrl(nextAnchor.attr("href"))
            if (candidate.isNotBlank() && URI.create(candidate).path == URI.create(url).path) {
                next = candidate
            }
        }
        return AccountPage(items.values.toList(), next)
    }

    private fun actionLabel(title: String?): Boolean =
        title.isNullOrBlank() || actionLabelRegex.matches(title.trim())

    private fun accountScore(anime: Anime): Int =
        (if (actionLabel(anime.title)) 0 else 4) + (if (anime.poster.isBlank()) 0 else 1)

    private fun accountCard(link: Element, boundary: Element): Anime {
        val direct = card(link)
        var cardTitle = if (actionLabel(direct.title)) "" else direct.title
        var poster = direct.poster
        val key = seriesKey(direct.url)
        var row: Element? = link
        for (depth in 0 until 6) {
            if (row == null || row == boundary) break
            val keys = HashSet<String>()
            for (anchor in row.select("a[href]")) {
                val u = siteUrl(anchor.attr("href"))
                if (u.isNotBlank() && SERIES.matches(URI.create(u).path ?: "")) {
                    keys.add(seriesKey(u))
                }
            }
            if (keys.size > 1 || (keys.isNotEmpty() && key !in keys)) break
            if (cardTitle.isBlank()) {
                for (element in row.select(
                    "[data-series-title],.series-title,.series-name,.card-title,.title,h2,h3,h4,a[title],img[alt]"
                )) {
                    val value = when {
                        element.hasAttr("data-series-title") -> element.attr("data-series-title")
                        element.tagName() == "img" -> element.attr("alt")
                        element.tagName() == "a" && element.hasAttr("title") -> element.attr("title")
                        else -> element.text()
                    }
                    if (!actionLabel(value)) {
                        cardTitle = value.trim()
                        break
                    }
                }
            }
            if (poster.isBlank()) poster = image(row)
            if (cardTitle.isNotBlank() && poster.isNotBlank()) break
            row = row.parent()
        }
        return Anime(direct.url, cardTitle, poster, "", "", "", cardTitle, 0L)
    }

    /** Only explicit HTML5 media sources. No script evaluation or protection bypass. */
    fun media(html: String, pageUrl: String): String? {
        val document = doc(html, pageUrl)
        for (element in document.select("video[src],video source[src]")) {
            try {
                val uri = URI.create(pageUrl).resolve(element.attr("src"))
                if (
                    "https".equals(uri.scheme, ignoreCase = true) &&
                    uri.host != null &&
                    uri.rawUserInfo == null
                ) {
                    return uri.toString()
                }
            } catch (_: IllegalArgumentException) {
            }
        }
        return null
    }
}
