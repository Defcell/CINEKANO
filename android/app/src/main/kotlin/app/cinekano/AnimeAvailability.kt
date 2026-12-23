package app.cinekano

import app.cinekano.core.ContentIds
import app.cinekano.core.Models.Anime
import app.cinekano.core.Models.Detail

internal object AnimeAvailability {
    fun inComingSeason(item: Anime, upcoming: List<Anime>): Boolean {
        if (AnimeSeasons.isSeasonItem(item)) {
            return upcoming.any { AnimeSeasons.sameMalEntry(it, item) }
        }
        val slug = ContentIds.seriesKey(item.url).substringAfterLast('/')
        return upcoming.any { candidate ->
            AnimePlaybackCatalogue.localSeasonForMal(candidate.url)?.first == slug ||
                AnimeSeasons.match(candidate, listOf(item)) != null
        }
    }

    /** Null keeps a result whose availability cannot be checked within the search budget. */
    fun check(root: String, load: (String) -> Detail, hasProviders: (String) -> Boolean): Boolean? {
        val first = load(root)
        val episodes = first.episodes.toMutableList()
        val checked = mutableSetOf<String>()
        fun checkOffers(): Boolean {
            val candidates = episodes.filter { it.available && it.url.isNotBlank() && it.url !in checked }
            return candidates.distinctBy { it.url }.take(3 - checked.size).any { episode ->
                checked.add(episode.url)
                hasProviders(episode.url)
            }
        }
        if (checkOffers()) return true
        val seasons = first.seasons.map { it.url }.filter {
            it.isNotBlank() && it != root && ContentIds.seriesKey(it) == ContentIds.seriesKey(root)
        }.distinct()
        // More seasons might have providers. Avoid removing the title based on a partial check.
        if (seasons.size > 5 || checked.size >= 3 && seasons.isNotEmpty()) return null
        for (season in seasons) {
            episodes.addAll(load(season).episodes)
            if (checkOffers()) return true
            if (checked.size >= 3) return null
        }
        return if (episodes.any { it.available && it.url.isNotBlank() && it.url !in checked }) null else false
    }
}
