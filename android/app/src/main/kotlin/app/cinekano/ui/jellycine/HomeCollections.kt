package app.cinekano

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import kotlinx.coroutines.CancellationException

@Composable
private fun homeFavorites(m: PhoneModel): List<PhoneModel.HomeCollection>? {
    val catalog = m.media
    val favorites = m.ownHomeFavorites()
    val saved = if (catalog != "movies") m.community.saved else emptyList()
    val result by
        produceState<List<PhoneModel.HomeCollection>?>(emptyList(), catalog, favorites, saved) {
            value = emptyList()
            value =
                try {
                    m.favoriteHomeCollections(catalog, favorites)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null
                }
        }
    return result
}

@Composable
internal fun HomeCollectionSettings(m: PhoneModel) {
    if (m.media == "movies") return
    val favorites = homeFavorites(m)
    if (favorites == null) {
        Text(
            m.tr("Sammlungen konnten nicht geladen werden.", "Could not load collections.")
        )
        return
    }
    Text(m.tr("Sammlungen auf der Startseite", "Collections on home"))
    if (favorites.isEmpty()) {
        Text(
            m.tr("Keine favorisierten Sammlungen.", "No favorite collections.")
        )
    }
    favorites.forEach { entry ->
        val pinned = m.homeCollectionPinned(entry.key)
        Tile(
            entry.title,
            if (pinned) m.tr("Von Startseite entfernen", "Remove from home")
            else m.tr("Zur Startseite hinzufügen", "Add to home"),
            "library",
        ) {
            m.toggleHomeCollection(entry.key)
        }
    }
}

@Composable
internal fun HomeCollectionShelves(m: PhoneModel) {
    if (m.media == "movies") return
    val catalog = m.media
    homeFavorites(m)
        .orEmpty()
        .filter { m.homeCollectionPinned(it.key) }
        .forEach { entry ->
            key(catalog, entry.key) {
                val titles by
                    produceState(emptyList(), entry) {
                        value =
                            try {
                                m.homeCollectionTitles(catalog, entry)
                            } catch (e: CancellationException) {
                                throw e
                            } catch (_: Exception) {
                                emptyList()
                            }
                    }
                if (titles.isNotEmpty()) FavoriteSection(m, entry.title, titles, showArrow = false) {}
            }
        }
}
