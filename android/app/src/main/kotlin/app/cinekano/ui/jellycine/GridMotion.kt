package app.cinekano

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.*
import androidx.compose.ui.platform.LocalDensity
import kotlinx.coroutines.*
import kotlin.math.abs
import kotlin.math.exp

internal val LocalGridMotion = staticCompositionLocalOf<GridMotion?> { null }

internal class GridMotion {
    private var selected by mutableIntStateOf(-1)
    private val pull = Animatable(0f)
    private var tilt by mutableFloatStateOf(0f)
    private var tap: Job? = null
    private var scroll: Job? = null
    private var travel = 0f

    fun choose(scope: CoroutineScope, index: Int, open: () -> Unit) {
        if (tap?.isActive == true) return
        tap = scope.launch {
            selected = index
            try {
                pull.snapTo(0f)
                pull.animateTo(1f, tween(145))
                delay(65)
                open()
                pull.animateTo(0f, tween(180))
            } finally {
                selected = -1
            }
        }
    }

    // One clock for the whole grid. Combine all drag and fling deltas in a frame
    // instead of restarting an animation on each card for every pointer event.
    fun move(scope: CoroutineScope, deltaDp: Float) {
        tap?.cancel()
        travel += deltaDp
        if (scroll?.isActive == true) return
        scroll = scope.launch {
            var previous = 0L
            var idle = 0f
            var target = 0f
            try {
                while (isActive) {
                    val now = withFrameNanos { it }
                    val ms = if (previous == 0L) 16f else ((now - previous) / 1e6f).coerceIn(4f, 64f)
                    previous = now
                    if (travel != 0f) {
                        target = (travel * 26f / ms).coerceIn(-28f, 28f)
                        travel = 0f
                        idle = 0f
                    } else {
                        idle += ms
                        if (idle >= 42f) target = 0f
                    }
                    val response = if (target == 0f) 62f else 24f
                    tilt += (target - tilt) * (1f - exp(-ms / response))
                    if (idle >= 42f && abs(tilt) < .15f) break
                }
            } finally {
                tilt = 0f
                travel = 0f
            }
        }
    }

    fun Modifier.pose(index: Int, columns: Int) = graphicsLayer {
        val pick = selected
        val dx = pick % columns - index % columns
        val dy = pick / columns - index / columns
        val distanceSquared = dx * dx + dy * dy
        val amount = if (pick < 0 || distanceSquared == 0) 0f else pull.value / distanceSquared
        val horizontal = dx * amount
        val vertical = dy * amount
        rotationX = if (pick < 0) tilt else -26f * vertical
        rotationY = 26f * horizontal
        rotationZ = 5f * horizontal
        translationX = size.width * .075f * horizontal
        translationY = size.height * .06f * vertical
        cameraDistance = size.height * 1.65f
    }
}

@Composable
internal fun Modifier.gridScroll(motion: GridMotion): Modifier {
    val density = LocalDensity.current.density
    val scope = rememberCoroutineScope()
    val connection = remember(density, motion, scope) {
        object : NestedScrollConnection {
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (consumed.y != 0f) motion.move(scope, consumed.y / density)
                return Offset.Zero
            }
        }
    }
    return nestedScroll(connection)
}
