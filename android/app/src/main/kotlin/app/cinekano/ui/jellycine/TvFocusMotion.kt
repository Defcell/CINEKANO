package app.cinekano

import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.key.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal val Key.isTvConfirmKey: Boolean
    get() = this == Key.DirectionCenter || this == Key.Enter || this == Key.NumPadEnter

internal fun Modifier.tvFocus(shape: Shape = RoundedCornerShape(12.dp)): Modifier =
    tvFocusMotion(shape)

internal class TvTitleNavigation {
    internal data class Move(val direction: Offset, val time: Long)
    private var lastMove: Move? = null

    fun record(event: KeyEvent) {
        if (event.type != KeyEventType.KeyDown) return
        val direction = when (event.key) {
            Key.DirectionLeft -> Offset(-1f, 0f)
            Key.DirectionRight -> Offset(1f, 0f)
            Key.DirectionUp -> Offset(0f, -1f)
            Key.DirectionDown -> Offset(0f, 1f)
            else -> null
        }
        lastMove = direction?.let { Move(it, SystemClock.uptimeMillis()) }
    }

    fun recentMove(): Move? =
        lastMove?.takeIf { SystemClock.uptimeMillis() - it.time <= 120L }
}

internal val LocalTvTitleNavigation = compositionLocalOf<TvTitleNavigation?> { null }

internal val LocalTvCoverTilt = compositionLocalOf { true }

internal fun Modifier.tvTitleFocus(shape: Shape, index: Int): Modifier = composed {
    if (!tvUi) return@composed this
    val navigation = LocalTvTitleNavigation.current
    val tiltEnabled = LocalTvCoverTilt.current
    val accent = Ocean
    var entered by rememberSaveable { mutableStateOf(false) }
    var focused by remember { mutableStateOf(false) }
    var pressed by remember { mutableStateOf(false) }
    var tilt by remember { mutableStateOf<Pair<TvTitleNavigation.Move, Boolean>?>(null) }
    val rotationX = remember { Animatable(0f) }
    val rotationY = remember { Animatable(0f) }
    val layer = rememberGraphicsLayer()
    val scope = rememberCoroutineScope()
    var releasePress by remember { mutableStateOf<Job?>(null) }
    LaunchedEffect(Unit) {
        if (!entered) {
            delay(index.coerceIn(0, 5) * 32L)
            entered = true
        }
    }
    LaunchedEffect(tilt, tiltEnabled) {
        if (!tiltEnabled) {
            tilt = null
            rotationX.snapTo(0f)
            rotationY.snapTo(0f)
            return@LaunchedEffect
        }
        val (move, arrived) = tilt ?: return@LaunchedEffect
        val direction = move.direction * if (arrived) -1f else 1f
        launch {
            rotationX.animateTo(-direction.y * 4f, tween(125, easing = FastOutSlowInEasing))
            rotationX.animateTo(0f, tween(240, easing = FastOutSlowInEasing))
        }
        launch {
            rotationY.animateTo(direction.x * 4f, tween(125, easing = FastOutSlowInEasing))
            rotationY.animateTo(0f, tween(240, easing = FastOutSlowInEasing))
        }
    }
    val arrival by animateFloatAsState(if (entered || focused) 1f else .85f, tween(210), label = "title-entrance")
    val scale by animateFloatAsState(
        if (pressed) .98f else if (focused) 1.055f else 1f,
        tween(if (pressed) 100 else 240, easing = FastOutSlowInEasing),
        label = "title-scale",
    )
    val highlight by animateFloatAsState(
        if (pressed) .26f else if (focused) .17f else 0f,
        tween(200, easing = FastOutSlowInEasing),
        label = "title-highlight",
    )
    tvRememberFocus().onFocusChanged { state ->
        if (focused != state.isFocused) {
            if (tiltEnabled) navigation?.recentMove()?.let { tilt = it to state.isFocused }
            focused = state.isFocused
        }
        if (!focused) {
            releasePress?.cancel()
            pressed = false
        }
    }.onPreviewKeyEvent {
        if (it.key.isTvConfirmKey && focused) {
            releasePress?.cancel()
            when (it.type) {
                KeyEventType.KeyDown -> pressed = true
                KeyEventType.KeyUp -> {
                    if (it.nativeKeyEvent.isCanceled) pressed = false
                    else releasePress = scope.launch {
                        delay(75)
                        pressed = false
                    }
                }
            }
        }
        false
    }.zIndex(if (focused) 1f else 0f)
        .drawWithCache {
            val outline = shape.createOutline(size, layoutDirection, this)
            val growth = 8.dp.toPx() / size.maxDimension.coerceAtLeast(1f)
            val distance = size.maxDimension.coerceAtLeast(1f) * 2f
            onDrawWithContent {
                // Settled cards need no extra layer recording while their row scrolls.
                if (scale == 1f && highlight == 0f && arrival == 1f &&
                    rotationX.value == 0f && rotationY.value == 0f) {
                    drawContent()
                    return@onDrawWithContent
                }
                // Apply the tilt to drawing only so D-pad bounds and scroll positions stay stable.
                layer.record {
                    this@onDrawWithContent.drawContent()
                    if (highlight > 0f) drawOutline(outline, accent, alpha = highlight)
                }
                val limitedScale = scale.coerceIn(1f - growth, 1f + growth)
                layer.scaleX = limitedScale
                layer.scaleY = limitedScale
                layer.rotationX = if (tiltEnabled) rotationX.value else 0f
                layer.rotationY = if (tiltEnabled) rotationY.value else 0f
                layer.cameraDistance = distance
                layer.alpha = arrival
                drawLayer(layer)
            }
        }
}

