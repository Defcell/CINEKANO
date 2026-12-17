package app.cinekano.core

import app.cinekano.core.Models.Anime
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import java.net.URI
import java.time.LocalDate

internal object CatalogMarkup {
    private val seriesPathRegex = Regex("/serie/[^/]+/?")
    private val yearRegex = Regex("\\b(?:19|20)\\d{2}\\b")
    private val nextTextRegex = Regex("(?i).*(weiter|next|→|»).*")

    fun text(element: Element, selector: String): String =
        element.selectFirst(selector)?.text()?.trim().orEmpty()

    fun image(element: Element): String {
        val img = element.selectFirst("img[data-src],img[src]") ?: return ""
        val value = if (img.hasAttr("data-src")) img.attr("data-src") else img.attr("src")
        return asset(img.baseUri(), value)
    }

    fun asset(base: String, raw: String?): String {
        return try {
            if (raw.isNullOrBlank()) "" else HttpTransport.https(URI.create(base).resolve(raw).toString()).toString()
        } catch (_: Exception) {
            ""
        }
    }

    fun meta(doc: Document, name: String): String =
        doc.selectFirst("meta[property='$name'],meta[name='$name']")?.attr("content").orEmpty()

    fun container(anchor: Element): Element {
        var cursor: Element? = anchor
        for (i in 0 until 4) {
            if (cursor == null) break
            val isCard = cursor == anchor || cursor.classNames().any { name ->
                name == "card" ||
                    name == "poster" ||
                    name == "top" ||
                    name.startsWith("card-mini") ||
                    name.startsWith("home-hero") ||
                    name == "show-card" ||
                    name == "cover-card"
            }
            if (isCard && cursor.selectFirst("img") != null) return cursor
            cursor = cursor.parent()
        }
        return anchor
    }

    fun title(anchor: Element): String {
        var title = text(
            anchor,
            ".poster__title,.top__title,.slide__title,.show-title,.home-hero-title,h2,h3,h4,h5,h6"
        )
        if (title.isBlank()) title = anchor.attr("title")
        if (title.isBlank()) title = anchor.text()
        if (title.isBlank()) {
            title = anchor.selectFirst("img[alt]")?.attr("alt").orEmpty()
        }
        return title
    }

    fun cards(element: Element, http: CatalogHttp, kind: String): List<Anime> {
        val all = LinkedHashMap<String, Anime>()
        val area = if (kind == "movies") element.selectFirst("#dle-content") ?: element else element
        val selector = if (kind == "movies") "a[href*='/films/']" else "a[href*='/serie/']"
        for (anchor in area.select(selector)) {
            val url = http.url(anchor.absUrl("href"))
            val id = ContentIds.seriesKey(url)
            if (id.isBlank()) continue
            if (kind == "series" && !seriesPathRegex.matches(URI.create(url).path ?: "")) continue
            val box = container(anchor)
            var cardTitle = title(anchor)
            if (cardTitle.isBlank()) {
                cardTitle = text(box, ".poster__title,.show-title,h2,h3,h4,h5,h6")
            }
            if (cardTitle.isBlank()) continue
            val image = image(box)
            val previous = all[id]
            if (previous != null) {
                if (!image.contains("/channel/") || previous.poster.contains("/channel/")) continue
                cardTitle = previous.title
            }
            val yearMatch = yearRegex.find(text(box, ".poster__subtitle,.poster__year,.year"))
            val label = yearMatch?.value.orEmpty()
            all[id] = Anime(
                url = ContentIds.rootUrl(url),
                title = cardTitle,
                poster = image,
                backdrop = previous?.backdrop ?: image,
                description = "",
                label = label,
                aliases = cardTitle,
                seriesId = 0L
            )
        }
        return all.values.toList()
    }

    fun releasedAt(row: Element): String {
        val date = row.selectFirst("time[datetime],[itemprop=datePublished],.episode-date,.episode-air-date")
            ?: return ""
        val value = when {
            date.hasAttr("datetime") -> date.attr("datetime")
            date.hasAttr("content") -> date.attr("content")
            else -> date.text()
        }
        return try {
            LocalDate.parse(value.substring(0, 10)).toString()
        } catch (_: Exception) {
            if (value.length < 40) value else ""
        }
    }

    fun information(doc: Document): String {
        val values = LinkedHashSet<String>()
        val selector =
            "[itemprop=dateCreated],[itemprop=datePublished],[itemprop=genre],.pmovie__year,.pmovie__age,.show-year,.series-genres,.genre-badges,a[href*='/jahr/'],a[href*='/genre/'],.series-hero__meta"
        for (element in doc.select(selector)) {
            val value = element.text().trim()
            if (value.isNotBlank() && value.length < 180) values.add(value)
        }
        return values.joinToString(" · ")
    }

    fun next(doc: Document, http: CatalogHttp): String {
        var anchor = doc.selectFirst(
            "a[rel=next],.pagination__btn-loader a[href],.pnext a[href],.pagination a[aria-label*='Next'],.pagination a[aria-label*='Weiter']"
        )
        if (anchor == null) {
            val active = doc.selectFirst(".pagination .active,.navigation .current")
            val sibling = active?.nextElementSibling()
            if (sibling != null) {
                anchor = if (sibling.tagName() == "a") sibling else sibling.selectFirst("a[href]")
            }
        }
        if (anchor == null) {
            anchor = doc.select(".navigation a[href],.pagination a[href]")
                .firstOrNull { nextTextRegex.matches(it.text()) }
        }
        return if (anchor == null) "" else http.url(anchor.absUrl("href"))
    }
}
