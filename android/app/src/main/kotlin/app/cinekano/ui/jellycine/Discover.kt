// Adapted from JellyCine phone (sureshfizzy, 2fe695b), GPL-3.0. CINEKANO data bindings.
package app.cinekano

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.cinekano.core.ContentIds
import app.cinekano.core.Models.Anime
import app.cinekano.core.Models.CalendarEpisode
import app.cinekano.core.Models.Episode
import app.cinekano.ui.jellycine.AnimatedCard
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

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
        HeaderProfileAndNotificationButtons(
            m = m,
            onOpenProfileMenu = { profile = true },
            pillStyle = false,
            modifier =
                Modifier.align(Alignment.TopEnd)
                    .then(if (insets) Modifier.statusBarsPadding() else Modifier)
                    .padding(end = 10.dp, top = 8.dp),
        )
    }
    if (profile) AccountOverview(m) { profile = false }
}

@Composable
internal fun DiscoverFeedPills(m: PhoneModel, feed: String, onFeedChange: (String) -> Unit) {
    val hasCalendar = m.media == "anime" || m.media == "series"
    val primaryTab = if (hasCalendar) "calendar" else "recommendations"
    val primaryLabel =
        when (m.media) {
            "series" -> m.tr("Serien Kalender", "Series Calendar")
            "anime" -> m.tr("Anime Kalender", "Anime Calendar")
            else -> m.tr("Empfehlungen", "Recommendations")
        }
    val randomAnchor = rememberCover(m.media)
    val randomLabel =
        when (m.media) {
            "movies" -> m.tr("Zufall Film", "Random Movie")
            "series" -> m.tr("Zufall Serie", "Random Series")
            else -> m.tr("Zufall Anime", "Random Anime")
        }

    Row(
        modifier =
            Modifier.fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        listOf(
            primaryTab to primaryLabel,
            "watched" to m.tr("Gesehen", "Watched"),
        )
            .forEach { (tab, label) ->
                val selected =
                    if (hasCalendar && tab == "calendar") feed == "calendar" || feed == "recommendations"
                    else feed == tab
                DiscoverPillChip(
                    label = label,
                    selected = selected,
                    testTag = "discover_pill_$tab",
                    onClick = { onFeedChange(tab) },
                )
            }

        DiscoverActionPillChip(
            label = randomLabel,
            busy = m.randomBusy,
            testTag = "discover_random_button",
            anchor = randomAnchor,
            onClick = { m.openRandomTitle { randomAnchor.open(m, it) } },
        )
    }
}

@Composable
private fun DiscoverPillChip(
    label: String,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit,
) {
    val interactionModifier =
        if (tvUi) {
            Modifier.tvFocus(CircleShape).tvFocusAction(onClick)
        } else {
            Modifier.minimumInteractiveComponentSize().clip(CircleShape).clickable(onClick = onClick)
        }
    Surface(
        shape = CircleShape,
        color =
            if (tvUi) {
                if (selected) Ocean else Color.Black
            } else if (selected) Ocean
            else Color.White.copy(alpha = 0.08f),
        border =
            if (!selected && !tvUi) BorderStroke(1.dp, Color.White.copy(alpha = 0.1f))
            else null,
        modifier = interactionModifier.testTag(testTag),
    ) {
        Text(
            text = label,
            color =
                if (tvUi) {
                    if (selected) Color.Black else TvLight
                } else if (selected) Color.Black
                else Color.White.copy(alpha = 0.9f),
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
        )
    }
}

