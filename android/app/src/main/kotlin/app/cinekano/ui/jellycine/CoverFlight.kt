package app.cinekano

import android.graphics.Bitmap
import androidx.compose.animation.core.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.*
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.*
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.*
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

private val flightCurve = CubicBezierEasing(.3f, .9f, .3f, 1f)
private const val duration = 450
internal val LocalFlight = staticCompositionLocalOf<FlightHost?> { null }
internal val LocalPageRoute = compositionLocalOf<String?> { null }

internal class FlightHost {
    var active by mutableStateOf<CoverAnchor?>(null)
    var origin = ""
}

// Each occurrence has its own anchor, even when a title appears in several shelves.
internal class CoverAnchor(private val host: FlightHost?) {
    val focus = FocusRequester()
    var bitmap by mutableStateOf<Bitmap?>(null)
    var bounds by mutableStateOf(Rect.Zero)
    val hidden get() = host?.active === this
    fun open(m: PhoneModel, url: String, seasonal: app.cinekano.core.Models.Anime? = null) {
        if (host?.active != null || url.isBlank()) return
        val route = m.route
        if (seasonal != null && AnimeSeasons.isSeasonItem(seasonal)) m.openSeasonalAnime(seasonal) else m.openDetail(url)
        if (host != null && m.route == "detail" && route != "detail" && !bounds.isEmpty) {
            host.origin = route
            host.active = this
        }
    }
}

@Composable
internal fun rememberCover(key: Any?): CoverAnchor {
    val host = LocalFlight.current
    return remember(host, key) { CoverAnchor(host) }
}

internal fun Modifier.coverSource(anchor: CoverAnchor) =
    onGloballyPositioned {
        anchor.bounds = it.findRootCoordinates().localBoundingBoxOf(it, clipBounds = false)
    }.drawWithContent { if (!anchor.hidden) drawContent() }

@Composable
internal fun bannerHeight() = if (tvUi)
    (LocalConfiguration.current.screenHeightDp * .48f).dp.coerceIn(220.dp, 290.dp) else 330.dp

@Composable
internal fun FlightPages(m: PhoneModel, content: @Composable (String) -> Unit) {
    val host = remember(m) { FlightHost() }
    val anchor = host.active
    val tv = tvUi
    val grid = remember { GridMotion() }
    val covered = anchor != null && m.route == "detail"
    CompositionLocalProvider(LocalFlight provides host, LocalGridMotion provides grid) {
        Box(Modifier.fillMaxSize().then(if (tv) Modifier else Modifier.gridScroll(grid))) {
            val route = if (covered) host.origin else m.route
            CompositionLocalProvider(LocalPageRoute provides route) {
                Box(if (covered) Modifier.clearAndSetSemantics { } else Modifier) { content(route) }
            }
            if (anchor != null) {
                if (covered) {
                    key(anchor) { DetailFlight(m, anchor) { content("detail") } }
                } else {
                    LaunchedEffect(anchor) {
                        if (tv) {
                            withFrameNanos { }
                            m.tvReturnFocus = false
                            runCatching { anchor.focus.requestFocus() }
                        }
                        host.active = null
                    }
                }
            }
        }
    }
}


internal val LocalDetailList = staticCompositionLocalOf<androidx.compose.foundation.lazy.LazyListState?> { null }
internal val LocalDetailProgress = staticCompositionLocalOf<(() -> Float)?> { null }

@Composable
internal fun Modifier.detailEntrance(delay: Float): Modifier {
    val progress = LocalDetailProgress.current ?: return this
    return graphicsLayer {
        val part = ((progress() - delay) / (1f - delay)).coerceIn(0f, 1f)
        val fraction = flightCurve.transform(part)
        alpha = fraction
        translationY = (1f - fraction) * 30.dp.toPx()
    }
}

@Composable
private fun DetailFlight(m: PhoneModel, anchor: CoverAnchor, content: @Composable () -> Unit) {
    val clock = remember { Animatable(0f) }
    val list = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var returning by remember { mutableStateOf(false) }
    val height = bannerHeight()
    val origin = remember { anchor.bounds }
    val sourceImage = remember { anchor.bitmap }
    // Slow network responses still get an entrance, without holding up the cover.
    val reveal = remember { Animatable(.3f) }
    val ready = !m.busy && m.detail != null
    LaunchedEffect(ready) {
        if (ready) reveal.animateTo(1f, tween(315, easing = LinearEasing))
    }
    val progress = remember { { minOf(clock.value, reveal.value) } }
    LaunchedEffect(Unit) { clock.animateTo(1f, tween(duration, easing = LinearEasing)) }
    DisposableEffect(m) {
        m.closeFlight = {
            if (!returning) {
                returning = true
                scope.launch {
                    if (list.firstVisibleItemIndex != 0 || list.firstVisibleItemScrollOffset != 0)
                        list.scrollToItem(0)
                    clock.animateTo(0f, tween((duration * clock.value).roundToInt(), easing = LinearEasing))
                    m.closeFlight = null
                    m.finishFlight()
                }
            }
        }
        onDispose { m.closeFlight = null }
    }

    Box(Modifier.fillMaxSize().focusProperties { onExit = { cancelFocusChange() } }.focusGroup()) {
        Box(Modifier.matchParentSize().pointerInput(Unit) {
            awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } }
        }.graphicsLayer { alpha = clock.value }.background(Color.Black))
        if (clock.value < 1f || m.busy || returning) {
            Box(Modifier.layout { measurable, constraints ->
                val end = Rect(0f, 0f, constraints.maxWidth.toFloat(), height.toPx())
                val rect = lerp(if (returning) anchor.bounds else origin, end, flightCurve.transform(clock.value))
                val child = measurable.measure(Constraints.fixed(rect.width.roundToInt().coerceAtLeast(1),
                    rect.height.roundToInt().coerceAtLeast(1)))
                layout(constraints.maxWidth, constraints.maxHeight) {
                    child.place(rect.left.roundToInt(), rect.top.roundToInt())
                }
            }.testTag("cover-flight").graphicsLayer {
                shape = RoundedCornerShape((12f * (1f - flightCurve.transform(clock.value))).dp)
                clip = true
            }.background(Panel)) {
                val image = sourceImage ?: anchor.bitmap
                if (image != null) Image(image.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            }
        }
        CompositionLocalProvider(
            LocalPageRoute provides "detail",
            LocalDetailProgress provides progress,
            LocalDetailList provides list,
        ) {
            Box(Modifier.fillMaxSize().graphicsLayer {
                alpha = ((clock.value - .3f) / .7f).coerceIn(0f, 1f)
            }) { content() }
        }
    }
}
