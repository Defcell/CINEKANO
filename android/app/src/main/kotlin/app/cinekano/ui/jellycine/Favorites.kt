// Adapted from JellyCine phone (sureshfizzy, 2fe695b), GPL-3.0. CINEKANO data bindings.
package app.cinekano

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal fun LazyListScope.library(m: PhoneModel, header: Boolean = true) {
    if (header) {
        item {
            CompactPageHeader(title = m.tr("Meine Liste", "My list"), includeStatusBarsPadding = false)
        }
    }
    if (header && m.media != "movies" && m.accountActive) {
        item {
            PagePadding {
                Tile(
                    m.tr("Lokale Watchlist & Abos", "Local watchlist & subscriptions"),
                    m.tr(
                        "Vor der Anmeldung gespeicherte Titel ansehen",
                        "View titles saved locally before signing in",
                    ),
                    "library",
                    modifier = Modifier.testTag("my_list_local_button"),
                ) {
                    m.openLocalLibrary()
                }
            }
        }
    }
    val isLocal = !m.accountActive
    val holdHint = if (isLocal) m.tr("Gedrückt halten zum Entfernen", "Hold to remove") else null
    item {
        FavoriteSection(
            m = m,
            title = AppLanguage.text("Watchlist", "Watchlist"),
            items = m.libraryItems,
            tvEntry = "library",
            hint = holdHint,
            onItemLongClick = if (isLocal) {
                { anime -> m.removeLibraryItemWithConfirm(anime, follow = false) }
            } else null,
        ) { m.openLibrary("watchlist") }
    }
    if (m.media != "movies") {
        item {
            FavoriteSection(
                m = m,
                title = m.tr("Abos", "Following"),
                items = m.followedItems,
                hint = holdHint,
                onItemLongClick = if (isLocal) {
                    { anime -> m.removeLibraryItemWithConfirm(anime, follow = true) }
                } else null,
            ) {
                m.openLibrary("subscribed")
            }
        }
    }
    if (m.media != "movies") {
        item {
            PagePadding {
                Tile(m.tr("Öffentliche Sammlungen", "Public collections"), icon = "library") {
                    m.browseCommunity()
                }
                Tile(m.tr("Gespeicherte Sammlungen", "Saved collections"), icon = "library") {
                    m.browseCommunity(true)
                }
            }
        }
    }
    item {
        PagePadding {
            val collectionsFocus = remember { FocusRequester() }
            FocusTvEntry(m, "library", collectionsFocus, m.libraryItems.isEmpty() && !m.busy)
            Tile(m.tr("Eigene Sammlungen", "My collections"), icon = "library",
                modifier = Modifier.focusRequester(collectionsFocus)) {
                m.openLibrary("collections")
            }
        }
    }
    if (m.libraryItems.isEmpty() && (m.media == "movies" || m.followedItems.isEmpty())) {
        item {
            Text(
                m.tr("Noch keine gespeicherten Titel", "No saved titles yet"),
                Modifier.fillMaxWidth().padding(28.dp),
                color = Muted,
                textAlign = TextAlign.Center,
            )
        }
    }
}

internal fun LazyListScope.localLibrary(m: PhoneModel) {
    item {
        PagePadding {
            Title(
                m.tr("Lokale Liste", "Local list"),
                m.categoryTitle(m.media) +
                    " · " +
                    m.tr(
                        "Lokal gespeicherte Watchlist & Abos",
                        "Locally saved watchlist & subscriptions",
                    ),
            )
        }
    }
    val holdHint = m.tr("Gedrückt halten zum Entfernen", "Hold to remove")
    if (m.localWatchlistItems.isNotEmpty()) {
        item {
            FavoriteSection(
                m = m,
                title = AppLanguage.text("Watchlist", "Watchlist"),
                items = m.localWatchlistItems,
                hint = holdHint,
                onItemLongClick = { anime -> m.removeLibraryItemWithConfirm(anime, follow = false) },
            ) {
                m.openLocalLibrary("watchlist")
            }
        }
    }
    if (m.media != "movies" && m.localFollowedItems.isNotEmpty()) {
        item {
            FavoriteSection(
                m = m,
                title = m.tr("Abos", "Subscriptions"),
                items = m.localFollowedItems,
                hint = holdHint,
                onItemLongClick = { anime -> m.removeLibraryItemWithConfirm(anime, follow = true) },
            ) {
                m.openLocalLibrary("subscribed")
            }
        }
    }
    if (m.localWatchlistItems.isEmpty() && (m.media == "movies" || m.localFollowedItems.isEmpty())) {
        item {
            Text(
                m.tr("Keine lokal gespeicherten Titel", "No locally saved titles"),
                Modifier.fillMaxWidth().padding(28.dp),
                color = Muted,
                textAlign = TextAlign.Center,
            )
        }
    }
}

