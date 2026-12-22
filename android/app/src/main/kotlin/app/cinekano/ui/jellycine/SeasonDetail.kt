// Adapted from JellyCine phone SeasonCard.kt and SeasonDetailScreen.kt.
// Copyright JellyCine contributors. GPL-3.0.
package app.cinekano

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.onFocusChanged
import kotlinx.coroutines.delay
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.*
import androidx.compose.ui.platform.LocalDensity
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
    val episodes = rememberLazyListState()
    val scroll = rememberCoroutineScope()
    val scrollStep = with(LocalDensity.current) { 90.dp.toPx() }
    val lastPlayable = detail.episodes.indexOfLast { it.available }
    // On the TV the picker opens on the first episode not watched yet, or the first playable one,
    // instead of on the close button below the list.
    val firstOpen = detail.episodes.indexOfFirst { it.available && !model.episodeWatched(it) }
    val startEpisode = if (firstOpen >= 0) firstOpen else detail.episodes.indexOfFirst { it.available }
    val startFocus = remember { FocusRequester() }
    var focusedEpisode by remember { mutableIntStateOf(-1) }
    CinekanoDialogShell(
        title = model.seasonLabel(season),
        subtitle = seriesTitle,
        wideOnTv = true,
        onDismiss = { model.back() },
        buttons = { ModernDialogSecondaryButton(model.tr("Schließen", "Close")) { model.back() } },
    ) {
        if (model.pendingSeason.isNotEmpty()) {
            CircularProgressIndicator()
        } else if (detail.episodes.isEmpty()) {
            Text(model.tr("Keine Folgen verfügbar.", "No episodes available."), color = Muted)
        } else {
            if (isTv && startEpisode >= 0) {
                LaunchedEffect(detail.episodes) {
                    episodes.scrollToItem((startEpisode - 1).coerceAtLeast(0))
                    withFrameNanos { }
                    runCatching { startFocus.requestFocus() }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            androidx.compose.foundation.lazy.LazyColumn(
                Modifier.weight(1f).heightIn(max = if (isTv) 300.dp else 420.dp)
                    .then(
                        if (isTv && lastPlayable == -1) Modifier
                            .onPreviewKeyEvent { event ->
                                val direction = when (event.key) {
                                    Key.DirectionDown -> 1
                                    Key.DirectionUp -> -1
                                    else -> 0
                                }
                                val canScroll = if (direction > 0) episodes.canScrollForward else episodes.canScrollBackward
                                if (event.type != KeyEventType.KeyDown || direction == 0 || !canScroll) {
                                    false
                                } else {
                                    scroll.launch {
                                        val layout = episodes.layoutInfo
                                        episodes.animateScrollBy(direction * (layout.viewportEndOffset - layout.viewportStartOffset) * .65f)
                                    }
                                    true
                                }
                            }.focusable()
                        else Modifier
                    ),
                state = episodes,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                itemsIndexed(detail.episodes, key = { index, episode -> "${episode.url}:$index" }) { index, episode ->
                    val languages = Languages.formatEpisodeLanguages(
                        episode.languages,
                        model.en,
                        defaultJapaneseOrigin = model.media == "anime",
                    )
                    val watched = model.episodeWatched(episode)
                    val episodeInfo = listOf(
                        episode.number,
                        languages,
                        if (episode.available) model.episodeStatus(episode) else "",
                        if (episode.available) "" else model.tr("Demnächst", "Upcoming"),
                        if (episode.available) "" else episode.releasedAt,
                    ).filter { it.isNotBlank() }.joinToString(" · ")
                    Tile(
                        episode.title,
                        episodeInfo,
                        if (watched) "check" else "play",
                        enabled = episode.available,
                        highlighted = watched,
                        onLongClick = { model.toggleWatched(episode) },
                        modifier = (if (isTv && index == startEpisode) Modifier.focusRequester(startFocus) else Modifier)
                            .then(if (isTv) Modifier.onFocusChanged { if (it.hasFocus) focusedEpisode = index } else Modifier)
                            .then(if (isTv && index == lastPlayable) Modifier.onPreviewKeyEvent { event ->
                            if (event.key != Key.DirectionDown || event.type != KeyEventType.KeyDown ||
                                index == detail.episodes.lastIndex || !episodes.canScrollForward
                            ) {
                                false
                            } else {
                                scroll.launch { episodes.animateScrollBy(scrollStep) }
                                true
                            }
                        } else Modifier),
                    ) {
                        model.back()
                        play(episode, detail.anime.url, detail.anime.poster, model.preferredTrack,
                            seriesTitle)
                    }
                }
            }
            if (isTv) {
                EpisodeSummary(
                    model,
                    detail.episodes.getOrNull(if (focusedEpisode >= 0) focusedEpisode else startEpisode),
                    Modifier.weight(1f).height(300.dp),
                )
            }
            }
        }
    }
}

/** TV only: summary of the focused episode, loaded from its page once the focus rests on it. */
@Composable
private fun EpisodeSummary(model: PhoneModel, episode: Episode?, modifier: Modifier) {
    Column(
        modifier.background(Color.White.copy(alpha = .05f), RoundedCornerShape(16.dp)).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (episode == null) return@Column
        if (episode.available) {
            LaunchedEffect(episode.url) {
                delay(350)
                model.loadEpisodeSummary(episode.url)
            }
        }
        if (episode.number.isNotBlank()) {
            Text(model.tr("Folge ${episode.number}", "Episode ${episode.number}"), color = Ocean, fontSize = 12.sp)
        }
        Text(
            episode.title,
            fontSize = 16.sp,
            lineHeight = 20.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        val summary = model.episodeSummaries[episode.url]
        val note = when {
            !episode.available -> model.tr("Diese Folge ist noch nicht verfügbar.", "This episode is not available yet.")
            summary == null -> "…"
            summary.isBlank() -> model.tr("Keine Beschreibung verfügbar.", "No description available.")
            else -> ""
        }
        if (note.isNotEmpty()) {
            Text(note, color = Muted, fontSize = 14.sp)
        } else {
            Text(
                summary.orEmpty(),
                color = Color.White.copy(alpha = .88f),
                fontSize = 14.sp,
                lineHeight = 20.sp,
                overflow = TextOverflow.Ellipsis,
            )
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
            val watched = model.episodeWatched(episode)
            val open = { play(episode, anime.url, effectivePoster, model.preferredTrack, seriesTitle) }
            val toggle = { model.toggleWatched(episode) }
            val action = when {
                !episode.available -> Modifier
                tvUi -> Modifier.tvFocus().tvFocusAction(open, toggle)
                else -> Modifier.combinedClickable(onClick = open, onLongClick = toggle)
            }
            Card(
                modifier = Modifier.fillMaxWidth().padding(bottom = 14.dp).then(action),
                colors =
                    CardDefaults.cardColors(
                        containerColor = if (watched) Ocean.copy(alpha = .16f) else Color.Transparent,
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
