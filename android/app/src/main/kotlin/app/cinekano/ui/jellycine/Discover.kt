// Adapted from JellyCine phone (sureshfizzy, 2fe695b), GPL-3.0. CINEKANO data bindings.
package app.cinekano

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun CompactPageHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    includeStatusBarsPadding: Boolean = true,
    horizontalPadding: Dp = 16.dp,
    verticalPadding: Dp = 16.dp,
    titleFontSize: TextUnit = 24.sp,
    titleFontWeight: FontWeight = FontWeight.SemiBold,
    subtitleFontSize: TextUnit = 14.sp,
    centered: Boolean = false,
) {
    val horizontalAlignment = if (centered) Alignment.CenterHorizontally else Alignment.Start
    val textAlign = if (centered) TextAlign.Center else TextAlign.Start

    Surface(
        modifier =
            modifier
                .fillMaxWidth()
                .then(if (includeStatusBarsPadding) Modifier.statusBarsPadding() else Modifier),
        color = if (tvUi) Color.Black else MaterialTheme.colorScheme.background,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = horizontalPadding, vertical = verticalPadding),
            horizontalAlignment = horizontalAlignment,
        ) {
            Text(
                text = title,
                color = Color.White,
                fontSize = titleFontSize,
                fontWeight = titleFontWeight,
                textAlign = textAlign,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            subtitle
                ?.takeIf { it.isNotBlank() }
                ?.let { subtitleText ->
                    Text(
                        text = subtitleText,
                        color = Color.White.copy(alpha = 0.6f),
                        fontSize = subtitleFontSize,
                        textAlign = textAlign,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
        }
    }
}

@Composable
internal fun CompactProfileHeader(m: PhoneModel, title: String, insets: Boolean = true) {
    var profile by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxWidth()) {
        CompactPageHeader(title = title, includeStatusBarsPadding = insets)
        IconButton(
            { profile = true },
            modifier =
                Modifier.align(Alignment.TopEnd)
                    .then(if (insets) Modifier.statusBarsPadding() else Modifier)
                    .padding(end = 16.dp, top = 15.dp)
                    .size(34.dp)
                    .tvFocus(CircleShape)
                    .background(Color.White.copy(.14f), CircleShape),
        ) {
            Icon(Icons.Rounded.Person, m.tr("Profil", "Profile"), tint = Color.White)
        }
    }
    if (profile) AccountOverview(m) { profile = false }
}

@Composable
internal fun DiscoverFeedPills(m: PhoneModel, feed: String, onFeedChange: (String) -> Unit) {
    Row(
        modifier =
            Modifier.fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        listOf(
            "recommendations" to m.tr("Empfehlungen", "Recommendations"),
            "watched" to m.tr("Gesehen", "Watched"),
            "favorites" to m.tr("Favoriten", "Favorites"),
        )
            .forEach { (tab, label) ->
                val selected = feed == tab
                Surface(
                    shape = CircleShape,
                    color = if (tvUi) {
                        if (selected) Ocean else Color.Black
                    } else if (selected) Ocean else Panel,
                    modifier = Modifier.tvFocus(CircleShape).clickable { onFeedChange(tab) },
                ) {
                    Text(
                        text = label,
                        color = if (tvUi) {
                            if (selected) Color.Black else TvLight
                        } else if (selected) MaterialTheme.colorScheme.onPrimary else Turquoise,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    )
                }
            }
    }
}
