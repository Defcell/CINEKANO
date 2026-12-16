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

class CatalogGateway(
    site: SiteClient,
    configs: List<CatalogConfig>,
    transport: HttpTransport = HttpTransport()
) {
    private val sources = HashMap<String, CatalogSource>()
    private val publicLists = HashMap<String, PublicCollections>()

    init {
        publicLists["anime"] = PublicCollections(
            CatalogConfig("anime", "${SiteParser.BASE}/", setOf("aniworld.to")),
            transport
        )
        for (config in configs) {
            if (config.id == "series") {
                publicLists["series"] = PublicCollections(config, transport)
            }
        }
        sources["anime"] = object : CatalogSource {
            override fun id(): String = "anime"
            override fun url(candidate: String): String = SiteParser.siteUrl(candidate)

            @Throws(IOException::class)
            override fun home(force: Boolean): Home = site.home(force)

            @Throws(IOException::class)
            override fun calendar(): Map<String, List<CalendarEpisode>> = site.calendar()

            @Throws(IOException::class)
            override fun browse(query: String, next: String): AccountPage = AccountPage(
                items = if (query.isBlank()) site.catalog() else SiteParser.search(site.catalog(), query),
                nextUrl = ""
            )

            @Throws(IOException::class)
            override fun genres(): List<Link> = site.genres()

            @Throws(IOException::class)
            override fun browse(query: String, next: String, genre: String): AccountPage =
                if (genre.isBlank()) browse(query, next) else site.browseGenre(query, genre)

            @Throws(IOException::class)
            override fun detail(url: String): Detail = site.detail(url)

            @Throws(IOException::class)
            override fun episode(url: String): EpisodePage = site.episode(url)

            @Throws(IOException::class)
            override fun resolve(offer: Provider): Media = site.resolve(offer)
        }
        for (config in configs) {
            val source: CatalogSource = when (config.id) {
                "movies" -> MovieCatalog(config, transport)
                "series" -> SeriesCatalog(config, transport)
                else -> throw IllegalArgumentException("Unknown catalogue")
            }
            sources[config.id] = source
        }
    }

    fun publicCollections(id: String): PublicCollections =
        requireNotNull(publicLists[id]) { "Unknown public collection catalogue: $id" }

    fun source(id: String): CatalogSource =
        sources[id] ?: throw IllegalArgumentException("Unknown catalogue")
}
