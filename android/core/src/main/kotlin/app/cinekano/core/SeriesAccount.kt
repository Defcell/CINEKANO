package app.cinekano.core

/** Inert compatibility API for local profiles and lists. No network or session storage. */
@Suppress("UNUSED_PARAMETER")
class SeriesAccount {
    fun accountList(kind: String, next: String? = null): Models.AccountPage = Models.AccountPage(emptyList(), "")
    fun listItems(kind: String): List<Models.Anime> = emptyList()
    fun collections(): List<Models.Collection> = emptyList()
    fun collectionItems(id: Long, next: String? = null): Models.AccountPage = Models.AccountPage(emptyList(), "")
    fun collectionsFor(anime: Models.Anime): Set<Long> = emptySet()
    fun setCollection(anime: Models.Anime, collectionId: Long? = null, on: Boolean = true, newTitle: String? = null): Unit = unavailable()
    fun createCollection(title: String, description: String): Unit = unavailable()
    fun membership(anime: Models.Anime): Models.Membership = Models.Membership(false, false)
    fun toggleSeries(anime: Models.Anime, subscribed: Boolean): Boolean = unavailable()
}
