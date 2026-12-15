// Adapted from JellyCine phone (sureshfizzy, 2fe695b), GPL-3.0. CINEKANO data bindings.
package de.defcell.cinekano

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.focus.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.nestedscroll.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import de.defcell.cinekano.core.Models.*
import kotlin.math.*

internal fun LazyListScope.detail(m: PhoneModel, play: PlayEpisode) {
    val data = m.detail ?: return
    val anime = data.anime()
    item {
        de.defcell.cinekano.ui.jellycine.DetailHeader(
            image = {
                val external = if (tvUi) heroMetadata(anime, m.media, m.en, m.customTitle(anime.url())) else null
                val catalogImage = anime.backdrop().ifBlank { anime.poster() }
                Artwork(
                    external?.backdrop().orEmpty().ifBlank { catalogImage },
                    null,
                    Modifier.fillMaxSize(),
                    1200,
                    anime = anime,
                    site = m.site,
                    source = m.artworkSource(),
                    fallbackUrl = catalogImage,
                )
            },
            content = {
                Text(
                    when (m.media) {
                        "movies" -> m.tr("FILM", "MOVIE")
                        "series" -> m.tr("SERIE", "SERIES")
                        else -> "ANIME"
                    },
                    fontSize = 10.sp,
                    color = Ocean,
                )
                Text(
                    catalogueDisplayTitle(m, anime),
                    fontSize = 30.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
                if (anime.label().isNotBlank())
                    de.defcell.cinekano.ui.jellycine.GenreLabels(
                        anime.label().split(" · "),
                        Modifier.padding(top = 10.dp),
                        maxGenres = 5,
                    )
            },
        )
    }
    item {
        PagePadding {
            val title = catalogueDisplayTitle(m, anime)
            val revision = m.revision
            val last = m.lastEpisode()
            val first = data.episodes().firstOrNull { it.available() }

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
                        isPartiallyWatched = last != null && last.duration() > 0,
                        resumeProgress =
                            if (last != null && last.duration() > 0)
                                last.position().toFloat() / last.duration()
                            else 0f,
                        onClick = {
                            val ep =
                                if (last != null) Episode(last.title(), last.episode(), "", "")
                                else first!!
                            play(
                                ep,
                                anime.url(),
                                anime.poster(),
                                last?.track() ?: m.preferredTrack,
                                title,
                            )
                        },
                        modifier = Modifier.weight(1f).height(48.dp),
                    )
                }
                if (m.canEditCollections)
                    IconButton({ m.chooseCollections(anime) }, Modifier.tvFocus(), enabled = !m.actionBusy) {
                        Icon(Icons.Outlined.PlaylistAdd, m.tr("Sammlungen", "Collections"))
                    }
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
            if (tvUi) Tile(m.tr("Eigener Titel", "Custom title"), m.displayTitle(anime)) {
                m.dialog = PhoneDialog.EditTitle(anime.url(), anime.title())
            }
            if (anime.description().isNotBlank()) {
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
                    var expanded by rememberSaveable(anime.url()) { mutableStateOf(false) }
                    Text(
                        anime.description(),
                        Modifier,
                        color = Muted,
                        fontSize = 14.sp,
                        maxLines = if (expanded) Int.MAX_VALUE else 4,
                        overflow = TextOverflow.Ellipsis,
                    )
                    TextButton(onClick = { expanded = !expanded }, modifier = Modifier.tvFocus()) {
                        Text(
                            if (expanded) m.tr("Weniger lesen", "Read less")
                            else m.tr("Mehr lesen", "Read more"),
                            color = Turquoise,
                        )
                    }
                }
            }
        }
    }
    if (m.media != "movies" && m.seasons.isNotEmpty())
        item { PagePadding { SeasonsSection(m, anime) } }
    else if (m.media != "movies") seasonEpisodes(m, anime, data.episodes(), play)
    if (m.media == "anime")
        item {
            PagePadding { CommentSection(m, anime.seriesId(), 0, m.en) { m.navigate("login") } }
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
                isPartiallyWatched = isPartiallyWatched,
                iconTint = if (isPartiallyWatched) TvLight else Color.Black,
                textColor = if (isPartiallyWatched) TvLight else Color.Black,
                modifier = Modifier.fillMaxSize(),
            )
            if (isPartiallyWatched) {
                LinearProgressIndicator(
                    progress = { resumeProgress.coerceIn(0f, 1f) },
                    modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(.8f).height(2.dp),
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
                containerColor = if (tvUi) { if (isPartiallyWatched) Panel else TvLight } else if (isPartiallyWatched) Color(0xFF1F1F24) else Color.White,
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
                isPartiallyWatched = isPartiallyWatched,
                iconTint = if (isPartiallyWatched) Color.White else Color.Black,
                textColor = if (isPartiallyWatched) Color.White else Color.Black,
                modifier = Modifier.fillMaxSize(),
            )

            if (isPartiallyWatched) {
                DetailPlayActionButtonContent(
                    text = text,
                    isPartiallyWatched = true,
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
    isPartiallyWatched: Boolean,
    iconTint: Color,
    textColor: Color,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.padding(horizontal = 14.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (isPartiallyWatched) {
            Icon(
                imageVector = Icons.Rounded.PlayArrow,
                contentDescription = null,
                modifier = Modifier.size(22.dp),
                tint = iconTint,
            )
        } else {
            Icon(
                imageVector = Icons.Rounded.PlayArrow,
                contentDescription = null,
                modifier = Modifier.size(22.dp),
                tint = iconTint,
            )
        }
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
