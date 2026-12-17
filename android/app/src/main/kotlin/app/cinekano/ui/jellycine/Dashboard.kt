// Adapted from JellyCine phone (sureshfizzy, 2fe695b), GPL-3.0. CINEKANO data bindings.
package app.cinekano

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.cinekano.core.Models.Anime
import app.cinekano.core.Models.Episode

private val hiddenHomeShelves =
    Regex(
        "zuletzt (?:an)?gesehen|recently watched|continue watching|weiter\\s*(?:an)?schauen|new (?:episodes )?(?:in|to|from) (?:your )?subscriptions?|neu(?:e folgen)? (?:in|bei|zu|aus) (?:deinen )?abos?|^(?:(?:your|deine)\\s+)?(?:watchlist|subscriptions?|abos)$",
        RegexOption.IGNORE_CASE,
    )
private val trendingShelfTitle =
    Regex("(?:angesagt|trending|beliebt|popular|top\\s*10|top\\s*16)", RegexOption.IGNORE_CASE)
private val freshShelfTitle =
    Regex(
        "^(?:neu\\s+hinzugef[üu]gt|neu\\s+(?:auf|bei)\\s+(?:aniworld|cinekano)|new\\s+on\\s+(?:aniworld|cinekano)|recently\\s+added)$",
        RegexOption.IGNORE_CASE,
    )
private val plainShelfTitle =
    Regex(
        "^(?:angesagt|trending|neu (?:hinzugefügt|auf|bei)|new on|recently added)",
        RegexOption.IGNORE_CASE,
    )