@Composable
private fun DiscoverActionPillChip(
    anchor: CoverAnchor,
    label: String,
    busy: Boolean,
    testTag: String,
    onClick: () -> Unit,
) {
    val interactionModifier =
        if (tvUi) {
            Modifier.tvFocus(CircleShape).tvFocusAction { if (!busy) onClick() }
        } else {
            Modifier.minimumInteractiveComponentSize()
                .clip(CircleShape)
                .clickable(enabled = !busy, onClick = onClick)
        }
    Surface(
        shape = CircleShape,
        color = if (tvUi) Color.Black else Ocean.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, Ocean.copy(alpha = 0.45f)),
        modifier = Modifier.focusRequester(anchor.focus).coverSource(anchor).then(interactionModifier).testTag(testTag),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (busy) {
                CircularProgressIndicator(
                    modifier = Modifier.size(14.dp),
                    strokeWidth = 2.dp,
                    color = Ocean,
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.Shuffle,
                    contentDescription = null,
                    tint = Ocean,
                    modifier = Modifier.size(15.dp),
                )
            }
            Text(
                text = label,
                color = Ocean,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

internal fun LazyListScope.discoverCalendar(m: PhoneModel, play: PlayEpisode) {
    val todayDate = LocalDate.now()
    val today = todayDate.toString()
    val tomorrow = todayDate.plusDays(1).toString()
    val dates = m.calendar.keys.sorted().filter { it >= today }.take(10)

    val nonEmptyDates = dates.filter { m.calendar[it].orEmpty().isNotEmpty() }
    if (nonEmptyDates.isNotEmpty()) {
        item(key = "calendar-day-filters") {
            CalendarDayFilterRow(
                m = m,
                dates = nonEmptyDates,
                today = today,
                tomorrow = tomorrow,
                selectedDay = m.calendarSelectedDay.takeIf { it in nonEmptyDates }.orEmpty(),
                onSelectDay = m::selectCalendarDay,
            )
        }
    }

    val activeDay = m.calendarSelectedDay.takeIf { it in nonEmptyDates }.orEmpty()
    val visibleDates = if (activeDay.isNotBlank()) listOf(activeDay) else nonEmptyDates
    var renderedCount = 0

    visibleDates.forEach { day ->
        val episodes = m.calendar[day].orEmpty()
        if (episodes.isNotEmpty()) {
            val formattedDate = formatCalendarDayLabel(day, m.en)
            val sectionTitle =
                when (day) {
                    today -> m.tr("Heute", "Today") + " · $formattedDate"
                    tomorrow -> m.tr("Morgen", "Tomorrow") + " · $formattedDate"
                    else -> formattedDate
                }
            item(key = "cal-header-$day") {
                Row(
                    modifier =
                        Modifier.fillMaxWidth()
                            .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = sectionTitle,
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Surface(
                        shape = CircleShape,
                        color = Color.White.copy(alpha = 0.08f),
                    ) {
                        Text(
                            text = "${episodes.size}",
                            color = Muted,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                        )
                    }
                }
            }
            val visibleEpisodes = episodes.take(100)
            renderedCount += visibleEpisodes.size
            items(
                items = visibleEpisodes,
                key = { ep -> "$day#${ep.url}#${ep.time}#${ep.language}#${ep.title}" },
            ) { episode ->
                CalendarEpisodeCard(m, episode, play, first = day == visibleDates.firstOrNull() && episode == visibleEpisodes.firstOrNull())
            }
        }
    }

    if (renderedCount == 0) {
        item(key = "calendar-empty") {
            val refreshFocus = remember { androidx.compose.ui.focus.FocusRequester() }
            FocusTvEntry(m, "discover", refreshFocus, !m.busy)
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 48.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.CalendarMonth,
                    contentDescription = null,
                    tint = Muted,
                    modifier = Modifier.size(36.dp),
                )
                Text(
                    text =
                        m.tr(
                            "Für diese Tage sind noch keine Ausstrahlungen eingetragen.",
                            "No releases are scheduled for these dates yet.",
                        ),
                    color = Muted,
                    fontSize = 14.sp,
                    textAlign = TextAlign.Center,
                )
                if (tvUi && !m.busy) {
                    Tile(m.tr("Kalender aktualisieren", "Refresh calendar"), icon = "refresh",
                        modifier = Modifier.focusRequester(refreshFocus)) { m.refresh() }
                }
            }
        }
    }
}

@Composable
private fun CalendarDayFilterRow(
    m: PhoneModel,
    dates: List<String>,
    today: String,
    tomorrow: String,
    selectedDay: String,
    onSelectDay: (String) -> Unit,
) {
    Row(
        modifier =
            Modifier.fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CalendarFilterChip(
            label = m.tr("Alle", "All"),
            selected = selectedDay.isBlank(),
            testTag = "calendar_day_all",
            onClick = { onSelectDay("") },
        )
        dates.forEach { day ->
            val label =
                when (day) {
                    today -> m.tr("Heute", "Today")
                    tomorrow -> m.tr("Morgen", "Tomorrow")
                    else -> formatCalendarDayLabel(day, m.en)
                }
            CalendarFilterChip(
                label = label,
                selected = selectedDay == day,
                testTag = "calendar_day_$day",
                onClick = { onSelectDay(if (selectedDay == day) "" else day) },
            )
        }
    }
}

