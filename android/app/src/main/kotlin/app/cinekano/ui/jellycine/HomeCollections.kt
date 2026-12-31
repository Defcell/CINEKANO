package app.cinekano

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException

private sealed interface HomeCollectionLoadState {
    data object Loading : HomeCollectionLoadState

    data object Error : HomeCollectionLoadState

    data class Ready(val items: List<PhoneModel.HomeCollection>) : HomeCollectionLoadState
}

@Composable
private fun homeFavoritesState(m: PhoneModel, catalog: String): HomeCollectionLoadState {
    val favorites = m.ownHomeFavorites(catalog)
    val saved = if (catalog != "movies") m.communityFor(catalog).saved else emptyList()
    val result by
        produceState<HomeCollectionLoadState>(
            HomeCollectionLoadState.Loading,
            catalog,
            favorites,
            saved,
            m.signedIn,
            m.seriesSignedIn,
            m.collectionListRevision,
        ) {
            value = HomeCollectionLoadState.Loading
            value =
                try {
                    HomeCollectionLoadState.Ready(m.favoriteHomeCollections(catalog, favorites))
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    HomeCollectionLoadState.Error
                }
        }
    return result
}

@Composable
private fun homeFavorites(m: PhoneModel, catalog: String): List<PhoneModel.HomeCollection>? =
    when (val state = homeFavoritesState(m, catalog)) {
        is HomeCollectionLoadState.Ready -> state.items
        HomeCollectionLoadState.Error -> null
        HomeCollectionLoadState.Loading -> emptyList()
    }

