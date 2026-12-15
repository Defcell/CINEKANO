// Adapted from JellyCine phone detail/EpisodeCard.kt; GPL-3.0.
// CINEKANO changes: immutable display values and image slot replace Jellyfin repository calls.
package app.cinekano.ui.jellycine

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
internal fun EpisodeCard(
    title: String,
    subtitle: String,
    enabled: Boolean,
    onClick: () -> Unit,
    image: @Composable BoxScope.() -> Unit,
) {
    AnimatedCard(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp).alpha(if (enabled) 1f else .4f),
        colors = CardDefaults.cardColors(containerColor = Color(0xff1a1a1a)),
        shape = RoundedCornerShape(12.dp),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.width(120.dp).height(68.dp).clip(RoundedCornerShape(8.dp))) {
                image()
                Surface(
                    Modifier.align(Alignment.Center).size(32.dp),
                    shape = RoundedCornerShape(16.dp),
                    color = Color.Black.copy(alpha = .7f),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text("▶", color = Color.White, fontSize = 14.sp)
                    }
                }
            }
            Column(Modifier.weight(1f)) {
                Text(
                    title,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    subtitle,
                    Modifier.padding(top = 6.dp),
                    color = Color.White.copy(alpha = .7f),
                    fontSize = 12.sp,
                    maxLines = 2,
                )
            }
        }
    }
}
