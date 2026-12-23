// Adapted from JellyCine phone (sureshfizzy, 2fe695b), GPL-3.0. CINEKANO data bindings.
package app.cinekano

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.cinekano.core.ContentIds
import app.cinekano.core.Models.Anime
import app.cinekano.core.Models.Episode
import app.cinekano.ui.jellycine.SettingsItem
import app.cinekano.ui.jellycine.SettingsSection
import java.net.URI
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

internal fun LazyListScope.calendar(m: PhoneModel, play: PlayEpisode) {
    item {
        PagePadding {
            Title(
                if (m.media == "series") m.tr("Serien-Kalender.", "Series calendar.")
                else m.tr("Anime-Kalender.", "Anime calendar."),
                m.tr("Ausstrahlungen und neue Episoden.", "Releases and new episodes."),
            )
        }
    }
    discoverCalendar(m, play)
}

internal fun LazyListScope.notifications(m: PhoneModel, play: PlayEpisode) {
    item {
        PagePadding {
            Title(
                m.tr("Neue Folgen", "New episodes"),
                m.tr(
                    "Updates zu deinen abonnierten Anime und Serien.",
                    "Updates from the anime and series you follow.",
                ),
            )
        }
    }
    if (m.notifications.isEmpty()) {
        item {
            PagePadding {
                Text(
                    m.tr("Noch keine neuen Folgen.", "No new episodes yet."),
                    color = Muted,
                )
            }
        }
    }
    items(m.notifications, key = { it.id }) { notice ->
        PagePadding {
            SettingsSection { NotificationEpisode(m, notice, play) }
        }
    }
    item {
        PagePadding {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ModernDialogPrimaryButton(m.tr("Jetzt prüfen", "Check now")) { m.checkFeed(true) }
                ModernDialogSecondaryButton(
                    m.tr("Löschen", "Delete"),
                    enabled = m.notifications.isNotEmpty(),
                    onClick = m::clearNotifications,
                )
            }
        }
    }
}

@Composable
internal fun TvNotifications(m: PhoneModel, play: PlayEpisode) {
    CinekanoDialogShell(
        title = m.tr("Neue Folgen", "New episodes"),
        onDismiss = { m.dialog = null },
        headerAction = {
            IconButton(
                onClick = { m.dialog = null },
                modifier = Modifier.tvFocus().testTag("notifications-close"),
            ) {
                Icon(Icons.Rounded.Close, m.tr("Schließen", "Close"), tint = Color.White)
            }
        },
        buttons = {
            ModernDialogSecondaryButton(m.tr("Löschen", "Delete"), onClick = m::clearNotifications)
            ModernDialogPrimaryButton(m.tr("Jetzt prüfen", "Check now")) { m.checkFeed(true) }
        },
    ) {
        androidx.compose.foundation.lazy.LazyColumn(
            Modifier.fillMaxWidth().heightIn(max = 240.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (m.notifications.isEmpty()) item {
                Text(m.tr("Noch keine neuen Folgen.", "No new episodes yet."), color = Muted)
            }
            items(m.notifications, key = { it.id }) { notice ->
                NotificationEpisode(m, notice, play) { m.dialog = null }
            }
        }
    }
}

private val notificationEpisodeNumber = Regex("/staffel-(\\d+)/episode-(\\d+)")

@Composable
private fun NotificationEpisode(
    m: PhoneModel,
    notice: SubscriptionFeed.Notice,
    play: PlayEpisode,
    onOpen: () -> Unit = {},
) {
    val root = ContentIds.rootUrl(notice.episode)
    val sourceId = if (ContentIds.seriesKey(root).startsWith("series:")) "series" else "anime"
    val catalog = m.artworkSource(sourceId)
    val artworkTitle = remember(root, notice.title, catalog) {
        Anime(catalog.url(root), notice.title, "", "", "", "")
    }
    val poster = remember(notice.poster, notice.episode) {
        if (notice.poster.isBlank()) ""
        else runCatching { URI.create(notice.episode).resolve(notice.poster).toString() }.getOrDefault("")
    }
    val episodeNumber = notificationEpisodeNumber.find(notice.episode)?.destructured
        ?.let { (season, episode) -> "S$season · E$episode" }.orEmpty()
    SettingsItem(
        icon = {},
        title = notice.title,
        subtitle = episodeNumber,
        onClick = {
            onOpen()
            play(Episode(notice.title, notice.episode, "", ""), root, poster, m.preferredTrack, notice.title)
        },
        leading = {
            Artwork(
                url = "",
                description = null,
                modifier = Modifier.width(48.dp).height(66.dp).clip(RoundedCornerShape(8.dp)),
                size = 180,
                anime = artworkTitle,
                site = m.site,
                source = catalog,
                fallbackUrl = poster,
                media = sourceId,
                en = m.en,
            )
        },
    )
}

@Composable
internal fun Settings(m: PhoneModel, updates: () -> Unit) {
    val maxWidth = if (tvUi) Modifier.widthIn(max = 520.dp) else Modifier
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        Column(maxWidth.fillMaxWidth()) {
            SettingsContent(m, updates)
        }
    }
}