internal fun LazyListScope.localListAll(m: PhoneModel) {
    heading(
        when (m.kind) {
            "subscribed" -> m.tr("Lokale Abos", "Local subscriptions")
            else -> m.tr("Lokale Watchlist", "Local watchlist")
        }
    )
    if (m.libraryItems.isEmpty()) {
        item {
            PagePadding {
                Text(
                    m.tr("Keine lokal gespeicherten Titel.", "No locally saved titles."),
                    color = Muted,
                )
            }
        }
    } else {
        item {
            PagePadding {
                Text(
                    m.tr("Gedrückt halten zum Entfernen", "Hold to remove"),
                    color = Muted,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
            }
        }
        val isSubscribed = m.kind == "subscribed"
        TitelRaster(m.libraryItems, m) { anime ->
            m.removeLibraryItemWithConfirm(anime, follow = isSubscribed)
        }
    }
}

internal fun LazyListScope.listAll(m: PhoneModel, tvUiForCollections: Boolean = false) {
    heading(
        when (m.kind) {
            "watchlist" -> AppLanguage.text("Watchlist", "Watchlist")
            "subscribed" -> m.tr("Abos", "Following")
            else -> m.tr("Sammlungen", "Collections")
        }
    )
    if (m.kind == "collections") {
        if (m.canEditCollections || m.remoteSeriesCollections) {
            if (m.canEditCollections) {
                item {
                    PagePadding {
                        val createFocus = remember { FocusRequester() }
                        var restoreFocus by remember { mutableStateOf(false) }
                        LaunchedEffect(m.dialog) {
                            if (tvUiForCollections && restoreFocus && m.dialog == null) {
                                withFrameNanos { }
                                createFocus.requestFocus()
                                restoreFocus = false
                            }
                        }
                        RoundIcon(
                            "plus",
                            m.tr("Neue Sammlung", "New collection"),
                            Modifier.align(Alignment.CenterHorizontally).focusRequester(createFocus),
                        ) {
                            restoreFocus = tvUiForCollections
                            m.editCollection(null)
                        }
                    }
                }
            }
            if (m.remoteSeriesCollections && m.collections.isEmpty() && !m.busy) {
                item { PagePadding { Text(m.tr("Keine Sammlungen.", "No collections."), color = Muted) } }
            }
            val columns = if (tvUiForCollections) 2 else 3
            items(m.collections.chunked(columns)) { chunk ->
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
                                Text(value.title, fontSize = 13.sp, textAlign = TextAlign.Center)
                                Text(if (value.id < 0) m.tr("Lokal", "Local") else m.tr("Konto", "Account"), fontSize = 11.sp, color = Muted)
                                Text(
                                    "${value.count} " + m.categoryTitle(m.media),
                                    fontSize = 11.sp,
                                    color = Muted,
                                )
                            }
                        }
                        repeat(columns - chunk.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        } else {
            item {
                PagePadding {
                    Text(
                        if (m.media == "anime")
                            m.tr(
                                "Sammlungen kannst du mit deinem Konto verbinden.",
                                "Connect your account to access collections.",
                            )
                        else m.tr("Demnächst verfügbar", "Coming soon"),
                        color = Muted,
                    )
                    if (m.media == "anime")
                        Action(m.tr("Konto verbinden", "Connect account")) { m.navigate("aniworld") }
                }
            }
        }
    } else {
        if (m.libraryItems.isEmpty()) {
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
        }
        val isLocal = !m.accountActive
        if (isLocal && m.libraryItems.isNotEmpty()) {
            item {
                PagePadding {
                    Text(
                        m.tr("Gedrückt halten zum Entfernen", "Hold to remove"),
                        color = Muted,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(bottom = 8.dp),
                    )
                }
            }
        }
        TitelRaster(
            m.libraryItems,
            m,
            onItemLongClick = if (isLocal) {
                { anime -> m.removeLibraryItemWithConfirm(anime, follow = m.kind == "subscribed") }
            } else null,
        )
        if (m.nextPage.isNotBlank()) {
            item {
                PagePadding {
                    Action(m.tr("Weitere laden", "Load more"), enabled = !m.actionBusy) {
                        m.moreLibrary()
                    }
                }
            }
        }
    }
}

internal fun LazyListScope.collection(m: PhoneModel) {
    val value = m.collection ?: return
    item {
        PagePadding {
            Title(value.title, "")
            if (value.id < 0 || m.accountActive) {
                Action(
                    if (m.ownCollectionFavorite(value.id)) m.tr("Favorit entfernen", "Remove favorite")
                    else m.tr("Als Favorit speichern", "Save as favorite"),
                ) { m.toggleOwnCollectionFavorite(value.id) }
                if (value.id < 0 || m.accountAnime) {
                    Action(m.tr("Sammlung bearbeiten", "Edit collection")) { m.editCollection(value) }
                }
            }
        }
    }
    TitelRaster(m.libraryItems, m)
    if (m.libraryItems.isEmpty())
        item { PagePadding { Text(m.tr("Noch keine Titel.", "No titles yet."), color = Muted) } }
}
