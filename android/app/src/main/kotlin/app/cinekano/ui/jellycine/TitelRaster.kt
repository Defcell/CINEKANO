package app.cinekano

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.remember
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.cinekano.core.Models.Anime

private const val SPALTEN = 5

// Use the page's vertical lazy list so filters, headings and pagination scroll together.
internal fun LazyListScope.TitelRaster(eintraege: List<Anime>, m: PhoneModel) {
    if (!isTvDevice(m.app)) {
        phoneGrid(eintraege, m)
        return
    }
    val selection = m.titleSelection("grid")
    val columns = SPALTEN
    val rows = (eintraege.size + columns - 1) / columns
    items(rows) { row ->
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val schmal = maxWidth < 600.dp
            val rand = if (schmal) 16.dp else 32.dp
            val abstand = if (schmal) 12.dp else 28.dp
            val breite = (maxWidth - rand * 2 - abstand * (columns - 1)) / columns
            val selected = selection.index.coerceIn(0, eintraege.lastIndex)
            Row(
                Modifier.fillMaxWidth().padding(horizontal = rand, vertical = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(abstand),
            ) {
                val start = row * columns
                for (i in start until minOf(start + columns, eintraege.size)) {
                    TitelEintrag(m, eintraege[i], selection, i, selected, breite, columns, null)
                }
            }
        }
    }
}

@Composable
private fun PhoneCover(
    anime: Anime,
    index: Int,
    columns: Int,
    m: PhoneModel,
    modifier: Modifier = Modifier,
) {
    val anchor = rememberCover(anime.url)
    val motion = LocalGridMotion.current ?: remember { GridMotion() }
    val scope = rememberCoroutineScope()
    val cardMeta = cardMetadata(anime, m.media, m.en, m.customTitle(anime.url))
    Card(
        modifier = modifier,
        onClick = {
            if (motion.tap?.isActive != true) {
                motion.tap = scope.launch {
                    motion.selected = index
                    try {
                        delay(145)
                        anchor.open(m, anime.url)
                    } finally {
                        motion.selected = -1
                    }
                }
            }
        },
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        shape = RoundedCornerShape(16.dp),
    ) {
        Artwork(
            if (m.media == "series" && anime.poster.contains("/backdrop/")) ""
            else anime.poster,
            null,
            Modifier.fillMaxWidth().gridPose(motion, index, columns).aspectRatio(1f / 1.42f).clip(RoundedCornerShape(12.dp)),
            anime = anime, anchor = anchor,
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

private fun LazyListScope.phoneGrid(list: List<Anime>, m: PhoneModel) {
    val columns = 3
    itemsIndexed(list.chunked(columns)) { row, chunk ->
        PagePadding {
            Row(
                Modifier.fillMaxWidth().padding(bottom = 13.dp),
                horizontalArrangement = Arrangement.spacedBy(9.dp),
            ) {
                chunk.forEachIndexed { column, title ->
                    PhoneCover(title, row * columns + column, columns, m, Modifier.weight(1f))
                }
                repeat(columns - chunk.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}
