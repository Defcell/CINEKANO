package de.defcell.cinekano

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import de.defcell.cinekano.core.Models.*

internal val tvUi = BuildConfig.FLAVOR == "tv"
internal val TvBackground = Color.Black
internal val TvLight = Color(0xffbdddfc)
private val TvAccent = Color(0xff88bdf2)
private val TvSurface = Color.Black
private val TvSecondary = Color(0xff6a89a7)

internal val Ocean: Color
    @Composable get() = if (tvUi) TvAccent else Color(LocalPhoneBrand.current.accent)
internal val Turquoise: Color
    @Composable get() = if (tvUi) TvLight else Color(LocalPhoneBrand.current.text)
internal val Panel: Color
    @Composable get() = if (tvUi) TvSurface else Color(LocalPhoneBrand.current.surface)
internal val Muted: Color
    @Composable get() = if (tvUi) TvSecondary else Color(LocalPhoneBrand.current.secondary)

internal typealias PlayEpisode = (Episode, String, String, String, String) -> Unit

internal fun Modifier.tvFocus(): Modifier =
    if (BuildConfig.FLAVOR != "tv") this
    else
        composed {
            var focused by remember { mutableStateOf(false) }
            val scale by
                androidx.compose.animation.core.animateFloatAsState(if (focused) 1.035f else 1f)
            this.onFocusChanged { focused = it.isFocused }
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .drawWithContent {
                    drawContent()
                    if (focused) {
                        drawRoundRect(
                            TvLight.copy(alpha = .30f),
                            cornerRadius = CornerRadius(15.dp.toPx()),
                            style = Stroke(6.dp.toPx()),
                        )
                        drawRoundRect(
                            color = TvAccent,
                            cornerRadius = CornerRadius(15.dp.toPx()),
                            style = Stroke(3.dp.toPx()),
                        )
                    }
                }
        }

internal val OceanScheme =
    darkColorScheme(
        primary = TvAccent,
        secondary = TvLight,
        tertiary = TvLight,
        onPrimary = Color.White,
        onSecondary = Color.White,
        onTertiary = Color.White,
        primaryContainer = if (tvUi) TvSurface else Color(0xff50112d),
        secondaryContainer = if (tvUi) TvSurface else Color(0xff50112d),
        tertiaryContainer = if (tvUi) TvSurface else Color(0xff50112d),
        onPrimaryContainer = Color.White,
        onSecondaryContainer = Color.White,
        onTertiaryContainer = Color.White,
        background = if (tvUi) TvBackground else Color.Black,
        surface = TvSurface,
        onBackground = if (tvUi) TvLight else Color(0xfff5f5f7),
        onSurface = if (tvUi) TvLight else Color(0xfff5f5f7),
        surfaceVariant = TvSurface,
        onSurfaceVariant = TvSecondary,
        outline = Color(0xff57434c),
        outlineVariant = Color(0xff302026),
        surfaceDim = Color.Black,
        surfaceBright = TvSurface,
        surfaceContainerLowest = Color.Black,
        surfaceContainerLow = Color.Black,
        surfaceContainer = TvSurface,
        surfaceContainerHigh = Color.Black,
        surfaceContainerHighest = Color.Black,
    )

@Composable
internal fun RoundIcon(icon: String, label: String, onClick: () -> Unit) {
    IconButton(
        onClick,
        Modifier.size(44.dp)
            .tvFocus()
            .background(
                Color.Black.copy(alpha = .35f),
                androidx.compose.foundation.shape.CircleShape,
            ),
    ) {
        Glyph(icon, Color.White, label, Modifier.size(24.dp))
    }
}

@Composable
internal fun PagePadding(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp), content = content)
}

@Composable
internal fun Title(title: String, subtitle: String) {
    Text(title, fontSize = 28.sp, fontWeight = FontWeight.Bold)
    if (subtitle.isNotBlank()) {
        Spacer(Modifier.height(8.dp))
        Text(subtitle, color = Muted, fontSize = 14.sp)
    }
    Spacer(Modifier.height(22.dp))
}

