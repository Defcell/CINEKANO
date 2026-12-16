package app.cinekano

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.cinekano.core.Models.Anime

internal val tvUi: Boolean
    @Composable @ReadOnlyComposable get() = LocalTvUi.current

internal val TvBackground = Color.Black
internal val TvLight: Color
    @Composable get() = Color(LocalPhoneBrand.current.text)
internal val Ocean: Color
    @Composable get() = Color(LocalPhoneBrand.current.accent)
internal val Turquoise: Color
    @Composable get() = Color(LocalPhoneBrand.current.text)
internal val Panel: Color
    @Composable get() = Color.Black
internal val Muted: Color
    @Composable get() = Color(LocalPhoneBrand.current.secondary)

internal typealias PlayEpisode = (AnimeEpisode, String, String, String, String) -> Unit
private typealias AnimeEpisode = app.cinekano.core.Models.Episode

internal fun Modifier.tvFocus(shape: Shape = RoundedCornerShape(12.dp)): Modifier = composed {
    if (!tvUi) return@composed this
    var focused by remember { mutableStateOf(false) }
    onFocusChanged { focused = it.isFocused }
        .drawWithCache {
            val edge = minOf(5.dp.toPx(), size.minDimension / 3)
            val inset = edge / 2
            val outline = shape.createOutline(Size(size.width - edge, size.height - edge), layoutDirection, this)
            val darkStroke = Stroke(width = edge)
            val lightStroke = Stroke(width = edge * 0.6f)
            onDrawWithContent {
                drawContent()
                if (focused && edge > 0) {
                    translate(left = inset, top = inset) {
                        drawOutline(outline, Color.Black, style = darkStroke)
                        drawOutline(outline, Color.White, style = lightStroke)
                    }
                }
            }
        }
}

@Composable
internal fun RoundIcon(icon: String, label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    if (tvUi) {
        Box(
            modifier.size(48.dp)
                .tvFocus(CircleShape)
                .background(Color.Black, CircleShape)
                .tvFocusAction(onClick),
            contentAlignment = Alignment.Center,
        ) { Glyph(icon, TvLight, label, Modifier.size(24.dp)) }
        return
    }
    IconButton(
        onClick,
        modifier.size(48.dp)
            .tvFocus()
            .background(Color.Black.copy(alpha = .35f), CircleShape),
    ) {
        Glyph(icon, Color.White, label, Modifier.size(24.dp))
    }
}

@Composable
internal fun PagePadding(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp), content = content)
}

@Composable
internal fun Title(title: String, subtitle: String) {
    Text(title, fontSize = 28.sp, fontWeight = FontWeight.Bold)
    if (subtitle.isNotBlank()) {
        Spacer(Modifier.height(8.dp))
        Text(subtitle, color = Muted, fontSize = 14.sp)
    }
    Spacer(Modifier.height(22.dp))
}

@Composable
internal fun Action(
    label: String,
    primary: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(24.dp)
    Box(
        Modifier.fillMaxWidth()
            .padding(vertical = 5.dp)
            .tvFocus(shape)
            .clip(shape)
            .background(
                if (primary) Brush.horizontalGradient(listOf(Ocean, Ocean))
                else if (tvUi) Brush.horizontalGradient(listOf(Color.Black, Color.Black))
                else Brush.horizontalGradient(listOf(Panel, Panel))
            )
            .alpha(if (enabled) 1f else .38f)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            fontWeight = FontWeight.SemiBold,
            fontSize = 14.sp,
            color = if (tvUi) {
                if (primary) Color.Black else Color.White
            } else if (primary) MaterialTheme.colorScheme.onPrimary
            else MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
internal fun Tile(
    title: String,
    subtitle: String = "",
    icon: String = "chevron",
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    trailing: @Composable (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    Box(modifier.fillMaxWidth().padding(bottom = 8.dp).alpha(if (enabled) 1f else .38f)) {
        app.cinekano.ui.jellycine.SettingsSection {
            app.cinekano.ui.jellycine.SettingsItem(
                icon = { Glyph(icon, Ocean, null, Modifier.size(20.dp)) },
                title = title,
                subtitle = subtitle,
                trailing = trailing,
                onClick = if (enabled) onClick else null,
            )
        }
    }
}

internal fun LazyListScope.heading(title: String, more: (() -> Unit)? = null) {
    item {
        PagePadding {
            Row(
                Modifier.fillMaxWidth().padding(top = 22.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(title, Modifier.weight(1f), fontSize = 21.sp, fontWeight = FontWeight.Bold)
                if (more != null) TextButton(onClick = more, modifier = Modifier.tvFocus(CircleShape)) { Text("→", color = Turquoise) }
            }
        }
    }
}

@Composable
internal fun Cover(anime: Anime, m: PhoneModel, modifier: Modifier = Modifier) {
    val cardMeta = cardMetadata(anime, m.media, m.en, m.customTitle(anime.url))
    app.cinekano.ui.jellycine.AnimatedCard(
        modifier = modifier,
        onClick = { m.openDetail(anime.url) },
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        shape = RoundedCornerShape(16.dp),
    ) {
        Artwork(
            if (m.media == "series" && anime.poster.contains("/backdrop/")) ""
            else anime.poster,
            null,
            Modifier.fillMaxWidth().aspectRatio(1f / 1.42f).clip(RoundedCornerShape(12.dp)),
            anime = anime,
            site = m.site,
            source = m.artworkSource(),
            fallbackUrl = cardMeta?.poster.orEmpty(),
            media = m.media,
            en = m.en,
        )
        Text(
            catalogueDisplayTitle(m, anime),
            Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 7.dp, vertical = 8.dp),
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

internal fun LazyListScope.grid(list: List<Anime>, m: PhoneModel, columnCount: Int? = null) {
    val columns = columnCount ?:
        if (isTvDevice(m.app)) 6 else UiDesign.number(m.app, "columns", 3.0).toInt()
    items(list.chunked(columns)) { chunk ->
        PagePadding {
            Row(
                Modifier.fillMaxWidth().padding(bottom = 13.dp),
                horizontalArrangement = Arrangement.spacedBy(9.dp),
            ) {
                chunk.forEach { Cover(it, m, Modifier.weight(1f)) }
                repeat(columns - chunk.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
internal fun PhoneDialogs(m: PhoneModel) {
    ModernPhoneDialogs(m)
}
