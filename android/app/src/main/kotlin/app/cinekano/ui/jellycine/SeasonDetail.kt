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
import androidx.compose.runtime.*
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import kotlinx.coroutines.delay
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
            .replace("Staffel ", "Season ").replace("Season ", tr("Staffel ", "Season "))
            .replace("Filme & Specials", tr("Filme & Specials", "Movies & specials"))
    else season.title

@Composable
internal fun SeasonsSection(model: PhoneModel, anime: Anime, fallbackPoster: String = "", includeSpecials: Boolean = true) {
    val seasons = model.seasons.filter { includeSpecials || !it.url.endsWith("/staffel-0") }
    if (seasons.isEmpty()) return
    Column(Modifier.padding(top = 24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(model.tr("Staffeln", "Seasons"), fontSize = 20.sp, fontWeight = FontWeight.Bold)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(seasons, key = { it.url }) { season ->
                SeasonCard(model, anime, model.seasonLabel(season), fallbackPoster) { model.openSeason(season) }
            }
        }
    }
}

@Composable
internal fun SeasonCard(model: PhoneModel, anime: Anime, label: String, fallbackPoster: String = "", open: () -> Unit) {
    AnimatedCard(
        onClick = open,
        modifier = Modifier.width(140.dp),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        shape = RoundedCornerShape(12.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Artwork(
                anime.poster, null,
                Modifier.fillMaxWidth().height(210.dp).clip(RoundedCornerShape(12.dp)),
                anime = anime, site = model.site, source = model.artworkSource(),
                fallbackUrl = fallbackPoster, media = model.media, en = model.en,
            )
            Text(label, fontWeight = FontWeight.SemiBold, maxLines = 2)
        }
    }
}

@Composable
internal fun SeasonPickerDialog(model: PhoneModel, season: Link, play: PlayEpisode) {
    val detail = model.detail ?: return
    val seriesTitle = catalogueDisplayTitle(model, detail.anime)
    val entries = model.extraSeason?.flatMap { edition ->
        edition.episodes.map { episode -> edition.anime to episode }
    } ?: detail.episodes.map { detail.anime to it }
    SharedSeasonPicker(
        dialogKey = season.url,
        title = model.seasonLabel(season),
        subtitle = seriesTitle,
        entries = entries.map { it.second },
        loading = model.pendingSeason.isNotEmpty(),
        watched = model::episodeWatched,
        toggle = model::toggleWatched,
        close = { model.back() },
        fetchSummary = { url -> model.loadEpisodeSummary(url); model.episodeSummaries[url].orEmpty() },
        rowTitle = { index, episode ->
            val entry = entries[index].first
            if (entry.url != detail.anime.url && episode.number == "1" &&
                model.extraSeason?.any { it.anime.url == entry.url && it.episodes.size == 1 } == true)
                seasonalDisplayTitle(entry) else episode.title
        },
        play = { index, episode ->
            val entry = entries[index].first
            play(episode, entry.url, entry.poster.ifBlank { detail.anime.poster }, model.preferredTrack,
                if (entry.url == detail.anime.url) seriesTitle else entry.title)
        },
    )
}

