package app.cinekano.core

import app.cinekano.core.Models.AccountPage
import app.cinekano.core.Models.Anime
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import java.io.IOException
import java.net.URI

/** Only the providers' public collection directories. Never uses the signed-in client. */
class PublicCollections internal constructor(
    config: CatalogConfig,
    transport: HttpTransport
) {
    data class Entry(
        val url: String,
        val title: String,
        val author: String,
        val count: String
    )

    data class Directory(
        val entries: List<Entry>,
        val next: String
    )

    private val http = CatalogHttp(config, transport)
    private val prefix = if (config.id == "anime") "/anime/" else "/serie/"

    @Throws(IOException::class)
    private fun read(url: String, path: String): Document {
        val accepted = http.url(url)
        if (accepted.isEmpty() || URI.create(accepted).path != path) {
            throw IOException("Ungültige Adresse der Sammlung.")
        }
        val response = http.get(accepted)
        if (URI.create(response.url).path != path) {
            throw IOException("Sammlung nicht verfügbar.")
        }
        return Jsoup.parse(response.body, response.url)
    }

    private fun next(doc: Document): String {
        val link = doc.selectFirst("a[rel=next][href]") ?: return ""
        val url = http.url(link.absUrl("href"))
        if (url.isEmpty()) return ""
        val nextUri = URI.create(url)
        if (
            nextUri.path != URI.create(doc.location()).path ||
            url == doc.location() ||
            nextUri.query == null ||
            !pageQueryRegex.matches(nextUri.query)
        ) {
            return ""
        }
        return url
    }

    @Throws(IOException::class)
    fun directory(term: String, page: String): Directory {
        val path = "/sammlungen"
        val initial = if (term.isBlank()) {
            path
        } else {
            "$path?sort=followers&q=${HttpTransport.encodeQuery(term.trim())}"
        }
        val doc = read(page.ifBlank { initial }, path)
        val result = LinkedHashMap<String, Entry>()
        for (link in doc.select("a[href*='/sammlung/']")) {
            val url = http.url(link.absUrl("href"))
            if (url.isBlank() || !collectionPathRegex.matches(URI.create(url).path ?: "")) continue
            val tile = link.closest(".collection-tile,.card-body") ?: continue
            val title = (link.selectFirst("h2") ?: link).text().trim()
            if (title.isBlank()) continue
            val owner = tile.selectFirst("a[href*='/user/']")
            val stats = tile.selectFirst(".collection-tile__stats,div.small")
            val count = stats?.text()?.split(" · ")?.firstOrNull()?.replace(nonDigitRegex, "").orEmpty()
            result.putIfAbsent(url, Entry(url, title, owner?.text().orEmpty(), count))
        }
        if (result.isEmpty() && doc.selectFirst("input[name=q]") == null) {
            throw IOException("Sammlungen konnten nicht geladen werden.")
        }
        return Directory(result.values.toList(), next(doc))
    }

    @Throws(IOException::class)
    fun items(collection: Entry, page: String): AccountPage {
        val url = http.url(collection.url)
        val path = URI.create(url).path ?: ""
        if (!collectionPathRegex.matches(path)) throw IOException("Ungültige Sammlung.")
        val doc = read(page.ifBlank { url }, path)
        val result = LinkedHashMap<String, Anime>()
        val itemPathRegex = Regex("${Regex.escape(prefix)}[^/]+/?")
        for (link in doc.select("a.show-card[href]")) {
            val target = http.url(link.absUrl("href"))
            if (target.isBlank() || !itemPathRegex.matches(URI.create(target).path ?: "")) continue
            val heading = link.parent()?.selectFirst("h2[title],h6[title]")
            val image = link.selectFirst("img")
            var title = heading?.attr("title")?.trim().orEmpty()
            if (title.isEmpty() && image != null) title = image.attr("alt").trim()
            if (title.isBlank()) continue
            val poster = if (image == null) {
                ""
            } else {
                http.url(image.absUrl(if (image.hasAttr("data-src")) "data-src" else "src"))
            }
            result.putIfAbsent(target, Anime(target, title, poster, "", "", ""))
        }
        if (result.isEmpty() && doc.selectFirst(".collection-hero__title,.collection-header-title") == null) {
            throw IOException("Sammlung konnte nicht gelesen werden.")
        }
        return AccountPage(result.values.toList(), next(doc))
    }

    companion object {
        private val pageQueryRegex = Regex("(?:.*&)?page=[0-9]+(?:&.*)?")
        private val collectionPathRegex = Regex("/sammlung/[^/]+")
        private val nonDigitRegex = Regex("[^0-9]")
    }
}
