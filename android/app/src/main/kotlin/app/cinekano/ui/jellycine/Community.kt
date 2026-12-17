package app.cinekano

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.Text
import androidx.compose.runtime.remember
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.unit.dp
import app.cinekano.core.PublicCollections.Entry
import app.cinekano.ui.jellycine.SettingsItem
import app.cinekano.ui.jellycine.SettingsSection

/** Reuses the dashboard search and settings rows for provider-specific collections. */
internal fun LazyListScope.community(m: PhoneModel, tv: Boolean) {
    val model = m.community
    val current = model.opened
    if (current != null) {
        item { CollectionRow(m, current, false) }
        TitelRaster(model.titles, m)
    } else {
        heading(
            if (model.savedOnly) m.tr("Gespeicherte Sammlungen", "Saved collections")
            else m.tr("Öffentliche Sammlungen", "Public collections")
        )
        if (!model.savedOnly) {
            item {
                val keyboard = LocalSoftwareKeyboardController.current
                SearchBar(
                    m,
                    model.query,
                    model::search,
                    { m.back() },
                    { keyboard?.hide() },
                    remember { FocusRequester() },
                    keyboard,
                    Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    m.tr("Sammlungen suchen", "Search collections"),
                )
            }
        }
        val entries = if (model.savedOnly) model.saved else model.entries
        if (tv) {
            items(entries.chunked(2), key = { it.first().url }) { row ->
                Row(Modifier.fillMaxWidth()) {
                    row.forEach { entry ->
                        Box(Modifier.weight(1f)) { CollectionRow(m, entry, true) }
                    }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        } else {
            items(entries, key = { it.url }) { CollectionRow(m, it, true) }
        }
    }
    when {
        model.loading -> item { CircularProgressIndicator(Modifier.padding(16.dp)) }
        model.failed ->
            item {
                PagePadding {
                    Text(
                        m.tr(
                            "Sammlungen konnten nicht geladen werden. Die Quelle ist möglicherweise nicht mehr öffentlich.",
                            "Unable to load collections. The source may no longer be public.",
                        )
                    )
                    Action(m.tr("Erneut versuchen", "Retry")) { model.retry() }
                }
            }
        model.hasNext ->
            item { PagePadding { Action(m.tr("Weitere laden", "Load more")) { model.more() } } }
        current != null && model.titles.isEmpty() ->
            item { PagePadding { Text(m.tr("Keine Titel verfügbar.", "No titles available.")) } }
        current == null && model.savedOnly && model.saved.isEmpty() ->
            item {
                PagePadding {
                    Text(
                        m.tr(
                            "Markiere öffentliche Sammlungen mit dem Stern, um sie hier zu speichern.",
                            "Star a public collection to save it here.",
                        )
                    )
                    Action(m.tr("Sammlungen entdecken", "Browse collections")) {
                        model.browse(false)
                    }
                }
            }
        current == null && !model.savedOnly && model.entries.isEmpty() ->
            item {
                PagePadding { Text(m.tr("Keine Sammlungen gefunden.", "No collections found.")) }
            }
    }
}

@Composable
private fun CollectionRow(m: PhoneModel, entry: Entry, open: Boolean) {
    val model = m.community
    val selected = model.favorite(entry)
    val count =
        entry.count.takeIf { it.isNotBlank() }?.let { it + m.tr(" Titel", " titles") }.orEmpty()
    val subtitle = listOf(entry.author, count).filter { it.isNotBlank() }.joinToString(" · ")
    Box(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
        SettingsSection {
            SettingsItem(
                icon = { Glyph("library", Ocean, null, Modifier.size(20.dp)) },
                title = entry.title,
                subtitle = subtitle,
                onClick = if (open) ({ model.open(entry) }) else null,
                trailing = {
                    IconToggleButton(selected, { model.toggle(entry) }, Modifier.tvFocus(CircleShape)) {
                        Icon(
                            if (selected) Icons.Filled.Star else Icons.Outlined.StarBorder,
                            if (selected) m.tr("Aus Favoriten entfernen", "Remove favorite")
                            else m.tr("Als Favorit speichern", "Save as favorite"),
                            tint = if (selected) Ocean else Muted,
                        )
                    }
                },
            )
        }
    }
}
