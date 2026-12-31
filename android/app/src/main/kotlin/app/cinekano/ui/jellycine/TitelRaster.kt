package app.cinekano

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.remember
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import app.cinekano.core.Models.Anime

private const val SPALTEN = 5

// Use the page's vertical lazy list so filters, headings and pagination scroll together.
internal fun LazyListScope.TitelRaster(
    eintraege: List<Anime>,
    m: PhoneModel,
    onItemLongClick: ((Anime) -> Unit)? = null,
) {
    if (!isTvDevice(m.app)) {
        phoneGrid(eintraege, m, onItemLongClick)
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
            Row(
                Modifier.fillMaxWidth().tvTitleRow().padding(horizontal = rand, vertical = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(abstand),
            ) {
                val start = row * columns
                for (i in start until minOf(start + columns, eintraege.size)) {
                    val item = eintraege[i]
                    TitelEintrag(
                        m = m,
                        item = item,
                        selection = selection,
                        i = i,
                        lastIndex = eintraege.lastIndex,
                        width = breite,
                        columns = columns,
                        rank = null,
                        tvEntry = m.route.takeIf { i == 0 && it in setOf("search", "shelf") },
                        onLongClick = onItemLongClick?.let { callback -> { callback(item) } },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PhoneCover(
    anime: Anime,
    index: Int,
    columns: Int,
    m: PhoneModel,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
) {
    if (m.route == "search" && m.media == "anime") {
        androidx.compose.runtime.LaunchedEffect(anime.url, m.availabilitySearchTerm) { m.checkSearchAnime(anime) }
    }
    val anchor = rememberCover(anime.url)
    val motion = LocalGridMotion.current ?: remember { GridMotion() }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val customTitle = remember(anime.url, m.activeProfileId, m.revision) { m.customTitle(anime.url) }
    val cardMeta = cardMetadata(anime, m.media, m.en, customTitle)
    Column(
        modifier.combinedClickable(
            onClick = {
                motion.choose(scope, index) {
                    anchor.open(m, anime.url, anime)
                }
            },
            onLongClick = onLongClick?.let { callback ->
                {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    callback()
                }
            },
        )
    ) {
        Box(with(motion) {
            Modifier.fillMaxWidth().aspectRatio(1f / 1.42f).pose(index, columns)
                .testTag("grid-poster-$index").clip(RoundedCornerShape(12.dp))
        }) {
            Artwork(
                if (m.media == "series" && anime.poster.contains("/backdrop/")) "" else anime.poster,
                null, Modifier.fillMaxSize(), anime = anime, anchor = anchor,
                site = m.site, source = m.artworkSource(), fallbackUrl = cardMeta?.poster.orEmpty(),
                media = m.media, en = m.en,
            )
            TitleCardRating(anime, cardMeta, Modifier.align(Alignment.TopEnd).padding(5.dp))
        }
        Text(
            if (AnimeSeasons.isSeasonItem(anime)) seasonalDisplayTitle(anime) else catalogueDisplayTitle(m, anime),
            Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 7.dp, vertical = 8.dp),
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            titleCardInfo(anime, cardMeta, m.media, m.en),
            Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            color = Muted, fontSize = 11.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private fun LazyListScope.phoneGrid(
    list: List<Anime>,
    m: PhoneModel,
    onItemLongClick: ((Anime) -> Unit)? = null,
) {
    val columns = 3
    items((list.size + columns - 1) / columns) { row ->
        PagePadding {
            Row(
                Modifier.fillMaxWidth().padding(bottom = 13.dp),
                horizontalArrangement = Arrangement.spacedBy(9.dp),
            ) {
                val start = row * columns
                val count = minOf(columns, list.size - start)
                repeat(count) { column ->
                    val title = list[start + column]
                    PhoneCover(
                        anime = title,
                        index = row * columns + column,
                        columns = columns,
                        m = m,
                        modifier = Modifier.weight(1f),
                        onLongClick = onItemLongClick?.let { callback -> { callback(title) } },
                    )
                }
                repeat(columns - count) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}