@Composable
internal fun SharedSeasonPicker(
    dialogKey: String,
    title: String,
    subtitle: String,
    entries: List<Episode>,
    loading: Boolean = false,
    watched: (Episode) -> Boolean,
    toggle: (Episode) -> Unit,
    close: () -> Unit,
    fetchSummary: suspend (String) -> String,
    rowTitle: @Composable (Int, Episode) -> String = { _, episode -> episode.title },
    play: (Int, Episode) -> Unit,
) {
    val isTv = tvUi
    val episodes = rememberLazyListState()
    val scroll = rememberCoroutineScope()
    val scrollStep = with(LocalDensity.current) { 90.dp.toPx() }
    var revision by remember(dialogKey) { mutableIntStateOf(0) }
    val lastPlayable = entries.indexOfLast { it.available }
    val startEpisode = entries.indexOfFirst { it.available && !watched(it) }
        .takeIf { it >= 0 } ?: entries.indexOfFirst { it.available }
    val focus = remember(dialogKey) { FocusRequester() }
    var focused by remember(dialogKey) { mutableIntStateOf(-1) }
    CinekanoDialogShell(
        title = title,
        wideOnTv = true,
        subtitle = subtitle,
        onDismiss = close,
        buttons = { ModernDialogSecondaryButton(AppLanguage.text("Schließen", "Close"), onClick = close) },
    ) {
        if (loading) {
            CircularProgressIndicator()
        } else if (entries.isEmpty()) {
            Text(AppLanguage.text("Keine Folgen verfügbar.", "No episodes available."), color = Muted)
        } else {
            if (isTv && startEpisode >= 0) {
                LaunchedEffect(dialogKey, entries.map { it.url }) {
                    episodes.scrollToItem((startEpisode - 1).coerceAtLeast(0))
                    withFrameNanos { }
                    runCatching { focus.requestFocus() }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            androidx.compose.foundation.lazy.LazyColumn(
                (if (isTv) Modifier.weight(1f) else Modifier.fillMaxWidth())
                    .heightIn(max = if (isTv) 300.dp else 420.dp)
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
                itemsIndexed(entries, key = { index, episode -> "${episode.url}:$index" }) { index, episode ->
                    val seen = remember(episode.url, revision) { watched(episode) }
                    val episodeInfo = listOf(
                        episode.number,
                        if (episode.available) if (seen) AppLanguage.text("Gesehen", "Watched") else AppLanguage.text("Nicht angesehen", "Not watched") else "",
                        if (episode.available) "" else AppLanguage.text("Demnächst", "Upcoming"),
                        if (episode.available) "" else episode.releasedAt,
                    ).filter { it.isNotBlank() }.joinToString(" · ")
                    Tile(
                        rowTitle(index, episode),
                        episodeInfo,
                        if (seen) "check" else "play",
                        enabled = episode.available,
                        highlighted = seen,
                        onLongClick = if (episode.available) ({ toggle(episode); revision++ }) else null,
                        modifier = (if (isTv && index == startEpisode) Modifier.focusRequester(focus) else Modifier)
                            .then(if (isTv) Modifier.onFocusChanged { if (it.hasFocus) focused = index } else Modifier)
                            .then(if (isTv && index == lastPlayable) Modifier.onPreviewKeyEvent { event ->
                            if (event.key != Key.DirectionDown || event.type != KeyEventType.KeyDown ||
                                index == entries.lastIndex || !episodes.canScrollForward
                            ) {
                                false
                            } else {
                                scroll.launch { episodes.animateScrollBy(scrollStep) }
                                true
                            }
                        } else Modifier),
                    ) {
                        close()
                        play(index, episode)
                    }
                }
            }
            if (isTv) {
                EpisodeSummary(entries.getOrNull(if (focused >= 0) focused else startEpisode),
                    Modifier.weight(1f).height(300.dp), fetchSummary)
            }
            }
        }
    }
}
@Composable
private fun EpisodeSummary(episode: Episode?, modifier: Modifier, fetch: suspend (String) -> String) {
    Column(
        modifier.background(Color.White.copy(alpha = .05f), RoundedCornerShape(16.dp)).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (episode == null) return@Column
        val synopsis = key(episode.url) {
            val text by produceState<String?>(null) {
                if (episode.available) {
                    delay(350)
                    value = fetch(episode.url)
                }
            }
            text
        }
        if (episode.number.isNotBlank()) {
            Text(AppLanguage.text("Folge ${episode.number}", "Episode ${episode.number}"), color = Ocean, fontSize = 12.sp)
        }
        Text(episode.title, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 2,
            overflow = TextOverflow.Ellipsis)
        val text = when {
            !episode.available -> AppLanguage.text("Diese Folge ist noch nicht verfügbar.", "This episode is not available yet.")
            synopsis == null -> "…"
            synopsis.isBlank() -> AppLanguage.text("Keine Beschreibung verfügbar.", "No description available.")
            else -> localizedSynopsis(synopsis)
        }
        Text(text, color = Muted, fontSize = 14.sp, lineHeight = 20.sp,
            maxLines = 9, overflow = TextOverflow.Ellipsis)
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
                        val metadata = listOf(
                            model.episodeStatus(episode), episode.releasedAt,
                        ).filter(String::isNotBlank).joinToString(" · ")
                        if (metadata.isNotBlank()) Text(metadata, fontSize = 14.sp, color = Muted)
                    }
                }
            }
        }
    }
}