private fun Modifier.tvFocusMotion(shape: Shape): Modifier = composed {
    if (!tvUi) return@composed this
    val accent = Ocean
    var focused by remember { mutableStateOf(false) }
    var pressed by remember { mutableStateOf(false) }
    val highlight by animateFloatAsState(
        targetValue = if (pressed) 1.28f else if (focused) 1f else 0f,
        animationSpec = tween(if (pressed) 75 else 155, easing = FastOutSlowInEasing),
        label = "tv-focus-color",
    )
    val scale by animateFloatAsState(
        targetValue = if (pressed) .98f else if (focused) 1.035f else 1f,
        animationSpec = tween(if (pressed) 75 else 155, easing = FastOutSlowInEasing),
        label = "tv-focus-scale",
    )
    tvRememberFocus().onFocusChanged {
        focused = it.isFocused
        if (!focused) pressed = false
    }.onPreviewKeyEvent {
        if (it.key.isTvConfirmKey) pressed = focused && it.type == KeyEventType.KeyDown
        false
    }.zIndex(if (focused) 1f else 0f)
        .graphicsLayer {
            val growth = 6.dp.toPx() / size.maxDimension.coerceAtLeast(1f)
            val actualScale = scale.coerceIn(1f - growth, 1f + growth)
            scaleX = actualScale
            scaleY = actualScale
        }
        .drawWithCache {
            val outline = shape.createOutline(size, layoutDirection, this)
            onDrawWithContent {
                drawContent()
                if (highlight > 0f) drawOutline(outline, accent, alpha = highlight * .32f)
            }
        }
}

internal val TvVerticalSpring = spring<Float>(dampingRatio = .8f, stiffness = 110f)

@OptIn(ExperimentalFoundationApi::class)
internal object TvShelfHorizontalScrollSpec : BringIntoViewSpec

@OptIn(ExperimentalFoundationApi::class)
internal object TvTitleScrollSpec : BringIntoViewSpec {
    @Suppress("OVERRIDE_DEPRECATION")
    override val scrollAnimationSpec: AnimationSpec<Float> = TvVerticalSpring

    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float =
        offset - (containerSize * .28f).coerceIn(0f, (containerSize - size).coerceAtLeast(0f))
}

internal fun Modifier.tvTitleRow(onUp: (() -> Unit)? = null): Modifier = composed {
    if (!tvUi) return@composed this
    var focused by remember { mutableStateOf(false) }
    val opacity by animateFloatAsState(
        targetValue = if (focused) 1f else .72f,
        animationSpec = TvVerticalSpring,
        label = "tv-row-opacity",
    )
    onFocusChanged { focused = it.hasFocus }
        .onPreviewKeyEvent {
            if (onUp == null || it.key != Key.DirectionUp || it.type != KeyEventType.KeyDown) {
                false
            } else {
                onUp()
                true
            }
        }
        .focusGroup()
        .graphicsLayer { alpha = opacity }
}
