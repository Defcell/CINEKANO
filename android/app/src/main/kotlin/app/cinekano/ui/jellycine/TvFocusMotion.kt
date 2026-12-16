package app.cinekano

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.delay

internal val Key.isTvConfirmKey: Boolean
    get() = this == Key.DirectionCenter || this == Key.Enter || this == Key.NumPadEnter

internal fun Modifier.tvFocus(shape: Shape = RoundedCornerShape(12.dp)): Modifier =
    tvFocusMotion(shape, title = false)

internal fun Modifier.tvTitleFocus(shape: Shape, index: Int): Modifier = composed {
    if (!tvUi) return@composed this
    // Keep the stagger from the title-card prototype without replaying it on every scroll.
    var entered by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (!entered) {
            delay(index.coerceIn(0, 5) * 32L)
            entered = true
        }
    }
    val arrival by animateFloatAsState(if (entered) 1f else 0f, tween(210), label = "title-entrance")
    graphicsLayer {
        alpha = .84f + .16f * arrival
        translationY = (1f - arrival) * 6.dp.toPx()
    }.tvFocusMotion(shape, title = true)
}

private fun Modifier.tvFocusMotion(shape: Shape, title: Boolean): Modifier = composed {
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
        targetValue = if (pressed) .98f else if (focused) (if (title) 1.07f else 1.035f) else 1f,
        animationSpec = tween(if (pressed) 75 else 155, easing = FastOutSlowInEasing),
        label = "tv-focus-scale",
    )
    onFocusChanged {
        focused = it.isFocused
        if (!focused) pressed = false
    }.onPreviewKeyEvent {
        if (it.key.isTvConfirmKey) {
            pressed = focused && it.type == KeyEventType.KeyDown
        }
        false
    }.zIndex(if (focused) 1f else 0f)
        .graphicsLayer {
            // Wide settings rows should not grow into adjacent controls.
            val growth = (if (title) 10.dp else 6.dp).toPx() / size.maxDimension.coerceAtLeast(1f)
            val actualScale = scale.coerceIn(1f - growth, 1f + growth)
            scaleX = actualScale
            scaleY = actualScale
        }
        .drawWithCache {
            val outline = shape.createOutline(size, layoutDirection, this)
            onDrawWithContent {
                drawContent()
                if (highlight > 0f) {
                    drawOutline(outline, accent, alpha = highlight * if (title) .25f else .32f)
                }
            }
        }
}
