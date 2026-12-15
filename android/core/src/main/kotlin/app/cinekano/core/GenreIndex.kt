package app.cinekano.core

import app.cinekano.core.Models.AccountPage
import app.cinekano.core.Models.Anime
import app.cinekano.core.Models.Link
import org.jsoup.Jsoup

/** Genre membership comes from the current public catalogue, never from title guesses. */
internal object GenreIndex {
    fun parse(
        html: String,
        base: String,
        safeUrl: (String) -> String
    ): Map<String, List<Anime>> {
        val result = LinkedHashMap<String, List<Anime>>()
        for (heading in Jsoup.parse(html, base).select("h3")) {
            val list = heading.parent()?.nextElementSibling()
            if (list == null || !list.hasClass("series-list")) continue
            val titles = ArrayList<Anime>()
            for (anchor in list.select("a[href]")) {
                val url = safeUrl(anchor.absUrl("href"))
                if (url.isBlank() || anchor.text().isBlank()) continue
                val li = anchor.closest("li")
                val aliases = li?.attr("data-search") ?: anchor.text()
                titles.add(
                    Anime(
                        url = ContentIds.rootUrl(url),
                        title = anchor.text(),
                        poster = "",
                        backdrop = "",
                        description = "",
                        label = "",
                        aliases = aliases,
                        seriesId = 0L
                    )
                )
            }
            val genre = heading.text().replace("filter.genre_", "").replace('-', ' ')
            if (titles.isNotEmpty()) result[genre] = titles.toList()
        }
        return result.toMap()
    }

    fun options(index: Map<String, List<Anime>>): List<Link> =
        index.keys.map { Link(it, it) }

    fun search(index: Map<String, List<Anime>>, genre: String, query: String): AccountPage {
        val items = index[genre].orEmpty()
        return AccountPage(
            items = if (query.isBlank()) items else SiteParser.search(items, query),
            nextUrl = ""
        )
    }
}
