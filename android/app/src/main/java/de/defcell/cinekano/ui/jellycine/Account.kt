// Adapted from JellyCine phone (sureshfizzy, 2fe695b), GPL-3.0. CINEKANO data bindings.
package de.defcell.cinekano

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.focus.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.nestedscroll.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import de.defcell.cinekano.core.Models.*
import de.defcell.cinekano.core.SiteParser
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.*

internal fun LazyListScope.calendar(m: PhoneModel) {
    item {
        PagePadding {
            Title(
                m.tr("Anime-Kalender.", "Anime calendar."),
                m.tr("Ausstrahlungen und neue Episoden.", "Releases and new episodes."),
            )
        }
    }
    val today = LocalDate.now().toString()
    var dates = m.calendar.keys.sorted().filter { it >= today }.take(10)
    if (dates.isEmpty()) dates = m.calendar.keys.take(7)
    var count = 0
    dates.forEach { day ->
        val episodes = m.calendar[day].orEmpty()
        if (episodes.isNotEmpty()) {
            val label =
                try {
                    LocalDate.parse(day)
                        .format(
                            DateTimeFormatter.ofPattern(
                                "EEE, d. MMM",
                                if (m.en) Locale.ENGLISH else Locale.GERMAN,
                            )
                        )
                } catch (_: Exception) {
                    day
                }
            heading(label)
            episodes.forEach { episode ->
                if (count++ < 100)
                    item {
                        PagePadding {
                            Tile(
                                episode.title(),
                                episode.time() + " · " + episode.language(),
                                if (episode.released()) "play" else "calendar",
                            ) {
                                if (episode.url().isNotBlank())
                                    m.openDetail(SiteParser.seriesKey(episode.url()))
                            }
                        }
                    }
            }
        }
    }
    if (count == 0)
        item {
            PagePadding {
                Text(
                    m.tr(
                        "Für diese Tage sind noch keine Ausstrahlungen eingetragen.",
                        "No releases have been listed for these dates yet.",
                    ),
                    color = Muted,
                )
            }
        }
}

internal fun LazyListScope.notifications(m: PhoneModel, play: PlayEpisode) {
    item {
        PagePadding {
            Title(
                m.tr("Neue Folgen", "New episodes"),
                if (m.media == "anime")
                    m.tr(
                        "Updates zu deinen abonnierten Anime.",
                        "Updates from the anime you follow.",
                    )
                else "Coming soon",
            )
        }
    }
    if (m.notifications.isEmpty())
        item {
            PagePadding {
                Text(
                    m.tr(
                        "Noch keine neuen Folgen. Beim Öffnen und Aktualisieren wird erneut geprüft.",
                        "No new episodes yet. Checks run when you open or refresh the app.",
                    ),
                    color = Muted,
                )
            }
        }
    items(m.notifications, key = { it.id() }) { notice ->
        PagePadding {
            Tile(
                notice.title(),
                notice.episode().replace(Regex(".*?/staffel-(\\d+)/episode-(\\d+).*"), "S$1 · E$2"),
                "play",
            ) {
                play(
                    Episode(notice.title(), notice.episode(), "", ""),
                    SiteParser.seriesKey(notice.episode()),
                    notice.poster(),
                    m.preferredTrack,
                    notice.title(),
                )
            }
        }
    }
    item { PagePadding { Action(m.tr("Jetzt prüfen", "Check now")) { m.checkFeed(true) } } }
}

