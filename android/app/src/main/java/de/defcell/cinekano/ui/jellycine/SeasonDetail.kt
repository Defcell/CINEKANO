// Adapted from JellyCine phone SeasonCard.kt and SeasonDetailScreen.kt.
// Copyright JellyCine contributors. GPL-3.0.
package de.defcell.cinekano

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.defcell.cinekano.core.Models.Anime
import de.defcell.cinekano.core.Models.Episode
import de.defcell.cinekano.core.Models.Link
import de.defcell.cinekano.ui.jellycine.AnimatedCard
import de.defcell.cinekano.ui.jellycine.DetailHeader

private fun PhoneModel.seasonLabel(season: Link): String =
    if (en)
        season
            .title()
            .replace("Staffel ", "Season ")
            .replace("Filme & Specials", "Movies & specials")
    else season.title()

@Composable
internal fun SeasonsSection(model: PhoneModel, anime: Anime) {
    Column(Modifier.padding(top = 24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(model.tr("Staffeln", "Seasons"), fontSize = 20.sp, fontWeight = FontWeight.Bold)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(model.seasons, key = { it.url() }) { season ->
                AnimatedCard(
                    onClick = { model.openSeason(season) },
                    modifier = Modifier.width(140.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.Transparent),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Artwork(
                            anime.poster(),
                            null,
                            Modifier.fillMaxWidth().height(210.dp).clip(RoundedCornerShape(12.dp)),
                        )
                        Text(
                            model.seasonLabel(season),
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 2,
                        )
                    }
                }
            }
        }
    }
}

internal fun LazyListScope.seasonDetails(model: PhoneModel, season: Link, play: PlayEpisode) {
    val detail = model.detail ?: return
    val anime = detail.anime()
    item {
        DetailHeader(
            height = 380.dp,
            image = {
                Artwork(
                    anime.backdrop().ifBlank { anime.poster() },
                    null,
                    Modifier.fillMaxSize(),
                    1200,
                )
            },
            content = {
                Text(catalogueDisplayTitle(model, anime), fontSize = 26.sp, fontWeight = FontWeight.Bold)
                Text(model.seasonLabel(season), color = Muted)
            },
        )
    }
    if (model.pendingSeason.isNotEmpty()) item { PagePadding { CircularProgressIndicator() } }
    else seasonEpisodes(model, anime, detail.episodes(), play)
}

internal fun LazyListScope.seasonEpisodes(
    model: PhoneModel,
    anime: Anime,
    episodes: List<Episode>,
    play: PlayEpisode,
) {
    item {
        PagePadding {
            Text(
                model.tr("Episoden", "Episodes"),
                Modifier.padding(vertical = 14.dp),
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
    if (episodes.isEmpty())
        item {
            PagePadding {
                Text(model.tr("Keine Folgen verfügbar.", "No episodes available."), color = Muted)
            }
        }
    items(episodes) { episode ->
        PagePadding {
            val seriesTitle = catalogueDisplayTitle(model, anime)
            Card(
                onClick = {
                    play(episode, anime.url(), anime.poster(), model.preferredTrack, seriesTitle)
                },
                enabled = episode.available(),
                modifier = Modifier.fillMaxWidth().padding(bottom = 14.dp).tvFocus(),
                colors =
                    CardDefaults.cardColors(
                        containerColor = Color.Transparent,
                        disabledContainerColor = Color.Transparent,
                    ),
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Box(
                        Modifier.width(130.dp)
                            .height(74.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Panel)
                    ) {
                        Artwork(
                            anime.backdrop().ifBlank { anime.poster() },
                            null,
                            Modifier.fillMaxSize(),
                        )
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        val title =
                            if (episode.number().isBlank()) episode.title()
                            else "${episode.number()}. ${episode.title()}"
                        Text(
                            title,
                            fontSize = 16.sp,
                            lineHeight = 20.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val metadata =
                            listOf(model.episodeStatus(episode), episode.releasedAt())
                                .filter { it.isNotBlank() }
                                .joinToString(" · ")
                        if (metadata.isNotBlank()) Text(metadata, fontSize = 14.sp, color = Muted)
                    }
                }
            }
        }
    }
}
