// Adapted from JellyCine phone (sureshfizzy, 2fe695b), GPL-3.0. CINEKANO data bindings.
package app.cinekano

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.PlaylistAdd
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.cinekano.core.Models.Episode
import app.cinekano.core.MovieCatalog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runInterruptible

internal fun LazyListScope.detail(
    m: PhoneModel,
    play: PlayEpisode,
    back: (@Composable () -> Unit)? = null,
    playFocus: FocusRequester? = null,
    backFocus: FocusRequester? = null,
) {
    val data = m.detail ?: return
    val anime = data.anime
    item {
        val external = detailMetadata(anime, m.media, m.en, m.customTitle(anime.url))
        val catalogImage = anime.backdrop.ifBlank { anime.poster }
        val custom = m.customTitle(anime.url)
        val displayTitle =
            custom.ifBlank {
                if (AnimeSeasons.isSeasonItem(anime)) seasonalDisplayTitle(anime)
                else external?.title.orEmpty().ifBlank { anime.title }
            }
        val logo = external?.logo.orEmpty()
        val mergedGenres =
            (anime.label.split(" · ") + external?.genres.orEmpty())
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .distinct()

        val isTv = tvUi
        app.cinekano.ui.jellycine.DetailHeader(
            height = bannerHeight(),
            overlay = if (back == null) null else {
                { Box(Modifier.align(Alignment.TopStart).padding(16.dp)) { back() } }
            },
            image = {
                Artwork(
                    external?.backdrop.orEmpty().ifBlank { anime.backdrop }.ifBlank { external?.poster.orEmpty().ifBlank { anime.poster } },
                    null,
                    Modifier.fillMaxSize().testTag("detail-banner"),
                    if (isTv) 1920 else 1200,
                    anime = anime,
                    placeholder = LocalFlight.current?.active?.bitmap,
                    site = m.site,
                    source = m.artworkSource(),
                    fallbackUrl = catalogImage,
                    media = m.media,
                    en = m.en,
                )
            },
            content = {
                if (logo.isNotBlank()) {
                    Box(Modifier.detailEntrance(.30f).widthIn(max = if (isTv) 280.dp else 360.dp)) {
                        HeroTitle(displayTitle, logo)
                    }
                } else Text(
                    displayTitle,
                    modifier = Modifier.detailEntrance(.30f),
                    fontSize = if (isTv) 24.sp else 30.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
                if (mergedGenres.isNotEmpty()) {
                    app.cinekano.ui.jellycine.GenreLabels(
                        mergedGenres,
                        Modifier.detailEntrance(.4f).padding(top = 10.dp),
                        maxGenres = 6,
                    )
                }
            },
        )
    }
    item {
        val external = detailMetadata(anime, m.media, m.en, m.customTitle(anime.url))
        val custom = m.customTitle(anime.url)
        val title =
            custom.ifBlank {
                if (AnimeSeasons.isSeasonItem(anime)) seasonalDisplayTitle(anime)
                else external?.title.orEmpty().ifBlank { anime.title }
            }
        val effectivePoster = external?.poster.orEmpty().ifBlank { anime.poster }
        val effectiveDescription = localizedSynopsis(external?.overview.orEmpty().ifBlank { anime.description })
        val categoryLabel = m.mediaBadgeLabel()
        val fallbackYear = Regex("\\b(?:19|20)\\d{2}\\b").find(anime.label)?.value.orEmpty()
        val extraAudio = if (m.media == "movies") key(anime.url) {
            produceState(emptyList<String>(), anime.title, anime.label) {
                val movies = m.artworkSource() as? MovieCatalog ?: return@produceState
                value = runInterruptible(Dispatchers.IO) {
                    movies.additionalAudio(anime.title, anime.label).map { it.trackKey }
                }
            }.value
        } else emptyList()
        val quickStats = buildList {
            add(categoryLabel)
            val yearText = external?.year?.takeIf { it > 0 }?.toString() ?: fallbackYear
            if (yearText.isNotBlank()) add(yearText)
            else if (anime.listedYear > 0) add(anime.listedYear.toString())
            val rating = external?.rating.orEmpty().ifBlank { anime.listedRating }
            add("★ ${rating.ifBlank { "–" }}")
            val runtime = external?.runtimeMinutes?.takeIf { it > 0 }?.toString()
                ?: Regex("""(?i)\b(\d{1,3})\s*min\b""").find(anime.label)?.groupValues?.get(1)
            add("${runtime ?: "–"} min")
            if (m.media == "movies") {
                (data.episodes.firstOrNull()?.languages.orEmpty().split(",") + extraAudio)
                    .filter { it.isNotBlank() && it != "und" && "+" !in it }
                    .distinct().forEach { add(Languages.label(it, it, m.en)) }
            }
        }.joinToString(" · ")

        Box(Modifier.detailEntrance(.44f)) {
            PagePadding {
                @Suppress("UNUSED_VARIABLE")
                val revision = m.revision
                val seasonList = m.seasons
                val completed = key(data.anime.url, m.activeProfileId) {
                    produceState(false, data, seasonList, revision) {
                        value = false
                        value = m.titleFullyWatched(data, seasonList)
                    }.value
                }
                val last = m.lastEpisode()?.takeUnless { progress ->
                    (AnimeSeasons.isSeasonItem(anime) && data.episodes.isEmpty()) ||
                    (completed && m.media == "movies") ||
                        data.episodes.any { it.url == progress.episode && !it.available }
                }
                val first = data.episodes.firstOrNull { it.available }
                val episode = last?.let { Episode(it.title, it.episode, "", "") } ?: first

                Text(
                    quickStats,
                    modifier = Modifier.padding(top = 12.dp, bottom = 6.dp),
                    fontSize = 11.sp,
                    color = Ocean,
                    fontWeight = FontWeight.SemiBold,
                )
                if (completed) {
                    Row(
                        Modifier.padding(bottom = 8.dp).testTag("title-fully-watched"),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Glyph("check", Ocean, null, Modifier.size(16.dp))
                        Text(
                            m.tr("Vollständig geschaut", "Fully watched"),
                            color = Ocean,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    DetailPlayActionButton(
                        text = when {
                            episode == null && AnimeSeasons.isSeasonItem(anime) -> m.tr("Keine Folgen", "No episodes")
                            episode == null -> m.tr("Demnächst", "Soon")
                            last != null -> m.tr("Fortsetzen", "Resume")
                            else -> m.tr("Abspielen", "Play")
                        },
                        enabled = episode != null,
                        isPartiallyWatched = last != null && last.duration > 0,
                        resumeProgress = if (last != null && last.duration > 0) last.position.toFloat() / last.duration else 0f,
                        onClick = {
                            episode?.let { play(it, anime.url, effectivePoster, m.preferredTrack, title) }
                        },
                        modifier = (if (tvUi) Modifier.width(176.dp) else Modifier.weight(1f))
                            .height(48.dp)
                            .then(
                                if (playFocus != null && backFocus != null && episode != null) {
                                    Modifier.focusRequester(playFocus)
                                        .focusProperties { up = backFocus }
                                        .testTag("tv-detail-play")
                                } else Modifier
                            ),
                    )
                    if (m.canEditCollections && !AnimeSeasons.isSeasonItem(anime)) {
                        IconButton({ m.chooseCollections(anime) }, Modifier.tvFocus(CircleShape), enabled = !m.actionBusy) {
                            Icon(Icons.Outlined.PlaylistAdd, m.tr("Sammlungen", "Collections"))
                        }
                    }
                    if (m.media != "movies") {
                        IconButton(
                            { m.toggle(true) },
                            Modifier.tvFocus(CircleShape).background(Panel, CircleShape),
                            enabled = !m.actionBusy,
                        ) {
                            Icon(
                                if (m.following) Icons.Filled.Notifications
                                else Icons.Outlined.Notifications,
                                if (m.following) m.tr("Abonniert", "Following")
                                else m.tr("Abonnieren", "Follow"),
                            )
                        }
                    }
                    IconButton(
                        { m.toggle(false) },
                        Modifier.tvFocus(CircleShape).background(Panel, CircleShape),
                        enabled = !m.actionBusy,
                    ) {
                        Icon(
                            if (m.watchlisted) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                            if (m.watchlisted) m.tr("Gemerkt", "Saved") else AppLanguage.text("Watchlist", "Watchlist"),
                            tint = if (m.watchlisted) Ocean else Color.White,
                        )
                    }
                }
                if (AnimeSeasons.isSeasonItem(anime) && data.episodes.isEmpty()) {
                    Text(m.tr("Keine Folge zugeordnet · Watchlist und Abo werden lokal gespeichert.",
                        "No episodes linked · Watchlist and follows are saved locally."), color = Muted, fontSize = 13.sp)
                }
                val detailEpisode = episode?.takeIf { it.url.isNotBlank() }
                val detailCatalog = m.media
                val context = LocalContext.current
                val languageRevision by TitleLanguageCache.revision.collectAsState()
                val detailLanguages = remember(anime.url, detailCatalog, languageRevision) {
                    TitleLanguageCache.read(context, detailCatalog, anime.url)
                }
                LaunchedEffect(anime.url, detailCatalog, detailEpisode?.url) {
                    TitleLanguageCache.markOpened(context, detailCatalog, anime.url)
                    val candidate = detailEpisode ?: return@LaunchedEffect
                    TitleLanguageCache.loadIfMissing(context, detailCatalog, anime.url) {
                        val catalog = m.artworkSource(detailCatalog)
                        kotlinx.coroutines.coroutineScope {
                            val primary = async(Dispatchers.IO) {
                                runInterruptible { runCatching { catalog.episode(candidate.url).providers }.getOrDefault(emptyList()) }
                            }
                            val alternates = if (detailCatalog == "anime") runInterruptible(Dispatchers.IO) { runCatching {
                                if (AnimeSeasons.isSeasonItem(anime)) AnimePlaybackCatalogue.supplementalOffers(anime, candidate.url)
                                else AnimePlaybackCatalogue.findForEpisode(listOf(anime.title) +
                                    anime.aliases.split("|", ";", " / "), candidate.url)
                            }.getOrDefault(emptyList()) } else emptyList()
                            val providers = primary.await()
                            AnimePlaybackCatalogue.options(providers, alternates) to alternates.isNotEmpty()
                        }
                    }
                }
                detailLanguages?.let { (dub, sub) ->
                    val rows = listOf("Dub" to dub, "Sub" to sub)
                    rows.forEach { (heading, codes) ->
                        val flags = codes.map(app.cinekano.AnimePlaybackCatalogue::flag).filter(String::isNotBlank).distinct()
                        if (flags.isNotEmpty()) Text(
                            "$heading  " + flags.joinToString("  "),
                            Modifier.padding(top = 6.dp),
                            color = Ocean,
                            fontSize = 14.sp,
                        )
                    }
                }
                if (effectiveDescription.isNotBlank()) {
                    Text(
                        m.tr("Beschreibung", "Description"),
                        Modifier.padding(top = 24.dp, bottom = 12.dp),
                        fontWeight = FontWeight.Bold,
                        fontSize = 20.sp,
                    )
                    Column(
                        Modifier.fillMaxWidth()
                            .background(Panel, RoundedCornerShape(16.dp))
                            .padding(16.dp)
                    ) {
                        var expanded by rememberSaveable(anime.url) { mutableStateOf(false) }
                        Text(
                            effectiveDescription,
                            Modifier,
                            color = Muted,
                            fontSize = 14.sp,
                            maxLines = if (expanded) Int.MAX_VALUE else 4,
                            overflow = TextOverflow.Ellipsis,
                        )
                        TextButton(onClick = { expanded = !expanded }, modifier = Modifier.tvFocus(CircleShape)) {
                            Text(
                                if (expanded) m.tr("Weniger lesen", "Read less")
                                else m.tr("Mehr lesen", "Read more"),
                                color = Turquoise,
                            )
                        }
                    }
                }
                if (external != null && external.sources.isNotEmpty()) {
                    Text(
                        m.tr("Verfügbar bei", "Available on"),
                        Modifier.padding(top = 20.dp, bottom = 10.dp),
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                    )
                    app.cinekano.ui.jellycine.GenreLabels(
                        external.sources,
                        maxGenres = 6,
                    )
                }
            }
        }
    }
    val listedSeasons = m.seasons
    if (m.media == "series" && listedSeasons.isEmpty() && data.episodes.isNotEmpty()) {
        seasonEpisodes(m, anime, data.episodes, play)
    }
    if (m.media == "anime") {
        item(key = "anime-related-editions") {
            val seasonUrls = listedSeasons.map { it.url }
            val editions by produceState(emptyList<AnimeFranchise.Edition>(), anime.url, seasonUrls) {
                value = emptyList()
                value = AnimeFranchise.editions(anime, m.site, seasonUrls)
            }
            val inlineSpecials = editions.any { it.anime.url == anime.url }
            val art = if (AnimeSeasons.isSeasonItem(anime)) null else detailMetadata(anime, m.media, m.en, m.customTitle(anime.url))
            PagePadding {
                if (listedSeasons.isNotEmpty()) {
                    SeasonsSection(m, anime, art?.poster.orEmpty(), includeSpecials = !inlineSpecials)
                } else if (data.episodes.isNotEmpty()) {
                    val heading = m.tr("Folgen", "Episodes")
                    SeasonCard(m, anime, heading, art?.poster.orEmpty()) {
                        m.openExtras(listOf(AnimeFranchise.Edition(anime, data.episodes, AnimeFranchise.Group.SEASON)), heading)
                    }
                }
                val extras = editions.filter { it.group != AnimeFranchise.Group.SEASON }
                val furtherSeasons = editions.filter { it.group == AnimeFranchise.Group.SEASON }
                if (extras.isNotEmpty() || furtherSeasons.isNotEmpty()) {
                    androidx.compose.foundation.lazy.LazyRow(
                        Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (extras.isNotEmpty()) item(key = "extras") {
                            SeasonCard(m, anime, m.tr("Filme, Specials und Bonusfolgen", "Movies, specials and bonus episodes"),
                                art?.poster.orEmpty()) { m.openExtras(extras) }
                        }
                        furtherSeasons.forEach { edition ->
                            item(key = edition.anime.url) {
                                SeasonCard(m, anime, seasonalDisplayTitle(edition.anime), art?.poster.orEmpty()) {
                                    m.openExtras(listOf(edition))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    if (m.media == "series" && listedSeasons.isNotEmpty()) {
        item {
            val external = detailMetadata(anime, m.media, m.en, m.customTitle(anime.url))
            PagePadding { SeasonsSection(m, anime, external?.poster.orEmpty()) }
        }
    }
    if (m.media == "anime" && !AnimeSeasons.isSeasonItem(anime))
        item {
            PagePadding { CommentSection(m, anime.seriesId, 0, m.en) { m.navigate("login") } }
        }
}

@Composable
private fun DetailPlayActionButton(
    text: String,
    enabled: Boolean,
    isPartiallyWatched: Boolean,
    resumeProgress: Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (tvUi) {
        val shape = RoundedCornerShape(24.dp)
        Box(
            modifier
                .background(if (enabled && !isPartiallyWatched) TvLight else Panel, shape)
                .then(if (enabled) Modifier.tvFocus(shape).tvFocusAction(onClick) else Modifier.semantics { disabled() }),
        ) {
            DetailPlayActionButtonContent(
                text = text,
                iconTint = if (!enabled) Muted else if (isPartiallyWatched) TvLight else Color.Black,
                textColor = if (!enabled) Muted else if (isPartiallyWatched) TvLight else Color.Black,
                modifier = Modifier.fillMaxSize(),
            )
            if (isPartiallyWatched) {
                LinearProgressIndicator(
                    progress = { resumeProgress.coerceIn(0f, 1f) },
                    modifier = Modifier.align(Alignment.BottomCenter)
                        .padding(bottom = 6.dp)
                        .fillMaxWidth(.72f)
                        .height(2.dp),
                    color = Ocean,
                )
            }
        }
        return
    }
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.tvFocus(RoundedCornerShape(24.dp)),
        shape = RoundedCornerShape(24.dp),
        colors =
            ButtonDefaults.buttonColors(
                containerColor = if (isPartiallyWatched) Color(0xFF1F1F24) else Color.White,
                contentColor = Color.Black,
            ),
        contentPadding = PaddingValues(0.dp),
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            val progressFraction = resumeProgress.coerceIn(0f, 1f)

            if (isPartiallyWatched) {
                Box(
                    modifier =
                        Modifier.fillMaxHeight()
                            .fillMaxWidth(progressFraction)
                            .background(Color.White)
                )
            }

            DetailPlayActionButtonContent(
                text = text,
                iconTint = if (!enabled) Muted else if (isPartiallyWatched) Color.White else Color.Black,
                textColor = if (!enabled) Muted else if (isPartiallyWatched) Color.White else Color.Black,
                modifier = Modifier.fillMaxSize(),
            )

            if (isPartiallyWatched) {
                DetailPlayActionButtonContent(
                    text = text,
                    iconTint = Color.Black,
                    textColor = Color.Black,
                    modifier =
                        Modifier.fillMaxSize().drawWithContent {
                            clipRect(right = size.width * progressFraction) {
                                this@drawWithContent.drawContent()
                            }
                        },
                )
            }
        }
    }
}

@Composable
private fun DetailPlayActionButtonContent(
    text: String,
    iconTint: Color,
    textColor: Color,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.padding(horizontal = 14.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Rounded.PlayArrow,
            contentDescription = null,
            modifier = Modifier.size(22.dp),
            tint = iconTint,
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = text,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = textColor,
        )
    }
}