@Composable
internal fun HomeCollectionSettings(m: PhoneModel) {
    val animeFavorites = homeFavorites(m, "anime").orEmpty()
    val seriesFavorites = homeFavorites(m, "series").orEmpty()
    val movieFavorites = homeFavorites(m, "movies").orEmpty()
    val catalogs = listOf(
        Triple("anime", "Anime", animeFavorites),
        Triple("series", m.tr("Serien", "Series"), seriesFavorites),
        Triple("movies", m.tr("Filme", "Movies"), movieFavorites),
    )
    Column(modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
        Text(
            text = m.tr("Sammlungen auf der Startseite", "Collections on home"),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(bottom = 8.dp),
        )
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val labelStyle = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
            val measurer = rememberTextMeasurer()
            val labelWidth = with(LocalDensity.current) {
                catalogs.maxOf { (_, label, _) -> measurer.measure(label, labelStyle, maxLines = 1).size.width }.toDp()
            }
            val stack = !tvUi && (maxWidth - 20.dp) / 3 < labelWidth + 24.dp
            val buttons: @Composable (Modifier) -> Unit = { buttonModifier ->
                catalogs.forEach { (catalog, label, favorites) ->
                    HomeCollectionCatalogButton(
                        label = label,
                        pinnedCount = favorites.count { m.homeCollectionPinned(catalog, it.key) },
                        tag = "home_collections_${catalog}_button",
                        modifier = buttonModifier,
                        onClick = { m.dialog = PhoneDialog.HomeCollectionPicker(catalog) },
                    )
                }
            }
            if (stack) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    buttons(Modifier.fillMaxWidth())
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    buttons(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun HomeCollectionCatalogButton(
    label: String,
    pinnedCount: Int,
    tag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(16.dp)
    val tv = tvUi
    val interactive =
        if (tv) {
            Modifier.tvFocus(shape).tvFocusAction(onClick)
        } else {
            Modifier.clickable(onClick = onClick)
        }
    Surface(
        modifier = modifier.heightIn(min = if (tvUi) 42.dp else 52.dp).clip(shape).then(interactive).testTag(tag),
        color = if (tv) Color.Black else Color(0xFF111318),
        shape = shape,
        border =
            BorderStroke(
                width = 1.dp,
                color =
                    if (pinnedCount > 0) Ocean.copy(alpha = 0.45f)
                    else Color.White.copy(alpha = 0.1f),
            ),
    ) {
        val symbol: @Composable () -> Unit = {
            Box(
                modifier = Modifier.size(30.dp)
                    .background(Ocean.copy(alpha = 0.14f), RoundedCornerShape(9.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Glyph("library", Ocean, null, Modifier.size(16.dp))
            }
        }
        val name: @Composable () -> Unit = {
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                color = Color.White,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
            )
        }
        val count: @Composable () -> Unit = {
            if (pinnedCount > 0) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = Ocean.copy(alpha = 0.18f),
                ) {
                    Text(
                        text = pinnedCount.toString(),
                        color = Ocean,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                    )
                }
            }
        }
        val contentModifier = Modifier.fillMaxWidth().padding(12.dp)
        if (tv) {
            Row(
                modifier = contentModifier,
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            ) {
                symbol()
                name()
                count()
            }
        } else {
            Column(
                modifier = contentModifier,
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                symbol()
                name()
                count()
            }
        }
    }
}

@Composable
internal fun HomeCollectionPickerContent(m: PhoneModel, catalog: String) {
    when (val state = homeFavoritesState(m, catalog)) {
        HomeCollectionLoadState.Loading -> {
            Column(
                modifier = Modifier.fillMaxWidth().padding(vertical = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                CircularProgressIndicator(modifier = Modifier.size(28.dp), color = Ocean)
                Text(
                    text = m.tr("Sammlungen werden geladen...", "Loading collections..."),
                    color = Muted,
                    fontSize = 13.sp,
                )
            }
        }
        HomeCollectionLoadState.Error -> {
            Surface(
                color = Color.White.copy(alpha = 0.04f),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    m.tr("Sammlungen konnten nicht geladen werden.", "Could not load collections."),
                    color = Muted,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(14.dp),
                )
            }
        }
        is HomeCollectionLoadState.Ready -> {
            val favorites = state.items
            if (favorites.isEmpty()) {
                Surface(
                    color = Color.White.copy(alpha = 0.04f),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(
                            modifier =
                                Modifier.size(40.dp)
                                    .background(Ocean.copy(alpha = 0.14f), RoundedCornerShape(12.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Glyph("library", Ocean, null, Modifier.size(20.dp))
                        }
                        Text(
                            text =
                                m.tr(
                                    "Keine Sammlungen in diesem Bereich.",
                                    "No collections in this area yet.",
                                ),
                            color = Color.White.copy(alpha = 0.9f),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                        )
                        Text(
                            text =
                                m.tr(
                                    "Markiere zuerst eine Sammlung unter „Meine Liste“ als Favorit.",
                                    "Favorite a collection under My List first.",
                                ),
                            color = Muted,
                            fontSize = 12.sp,
                        )
                    }
                }
            } else {
                val tv = tvUi
                val rowShape = RoundedCornerShape(14.dp)
                Column(
                    modifier =
                        Modifier.fillMaxWidth()
                            .heightIn(max = if (tv) 260.dp else 380.dp)
                            .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    favorites.forEach { entry ->
                        val pinned = m.homeCollectionPinned(catalog, entry.key)
                        val toggle = { m.toggleHomeCollection(catalog, entry.key) }
                        val rowModifier =
                            Modifier.fillMaxWidth()
                                .heightIn(min = if (tv) 42.dp else 56.dp)
                                .clip(rowShape)
                                .then(
                                    if (tv) Modifier.tvFocus(rowShape).tvFocusAction(toggle)
                                    else Modifier.clickable(onClick = toggle)
                                )
                                .testTag("home_collection_item_${entry.key}")
                        Surface(
                            shape = rowShape,
                            color =
                                if (pinned) Ocean.copy(alpha = 0.14f)
                                else Color.White.copy(alpha = 0.04f),
                            border =
                                BorderStroke(
                                    width = 1.dp,
                                    color =
                                        if (pinned) Ocean.copy(alpha = 0.55f)
                                        else Color.White.copy(alpha = 0.08f),
                                ),
                            modifier = rowModifier,
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = if (tv) 7.dp else 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Box(
                                    modifier =
                                        Modifier.size(34.dp)
                                            .background(
                                                if (pinned) Ocean.copy(alpha = 0.18f)
                                                else Color.White.copy(alpha = 0.06f),
                                                RoundedCornerShape(10.dp),
                                            ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Glyph("library", if (pinned) Ocean else Muted, null, Modifier.size(17.dp))
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = entry.title,
                                        color = Color.White,
                                        fontSize = 15.sp,
                                        fontWeight = if (pinned) FontWeight.SemiBold else FontWeight.Medium,
                                        maxLines = if (tv) 1 else Int.MAX_VALUE,
                                        overflow = if (tv) TextOverflow.Ellipsis else TextOverflow.Clip,
                                    )
                                    Text(
                                        text =
                                            if (pinned) {
                                                m.tr(
                                                    "Auf der Startseite · Antippen zum Entfernen",
                                                    "On home · Tap to remove",
                                                )
                                            } else {
                                                m.tr(
                                                    "Antippen zum Hinzufügen",
                                                    "Tap to add to home",
                                                )
                                            },
                                        fontSize = 12.sp,
                                        color = if (pinned) Ocean else Muted,
                                        maxLines = if (tv) 1 else Int.MAX_VALUE,
                                        overflow = if (tv) TextOverflow.Ellipsis else TextOverflow.Clip,
                                    )
                                }
                                Icon(
                                    imageVector =
                                        if (pinned) Icons.Rounded.CheckCircle
                                        else Icons.Rounded.AddCircleOutline,
                                    contentDescription = null,
                                    tint = if (pinned) Ocean else Muted,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun homeCollectionShelves(m: PhoneModel): List<Pair<String, List<app.cinekano.core.Models.Anime>>> {
    val catalog = m.media
    return homeFavorites(m, catalog)
        .orEmpty()
        .filter { m.homeCollectionPinned(catalog, it.key) }
        .mapNotNull { entry ->
            key(catalog, entry.key, m.collectionListRevision) {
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
                if (titles.isEmpty()) null else entry.title to titles
            }
        }
}
