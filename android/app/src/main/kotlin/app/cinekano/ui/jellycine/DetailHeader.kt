// Adapted from JellyCine phone DetailScreen.kt hero gradients; GPL-3.0.
package app.cinekano.ui.jellycine

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Composable
internal fun DetailHeader(
    height: Dp = 330.dp,
    image: @Composable BoxScope.() -> Unit,
    overlay: (@Composable BoxScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Box(Modifier.fillMaxWidth().height(height)) {
        image()
        Box(
            Modifier.matchParentSize()
                .background(
                    Brush.verticalGradient(
                        colorStops = arrayOf(
                            0f to Color.Transparent,
                            .62f to Color.Transparent,
                            .78f to Color.Black.copy(alpha = .08f),
                            .88f to Color.Black.copy(alpha = .18f),
                            .95f to Color.Black.copy(alpha = .3f),
                            1f to Color.Black.copy(alpha = .46f),
                        )
                    )
                )
        )
        Box(
            Modifier.matchParentSize()
                .background(
                    Brush.verticalGradient(
                        colorStops = arrayOf(
                            0f to Color.Transparent,
                            .12f to Color.Transparent,
                            .34f to Color.Black.copy(alpha = .05f),
                            .56f to Color.Black.copy(alpha = .16f),
                            .74f to Color.Black.copy(alpha = .34f),
                            .88f to Color.Black.copy(alpha = .62f),
                            .96f to Color.Black.copy(alpha = .86f),
                            1f to Color.Black,
                        )
                    )
                )
        )
        Column(
            Modifier.align(Alignment.BottomStart).padding(horizontal = 14.dp, vertical = 8.dp),
            content = content,
        )
        overlay?.invoke(this)
    }
}
