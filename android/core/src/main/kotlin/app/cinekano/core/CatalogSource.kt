package app.cinekano.core

import app.cinekano.core.Models.AccountPage
import app.cinekano.core.Models.CalendarEpisode
import app.cinekano.core.Models.Detail
import app.cinekano.core.Models.EpisodePage
import app.cinekano.core.Models.Home
import app.cinekano.core.Models.Link
import app.cinekano.core.Models.Media
import app.cinekano.core.Models.Provider
import java.io.IOException

/** A public catalogue has no access to the anime account or its cookies. */
interface CatalogSource {
    fun id(): String
    fun url(candidate: String): String

    @Throws(IOException::class)
    fun home(force: Boolean): Home

    @Throws(IOException::class)
    fun calendar(): Map<String, List<CalendarEpisode>> = emptyMap()

    @Throws(IOException::class)
    fun browse(query: String, next: String): AccountPage

    @Throws(IOException::class)
    fun genres(): List<Link> = emptyList()

    @Throws(IOException::class)
    fun browse(query: String, next: String, genre: String): AccountPage = browse(query, next)

    @Throws(IOException::class)
    fun detail(url: String): Detail

    @Throws(IOException::class)
    fun episode(url: String): EpisodePage

    @Throws(IOException::class)
    fun resolve(offer: Provider): Media

    fun acceptBrowserSession(origin: String, cookies: String) {}
}