@Composable
internal fun Settings(m: PhoneModel, updates: () -> Unit) {

    Text(
        m.tr("Einstellungen", "Settings"),
        Modifier.fillMaxWidth(),
        textAlign = TextAlign.Center,
        fontSize = if (tvUi) 20.sp else 24.sp,
    )
    Card(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        border =
            BorderStroke(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
            ),
        shape = RoundedCornerShape(20.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(
            modifier = Modifier.padding(if (tvUi) 8.dp else 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (tvUi)
                Image(
                    painterResource(R.drawable.brand_emblem),
                    "CINEKANO",
                    Modifier.size(54.dp),
                )
            else PhoneBrandLogo(wide = false, modifier = Modifier.size(112.dp))
            Spacer(Modifier.height(if (tvUi) 6.dp else 16.dp))
            Text(
                if (m.accountAnime) "AniWorld" else m.tr("Lokal", "Local"),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(if (tvUi) 6.dp else 16.dp))
            if (m.media == "anime") {
                if (m.signedIn) {
                    Tile(
                        "Watchlist",
                        m.tr("Deine gespeicherten Serien", "Your saved series"),
                        "library",
                    ) {
                        m.openLibrary("watchlist")
                    }
                    Tile(m.tr("Abonnierte Anime", "Following"), icon = "calendar") {
                        m.openLibrary("subscribed")
                    }
                    Tile(m.tr("Sammlungen", "Collections"), icon = "library") {
                        m.openLibrary("collections")
                    }
                    Action(m.tr("Abmelden", "Sign out")) { m.logout() }
                } else {
                    Tile("AniWorld", m.tr("Konto verbinden", "Sign in"), "account") {
                        m.navigate("login")
                    }
                }
            } else
                Tile(m.tr("Meine Liste", "My list"), m.categoryTitle(m.media), "library") {
                    m.navigate("library")
                }
        }
    }
    Text(
        m.tr("Für dich eingestellt", "Make it yours"),
        Modifier.padding(top = if (tvUi) 12.dp else 30.dp, bottom = if (tvUi) 6.dp else 14.dp),
        fontSize = 20.sp,
        fontWeight = FontWeight.SemiBold,
    )
    HomeCollectionSettings(m)
    if (!tvUi)
        Tile(m.tr("Farbschema", "Color theme"), m.phoneBrand.label, "settings") {
            val themes = PhoneBrand.values()
            m.dialog =
                PhoneDialog.Choices(
                    m.tr("Farbschema", "Color theme"),
                    themes.map { it.label },
                    m.phoneBrand.ordinal,
                ) { index ->
                    m.changePhoneBrand(themes[index])
                }
        }
    Tile(
        m.tr("Aktualisieren", "Refresh"),
        m.tr("Startseite und Katalog neu laden", "Reload home and catalogue"),
        "refresh",
    ) {
        m.reloadAll()
    }
    Tile(m.tr("Sprache", "Language"), if (m.en) "English" else "German", "account") {
        m.dialog =
            PhoneDialog.Choices(
                m.tr("App-Sprache", "App language"),
                listOf("German", "English"),
                if (m.en) 1 else 0,
                m::changeLanguage,
            )
    }
    if (!tvUi) Row(
        Modifier.fillMaxWidth().padding(vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            m.tr("Updates automatisch herunterladen", "Download updates automatically"),
            Modifier.weight(1f),
            fontSize = 14.sp,
        )
        Switch(m.autoUpdates, m::automaticUpdates)
    }
    Tile(
        m.tr("Nach Updates suchen", "Check for updates"),
        if (tvUi) m.tr("Automatische Prüfung · ${BuildConfig.VERSION_NAME}", "Automatic checks · ${BuildConfig.VERSION_NAME}")
        else "cinekano ${BuildConfig.VERSION_NAME}",
        "refresh",
        onClick = updates,
    )
    if (BuildConfig.METADATA_ENABLED)
        Tile(m.tr("Bildnachweise", "Artwork credits"), "TMDB · Watchmode", "info") {
            m.dialog =
                PhoneDialog.Info(
                    m.tr("Bildnachweise", "Artwork credits"),
                    "This product uses the TMDB API but is not endorsed or certified by TMDB. Metadata matching: Watchmode.",
                )
        }
    Tile(m.tr("Lizenzen", "Licenses"), icon = "account") {
        val text = m.app.assets.open("NOTICE.txt").bufferedReader().use { it.readText() }
        m.dialog = PhoneDialog.Info(m.tr("Lizenzen", "Licenses"), text)
    }
}
