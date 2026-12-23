package app.cinekano

import androidx.compose.foundation.gestures.LocalBringIntoViewSpec

import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import app.cinekano.core.Models.Anime

import androidx.compose.animation.core.*
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.delay
import androidx.compose.foundation.gestures.BringIntoViewSpec
import kotlin.math.hypot

private const val AUSWAHL_GROESSE = 1.1f

/** Neigung in Grad beim direkten Nachbarn. Negativ = in die andere Richtung. */
internal const val NEIGUNG = 16f

/** Neigung zur Auswahl: x = links/rechts, y = oben/unten. Weiter weg = schwächer. */
internal fun neigungZur(dx: Int, dy: Int = 0): Offset {
    val abstand = hypot(dx.toFloat(), dy.toFloat())
    if (abstand == 0f || abstand > 2.5f) return Offset.Zero
    val faktor = NEIGUNG / (abstand * abstand)
    return Offset(dx * faktor, -dy * faktor)
}

/**
 * Titelkarte: Das ausgewählte Cover wird größer und hell, die anderen treten zurück.
 * Die umliegenden Karten neigen sich zur ausgewählten.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun AnimierteTitelKarte(
    index: Int,
    titel: String,
    info: String,
    ausgewaehlt: Boolean,
    onFocus: (Boolean) -> Unit,
    onOeffnen: () -> Unit,
    modifier: Modifier = Modifier,
    rang: Int? = null,
    breite: Dp = 140.dp,
    angeklickt: Boolean = false,
    neigung: Offset = Offset.Zero,
    stoss: () -> Float = { 1f }, // Größenfaktor beim Klick
    welle: () -> Float = { 0f }, // Fortschritt von Blitz und Welle
    restore: Boolean = false,
    onRestored: () -> Unit = {},
    onLongClick: (() -> Unit)? = null,
    ratingBadge: (@Composable BoxScope.() -> Unit)? = null,
    bild: @Composable (Modifier) -> Unit
) {
    // Einblenden nur einmal, nicht bei jedem Zurückscrollen
    var gezeigt by rememberSaveable { mutableStateOf(false) }
    val einblenden = remember { Animatable(if (gezeigt) 1f else .65f) }
    LaunchedEffect(Unit) {
        if (!gezeigt) {
            delay(index.coerceAtMost(6) * 35L)
            einblenden.animateTo(1f, tween(260, easing = FastOutSlowInEasing))
            gezeigt = true
        }
    }

    // Übergang zwischen "ausgewählt" und "nicht ausgewählt"
    val uebergang = updateTransition(ausgewaehlt, label = "auswahl")
    val groesse by uebergang.animateFloat(
        transitionSpec = { tween(155, easing = FastOutSlowInEasing) },
        label = "groesse"
    ) { if (it) AUSWAHL_GROESSE else 1f }
    val abdunkeln by uebergang.animateFloat(
        transitionSpec = { tween(250) },
        label = "abdunkeln"
    ) { if (it) 0f else 0.5f }
    val zoom = remember { Animatable(1f) }
    // Focus feedback stays immediate. Don't start looping effects on passing cards.
    var settled by remember(ausgewaehlt) { mutableStateOf(false) }
    LaunchedEffect(ausgewaehlt) {
        if (ausgewaehlt) {
            delay(180)
            settled = true
            zoom.animateTo(1.12f, tween(4000))
        } else if (zoom.value != 1f) {
            zoom.animateTo(1f, tween(150))
        }
    }
    val kipp by animateOffsetAsState(
        targetValue = neigung,
        animationSpec = tween(180, easing = FastOutSlowInEasing),
        label = "neigung"
    )
    val form = RoundedCornerShape(12.dp)

    val requester = remember { FocusRequester() }
    val tv = tvUi
    LaunchedEffect(restore) {
        if (restore) {
            withFrameNanos { }
            if (tv) requester.requestFocus()
            onRestored()
        }
    }
    val action = if (tv) Modifier.tvFocusAction(onOeffnen, onLongClick)
        else Modifier.combinedClickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
            onClick = onOeffnen,
            onLongClick = onLongClick,
        )
    Column(
        modifier = modifier
            .focusRequester(requester)
            .onFocusChanged { onFocus(it.isFocused) }
            .then(action)
            .width(breite)
            .zIndex(if (angeklickt) 2f else if (ausgewaehlt) 1f else 0f)
            .graphicsLayer {
                // die anderen Karten treten beim Klick zurück
                val zurueck = if (angeklickt) 0f else ((stoss() - 1f) / 0.12f).coerceIn(0f, 1f)
                alpha = einblenden.value * (1f - 0.85f * zurueck)
                translationY = (1f - einblenden.value) * 8.dp.toPx()
            },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier
                .size(breite, breite * 1.5f) // Posterformat 2:3
                .graphicsLayer {
                    val faktor = groesse * if (angeklickt) stoss() else 1f
                    scaleX = faktor
                    scaleY = faktor
                    rotationY = kipp.x
                    rotationZ = kipp.x / NEIGUNG * 4f // Anlehnen zur Mitte
                    rotationX = kipp.y
                    translationX = kipp.x / NEIGUNG * 6.dp.toPx()
                    translationY = -kipp.y / NEIGUNG * 6.dp.toPx()
                    cameraDistance = size.height * 3f
                }
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .clip(form)
                    .drawWithContent {
                        drawContent()
                        if (angeklickt) {
                            val w = welle()
                            if (w > 0f) drawRect(Color.White, alpha = 0.7f * (1f - w))
                        }
                    }
            ) {
                bild(
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer { scaleX = zoom.value; scaleY = zoom.value }
                )
                Box(Modifier.matchParentSize().drawBehind { drawRect(Color.Black, alpha = abdunkeln) })
                if (settled) Lichtreflex()
            }
            ratingBadge?.invoke(this)
            if (rang != null) {
                Rangzahl(
                    rang,
                    Modifier.align(Alignment.BottomStart).offset(x = (-18).dp, y = 10.dp)
                )
            }
        }

        Spacer(Modifier.height(if (rang == null) 13.dp else 19.dp))

        val textFarbe = if (ausgewaehlt) Color.White else Color.White.copy(alpha = 0.6f)
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            BasicText(
                text = titel,
                modifier = if (settled) Modifier.basicMarquee(iterations = Int.MAX_VALUE) else Modifier,
                style = TextStyle(textFarbe, fontSize = if (tv) 15.sp else 12.sp, fontWeight = FontWeight.Bold),
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
        BasicText(text = info, style = TextStyle(Color.Gray, fontSize = if (tv) 13.sp else 11.sp), maxLines = 1)
    }
}

/** Heller Streifen, der alle 2,6 s schräg über das Cover läuft. */
@Composable
private fun BoxScope.Lichtreflex() {
    val uebergang = rememberInfiniteTransition(label = "reflex")
    val x by uebergang.animateFloat(
        initialValue = -1f,
        targetValue = 2f,
        animationSpec = infiniteRepeatable(
            keyframes {
                durationMillis = 2600
                -1f at 0
                2f at 900
                2f at 2600
            }
        ),
        label = "reflexX"
    )
    Box(
        Modifier
            .matchParentSize()
            .drawBehind {
                val start = x * size.width
                drawRect(
                    Brush.linearGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color.White.copy(alpha = 0.30f),
                            Color.Transparent
                        ),
                        start = Offset(start, 0f),
                        end = Offset(start + size.width * 0.6f, size.height * 0.25f)
                    )
                )
            }
    )
}

