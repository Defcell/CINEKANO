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
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.cinekano.core.Models.Episode

internal fun LazyListScope.detail(
    m: PhoneModel,
    play: PlayEpisode,
    back: (@Composable () -> Unit)? = null,
    playFocus: FocusRequester? = null,
) {
    val data = m.detail ?: return
    val anime = data.anime
    item {
        val external = detailMetadata(anime, m.media, m.en, m.customTitle(anime.url))
        val catalogImage = anime.backdrop.ifBlank { anime.poster }
        val custom = m.customTitle(anime.url)
        val displayTitle =
            custom.ifBlank {
                if (tvUi || m.en) external?.title.orEmpty().ifBlank { anime.title }
                else anime.title
            }
        val logo = external?.logo.orEmpty()
        val categoryLabel = m.mediaBadgeLabel()
        val fallbackYear = Regex("\\b(?:19|20)\\d{2}\\b").find(anime.label)?.value.orEmpty()
        val quickStats = buildList {
            add(categoryLabel)
            val yearText = external?.year?.takeIf { it > 0 }?.toString() ?: fallbackYear
            if (yearText.isNotBlank()) add(yearText)
            if (external != null) {
                if (external.rating.isNotBlank()) add("★ ${external.rating}")
                if (external.runtimeMinutes > 0) add("${external.runtimeMinutes} min")
            }
        }.joinToString(" · ")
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
                    external?.backdrop.orEmpty().ifBlank { catalogImage },
                    null,
                    Modifier.fillMaxSize().testTag("detail-banner"),
                    if (isTv) 1920 else 1200,
                    anime = anime,
                    placeholder = LocalFlight.current?.active?.bitmap,
                    site = m.site,
                    source = m.artworkSource(),
                    fallbackUrl = if (isTv) catalogImage else external?.poster.orEmpty().ifBlank { catalogImage },
                    media = m.media,
                    en = m.en,
                )
            },
            content = {
                Text(
                    quickStats,
                    modifier = Modifier.detailEntrance(.35f),
                    fontSize = 11.sp,
                    color = Ocean,
                    fontWeight = FontWeight.SemiBold,
                )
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
                if (tvUi || m.en) external?.title.orEmpty().ifBlank { anime.title }
                else anime.title
            }
        val effectivePoster = external?.poster.orEmpty().ifBlank { anime.poster }
        val effectiveDescription = anime.description.ifBlank { external?.overview.orEmpty() }

        Box(Modifier.detailEntrance(.44f)) {
            PagePadding {
                @Suppress("UNUSED_VARIABLE")
                val revision = m.revision
                val last = m.lastEpisode()
                val first = data.episodes.firstOrNull { it.available }

                Row(
                    Modifier.fillMaxWidth().padding(top = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (last != null || first != null) {
                        DetailPlayActionButton(
                            text =
                                if (last != null) m.tr("Fortsetzen", "Resume")
                                else m.tr("Abspielen", "Play"),
                            isPartiallyWatched = last != null && last.duration > 0,
                            resumeProgress =
                                if (last != null && last.duration > 0)
                                    last.position.toFloat() / last.duration
                                else 0f,
                            onClick = {
                                val ep =
                                    if (last != null) Episode(last.title, last.episode, "", "")
                                    else first!!
                                play(
                                    ep,
                                    anime.url,
                                    effectivePoster,
                                    m.preferredTrack,
                                    title,
                                )
                            },
                            modifier = (if (tvUi) Modifier.width(176.dp) else Modifier.weight(1f)).height(48.dp)
                                .then(if (playFocus != null) Modifier.focusRequester(playFocus) else Modifier),
                        )
                    }
                    if (m.canEditCollections) {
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
                            if (m.watchlisted) m.tr("Gemerkt", "Saved") else "Watchlist",
                            tint = if (m.watchlisted) Ocean else Color.White,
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
    if (m.media != "movies" && m.seasons.isNotEmpty()) {
        item {
            val external = detailMetadata(anime, m.media, m.en, m.customTitle(anime.url))
            PagePadding { SeasonsSection(m, anime, external?.poster.orEmpty()) }
        }
    } else if (m.media != "movies") {
        seasonEpisodes(m, anime, data.episodes, play)
    }
    if (m.media == "anime")
        item {
            PagePadding { CommentSection(m, anime.seriesId, 0, m.en) { m.navigate("login") } }
        }
}

@Composable
private fun DetailPlayActionButton(
    text: String,
    isPartiallyWatched: Boolean,
    resumeProgress: Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (tvUi) {
        val shape = RoundedCornerShape(24.dp)
        Box(
            modifier.tvFocus(shape)
                .background(if (isPartiallyWatched) Panel else TvLight, shape)
                .tvFocusAction(onClick),
        ) {
            DetailPlayActionButtonContent(
                text = text,
                iconTint = if (isPartiallyWatched) TvLight else Color.Black,
                textColor = if (isPartiallyWatched) TvLight else Color.Black,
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
                iconTint = if (isPartiallyWatched) Color.White else Color.Black,
                textColor = if (isPartiallyWatched) Color.White else Color.Black,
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
