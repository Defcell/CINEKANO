package app.cinekano.core

import app.cinekano.core.Models.Detail
import app.cinekano.core.Models.Episode
import java.io.IOException

/** Resolves actual available neighbours, including across season boundaries. */
class EpisodeNavigator(private val source: CatalogSource) {
    data class Neighbours(val previous: Episode?, val next: Episode?, val seasonEpisodes: List<Episode> = emptyList())

    private val cache = object : LinkedHashMap<String, Detail>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Detail>?): Boolean =
            size > 8
    }

    @Throws(IOException::class)
    private fun detail(url: String): Detail =
        cache[url] ?: source.detail(url).also { cache[url] = it }

    @Throws(IOException::class)
    fun around(current: String): Neighbours {
        if (source.id() == "movies") return Neighbours(null, null)
        val seasonUrl = season(source.url(current))
        if (seasonUrl.isBlank()) return Neighbours(null, null)
        val page = detail(seasonUrl)
        val episodes = page.episodes.filter { it.available }
        val index = episodes.indexOfFirst {
            ContentIds.episodeKey(it.url) == ContentIds.episodeKey(current)
        }
        if (index < 0) return Neighbours(null, null)

        var previous: Episode? = if (index > 0) episodes[index - 1] else null
        var next: Episode? = if (index + 1 < episodes.size) episodes[index + 1] else null

        val seasons = page.seasons
            .filter { season(it.url).isNotBlank() }
            .distinct()
            .sortedBy { number(it.url) }
        val active = seasons.indexOfFirst { number(it.url) == number(seasonUrl) }
        if (active >= 0) {
            if (previous == null) {
                for (i in active - 1 downTo 0) {
                    val other = detail(seasons[i].url).episodes.filter { it.available }
                    if (other.isNotEmpty()) {
                        previous = other.last()
                        break
                    }
                }
            }
            if (next == null) {
                for (i in active + 1 until seasons.size) {
                    val other = detail(seasons[i].url).episodes.filter { it.available }
                    if (other.isNotEmpty()) {
                        next = other.first()
                        break
                    }
                }
            }
        }
        return Neighbours(previous, next, page.episodes)
    }

    companion object {
        private val seasonPrefixRegex = Regex("^(.*?/staffel-\\d+)")
        private val seasonNumberRegex = Regex("/staffel-(\\d+)")

        private fun season(url: String): String =
            seasonPrefixRegex.find(url)?.groupValues?.get(1).orEmpty()

        private fun number(url: String): Int =
            seasonNumberRegex.find(url)?.groupValues?.get(1)?.toIntOrNull() ?: 0
    }
}
