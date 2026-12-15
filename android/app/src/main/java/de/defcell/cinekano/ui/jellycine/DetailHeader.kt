// Adapted from JellyCine phone DetailScreen.kt hero gradients; GPL-3.0.
package de.defcell.cinekano.ui.jellycine

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.unit.dp

@Composable
internal fun DetailHeader(
    height: androidx.compose.ui.unit.Dp = 330.dp,
    image: @Composable BoxScope.() -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    Box(Modifier.fillMaxWidth().height(height)) {
        image()
        Box(
            Modifier.matchParentSize()
                .background(
                    Brush.verticalGradient(
                        colorStops =
                            arrayOf(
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
                        colorStops =
                            arrayOf(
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
    }
}
