// Adapted from JellyCine phone (sureshfizzy, 2fe695b), GPL-3.0. CINEKANO data bindings.
package de.defcell.cinekano

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.focus.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.nestedscroll.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.input.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import de.defcell.cinekano.core.Models.*
import kotlin.math.*

internal fun LazyListScope.library(m: PhoneModel, header: Boolean = true) {

    if (header) item { CompactProfileHeader(m, m.tr("Meine Liste", "My list"), false) }
    item { FavoriteSection(m, "Watchlist", m.libraryItems) { m.openLibrary("watchlist") } }
    item {
        FavoriteSection(m, m.tr("Abos", "Following"), m.followedItems) {
            m.openLibrary("subscribed")
        }
    }
    if (m.media != "movies")
        item {
            PagePadding {
                Tile(m.tr("Öffentliche Sammlungen", "Public collections"), icon = "library") {
                    m.browseCommunity()
                }
                Tile(m.tr("Gespeicherte Sammlungen", "Saved collections"), icon = "library") {
                    m.browseCommunity(true)
                }
                Tile(m.tr("Eigene Sammlungen", "My collections"), icon = "library") {
                    m.openLibrary("collections")
                }
            }
        }
    if (m.libraryItems.isEmpty() && m.followedItems.isEmpty())
        item {
            Text(
                m.tr("Noch keine gespeicherten Titel", "No saved titles yet"),
                Modifier.fillMaxWidth().padding(28.dp),
                color = Muted,
                textAlign = TextAlign.Center,
            )
        }
}

internal fun LazyListScope.listAll(m: PhoneModel) {
    heading(
        when (m.kind) {
            "watchlist" -> "Watchlist"
            "subscribed" -> m.tr("Abos", "Following")
            else -> m.tr("Sammlungen", "Collections")
        }
    )
    if (m.kind == "collections") {
        if (m.canEditCollections) {
            item {
                PagePadding {
                    Action(m.tr("Neue Sammlung", "New collection"), true) { m.editCollection(null) }
                }
            }
            items(m.collections.chunked(3)) { chunk ->
                PagePadding {
                    Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                        chunk.forEach { value ->
                            Column(
                                Modifier.weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Panel)
                                    .tvFocus().clickable { m.openCollection(value) }
                                    .padding(horizontal = 10.dp, vertical = 24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Glyph("library", Ocean, null, Modifier.size(32.dp))
                                Text(value.title(), fontSize = 13.sp, textAlign = TextAlign.Center)
                                Text(
                                    "${value.count()} " + m.categoryTitle(m.media),
                                    fontSize = 11.sp,
                                    color = Muted,
                                )
                            }
                        }
                        repeat(3 - chunk.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        } else
            item {
                PagePadding {
                    Text(
                        if (m.media == "anime")
                            m.tr(
                                "Sammlungen kannst du mit deinem Konto verbinden.",
                                "Connect your account to access collections.",
                            )
                        else "Coming soon",
                        color = Muted,
                    )
                    if (m.media == "anime")
                        Action(m.tr("Konto verbinden", "Connect account")) { m.navigate("login") }
                }
            }
    } else {
        if (m.libraryItems.isEmpty())
            item {
                PagePadding {
                    Text(
                        m.tr("Hier ist noch Platz.", "Room for your favourites."),
                        fontSize = 21.sp,
                    )
                    Action(m.tr("Titel entdecken", "Discover titles"), true) {
                        m.navigate(m.rootRoute)
                    }
                }
            }
        grid(m.libraryItems, m)
        if (m.nextPage.isNotBlank())
            item {
                PagePadding {
                    Action(m.tr("Weitere laden", "Load more"), enabled = !m.actionBusy) {
                        m.moreLibrary()
                    }
                }
            }
    }
}

internal fun LazyListScope.collection(m: PhoneModel) {
    val value = m.collection ?: return
    item {
        PagePadding {
            Title(value.title(), "")
            if (tvUi) Action(
                if (m.ownCollectionFavorite(value.id())) m.tr("Favorit entfernen", "Remove favorite")
                else m.tr("Als Favorit speichern", "Save as favorite"),
            ) { m.toggleOwnCollectionFavorite(value.id()) }
            Action(m.tr("Sammlung bearbeiten", "Edit collection")) { m.editCollection(value) }
        }
    }
    grid(m.libraryItems, m)
    if (m.libraryItems.isEmpty())
        item { PagePadding { Text(m.tr("Noch keine Titel.", "No titles yet."), color = Muted) } }
}