@Composable
internal fun Dashboard(m: PhoneModel, play: PlayEpisode, discover: Boolean = false) {
    val state = rememberLazyListState()
    val data = m.home
    LazyColumn(
        Modifier.fillMaxSize().testTag("phone-content"),
        state = state,
        contentPadding = PaddingValues(bottom = if (tvUi) 24.dp else 116.dp),
    ) {
        if (discover) {
            item { CompactProfileHeader(m, m.tr("Entdecken", "Discover")) }
            item { DiscoverFeedPills(m, m.feed, m::selectFeed) }
        } else {
            item {
                if (tvUi) TvFeatureTab(m, data?.featured.orEmpty())
                else {
                    FeatureTab(m, data?.featured.orEmpty()) {
                        state.firstVisibleItemScrollOffset.toFloat()
                    }
                }
            }
        }
        when {
            m.busy && data == null -> item { CircularProgressIndicator(Modifier.padding(16.dp)) }
            m.failure != null ->
                item {
                    PagePadding {
                        Text(m.failure!!)
                        Action(m.tr("Erneut versuchen", "Try again")) { m.refresh() }
                    }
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
                else if (m.accountAnime) TitelRaster(m.history, m)
                else if (m.continueEntries().isEmpty())
                    item {
                        PagePadding { Text(m.tr("Noch keine Wiedergaben", "No playback history")) }
                    }
            }
            discover && (m.media == "anime" || m.media == "series") -> {
                discoverCalendar(m)
            }
            data != null -> {
                if (m.media == "anime" && m.site.homeStale()) {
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
                }

                if (!discover) {
                    if (m.homeWatchlist.isNotEmpty()) {
                        item {
                            FavoriteSection(m, "Watchlist", m.homeWatchlist) {
                                m.openLibrary("watchlist")
                            }
                        }
                    }
                    if (m.homeSubscriptions.isNotEmpty()) {
                        item {
                            FavoriteSection(m, m.tr("Abos", "Subscriptions"), m.homeSubscriptions) {
                                m.openLibrary("subscribed")
                            }
                        }
                    }
                    if (isTvDevice(m.app) || !m.accountActive) {
                        item { PagePadding { ContinueCards(m, play) } }
                    }
                    item { HomeCollectionShelves(m) }
                }

                data.shelves.forEachIndexed { index, shelf ->
                    val rawTitle = shelf.title.trim()
                    if (!hiddenHomeShelves.containsMatchIn(rawTitle)) {
                        val isTrending = !discover && trendingShelfTitle.containsMatchIn(rawTitle)
                        val name =
                            when {
                                trendingShelfTitle.containsMatchIn(rawTitle) ->
                                    m.tr("Angesagt", "Trending")
                                freshShelfTitle.containsMatchIn(rawTitle) ->
                                    m.tr("Neu bei CINEKANO", "New on CINEKANO")
                                else -> rawTitle.replace("AniWorld", "CINEKANO", ignoreCase = true)
                            }
                        if (isTrending) {
                            item {
                                TrendingSection(
                                    m = m,
                                    title = name,
                                    items = shelf.items.take(if (m.media == "movies") 16 else 10),
                                )
                            }
                        } else {
                            item {
                                FavoriteSection(
                                    m,
                                    name,
                                    shelf.items,
                                    showArrow = !plainShelfTitle.containsMatchIn(name),
                                ) {
                                    m.showShelf(index, name)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ContinueCards(m: PhoneModel, play: PlayEpisode) {
    @Suppress("UNUSED_VARIABLE")
    val revision = m.revision
    val entries = m.continueEntries()
    if (entries.isEmpty()) return
    val haptics = LocalHapticFeedback.current
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 22.dp, bottom = 12.dp),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            m.tr("Weiterschauen", "Continue watching"),
            fontSize = 21.sp,
            fontWeight = FontWeight.Bold,
        )
        Text(
            m.tr("Gedrückt halten zum Entfernen", "Hold to remove"),
            color = Muted,
            fontSize = 11.sp,
            modifier = Modifier.padding(bottom = 2.dp),
        )
    }

    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = if (tvUi) PaddingValues(horizontal = 6.dp, vertical = 6.dp) else PaddingValues(0.dp),
    ) {
        itemsIndexed(entries, key = { _, entry -> entry.series.ifBlank { entry.episode } }) { index, entry ->
            val onClick = {
                play(
                    Episode(entry.title, entry.episode, "", ""),
                    entry.series,
                    entry.poster,
                    m.preferredTrack,
                    entry.seriesTitle,
                )
            }
            val onLongClick = {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                m.removeContinueEntry(entry)
            }
            val itemName = m.displayTitle(entry.series, entry.seriesTitle.ifBlank { entry.title })
            val numbers = Regex("/staffel-([0-9]+)/episode-([0-9]+)").find(entry.episode)
            val label =
                if (numbers != null) "S${numbers.groupValues[1]} · E${numbers.groupValues[2]}"
                else if (m.media == "movies") m.tr("Film", "Movie") else entry.title
            val metadataText = label + " · ${entry.position / 60000} min"
            Column(modifier = Modifier.width(200.dp).height(180.dp)) {
                ShelfImageCard(
                    modifier = Modifier.width(200.dp).height(120.dp).testTag("continue_card"),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.Transparent),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                    onClick = onClick,
                    onLongClick = onLongClick,
                    motionIndex = index,
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        Artwork(
                            entry.poster,
                            null,
                            Modifier.fillMaxSize(),
                            anime = Anime(
                                url = entry.series,
                                title = entry.seriesTitle.ifBlank { entry.title },
                                poster = entry.poster,
                                backdrop = entry.poster,
                                description = "",
                                label = "",
                            ),
                            site = m.site,
                            source = m.artworkSource(),
                            media = m.media,
                            en = m.en,
                        )
                        if (entry.duration > 0) {
                            val progress =
                                (entry.position.toFloat() / entry.duration).coerceIn(0f, 1f)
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
                            .height(60.dp)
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
internal fun TrendingSection(
    m: PhoneModel,
    title: String,
    items: List<Anime>,
) {
    if (items.isEmpty()) return
    val topCount = if (m.media == "movies") 16 else 10
    Column(modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = title,
                color = Color.White,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Surface(
                color = Ocean.copy(alpha = 0.16f),
                shape = RoundedCornerShape(50),
                border = BorderStroke(1.dp, Ocean.copy(alpha = 0.45f)),
            ) {
                Text(
                    text = "TOP $topCount",
                    color = Ocean,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.8.sp,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                )
            }
        }

        TitelReihe(m, items, title, ranked = true)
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
            if (showArrow) {
                IconButton(onClick = onViewAllClick, modifier = Modifier.size(48.dp).tvFocus(CircleShape)) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = m.tr("Alle anzeigen", "View all"),
                        tint = Color.White.copy(alpha = 0.72f),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }

        TitelReihe(m, items, title, ranked = false)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ShelfImageCard(
    modifier: Modifier,
    shape: Shape,
    colors: CardColors,
    elevation: CardElevation,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    motionIndex: Int = 0,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (tvUi) {
        Card(
            modifier.tvTitleFocus(shape, motionIndex).tvFocusAction(onClick, onLongClick, confirmationDelay = 100L),
            shape,
            colors,
            elevation,
            content = content,
        )
    } else if (onLongClick != null) {
        Card(
            modifier =
                modifier
                    .clip(shape)
                    .combinedClickable(onClick = onClick, onLongClick = onLongClick),
            shape = shape,
            colors = colors,
            elevation = elevation,
            content = content,
        )
    } else {
        Card(
            onClick,
            modifier,
            shape = shape,
            colors = colors,
            elevation = elevation,
            content = content,
        )
    }
}
