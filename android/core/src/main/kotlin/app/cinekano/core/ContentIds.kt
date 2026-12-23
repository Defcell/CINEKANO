package app.cinekano.core

import java.net.URI

/** Stable storage identity, independent of the public catalogue's current hostname. */
object ContentIds {
    private val seriesRegex = Regex("^/serie/([^/]+)")
    private val movieRegex = Regex("^/films/(\\d+)-[^/]+\\.html$")
    private val episodeRegex = Regex("/staffel-(\\d+)/episode-(\\d+)")
    private val rootSeriesRegex = Regex("^(/serie/[^/]+)")

    fun seriesKey(value: String?): String {
        if (value == null) return ""
        SupplementalAnimeIds.malId(value)?.let { return SupplementalAnimeIds.series(it) }
        if (value.startsWith("series:") || value.startsWith("movies:")) return value
        val legacy = SiteParser.seriesKey(value)
        if (legacy.isNotBlank()) return legacy
        return try {
            val path = URI.create(value).path ?: ""
            val series = seriesRegex.find(path)
            if (series != null) return "series:${series.groupValues[1]}"
            val movie = movieRegex.find(path)
            if (movie != null) return "movies:${movie.groupValues[1]}"
            ""
        } catch (_: IllegalArgumentException) {
            ""
        }
    }

    fun episodeKey(value: String?): String {
        val root = seriesKey(value)
        if (root.isBlank() || value == null) return ""
        if (root.startsWith("series:")) {
            val match = episodeRegex.find(value)
            return if (match != null) {
                "$root/${match.groupValues[1]}/${match.groupValues[2]}"
            } else {
                root
            }
        }
        return if (root.startsWith("movies:")) root else value
    }

    fun rootUrl(value: String?): String {
        if (value == null) return ""
        SupplementalAnimeIds.malId(value)?.let { return SupplementalAnimeIds.series(it) }
        return try {
            val uri = URI.create(value)
            val path = uri.path ?: ""
            val match = rootSeriesRegex.find(path)
            if (match != null) return uri.resolve(match.groupValues[1]).toString()
            val legacy = SiteParser.seriesKey(value)
            if (legacy.isNotBlank()) return legacy
            if (seriesKey(value).startsWith("movies:")) uri.resolve(path).toString() else ""
        } catch (_: Exception) {
            ""
        }
    }
}
