// Adapted from JellyCine phone (sureshfizzy, 2fe695b), GPL-3.0. CINEKANO data bindings.
package app.cinekano

import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.animation.core.animate
import androidx.compose.foundation.MutatePriority
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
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
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.produceState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.foundation.Image
import androidx.compose.ui.layout.ContentScale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.foundation.basicMarquee
import androidx.compose.ui.input.key.*
import androidx.compose.ui.zIndex
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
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
private const val freshFirst = "fresh-first"
private val trendingShelfTitle =
    Regex("(?:angesagt|trending|beliebt|popular|top\\s*10|top\\s*16)", RegexOption.IGNORE_CASE)
private val freshShelfTitle =
    Regex(
        "^(?:neu\\s+hinzugef[üu]gt|neu\\s+(?:auf|bei)\\s+cinekano|new\\s+on\\s+cinekano|recently\\s+added)$",
        RegexOption.IGNORE_CASE,
    )
private val plainShelfTitle =
    Regex(
        "^(?:angesagt|trending|neu (?:hinzugefügt|auf|bei)|new on|recently added)",
        RegexOption.IGNORE_CASE,
    )

// Do not inherit Android TV's pivot, which also scrolls fully visible items.
@OptIn(ExperimentalFoundationApi::class)
private object TvCalendarScrollSpec : BringIntoViewSpec {
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float =
        when {
            offset < 0f -> offset
            size > containerSize -> offset
            else -> (offset + size - containerSize).coerceAtLeast(0f)
        }
}