@Composable
private fun CalendarFilterChip(
    label: String,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit,
) {
    val interaction =
        if (tvUi) {
            Modifier.tvFocus(CircleShape).tvFocusAction(onClick)
        } else {
            Modifier.minimumInteractiveComponentSize().clip(CircleShape).clickable(onClick = onClick)
        }
    Surface(
        shape = CircleShape,
        color =
            if (selected) Ocean.copy(alpha = 0.2f)
            else Color.White.copy(alpha = 0.06f),
        border =
            BorderStroke(
                width = 1.dp,
                color = if (selected) Ocean.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.08f),
            ),
        modifier = interaction.testTag(testTag),
    ) {
        Text(
            text = label,
            color = if (selected) Ocean else Color.White.copy(alpha = 0.8f),
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CalendarEpisodeCard(
    m: PhoneModel,
    episode: CalendarEpisode,
    play: PlayEpisode,
    first: Boolean,
) {
    val resolvedUrl = m.artworkSource().url(episode.url)
    val seriesUrl =
        ContentIds.rootUrl(resolvedUrl)
            .ifBlank { ContentIds.seriesKey(episode.url) }
            .ifBlank { episode.url }
    val isPlayableEpisode =
        episode.released && resolvedUrl.isNotBlank() && calendarEpisodeRegex.containsMatchIn(resolvedUrl)
    val shape = RoundedCornerShape(14.dp)
    val badges =
        Languages.calendarBadges(
            raw = episode.language,
            en = m.en,
            defaultJapaneseOrigin = m.media == "anime",
        )
    val calendarAnime =
        remember(seriesUrl, episode.title, episode.poster) {
            Anime(
                url = seriesUrl,
                title = episode.title,
                poster = episode.poster,
                backdrop = "",
                description = "",
                label = "",
            )
        }
    val anchor = rememberCover(seriesUrl)
    if (first) FocusTvEntry(m, "discover", anchor.focus)
    val custom = m.customTitle(seriesUrl)
    val cardMeta = cardMetadata(calendarAnime, m.media, m.en, custom)
    val fallbackTitle = localizeCalendarText(episode.title, m.en)
    val displayTitle =
        custom.ifBlank {
            m.displayTitle(seriesUrl, cardMeta?.title.orEmpty().ifBlank { fallbackTitle })
        }
    val episodeInfo = formatCalendarEpisodeLabel(resolvedUrl.ifBlank { episode.url }, m.en)
    val playEpisodeTitle = episodeInfo.ifBlank { displayTitle }
    val effectivePoster = cardMeta?.poster.orEmpty().ifBlank { episode.poster }
    val metaInfo = metadataBadgeLabel(cardMeta)
    val infoLine = listOf(episodeInfo, metaInfo).filter { it.isNotBlank() }.joinToString(" · ")
    val localizedTime = localizeCalendarTime(episode.time, m.en)
    val statusLabel =
        if (episode.released) m.tr("Verfügbar", "Available") else m.tr("Geplant", "Upcoming")
    val timePillText =
        if (localizedTime.isNotBlank()) "$localizedTime · $statusLabel" else statusLabel
    val defaultTrack =
        badges.firstOrNull { it.trackKey == m.preferredTrack }?.trackKey
            ?: badges.firstOrNull {
                it.trackKey.startsWith("${m.preferredTrack}+") ||
                    it.trackKey.endsWith("+${m.preferredTrack}")
            }?.trackKey
            ?: badges.firstOrNull { it.trackKey.isNotBlank() }?.trackKey
            ?: Languages.trackKeyForLanguage(episode.language, m.preferredTrack)

    AnimatedCard(
        onClick = {
            if (isPlayableEpisode) {
                play(
                    Episode(playEpisodeTitle, resolvedUrl, "", episode.language, available = true),
                    seriesUrl,
                    effectivePoster,
                    defaultTrack,
                    displayTitle,
                )
            } else {
                m.openCalendarSeries(seriesUrl, episode.title)
            }
        },
        enabled = isPlayableEpisode || seriesUrl.isNotBlank() || episode.title.isNotBlank(),
        modifier =
            Modifier.fillMaxWidth().focusRequester(anchor.focus)
                .padding(horizontal = 16.dp, vertical = 5.dp)
                .testTag("calendar_episode_card"),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF13161B)),
        shape = shape,
        tvTitleIndex = 0,
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Row(
            modifier =
                Modifier.fillMaxWidth()
                    .border(
                        width = 1.dp,
                        color =
                            if (episode.released) Ocean.copy(alpha = 0.35f)
                            else Color.White.copy(alpha = 0.08f),
                        shape = shape,
                    )
                    .padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Artwork(
                url =
                    if (m.media == "series" && episode.poster.contains("/backdrop/")) ""
                    else episode.poster,
                description = displayTitle,
                modifier = Modifier.width(52.dp).height(74.dp).clip(RoundedCornerShape(10.dp)),
                anime = calendarAnime, anchor = anchor,
                site = m.site,
                source = m.artworkSource(),
                fallbackUrl = cardMeta?.poster.orEmpty(),
                media = m.media,
                en = m.en,
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = displayTitle,
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )

                if (infoLine.isNotBlank()) {
                    Text(
                        text = infoLine,
                        color = Muted,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                FlowRow(
                    modifier = Modifier.padding(top = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color =
                            if (episode.released) Ocean.copy(alpha = 0.16f)
                            else Color.White.copy(alpha = 0.08f),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier =
                                    Modifier.size(5.dp)
                                        .clip(CircleShape)
                                        .background(if (episode.released) Ocean else Muted)
                            )
                            Text(
                                text = timePillText,
                                color =
                                    if (episode.released) Ocean
                                    else Color.White.copy(alpha = 0.85f),
                                fontSize = 11.sp,
                                lineHeight = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                            )
                        }
                    }

                    badges.forEach { badge ->
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = Color.White.copy(alpha = 0.08f),
                            modifier = Modifier.semantics { contentDescription = badge.description },
                        ) {
                            Text(
                                text = badge.text,
                                color = Color.White.copy(alpha = 0.92f),
                                fontSize = 11.sp,
                                lineHeight = 14.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
            }

            Surface(
                shape = CircleShape,
                color =
                    if (episode.released) Ocean.copy(alpha = 0.16f)
                    else Color.White.copy(alpha = 0.06f),
                modifier = Modifier.size(34.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector =
                            if (episode.released) Icons.Rounded.PlayArrow
                            else Icons.Rounded.Schedule,
                        contentDescription = statusLabel,
                        tint = if (episode.released) Ocean else Muted,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

private val calendarEpisodeRegex = Regex("/staffel-(\\d+)/episode-(\\d+)")

private fun formatCalendarEpisodeLabel(url: String, en: Boolean): String {
    val match = calendarEpisodeRegex.find(url) ?: return ""
    val season = match.groupValues[1]
    val episode = match.groupValues[2]
    return if (en) "Season $season · Episode $episode" else "Staffel $season · Folge $episode"
}

private fun localizeCalendarText(text: String, en: Boolean): String {
    val trimmed = text.trim()
    if (trimmed.isBlank()) return ""
    return if (en) {
        trimmed
            .replace(Regex("\\bStaffel\\b", RegexOption.IGNORE_CASE), "Season")
            .replace(Regex("\\bFolge\\b", RegexOption.IGNORE_CASE), "Episode")
            .replace(Regex("\\bSpezial\\b", RegexOption.IGNORE_CASE), "Special")
            .replace(Regex("\\bFilme?\\b", RegexOption.IGNORE_CASE), "Movie")
    } else {
        trimmed
            .replace(Regex("\\bSeason\\b", RegexOption.IGNORE_CASE), "Staffel")
            .replace(Regex("\\bEpisode\\b", RegexOption.IGNORE_CASE), "Folge")
            .replace(Regex("\\bSpecial\\b", RegexOption.IGNORE_CASE), "Spezial")
            .replace(Regex("\\bMovie\\b", RegexOption.IGNORE_CASE), "Film")
    }
}

private fun localizeCalendarTime(time: String, en: Boolean): String {
    val trimmed = time.trim()
    if (trimmed.isBlank()) return ""
    return if (en) {
        trimmed
            .replace(Regex("\\s*Uhr\\b", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\bca\\.", RegexOption.IGNORE_CASE), "approx.")
            .replace(Regex("\\bHeute\\b", RegexOption.IGNORE_CASE), "Today")
            .replace(Regex("\\bMorgen\\b", RegexOption.IGNORE_CASE), "Tomorrow")
            .replace(Regex("\\bUnbekannt\\b", RegexOption.IGNORE_CASE), "TBA")
            .trim()
    } else {
        trimmed
            .replace(Regex("\\bapprox\\.", RegexOption.IGNORE_CASE), "ca.")
            .replace(Regex("\\bToday\\b", RegexOption.IGNORE_CASE), "Heute")
            .replace(Regex("\\bTomorrow\\b", RegexOption.IGNORE_CASE), "Morgen")
            .replace(Regex("\\bTBA\\b", RegexOption.IGNORE_CASE), "Unbekannt")
            .trim()
    }
}

private fun formatCalendarDayLabel(day: String, en: Boolean): String =
    try {
        LocalDate.parse(day)
            .format(
                DateTimeFormatter.ofPattern(
                    "EEE, d. MMM",
                    if (en) Locale.ENGLISH else Locale.GERMAN,
                )
            )
    } catch (_: Exception) {
        day
    }