@Composable
internal fun Action(
    label: String,
    primary: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(24.dp)
    Box(
        Modifier.fillMaxWidth()
            .padding(vertical = 5.dp)
            .tvFocus()
            .clip(shape)
            .background(
                if (primary) Brush.horizontalGradient(listOf(Ocean, Ocean))
                else if (tvUi)
                    Brush.horizontalGradient(listOf(Color.Black, Color.Black))
                else Brush.horizontalGradient(listOf(Panel, Panel))
            )
            .alpha(if (enabled) 1f else .38f)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            fontWeight = FontWeight.SemiBold,
            fontSize = 14.sp,
            color =
                if (tvUi) {
                    if (primary) Color.Black else Color.White
                } else if (primary) MaterialTheme.colorScheme.onPrimary
                else MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
internal fun Tile(
    title: String,
    subtitle: String = "",
    icon: String = "chevron",
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Box(Modifier.fillMaxWidth().padding(bottom = 8.dp).alpha(if (enabled) 1f else .38f)) {
        de.defcell.cinekano.ui.jellycine.SettingsSection {
            de.defcell.cinekano.ui.jellycine.SettingsItem(
                icon = { Glyph(icon, Ocean, null, Modifier.size(20.dp)) },
                title = title,
                subtitle = subtitle,
                onClick = if (enabled) onClick else null,
            )
        }
    }
}

internal fun LazyListScope.heading(title: String, more: (() -> Unit)? = null) {
    item {
        PagePadding {
            Row(
                Modifier.fillMaxWidth().padding(top = 22.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(title, Modifier.weight(1f), fontSize = 21.sp, fontWeight = FontWeight.Bold)
                if (more != null) TextButton(onClick = more) { Text("→", color = Turquoise) }
            }
        }
    }
}

@Composable
internal fun Cover(anime: Anime, m: PhoneModel, modifier: Modifier = Modifier) {
    de.defcell.cinekano.ui.jellycine.AnimatedCard(
        modifier = modifier,
        onClick = { m.openDetail(anime.url()) },
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        shape = RoundedCornerShape(16.dp),
    ) {
        Artwork(
            if (m.media == "series" && anime.poster().contains("/backdrop/")) ""
            else anime.poster(),
            null,
            Modifier.fillMaxWidth().aspectRatio(1f / 1.42f).clip(RoundedCornerShape(12.dp)),
            anime = anime,
            site = m.site,
            source = m.artworkSource(),
        )
        Text(
            m.displayTitle(anime),
            Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 7.dp, vertical = 8.dp),
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

internal fun LazyListScope.grid(list: List<Anime>, m: PhoneModel) {
    val columns =
        if (BuildConfig.FLAVOR == "tv") 6 else UiDesign.number(m.app, "columns", 3.0).toInt()
    items(list.chunked(columns)) { chunk ->
        PagePadding {
            Row(
                Modifier.fillMaxWidth().padding(bottom = 13.dp),
                horizontalArrangement = Arrangement.spacedBy(9.dp),
            ) {
                chunk.forEach { Cover(it, m, Modifier.weight(1f)) }
                repeat(columns - chunk.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
internal fun PhoneDialogs(m: PhoneModel) {
    when (val dialog = m.dialog) {
        null -> Unit
        is PhoneDialog.EditTitle -> {
            var title by remember(dialog.url) { mutableStateOf(m.customTitle(dialog.url)) }
            AlertDialog(
                onDismissRequest = { m.dialog = null },
                title = { Text(m.tr("Eigener Titel", "Custom title")) },
                text = {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it.take(160) },
                        singleLine = true,
                        label = { Text(dialog.original) },
                    )
                },
                confirmButton = {
                    TextButton(onClick = { m.saveCustomTitle(dialog.url, title) }, modifier = Modifier.tvFocus()) {
                        Text(m.tr("Speichern", "Save"))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { m.saveCustomTitle(dialog.url, "") }, modifier = Modifier.tvFocus()) {
                        Text(m.tr("Originaltitel verwenden", "Use original title"))
                    }
                },
            )
        }
        is PhoneDialog.Info ->
            AlertDialog(
                onDismissRequest = { m.dialog = null },
                title = { Text(dialog.title) },
                text = {
                    Text(
                        dialog.message,
                        Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                    )
                },
                confirmButton = { TextButton(onClick = { m.dialog = null }) { Text("OK") } },
            )
        is PhoneDialog.Confirm ->
            AlertDialog(
                onDismissRequest = { m.dialog = null },
                title = { Text(dialog.title) },
                text = { Text(dialog.message) },
                confirmButton = {
                    TextButton(
                        onClick = {
                            m.dialog = null
                            dialog.accept()
                        }
                    ) {
                        Text(m.tr("Bestätigen", "Confirm"))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { m.dialog = null }) { Text(m.tr("Abbrechen", "Cancel")) }
                },
            )
        is PhoneDialog.Choices ->
            AlertDialog(
                onDismissRequest = { m.dialog = null },
                title = { Text(dialog.title) },
                text = {
                    Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                        dialog.labels.forEachIndexed { index, label ->
                            Row(
                                Modifier.fillMaxWidth().clickable {
                                    m.dialog = null
                                    dialog.choose(index)
                                },
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                RadioButton(
                                    index == dialog.selected,
                                    {
                                        m.dialog = null
                                        dialog.choose(index)
                                    },
                                )
                                Text(label)
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { m.dialog = null }) { Text(m.tr("Abbrechen", "Cancel")) }
                },
            )
        is PhoneDialog.CollectionPicker ->
            AlertDialog(
                onDismissRequest = { m.dialog = null },
                title = { Text(m.tr("Sammlungen", "Collections")) },
                text = {
                    Column(Modifier.heightIn(max = 400.dp).verticalScroll(rememberScrollState())) {
                        if (m.media == "series")
                            TextButton(onClick = { m.editCollection(null) }) {
                                Text(m.tr("Neue Sammlung", "New collection"))
                            }
                        dialog.collections.forEach { collection ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(
                                    collection.id() in dialog.checked,
                                    { on -> m.collectionMembership(dialog, collection.id(), on) },
                                    enabled = !m.actionBusy,
                                )
                                Text(collection.title())
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { m.dialog = null }) { Text(m.tr("Fertig", "Done")) }
                },
            )
        is PhoneDialog.EditCollection -> {
            var name by
                remember(dialog.collection?.id()) { mutableStateOf(dialog.details?.title() ?: "") }
            var description by
                remember(dialog.collection?.id()) {
                    mutableStateOf(dialog.details?.description() ?: "")
                }
            var public by
                remember(dialog.collection?.id()) {
                    mutableStateOf(dialog.details?.isPublic() ?: false)
                }
            AlertDialog(
                onDismissRequest = { if (!m.actionBusy) m.dialog = null },
                title = {
                    Text(
                        if (dialog.collection == null) m.tr("Neue Sammlung", "New collection")
                        else m.tr("Sammlung bearbeiten", "Edit collection")
                    )
                },
                text = {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        OutlinedTextField(
                            name,
                            { name = it.take(160) },
                            label = { Text(m.tr("Name der Sammlung", "Collection name")) },
                            singleLine = true,
                        )
                        OutlinedTextField(
                            description,
                            { description = it.take(500) },
                            label = {
                                Text(m.tr("Beschreibung (optional)", "Description (optional)"))
                            },
                            minLines = 2,
                        )
                        if (m.accountAnime)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(public, { public = it })
                                Text(m.tr("Öffentlich sichtbar", "Publicly visible"))
                            }
                        dialog.collection?.let { collection ->
                            TextButton(
                                onClick = { m.deleteCollection(collection) },
                                enabled = !m.actionBusy,
                            ) {
                                Text(m.tr("Löschen", "Delete"))
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            m.saveCollection(
                                dialog.collection,
                                name.trim(),
                                description.trim(),
                                public,
                            )
                        },
                        enabled = !m.actionBusy,
                    ) {
                        Text(m.tr("Speichern", "Save"))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { m.dialog = null }, enabled = !m.actionBusy) {
                        Text(m.tr("Abbrechen", "Cancel"))
                    }
                },
            )
        }
    }
}
