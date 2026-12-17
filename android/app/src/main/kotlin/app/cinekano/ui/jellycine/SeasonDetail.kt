// Adapted from JellyCine phone SeasonCard.kt and SeasonDetailScreen.kt.
// Copyright JellyCine contributors. GPL-3.0.
package app.cinekano

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.cinekano.core.Models.Anime
import app.cinekano.core.Models.Episode
import app.cinekano.core.Models.Link
import app.cinekano.ui.jellycine.AnimatedCard

private fun PhoneModel.seasonLabel(season: Link): String =
    if (en)
        season
            .title
            .replace("Staffel ", "Season ")
            .replace("Filme & Specials", "Movies & specials")
    else season.title

@Composable
internal fun SeasonsSection(model: PhoneModel, anime: Anime, fallbackPoster: String = "") {
    Column(Modifier.padding(top = 24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(model.tr("Staffeln", "Seasons"), fontSize = 20.sp, fontWeight = FontWeight.Bold)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(model.seasons, key = { it.url }) { season ->
                AnimatedCard(
                    onClick = { model.openSeason(season) },
                    modifier = Modifier.width(140.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.Transparent),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Artwork(
                            anime.poster,
                            null,
                            Modifier.fillMaxWidth().height(210.dp).clip(RoundedCornerShape(12.dp)),
                            anime = anime,
                            site = model.site,
                            source = model.artworkSource(),
                            fallbackUrl = fallbackPoster,
                            media = model.media,
                            en = model.en,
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

@Composable
internal fun SeasonPickerDialog(model: PhoneModel, season: Link, play: PlayEpisode) {
    val detail = model.detail ?: return
    val isTv = tvUi
    val seriesTitle = catalogueDisplayTitle(model, detail.anime)
    CinekanoDialogShell(
        title = model.seasonLabel(season),
        subtitle = seriesTitle,
        onDismiss = { model.back() },
        buttons = { ModernDialogSecondaryButton(model.tr("Schließen", "Close")) { model.back() } },
    ) {
        if (model.pendingSeason.isNotEmpty()) {
            CircularProgressIndicator()
        } else if (detail.episodes.isEmpty()) {
            Text(model.tr("Keine Folgen verfügbar.", "No episodes available."), color = Muted)
        } else {
            androidx.compose.foundation.lazy.LazyColumn(
                Modifier.fillMaxWidth().heightIn(max = if (isTv) 220.dp else 420.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                itemsIndexed(detail.episodes, key = { index, episode -> "${episode.url}:$index" }) { _, episode ->
                    Tile(
                        episode.title,
                        if (episode.available) episode.number else model.tr("Demnächst", "Upcoming"),
                        "play",
                        enabled = episode.available,
                    ) {
                        model.back()
                        play(episode, detail.anime.url, detail.anime.poster, model.preferredTrack,
                            seriesTitle)
                    }
                }
            }
        }
    }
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
    if (episodes.isEmpty()) {
        item {
            PagePadding {
                Text(model.tr("Keine Folgen verfügbar.", "No episodes available."), color = Muted)
            }
        }
    }
    items(episodes) { episode ->
        PagePadding {
            val external = detailMetadata(anime, model.media, model.en, model.customTitle(anime.url))
            val seriesTitle = catalogueDisplayTitle(model, anime)
            val effectivePoster = external?.poster.orEmpty().ifBlank { anime.poster }
            val effectiveThumb = external?.backdrop.orEmpty().ifBlank { anime.backdrop.ifBlank { effectivePoster } }
            Card(
                onClick = {
                    play(episode, anime.url, effectivePoster, model.preferredTrack, seriesTitle)
                },
                enabled = episode.available,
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
                            effectiveThumb,
                            null,
                            Modifier.fillMaxSize(),
                            anime = anime,
                            site = model.site,
                            source = model.artworkSource(),
                            fallbackUrl = effectivePoster,
                            media = model.media,
                            en = model.en,
                        )
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        val title =
                            if (episode.number.isBlank()) episode.title
                            else "${episode.number}. ${episode.title}"
                        Text(
                            title,
                            fontSize = 16.sp,
                            lineHeight = 20.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val formattedLanguages =
                            Languages.formatEpisodeLanguages(
                                episode.languages,
                                model.en,
                                defaultJapaneseOrigin = model.media == "anime",
                            )
                        val statusText = model.episodeStatus(episode)
                        val displayStatus =
                            if (statusText == episode.languages) formattedLanguages else statusText
                        val metadata =
                            listOfNotNull(
                                displayStatus.takeIf { it.isNotBlank() },
                                formattedLanguages.takeIf { it.isNotBlank() && it != displayStatus },
                                episode.releasedAt.takeIf { it.isNotBlank() },
                            ).joinToString(" · ")
                        if (metadata.isNotBlank()) Text(metadata, fontSize = 14.sp, color = Muted)
                    }
                }
            }
        }
    }
}