/** Große Rangzahl: Platz 1-3 rot, danach silber (wie in deinem Screenshot). */
@Composable
private fun Rangzahl(rang: Int, modifier: Modifier = Modifier) {
    val farben = if (rang <= 3) {
        listOf(Color(0xFFFFC1C1), Color(0xFFE5484D))
    } else {
        listOf(Color.White, Color(0xFFB8BEC9))
    }
    val basis = TextStyle(fontSize = if (tvUi) 64.sp else 48.sp, fontWeight = FontWeight.Black)

    Box(modifier) {
        BasicText(
            "$rang",
            style = basis.copy(
                color = Color.Black,
                drawStyle = Stroke(width = 14f, join = StrokeJoin.Round)
            )
        )
        BasicText("$rang", style = basis.copy(brush = Brush.verticalGradient(farben)))
    }
}


internal class TitelAuswahl {
    var index by mutableIntStateOf(0)
    var focusedIndex by mutableIntStateOf(-1)
    var restore by mutableStateOf(false)
    var opening by mutableStateOf<String?>(null)
    val stoss = Animatable(1f)
    val welle = Animatable(0f)

    suspend fun open(id: String, tv: Boolean, action: () -> Unit) {
        if (opening != null) return
        opening = id
        try {
            if (tv) coroutineScope {
                launch { stoss.animateTo(1.12f, keyframes { durationMillis = 450; 0.9f at 110 }) }
                launch { welle.animateTo(1f, tween(450, delayMillis = 110)) }
            }
            restore = true
            action()
        } finally {
            opening = null
            kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {
                welle.snapTo(0f)
                stoss.snapTo(1f)
            }
        }
    }
}