@OptIn(ExperimentalFoundationApi::class)
private object TvHeroScrollSpec : BringIntoViewSpec {
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float) = 0f
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun Dashboard(m: PhoneModel, play: PlayEpisode, discover: Boolean = false) {
    val state = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val data = m.home
    val currentSeason = AnimeSeasons.current()
    val nextSeason = AnimeSeasons.next(currentSeason)
    val loadSeasons = m.media == "anime" && !discover
    val currentAnime by produceState(if (loadSeasons) AnimeSeasons.cached(currentSeason) else emptyList(), currentSeason, loadSeasons) {
        value = if (loadSeasons) kotlinx.coroutines.runInterruptible(Dispatchers.IO) {
            runCatching { AnimeSeasons.load(currentSeason) }.getOrDefault(emptyList())
        } else emptyList()
    }
    val upcomingAnime by produceState(if (loadSeasons) AnimeSeasons.cached(nextSeason) else emptyList(), nextSeason, loadSeasons) {
        value = if (loadSeasons) kotlinx.coroutines.runInterruptible(Dispatchers.IO) {
            runCatching { AnimeSeasons.load(nextSeason) }.getOrDefault(emptyList())
        } else emptyList()
    }
    val topPadding =
        if (discover && !tvUi) {
            WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 64.dp
        } else {
            0.dp
        }
    val tv = tvUi
    val detailsFocus = remember { FocusRequester() }
    val focusTopStart = tv && m.tvEntryTarget == "trending-first"
    var heroFocused by remember { mutableStateOf(false) }
    val featured = data?.featured.orEmpty()
    val collections = if (!discover && data != null) homeCollectionShelves(m) else emptyList()
    val revision = m.revision
    val showHistory = !discover || m.feed == "watched"
    val entries = remember(m, m.playbackScope(), m.media, showHistory, revision) {
        if (showHistory) m.continueEntries() else emptyList()
    }
    val tvCalendar = tv && discover && (m.media == "anime" || m.media == "series") && m.feed != "watched"
    if (tvCalendar) {
        // Only reset on explicit sidebar entry. Back from details keeps the previous position.
        LaunchedEffect(m.tvEntryGeneration, m.media) {
            if (m.tvEntryTarget == "discover") state.scrollToItem(0)
        }
    }
    val scrollSpec = when {
        // Keep fully visible calendar cards in place instead of aligning them at 28%.
        !tv -> LocalBringIntoViewSpec.current
        tvCalendar -> TvCalendarScrollSpec
        heroFocused -> TvHeroScrollSpec
        else -> TvTitleScrollSpec
    }
    LaunchedEffect(heroFocused, m.media) {
        if (!heroFocused) return@LaunchedEffect
        if (state.firstVisibleItemIndex != 0) {
            state.animateScrollToItem(0)
        } else {
            // A focus-driven scroll for the previously selected shelf may still be running.
            state.scroll(MutatePriority.PreventUserInput) {
                val distance = -state.firstVisibleItemScrollOffset.toFloat()
                if (distance != 0f) {
                    var consumed = 0f
                    animate(0f, distance, animationSpec = TvVerticalSpring) { value, _ ->
                        consumed += scrollBy(value - consumed)
                    }
                }
            }
        }
    }
    val returnToDetails: (() -> Unit)? = if (tv && !discover && featured.isNotEmpty()) {
        {
            if (state.layoutInfo.visibleItemsInfo.any { it.index == 0 }) {
                detailsFocus.requestFocus()
            } else {
                scope.launch {
                    state.animateScrollToItem(0)
                    withFrameNanos { }
                    detailsFocus.requestFocus()
                }
            }
        }
    } else null
    CompositionLocalProvider(LocalBringIntoViewSpec provides scrollSpec) {
        LazyColumn(
            Modifier.fillMaxSize().testTag("phone-content"),
            state = state,
            contentPadding = PaddingValues(top = topPadding, bottom = if (tvUi) 24.dp else 116.dp),
        ) {
            if (discover) {
                item {
                    CompactPageHeader(title = m.tr("Entdecken", "Discover"), includeStatusBarsPadding = false)
                }
                item { DiscoverFeedPills(m, m.feed, m::selectFeed) }
            } else {
                item {
                    if (tv) TvFeatureTab(m, featured, detailsFocus) { focused ->
                        heroFocused = focused
                    }
                    else {
                        FeatureTab(m, data?.featured.orEmpty()) {
                            state.firstVisibleItemScrollOffset.toFloat()
                        }
                    }
                }
            }
            when {
                m.busy && m.route != "detail" && data == null -> item { CircularProgressIndicator(Modifier.padding(16.dp)) }
                m.failure != null && m.route != "detail" ->
                    item {
                        PagePadding {
                            Text(m.failure!!)
                            Action(m.tr("Erneut versuchen", "Try again")) { m.refresh() }
                        }
                    }
                discover && m.feed == "watched" -> {
                    if (entries.isNotEmpty()) {
                        item { PagePadding { ContinueCards(m, play, entries) } }
                    }
                    if (m.historyLoading) item { CircularProgressIndicator(Modifier.padding(16.dp)) }
                    else if (m.historyError)
                        item {
                            PagePadding {
                                Text(m.tr("Verlauf gerade nicht erreichbar.", "History unavailable."))
                            }
                        }
                    else if (m.accountActive && m.history.isNotEmpty()) TitelRaster(m.history, m)
                    else if (entries.isEmpty())
                        item {
                            PagePadding { Text(m.tr("Noch keine Wiedergaben", "No playback history")) }
                        }
                }
                discover && (m.media == "anime" || m.media == "series") -> {
                    discoverCalendar(m, play)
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

                    var firstShelf = true
                    fun nextShelfModifier(hasTitles: Boolean = true): Modifier {
                        if (discover || !hasTitles) return Modifier
                        val up = returnToDetails.takeIf { firstShelf }
                        firstShelf = false
                        return Modifier.tvTitleRow(up)
                    }
                    if (!discover) {
                        if (entries.isNotEmpty()) {
                            val shelfModifier = nextShelfModifier()
                            item { Box(shelfModifier) { PagePadding { ContinueCards(m, play, entries) } } }
                        }
                        if (m.media == "series" && m.seriesSignedIn && m.history.isNotEmpty()) {
                            val shelfModifier = nextShelfModifier()
                            item {
                                FavoriteSection(
                                    m = m,
                                    title = m.tr("Zuletzt gesehen", "Recently watched"),
                                    items = m.history,
                                    modifier = shelfModifier,
                                ) { m.openWatchedHistory("series") }
                            }
                        }
                        if (m.homeWatchlist.isNotEmpty()) {
                            val isLocal = !m.accountSignedInFor(m.media)
                            val shelfModifier = nextShelfModifier()
                            item {
                                FavoriteSection(
                                    m = m,
                                    title = AppLanguage.text("Watchlist", "Watchlist"),
                                    items = m.homeWatchlist,
                                    modifier = shelfModifier,
                                    hint = if (isLocal) m.tr("Gedrückt halten zum Entfernen", "Hold to remove") else null,
                                    onItemLongClick = if (isLocal) {
                                        { anime -> m.removeLibraryItemWithConfirm(anime, follow = false) }
                                    } else null,
                                ) {
                                    m.openLibrary("watchlist")
                                }
                            }
                        }
                        if (m.media != "movies" && m.homeSubscriptions.isNotEmpty()) {
                            val isLocal = !m.accountSignedInFor(m.media)
                            val shelfModifier = nextShelfModifier()
                            item {
                                FavoriteSection(
                                    m = m,
                                    title = m.tr("Abos", "Subscriptions"),
                                    items = m.homeSubscriptions,
                                    modifier = shelfModifier,
                                    hint = if (isLocal) m.tr("Gedrückt halten zum Entfernen", "Hold to remove") else null,
                                    onItemLongClick = if (isLocal) {
                                        { anime -> m.removeLibraryItemWithConfirm(anime, follow = true) }
                                    } else null,
                                ) {
                                    m.openLibrary("subscribed")
                                }
                            }
                        }
                        collections.forEach { (title, titles) ->
                            val shelfModifier = nextShelfModifier()
                            item { FavoriteSection(m, title, titles, showArrow = false, modifier = shelfModifier) {} }
                        }
                    }

                    val firstMovieShelf = data.shelves.indexOfFirst { it.items.isNotEmpty() && !hiddenHomeShelves.containsMatchIn(it.title.trim()) }
                    val trendingIndex = data.shelves.indexOfFirst { trendingShelfTitle.containsMatchIn(it.title.trim()) }
                    val freshIndex = data.shelves.indexOfFirst { freshShelfTitle.containsMatchIn(it.title.trim()) }
                    val upcomingIndex = if (freshIndex >= 0) freshIndex else data.shelves.lastIndex
                    fun animateSeason(season: AnimeSeasons.Season, items: List<Anime>, upcoming: Boolean) {
                        if (items.isEmpty()) return
                        val unique = SeasonEnglishTitle.uniqueSeries(items)
                        val title = season.title(m.en, upcoming)
                        val modifier = nextShelfModifier()
                        val above = data.shelves.getOrNull(if (upcoming) freshIndex else trendingIndex)
                        val arrowNavigation = if (tv && above != null && above.items.isNotEmpty() &&
                            !hiddenHomeShelves.containsMatchIn(above.title.trim())) {
                            Modifier.onPreviewKeyEvent {
                                if (it.key != Key.DirectionUp || it.type != KeyEventType.KeyDown) false
                                else {
                                    m.requestTvEntry(if (upcoming) freshFirst else "trending-first")
                                    true
                                }
                            }
                        } else Modifier
                        item {
                            FavoriteSection(m, title, unique.take(20), showArrow = true, modifier = modifier,
                                arrowNavigation = arrowNavigation) {
                                m.showAnimeSeason(title, items)
                            }
                        }
                    }
                    if (trendingIndex < 0) animateSeason(currentSeason, currentAnime, false)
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
                                    else -> rawTitle
                                }
                            val shelfModifier = nextShelfModifier(shelf.items.isNotEmpty() || !plainShelfTitle.containsMatchIn(name))
                            if (isTrending) {
                                item {
                                    TrendingSection(
                                        m = m,
                                        title = name,
                                        items = shelf.items.take(if (m.media == "movies") 16 else 10),
                                        startAtFirst = focusTopStart,
                                        modifier = shelfModifier,
                                    )
                                }
                            } else {
                                item {
                                    FavoriteSection(
                                        m,
                                        name,
                                        shelf.items,
                                        showArrow = !plainShelfTitle.containsMatchIn(name),
                                        modifier = shelfModifier,
                                        tvEntry = when {
                                            tv && loadSeasons && index == freshIndex -> freshFirst
                                            discover && m.media == "movies" && index == firstMovieShelf -> "discover"
                                            else -> null
                                        },
                                    ) {
                                        m.showShelf(index, name)
                                    }
                                }
                            }
                        }
                        if (index == trendingIndex) animateSeason(currentSeason, currentAnime, false)
                        if (index == upcomingIndex) animateSeason(nextSeason, upcomingAnime, true)
                    }
                    if (data.shelves.isEmpty()) animateSeason(nextSeason, upcomingAnime, true)
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ContinueCards(m: PhoneModel, play: PlayEpisode, entries: List<PlaybackStore.Entry>) {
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

    CompositionLocalProvider(LocalBringIntoViewSpec provides TvShelfHorizontalScrollSpec) {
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
                        entry.track.ifBlank { m.preferredTrack },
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
                val continuing = Anime(entry.series, itemName, entry.poster, "", "", "")
                val continuingMeta = cardMetadata(continuing, m.media, m.en, m.customTitle(entry.series))
                val total = continuingMeta?.episodeTotal?.takeIf { it > 0 && m.media != "movies" }
                val counter = total?.let { m.tr(" · $it Folgen", " · $it eps") }.orEmpty()
                val metadataText = label + counter + " · ${entry.position / 60000} min"
                var focused by remember { mutableStateOf(false) }
                Column(modifier = Modifier.width(200.dp).height(180.dp)) {
                    ShelfImageCard(
                        modifier = Modifier.width(200.dp).height(120.dp).testTag("continue_card")
                            .then(if (tvUi) Modifier.onFocusChanged { focused = it.hasFocus } else Modifier),
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
                        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                        onClick = onClick,
                        onLongClick = onLongClick,
                        motionIndex = index,
                    ) {
                        Box(modifier = Modifier.fillMaxSize()) {
                            ContinueArtwork(m, entry)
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
                            modifier = Modifier.fillMaxWidth()
                                .then(if (focused) Modifier.basicMarquee(iterations = Int.MAX_VALUE) else Modifier),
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
}

@Composable
internal fun TrendingSection(
    m: PhoneModel,
    title: String,
    items: List<Anime>,
    modifier: Modifier = Modifier,
    startAtFirst: Boolean = false,
) {
    if (items.isEmpty()) return
    val topCount = if (m.media == "movies") 16 else 10
    Column(modifier = modifier.fillMaxWidth().padding(top = 8.dp, bottom = 8.dp)) {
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

        if (tvUi) {
            TitelReihe(m, items, title, ranked = true, tvEntry = "trending-first", startAtFirst = startAtFirst)
        } else LazyRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        ) {
            itemsIndexed(items, key = { index, item -> "${item.url}#$index" }) { index, item ->
                TrendingRankCard(m = m, item = item, rank = index + 1)
            }
        }
    }
}

@Composable
private fun TrendingRankCard(m: PhoneModel, item: Anime, rank: Int) {
    val cardMeta = cardMetadata(item, m.media, m.en, m.customTitle(item.url))
    val displayName = catalogueDisplayTitle(m, item)
    val metadataText = titleCardInfo(item, cardMeta, m.media, m.en)
    val anchor = rememberCover(item.url)
    val rankText = rank.toString()
    val rankFontSize = if (rank >= 10) 42.sp else 48.sp
    val rankBrush =
        if (rank <= 3) {
            Brush.verticalGradient(listOf(Color.White, Ocean))
        } else {
            Brush.verticalGradient(listOf(Color.White, Color(0xFFB3BECB)))
        }

    Column(modifier = Modifier.width(134.dp).height(222.dp)) {
        Box(modifier = Modifier.width(134.dp).height(172.dp)) {
            ShelfImageCard(
                modifier =
                    Modifier.align(Alignment.TopEnd)
                        .width(116.dp)
                        .height(168.dp)
                        .testTag("trending_card_$rank"),
                shape = RoundedCornerShape(13.dp),
                colors = CardDefaults.cardColors(containerColor = Color.Transparent),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                onClick = { anchor.open(m, item.url) },
                motionIndex = rank - 1,
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    Artwork(
                        if (m.media == "series" && item.poster.contains("/backdrop/")) ""
                        else item.poster,
                        null,
                        Modifier.fillMaxSize(),
                        anime = item, anchor = anchor,
                        site = m.site,
                        source = m.artworkSource(),
                        fallbackUrl = cardMeta?.poster.orEmpty(),
                        media = m.media,
                        en = m.en,
                    )
                    TitleCardRating(item, cardMeta, Modifier.align(Alignment.TopEnd).padding(5.dp))
                    Box(
                        modifier =
                            Modifier.fillMaxWidth()
                                .height(72.dp)
                                .align(Alignment.BottomStart)
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f))
                                    )
                                )
                    )
                }
            }

            Box(
                modifier =
                    Modifier.align(Alignment.BottomStart)
                        .padding(start = 1.dp, bottom = 0.dp)
                        .zIndex(if (tvUi) 2f else 0f),
            ) {
                Text(
                    text = rankText,
                    style =
                        TextStyle(
                            color = Color.Black.copy(alpha = 0.94f),
                            fontSize = rankFontSize,
                            fontWeight = FontWeight.Black,
                            letterSpacing = (-2.5).sp,
                            drawStyle = Stroke(width = 9f, join = StrokeJoin.Round),
                        ),
                )
                Text(
                    text = rankText,
                    style =
                        TextStyle(
                            brush = rankBrush,
                            fontSize = rankFontSize,
                            fontWeight = FontWeight.Black,
                            letterSpacing = (-2.5).sp,
                            shadow =
                                Shadow(
                                    color = Color.Black.copy(alpha = 0.75f),
                                    offset = Offset(0f, 3f),
                                    blurRadius = 8f,
                                ),
                        ),
                )
            }
        }

        Column(
            modifier =
                Modifier.fillMaxWidth()
                    .height(48.dp)
                    .padding(start = 18.dp, top = 4.dp, end = 4.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = displayName,
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                lineHeight = 15.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            if (metadataText.isNotEmpty()) {
                Text(
                    text = metadataText,
                    color = Color.White.copy(alpha = 0.7f),
                    fontSize = 12.sp,
                    lineHeight = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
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
    hint: String? = null,
    onItemLongClick: ((Anime) -> Unit)? = null,
    tvEntry: String? = null,
    modifier: Modifier = Modifier,
    arrowNavigation: Modifier = Modifier,
    onViewAllClick: () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    Column(modifier = modifier.fillMaxWidth().padding(top = 8.dp, bottom = 8.dp)) {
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
                modifier = Modifier.weight(1f),
            )
            if (!hint.isNullOrBlank() && items.isNotEmpty()) {
                Text(
                    text = hint,
                    color = Muted,
                    fontSize = 11.sp,
                    modifier = Modifier.padding(end = if (showArrow) 4.dp else 8.dp),
                )
            }
            if (showArrow) {
                IconButton(onClick = onViewAllClick, modifier = arrowNavigation.size(48.dp).tvFocus(CircleShape)) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = m.tr("Alle anzeigen", "View all"),
                        tint = Color.White.copy(alpha = 0.72f),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }

        if (tvUi) {
            TitelReihe(
                m, items, title, ranked = false, onItemLongClick = onItemLongClick, tvEntry = tvEntry,
                startAtFirst = tvEntry == freshFirst && m.tvEntryTarget == freshFirst,
            )
        } else LazyRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        ) {
            val keys = items.groupingBy { it.url }.eachCount()
            itemsIndexed(items, key = { index, item -> if (keys[item.url] == 1) item.url else "${item.url}#$index" }) { index, item ->
                LibraryItemCard(
                    m = m,
                    item = item,
                    motionIndex = index,
                    onLongClick = onItemLongClick?.let { callback ->
                        {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            callback(item)
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun LibraryItemCard(
    m: PhoneModel,
    item: Anime?,
    category: String? = null,
    motionIndex: Int = 0,
    onLongClick: (() -> Unit)? = null,
) {
    val modifier = Modifier
    val landscapeLayout = category != null
    val cardMeta =
        if (item != null) {
            cardMetadata(item, m.media, m.en, m.customTitle(item.url))
        } else {
            null
        }
    val displayName = item?.let { catalogueDisplayTitle(m, it) } ?: m.categoryTitle(category!!)
    val anchor = rememberCover(item?.url)
    val onClick = {
        if (item == null) m.navigate(category)
        else anchor.open(m, item.url, item)
    }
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
            modifier = Modifier.width(cardWidth).height(imageHeight).testTag("shelf-cover-$motionIndex"),
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = Color.Transparent),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
            onClick = onClick,
            onLongClick = onLongClick,
            motionIndex = motionIndex,
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                if (item != null) {
                    Artwork(
                        if (m.media == "series" && item.poster.contains("/backdrop/")) ""
                        else item.poster,
                        null,
                        Modifier.fillMaxSize(),
                        anime = item, anchor = anchor,
                        site = m.site,
                        source = m.artworkSource(),
                        fallbackUrl = cardMeta?.poster.orEmpty(),
                        media = m.media,
                        en = m.en,
                    )
                    TitleCardRating(item, cardMeta, Modifier.align(Alignment.TopEnd).padding(5.dp))
                } else {
                    val cover = m.categoryArtwork[category]
                    if (cover != null) Artwork(cover, null, Modifier.fillMaxSize())
                    Box(
                        Modifier.fillMaxSize().background(if (tvUi) Color.Black else Color.White.copy(.08f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(displayName, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        if (item != null) {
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

                    val metadataText = titleCardInfo(item, cardMeta, m.media, m.en)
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

@Composable
private fun ContinueArtwork(m: PhoneModel, entry: PlaybackStore.Entry) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val playbackScope = m.playbackScope()
    val frame by produceState<android.graphics.Bitmap?>(null, playbackScope, entry.episode, entry.updated) {
        value = withContext(Dispatchers.IO) {
            PlaybackPreviewFrames.read(context, playbackScope, entry.episode)
        }
    }
    val item = Anime(
        url = entry.series,
        title = entry.seriesTitle.ifBlank { entry.title },
        poster = entry.poster,
        backdrop = "",
        description = "",
        label = "",
    )
    val current = frame
    if (current != null) {
        Image(current.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
    } else {
        val metadata = heroMetadata(item, m.media, m.en, m.customTitle(entry.series))
        val backdrop = metadata?.backdrop.orEmpty()
        Artwork(
            backdrop.ifBlank { entry.poster }, null, Modifier.fillMaxSize(),
            fallbackUrl = entry.poster, anime = item, site = m.site,
            source = m.artworkSource(), media = m.media, en = m.en,
            contentScale = if (backdrop.isBlank()) ContentScale.Fit else ContentScale.Crop,
        )
    }
}
