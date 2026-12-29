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

/** Local-only public implementation. No remote catalogue, credentials or media endpoints. */
class CatalogGateway {
    private val lists = PublicCollections()
    private val sources = listOf("anime", "series", "movies").associateWith { LocalSource(it) }

    fun publicCollections(id: String): PublicCollections {
        require(id in sources)
        return lists
    }

    fun source(id: String): CatalogSource = sources.getValue(id)

    private class LocalSource(private val category: String) : CatalogSource {
        override fun id() = category
        override fun url(candidate: String) = candidate.takeIf { it.startsWith("cinekano-anime://mal/") }.orEmpty()
        override fun home(force: Boolean) = Home(emptyList(), emptyList())
        override fun browse(query: String, next: String) = AccountPage(emptyList(), "")
        override fun detail(url: String): Detail = unavailable()
        override fun episode(url: String): EpisodePage = unavailable()
        override fun resolve(offer: Provider): Media = unavailable()
    }
}

internal fun unavailable(): Nothing = throw IOException("No external catalogue configured.")
