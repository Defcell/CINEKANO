package app.cinekano.core

/** Internal playback references for a title indexed by its canonical MyAnimeList ID. */
object SupplementalAnimeIds {
    private val canonical = Regex("^https://myanimelist[.]net/anime/([1-9][0-9]*)(?:/[^/?#]+)?/?$")
    private val playback = Regex("^cinekano-anime://mal/([1-9][0-9]*)/staffel-1(?:/episode-([1-9][0-9]*))?$")

    fun malId(value: String): Int? =
        (canonical.matchEntire(value) ?: playback.matchEntire(value))?.groupValues?.get(1)?.toIntOrNull()

    fun number(value: String): Int? = playback.matchEntire(value)?.groupValues?.get(2)?.toIntOrNull()

    fun isPlayback(value: String): Boolean = playback.matches(value)

    fun series(id: Int) = "https://myanimelist.net/anime/$id"
    fun season(id: Int) = "cinekano-anime://mal/$id/staffel-1"
    fun episode(id: Int, number: Int) = "${season(id)}/episode-$number"
}
