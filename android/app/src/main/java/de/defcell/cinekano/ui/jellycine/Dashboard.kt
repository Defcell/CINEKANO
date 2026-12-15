// Adapted from JellyCine phone (sureshfizzy, 2fe695b), GPL-3.0. CINEKANO data bindings.
package de.defcell.cinekano

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import de.defcell.cinekano.core.Models.*
import kotlin.math.*

@Composable
internal fun Dashboard(m: PhoneModel, play: PlayEpisode, discover: Boolean = false) {
    val state = rememberLazyListState()
    val data = m.home
    LazyColumn(
        Modifier.fillMaxSize().testTag("phone-content"),
        state = state,
        contentPadding = PaddingValues(bottom = if (BuildConfig.FLAVOR == "tv") 24.dp else 116.dp),
    ) {
        if (discover) {
            item { CompactProfileHeader(m, m.tr("Entdecken", "Discover")) }
            item { DiscoverFeedPills(m, m.feed, m::selectFeed) }
        } else
            item {
                if (BuildConfig.FLAVOR == "tv") TvFeatureTab(m, data?.featured().orEmpty())
                else
                    FeatureTab(m, data?.featured().orEmpty()) {
                        state.firstVisibleItemScrollOffset.toFloat()
                    }
            }
        when {
            m.busy -> item { CircularProgressIndicator(Modifier.padding(16.dp)) }
            m.failure != null ->
                item {
                    PagePadding {
                        Text(m.failure!!)
                        Action(m.tr("Erneut versuchen", "Try again")) { m.refresh() }
                    }
                }
            discover && m.feed == "favorites" -> {
                library(m, header = false)
            }
            discover && m.feed == "watched" -> {
                item { PagePadding { ContinueCards(m, play) } }
                if (m.historyLoading) item { CircularProgressIndicator(Modifier.padding(16.dp)) }
                else if (m.historyError)
                    item {
                        PagePadding {
                            Text(m.tr("Verlauf gerade nicht erreichbar.", "History unavailable."))
                        }
                    }
                else if (m.accountAnime) grid(m.history, m)
                else if (m.continueEntries().isEmpty())
                    item {
                        PagePadding { Text(m.tr("Noch keine Wiedergaben", "No playback history")) }
                    }
            }
            data != null -> {
                if (m.media == "anime" && m.site.homeStale())
                    item {
                        PagePadding {
                            Text(
                                m.tr(
                                    "Aktualisieren fehlgeschlagen · Letzter geladener Stand",
                                    "Refresh failed · Showing previously loaded data",
                                ),
                                color = Muted,
                                fontSize = 12.sp,
                            )
                        }
                    }

                if (!discover) {
                    if (BuildConfig.FLAVOR != "tv") item { HomeMyMediaSection(m) }
                    item { PagePadding { ContinueCards(m, play) } }
                    if (tvUi) item { HomeCollectionShelves(m) }
                    if (BuildConfig.FLAVOR != "tv" && m.accountAnime) {
                        heading(m.tr("Zuletzt gesehen", "Recently watched"))
                        when {
                            m.historyLoading ->
                                item {
                                    PagePadding { CircularProgressIndicator(Modifier.size(24.dp)) }
                                }
                            m.historyError ->
                                item {
                                    PagePadding {
                                        Text(
                                            m.tr(
                                                "Verlauf gerade nicht erreichbar.",
                                                "History is currently unavailable.",
                                            ),
                                            color = Muted,
                                        )
                                    }
                                }
                            m.history.isEmpty() ->
                                item {
                                    PagePadding {
                                        Text(
                                            m.tr(
                                                "Noch keine angesehenen Anime.",
                                                "No watched anime yet.",
                                            ),
                                            color = Muted,
                                        )
                                    }
                                }
                            else ->
                                item {
                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = 16.dp),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        items(m.history) { LibraryItemCard(m, it) }
                                    }
                                }
                        }
                    }
                }

                data.shelves().forEachIndexed { index, shelf ->
                    if (
                        (BuildConfig.FLAVOR != "tv" && !m.accountAnime) ||
                            !Regex("zuletzt gesehen|recently watched", RegexOption.IGNORE_CASE)
                                .containsMatchIn(shelf.title())
                    ) {
                        val name =
                            when (shelf.title()) {
                                "Angesagt" -> m.tr("Angesagt", "Trending")
                                "Neu hinzugefügt",
                                "Neu auf AniWorld",
                                "New on AniWorld" -> m.tr("Neu hinzugefügt", "Recently added")
                                else -> shelf.title().replace("AniWorld", "CINEKANO")
                            }
                        item {
                            FavoriteSection(m, name, shelf.items(), showArrow = !tvUi || !Regex("angesagt|trending|neu|new on|recently added", RegexOption.IGNORE_CASE).containsMatchIn(name)) { m.showShelf(index, name) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ContinueCards(m: PhoneModel, play: PlayEpisode) {
    val revision = m.revision
    val entries = m.continueEntries()
    if (entries.isEmpty()) return
    Text(
        m.tr("Weiterschauen", "Continue watching"),
        Modifier.padding(top = 22.dp, bottom = 12.dp),
        fontSize = 21.sp,
        fontWeight = FontWeight.Bold,
    )

    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        items(entries) { entry ->
            val onClick = {
                play(
                    Episode(entry.title(), entry.episode(), "", ""),
                    entry.series(),
                    entry.poster(),
                    entry.track(),
                    entry.seriesTitle(),
                )
            }
            val itemName = entry.seriesTitle().ifBlank { entry.title() }
            val numbers = Regex("/staffel-([0-9]+)/episode-([0-9]+)").find(entry.episode())
            val label =
                if (numbers != null) "S${numbers.groupValues[1]} · E${numbers.groupValues[2]}"
                else if (m.media == "movies") m.tr("Film", "Movie") else entry.title()
            val metadataText = label + " · ${entry.position()/60000} min"
            Column(modifier = Modifier.width(200.dp).height(180.dp)) {
                ShelfImageCard(
                    modifier = Modifier.width(200.dp).height(120.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.Transparent),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                    onClick = onClick,
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        Artwork(entry.poster(), null, Modifier.fillMaxSize())
                        if (entry.duration() > 0) {
                            val progress =
                                (entry.position().toFloat() / entry.duration()).coerceIn(0f, 1f)
                            LinearProgressIndicator(
                                progress = { progress },
                                modifier =
                                    Modifier.fillMaxWidth()
                                        .height(4.dp)
                                        .align(Alignment.BottomCenter),
                                color = Ocean,
                                trackColor = Color.White.copy(alpha = 0.3f),
                            )
                        }
                    }
                }

                Column(
                    modifier =
                        Modifier.fillMaxWidth()
                            .height(60.dp) // Fixed height for title area
                            .padding(top = 8.dp, start = 4.dp, end = 4.dp),
                    verticalArrangement = Arrangement.Top,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = itemName,
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        lineHeight = 16.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(modifier = Modifier.height(4.dp))

                    if (metadataText.isNotBlank()) {
                        Text(
                            text = metadataText,
                            color = Color.White.copy(alpha = 0.7f),
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeMyMediaSection(m: PhoneModel) {
    Column(modifier = Modifier.fillMaxWidth().background(Color.Black)) {
        Text(
            text = m.tr("Meine Medien", "My media"),
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        )

        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(horizontal = 16.dp),
        ) {
            items(listOf("anime", "movies", "series")) { category ->
                LibraryItemCard(m, null, category)
            }
        }
    }
}

@Composable
internal fun FavoriteSection(
    m: PhoneModel,
    title: String,
    items: List<Anime>,
    showArrow: Boolean = !tvUi,
    onViewAllClick: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                color = Color.White,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (showArrow) IconButton(onClick = onViewAllClick, modifier = Modifier.size(32.dp).tvFocus()) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = m.tr("Alle anzeigen", "View all"),
                    tint = Color.White.copy(alpha = 0.72f),
                    modifier = Modifier.size(18.dp),
                )
            }
        }

        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        ) {
            items(items) { LibraryItemCard(m, it) }
        }
    }
}

@Composable
private fun LibraryItemCard(m: PhoneModel, item: Anime?, category: String? = null) {
    val modifier = Modifier
    val landscapeLayout = category != null
    val displayName = item?.title() ?: m.categoryTitle(category!!)
    val onClick = { if (item != null) m.openDetail(item.url()) else m.navigate(category) }
    val cardWidth = if (landscapeLayout) 200.dp else 112.dp
    val cardHeight = if (landscapeLayout) 182.dp else 214.dp
    val imageHeight = if (landscapeLayout) 120.dp else 166.dp
    val titleAreaHeight = if (landscapeLayout) 64.dp else 46.dp
    val titleTopPadding = if (landscapeLayout) 6.dp else 4.dp
    val titleFontSize = 13.sp
    val titleLineHeight = 15.sp
    val titleMaxLines = if (landscapeLayout) 2 else 1
    val metadataFontSize = 12.sp
    val metadataLineHeight = 13.sp

    Column(modifier = modifier.width(cardWidth).height(cardHeight)) {
        ShelfImageCard(
            modifier = Modifier.width(cardWidth).height(imageHeight),
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = Color.Transparent),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
            onClick = onClick,
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                if (item != null)
                    Artwork(
                        item.poster(),
                        null,
                        Modifier.fillMaxSize(),
                        anime = item,
                        site = m.site,
                        source = m.artworkSource(),
                    )
                else {
                    val cover = m.categoryArtwork[category]
                    if (cover != null) Artwork(cover, null, Modifier.fillMaxSize())
                    Box(
                        Modifier.fillMaxSize().background(Color.White.copy(.08f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(displayName, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        if (item != null)
            Box(
                modifier =
                    Modifier.fillMaxWidth()
                        .height(titleAreaHeight)
                        .padding(top = titleTopPadding, start = 4.dp, end = 4.dp),
                contentAlignment = Alignment.TopCenter,
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = displayName,
                        color = Color.White,
                        fontSize = titleFontSize,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = titleMaxLines,
                        overflow = TextOverflow.Ellipsis,
                        lineHeight = titleLineHeight,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    val metadataText = item?.label().orEmpty()
                    if (metadataText.isNotEmpty()) {
                        Text(
                            text = metadataText,
                            color = Color.White.copy(alpha = 0.7f),
                            fontSize = metadataFontSize,
                            lineHeight = metadataLineHeight,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
    }
}


@Composable
private fun ShelfImageCard(
    modifier: Modifier,
    shape: androidx.compose.ui.graphics.Shape,
    colors: CardColors,
    elevation: CardElevation,
    onClick: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (tvUi) Card(modifier.tvFocus().tvFocusAction(onClick), shape, colors, elevation, content = content)
    else Card(onClick, modifier, shape = shape, colors = colors, elevation = elevation, content = content)
}