// Let the focus system retarget one scroll instead of starting a second scroll per key.
@OptIn(ExperimentalFoundationApi::class)
private object CenteredPosterScroll : BringIntoViewSpec {
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float =
        offset - ((containerSize - size) / 2f).coerceAtLeast(0f)
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun TitelReihe(
    m: PhoneModel,
    items: List<Anime>,
    title: String,
    ranked: Boolean,
    onItemLongClick: ((Anime) -> Unit)? = null,
    tvEntry: String? = null,
    startAtFirst: Boolean = false,
) {
    val tv = tvUi
    val breite = if (tv) 130.dp else 108.dp
    val liste = rememberLazyListState()
    LaunchedEffect(startAtFirst, m.tvEntryGeneration) {
        if (startAtFirst) liste.scrollToItem(0)
    }
    val selection = m.titleSelection("row:$title")
    CompositionLocalProvider(LocalBringIntoViewSpec provides CenteredPosterScroll) {
        LazyRow(
            state = liste,
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 28.dp, vertical = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(if (ranked) 32.dp else 20.dp),
        ) {
            itemsIndexed(items, key = { i, item -> "${item.url}#$i" }) { i, item ->
                TitelEintrag(
                    m = m,
                    item = item,
                    selection = selection,
                    i = i,
                    lastIndex = items.lastIndex,
                    width = breite,
                    columns = 0,
                    rank = if (ranked) i + 1 else null,
                    tvEntry = tvEntry.takeIf { i == 0 },
                    onLongClick = onItemLongClick?.let { callback -> { callback(item) } },
                )
            }
        }
    }
}

@Composable
internal fun TitelEintrag(
    m: PhoneModel,
    item: Anime,
    selection: TitelAuswahl,
    i: Int,
    lastIndex: Int,
    width: Dp,
    columns: Int,
    rank: Int?,
    onLongClick: (() -> Unit)? = null,
    tvEntry: String? = null,
) {
    val tv = tvUi
    val scope = rememberCoroutineScope()
    if (m.route == "search" && m.media == "anime") {
        androidx.compose.runtime.LaunchedEffect(item.url, m.availabilitySearchTerm) { m.checkSearchAnime(item) }
    }
    val anchor = rememberCover(item.url)
    if (tvEntry != null) FocusTvEntry(m, tvEntry, anchor.focus)
    val own = remember(item.url, m.activeProfileId, m.revision) { m.customTitle(item.url) }
    val meta = cardMetadata(item, m.media, m.en, own)
    val name = if (AnimeSeasons.isSeasonItem(item)) seasonalDisplayTitle(item) else own.ifBlank { meta?.title.orEmpty().ifBlank { item.title } }
    val badge = titleCardInfo(item, meta, m.media, m.en)
    // Observe the visible result for this card, not the entire row/grid selection.
    val selected by remember(selection, i, lastIndex) {
        derivedStateOf { selection.index.coerceIn(0, lastIndex) == i }
    }
    val active by remember(selection) {
        derivedStateOf { selection.focusedIndex >= 0 || selection.opening != null }
    }
    val tiltEnabled = tv && m.coverTilt && active
    val tilt by remember(selection, i, columns, lastIndex, tiltEnabled) {
        derivedStateOf {
            val target = selection.index.coerceIn(0, lastIndex)
            if (!tiltEnabled) Offset.Zero
            else if (columns == 0) neigungZur(target - i)
            else neigungZur(target % columns - i % columns, target / columns - i / columns)
        }
    }
    AnimierteTitelKarte(
        index = if (columns == 0) i else i % columns,
        titel = name,
        info = badge,
        ausgewaehlt = active && selected,
        onFocus = { focused ->
            if (focused) {
                selection.focusedIndex = i
                if (selection.opening == null) selection.index = i
            } else if (selection.focusedIndex == i) {
                selection.focusedIndex = -1
            }
        },
        onOeffnen = {
            if (selection.opening == null) {
                selection.index = i
                scope.launch {
                    selection.open(item.url, tv) {
                        anchor.open(m, item.url, item)
                    }
                }
            }
        },
        modifier = (if (rank == null) Modifier else Modifier.testTag("trending_card_$rank")).focusRequester(anchor.focus),
        rang = rank,
        breite = width,
        angeklickt = selection.opening == item.url,
        neigung = tilt,
        stoss = { selection.stoss.value },
        welle = { selection.welle.value },
        restore = selection.restore && selected && m.route != "detail",
        onRestored = { selection.restore = false },
        onLongClick = onLongClick,
        ratingBadge = { TitleCardRating(item, meta, Modifier.align(Alignment.TopEnd).padding(5.dp)) },
    ) { bildModifier ->
        Artwork(
            if (m.media == "series" && item.poster.contains("/backdrop/")) "" else item.poster,
            null, bildModifier, anchor = anchor, anime = item, site = m.site, source = m.artworkSource(),
            fallbackUrl = meta?.poster.orEmpty(), media = m.media, en = m.en,
        )
    }
}
