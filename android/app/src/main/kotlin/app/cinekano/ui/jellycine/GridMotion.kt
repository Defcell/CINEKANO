package app.cinekano

import androidx.compose.animation.core.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.*
import androidx.compose.ui.platform.LocalDensity
import kotlinx.coroutines.*
import kotlin.math.abs
import kotlin.math.max

internal val LocalGridMotion = staticCompositionLocalOf<GridMotion?> { null }

internal class GridMotion {
    var selected by mutableIntStateOf(-1)
    var tilt by mutableFloatStateOf(0f)
    var tap: Job? = null
}

// Observe the parent's consumed distance, including flings. No competing drag recognizer.
@Composable
internal fun Modifier.gridScroll(motion: GridMotion): Modifier {
    val density = LocalDensity.current.density
    val scope = rememberCoroutineScope()
    val connection = remember(density, motion, scope) {
        object : NestedScrollConnection {
            var stop: Job? = null
            var last = 0L
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (consumed.y != 0f) {
                    motion.tap?.cancel()
                    val now = android.os.SystemClock.uptimeMillis()
                    val dt = (now - last).coerceIn(8L, 40L)
                    last = now
                    motion.tilt = (consumed.y / density * 12f / dt).coerceIn(-28f, 28f)
                    stop?.cancel()
                    stop = scope.launch { delay(64); motion.tilt = 0f }
                }
                return Offset.Zero
            }
        }
    }
    return nestedScroll(connection)
}

@Composable
internal fun Modifier.gridPose(motion: GridMotion, index: Int, columns: Int): Modifier {
    val selected = motion.selected
    val dx = selected % columns - index % columns
    val dy = selected / columns - index / columns
    val distance = max(abs(dx), abs(dy))
    val angle = if (selected < 0 || distance == 0) 0f else 26f / (dx * dx + dy * dy)
    val x = animateFloatAsState((motion.tilt - dy * angle).coerceIn(-28f, 28f), tween(115), label = "scroll")
    val y = animateFloatAsState(dx * angle, tween(115), label = "neighbour")
    return graphicsLayer {
        rotationX = x.value
        rotationY = y.value
        cameraDistance = size.height * 3f
    }
}
