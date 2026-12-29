package app.cinekano.core

import app.cinekano.core.Models.AccountPage
import app.cinekano.core.Models.Anime
import app.cinekano.core.Models.CalendarEpisode
import app.cinekano.core.Models.Collection
import app.cinekano.core.Models.CollectionDetails
import app.cinekano.core.Models.Detail
import app.cinekano.core.Models.EpisodePage
import app.cinekano.core.Models.Home
import app.cinekano.core.Models.Link
import app.cinekano.core.Models.Media
import app.cinekano.core.Models.Membership
import app.cinekano.core.Models.Provider
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream

/** Inert compatibility API for local profiles and lists. No network or session storage. */
@Suppress("UNUSED_PARAMETER")
class SiteClient {
    fun signedIn(): Boolean = false
    fun homeStale(): Boolean = false
    fun cachedCatalogue(): List<Anime> = emptyList()
    fun catalogStale(): Boolean = false
    fun accountScope(): String = "guest"
    fun language(value: String) = Unit
    fun home(force: Boolean = false): Home = Home(emptyList(), emptyList())
    fun catalog(force: Boolean = false): List<Anime> = emptyList()
    fun genres(): List<Link> = emptyList()
    fun suggestTitles(query: String): List<Anime> = emptyList()
    fun cover(anime: Anime): String = anime.poster
    fun episode(url: String): EpisodePage = unavailable()
    fun detail(url: String): Detail = unavailable()
    fun accountList(kind: String, query: String?, nextUrl: String?): AccountPage = Models.AccountPage(emptyList(), "")
    fun membership(anime: Anime): Membership = Models.Membership(false, false)
    fun toggleSeries(anime: Anime, subscription: Boolean): Boolean = unavailable()
    fun collections(): List<Collection> = emptyList()
    fun collectionsFor(seriesId: Long): Set<Long> = emptySet()
    fun collectionMembership(collectionId: Long, seriesId: Long, on: Boolean): Unit = unavailable()
    fun collectionItems(id: Long): AccountPage = Models.AccountPage(emptyList(), "")
    fun createCollection(title: String, description: String): Collection = unavailable()
    fun collectionDetails(id: Long): CollectionDetails = unavailable()
    fun editCollection(id: Long, title: String, description: String, isPublic: Boolean): Unit = unavailable()
    fun deleteCollection(id: Long): Unit = unavailable()
    fun calendar(): Map<String, List<CalendarEpisode>> = emptyMap()
    fun markSeen(page: EpisodePage) = Unit
    fun markSeen(page: EpisodePage, expectedScope: String) = Unit

    companion object {
        @Throws(IOException::class)
        fun readLimited(input: InputStream, max: Int): ByteArray {
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            var count: Int
            while (input.read(buffer).also { count = it } != -1) {
                if (out.size() + count > max) throw IOException("Antwort ist zu groß.")
                out.write(buffer, 0, count)
            }
            return out.toByteArray()
        }
    }
}