@Composable
internal fun AniWorldAccount(m: PhoneModel, series: Boolean = false) {
    val provider = if (series) "SerienStream" else "AniWorld"
    fun openList(kind: String) {
        if (series) m.openSeriesLibrary(kind) else m.openAniWorldLibrary(kind)
    }
    if (if (series) !m.seriesSignedIn else !m.signedIn) {
        LoginForm(m, provider, if (series) m::loginSeries else m::login)
        return
    }
    val maxWidth = if (tvUi) Modifier.widthIn(max = 520.dp) else Modifier
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = maxWidth.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Card(
                modifier = Modifier.fillMaxWidth().padding(bottom = 14.dp),
                colors =
                    CardDefaults.cardColors(
                        containerColor = if (tvUi) Color.Black else Color(0xFF111318)
                    ),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.1f)),
                shape = RoundedCornerShape(22.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    if (tvUi) {
                        Image(
                            painterResource(R.drawable.brand_emblem),
                            "CINEKANO",
                            Modifier.size(80.dp),
                        )
                    } else {
                        PhoneBrandLogo(wide = false, modifier = Modifier.size(120.dp))
                    }
                    Spacer(Modifier.height(if (tvUi) 8.dp else 12.dp))
                    Text(
                        provider,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.height(6.dp))
                    Surface(
                        color = Ocean.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(1.dp, Ocean.copy(alpha = 0.45f)),
                    ) {
                        Text(
                            text = m.tr("Konto verbunden", "Account connected"),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Ocean,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                        )
                    }
                }
            }
            Tile(
                AppLanguage.text("Watchlist", "Watchlist"),
                m.tr("Deine gespeicherten Titel", "Your saved titles"),
                "library",
                modifier = Modifier.testTag(if (series) "series_watchlist_button" else "aniworld_watchlist_button"),
            ) {
                openList("watchlist")
            }
            Tile(
                m.tr("Abonnierte Titel", "Following"),
                icon = "calendar",
                modifier = Modifier.testTag(if (series) "series_following_button" else "aniworld_following_button"),
            ) {
                openList("subscribed")
            }
            Tile(
                m.tr("Sammlungen", "Collections"),
                icon = "library",
                modifier = Modifier.testTag(if (series) "series_collections_button" else "aniworld_collections_button"),
            ) {
                openList("collections")
            }
            Tile(m.tr("Zuletzt gesehen", "Recently watched"), icon = "history") {
                m.openWatchedHistory(if (series) "series" else "anime")
            }
            Spacer(Modifier.height(10.dp))
            val errorColor = MaterialTheme.colorScheme.error
            OutlinedButton(
                onClick = { if (series) m.logoutSeries() else m.logout() },
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, errorColor.copy(alpha = 0.45f)),
                colors =
                    ButtonDefaults.outlinedButtonColors(
                        containerColor = errorColor.copy(alpha = 0.1f),
                        contentColor = errorColor,
                    ),
                modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).tvFocus(RoundedCornerShape(16.dp)),
            ) {
                Text(
                    text = m.tr("Abmelden", "Sign out"),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
private fun SettingsContent(m: PhoneModel, updates: () -> Unit) {
    Text(
        m.tr("Einstellungen", "Settings"),
        Modifier.fillMaxWidth(),
        textAlign = TextAlign.Center,
        fontSize = if (tvUi) 20.sp else 24.sp,
    )
    Card(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        colors = CardDefaults.cardColors(containerColor = if (tvUi) Color.Black else Color(0xFF111318)),
        border =
            BorderStroke(
                width = 1.dp,
                color = Color.White.copy(alpha = 0.1f),
            ),
        shape = RoundedCornerShape(20.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(
            modifier = Modifier.padding(if (tvUi) 8.dp else 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (tvUi) {
                Image(
                    painterResource(R.drawable.brand_emblem),
                    "CINEKANO",
                    Modifier.size(80.dp),
                )
            } else {
                PhoneBrandLogo(wide = false, modifier = Modifier.size(148.dp))
            }
            Spacer(Modifier.height(if (tvUi) 10.dp else 18.dp))
            val accountFocus = androidx.compose.runtime.remember { androidx.compose.ui.focus.FocusRequester() }
            FocusTvEntry(m, "account", accountFocus)
            Tile(
                "AniWorld",
                if (m.signedIn) {
                    m.tr("Verbunden · Konto verwalten", "Connected · Manage account")
                } else {
                    m.tr("Konto anmelden & verwalten", "Sign in & manage account")
                },
                "account",
                modifier = Modifier.focusRequester(accountFocus).testTag("settings_aniworld_button"),
            ) {
                m.navigate("aniworld")
            }
            Tile(
                "SerienStream",
                if (m.seriesSignedIn) m.tr("Verbunden · Konto verwalten", "Connected · Manage account")
                else m.tr("Konto anmelden & verwalten", "Sign in & manage account"),
                "series",
                modifier = Modifier.testTag("settings_serienstream_button"),
                onClick = m::openSeriesAccount,
            )
        }
    }

    Spacer(Modifier.height(if (tvUi) 12.dp else 20.dp))
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
    Text(
        m.tr("Video-Einstellungen", "Video settings"),
        Modifier.padding(top = 12.dp, bottom = 8.dp),
        fontSize = 18.sp,
        fontWeight = FontWeight.SemiBold,
    )
    val languages = listOf(m.tr("Deutsch", "German"), m.tr("Englisch", "English"))
    val languageIndex = if (m.preferredTrack == "en") 1 else 0
    val languageTitle = m.tr("Videosprache", "Video language")
    Tile(languageTitle, languages[languageIndex], "settings") {
        m.dialog = PhoneDialog.Choices(languageTitle, languages, languageIndex) { index ->
            m.setVideoDefaults(language = if (index == 1) "en" else "de")
        }
    }
    val heights = listOf(0, 2160, 1440, 1080, 720, 480, 360)
    val qualities = heights.map { if (it == 0) m.tr("Automatisch", "Auto") else "${it}p" }
    val qualityIndex = heights.indexOf(m.videoQuality).coerceAtLeast(0)
    val qualityTitle = m.tr("Videoqualität", "Video quality")
    Tile(qualityTitle, qualities[qualityIndex], "settings") {
        m.dialog = PhoneDialog.Choices(qualityTitle, qualities, qualityIndex) { index ->
            m.setVideoDefaults(height = heights[index])
        }
    }
    Spacer(Modifier.height(if (tvUi) 12.dp else 20.dp))
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
    Text(
        m.tr("Für dich eingestellt", "Make it yours"),
        Modifier.padding(top = if (tvUi) 12.dp else 26.dp, bottom = if (tvUi) 6.dp else 14.dp),
        fontSize = 20.sp,
        fontWeight = FontWeight.SemiBold,
    )
    HomeCollectionSettings(m)
    Tile(m.tr("Farbschema", "Color theme"), m.phoneBrand.label(m.en), "settings") {
        val themes = PhoneBrand.entries
        m.dialog = PhoneDialog.Choices(
            m.tr("Farbschema", "Color theme"),
            themes.map { it.label(m.en) },
            m.phoneBrand.ordinal,
        ) { index -> m.changePhoneBrand(themes[index]) }
    }
    if (tvUi) {
        val title = m.tr("Karten neigen", "Tilt cards")
        val choices = listOf(m.tr("An", "On"), m.tr("Aus", "Off"))
        val selected = if (m.coverTilt) 0 else 1
        Tile(title, choices[selected], "settings") {
            m.dialog = PhoneDialog.Choices(title, choices, selected) { index ->
                m.changeCoverTilt(index == 0)
            }
        }
    }
    Tile(m.tr("App-Sprache", "App language"), AppLanguage.names[AppLanguage.index], "account") {
        m.dialog =
            PhoneDialog.Choices(
                m.tr("App-Sprache", "App language"),
                AppLanguage.names,
                AppLanguage.index,
                m::changeLanguage,
            )
    }

    Spacer(Modifier.height(if (tvUi) 12.dp else 20.dp))
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
    Text(
        m.tr("System & Info", "System & Info"),
        Modifier.padding(top = if (tvUi) 12.dp else 20.dp, bottom = if (tvUi) 6.dp else 12.dp),
        fontSize = 18.sp,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.9f),
    )
    Tile(
        m.tr("Aktualisieren", "Refresh"),
        m.tr("Startseite und Katalog neu laden", "Reload home and catalogue"),
        "refresh",
        modifier = Modifier.testTag("settings_refresh_button"),
    ) {
        m.reloadAll()
    }
    Tile(
        m.tr("Nach Updates suchen", "Check for updates"),
        m.tr("Automatische Updates · ${BuildConfig.VERSION_NAME}", "Automatic updates · ${BuildConfig.VERSION_NAME}"),
        "refresh",
        modifier = Modifier.testTag("settings_updates_button"),
        onClick = updates,
    )
    Tile(
        m.tr("Was ist neu?", "What’s new?"),
        "CINEKANO ${BuildConfig.VERSION_NAME}",
        "info",
        modifier = Modifier.testTag("settings_release_notes_button"),
    ) {
        m.dialog = PhoneDialog.ReleaseNotes
    }
    if (PhoneMetadata.enabled) {
        Tile(
            m.tr("Bildnachweise", "Artwork credits"),
            "TMDB · Watchmode",
            "info",
            modifier = Modifier.testTag("settings_credits_button"),
        ) {
            m.dialog =
                PhoneDialog.Info(
                    m.tr("Bildnachweise", "Artwork credits"),
                    "This product uses the TMDB API but is not endorsed or certified by TMDB. Metadata matching: Watchmode.",
                )
        }
    }
    Tile(
        m.tr("Lizenzen", "Licenses"),
        icon = "account",
        modifier = Modifier.testTag("settings_licenses_button"),
    ) {
        val text = m.app.assets.open("NOTICE.txt").bufferedReader().use { it.readText() }
        m.dialog = PhoneDialog.Info(m.tr("Lizenzen", "Licenses"), text)
    }
}

@Composable
internal fun SeriesAccountScreen(m: PhoneModel) = AniWorldAccount(m, series = true)
