package app.cinekano

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.*
import androidx.compose.ui.text.font.FontWeight
import kotlinx.coroutines.launch
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal object ReleaseNews {
    private const val release = 48
    internal fun pending(build: Int, previous: Int, installed: Long, updated: Long) =
        build == release && previous < build && (previous > 0 || updated > installed)

    // Older builds never saved a version. Android supplies installation times on first migration.
    @Suppress("DEPRECATION")
    fun check(context: Context): Boolean {
        val prefs = context.getSharedPreferences("release-news", Context.MODE_PRIVATE)
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        val build = BuildConfig.VERSION_CODE
        val show = pending(build, prefs.getInt("seen", 0), info.firstInstallTime, info.lastUpdateTime)
        if (!show) markSeen(context)
        return show
    }

    fun markSeen(context: Context) {
        context.getSharedPreferences("release-news", Context.MODE_PRIVATE)
            .edit().putInt("seen", BuildConfig.VERSION_CODE).apply()
    }
}

@Composable
internal fun WhatsNew(m: PhoneModel, checkAgain: (() -> Unit)? = null, dismiss: () -> Unit) {
    val tv = tvUi
    val ok = remember { FocusRequester() }
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    val newsTitle = m.tr("Was ist neu?", "What’s new?")
    val scrollKeys = Modifier.onPreviewKeyEvent { event ->
        if (!tv || event.key !in listOf(Key.DirectionDown, Key.DirectionUp)) return@onPreviewKeyEvent false
        val down = event.key == Key.DirectionDown
        if (!down && scroll.value == 0) return@onPreviewKeyEvent false
        if (event.type == KeyEventType.KeyDown) {
            val step = (scroll.viewportSize * .7f).toInt()
            scope.launch { scroll.animateScrollTo(scroll.value + if (down) step else -step) }
        }
        true
    }
    CinekanoDialogShell(
        title = if (checkAgain == null) newsTitle else m.tr("Alles aktuell", "Up to date"),
        icon = if (checkAgain == null) Icons.Rounded.Info else Icons.Rounded.CheckCircle,
        subtitle = "CINEKANO " + BuildConfig.VERSION_NAME +
            if (tv) m.tr("  ·  ↑ ↓ zum Scrollen", "  ·  ↑ ↓ to scroll") else "",
        onDismiss = dismiss,
        buttons = {
            if (checkAgain != null) {
                ModernDialogSecondaryButton(m.tr("Erneut prüfen", "Check again"),
                    modifier = scrollKeys, onClick = checkAgain)
            }
            ModernDialogPrimaryButton(
                if (checkAgain == null) m.tr("Verstanden", "Got it") else "OK",
                modifier = Modifier.focusRequester(ok).testTag("news-ok").then(scrollKeys),
                onClick = dismiss,
            )
        },
    ) {
        LaunchedEffect(Unit) {
            if (checkAgain == null) ReleaseNews.markSeen(m.app)
            if (tv) {
                withFrameNanos { }
                ok.requestFocus()
            }
        }
        Column(
            Modifier.heightIn(max = if (tv) 210.dp else 300.dp).verticalScroll(scroll).testTag("news-list"),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (checkAgain != null) {
                Text(
                    m.tr("Du nutzt bereits die neueste verfügbare Ausgabe von CINEKANO.",
                        "You are already using the latest available edition of CINEKANO."),
                    color = Color.White, fontSize = 14.sp, lineHeight = 20.sp,
                )
                Text(newsTitle, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            }
            NewsSection(
                m.tr("Wiedergabe", "Playback"),
                if (tv) m.tr("Bei unterstützten Anime kannst du Intro und Outro mit der Fernbedienung überspringen.",
                    "Use your remote to skip intros and outros in supported anime.")
                else m.tr("Bei unterstützten Anime kannst du Intro und Outro überspringen.",
                    "Skip intros and outros in supported anime."),
                if (tv) m.tr("Auch bei Serien kannst du Intro und Outro mit der Fernbedienung überspringen, wenn Zeitmarken verfügbar sind.",
                    "Use your remote to skip intros and outros in TV series when timestamps are available.")
                else m.tr("Auch bei Serien kannst du Intro und Outro mit einem Tipp überspringen, wenn Zeitmarken verfügbar sind.",
                    "Tap to skip intros and outros in TV series when timestamps are available."),
                if (tv) m.tr("Die neuen, eckigeren Sprungtasten im Player zeigen den Fokus der Fernbedienung farblich an.",
                    "The redesigned skip buttons use colour to show which button has remote focus.")
                else m.tr("Ein Tipp überspringt Intro oder Outro direkt. Die rahmenlose Taste passt sich dem kleinen Player und dem Vollbild an.",
                    "Tap once to skip the intro or outro. The borderless button adapts to both the compact player and full screen."),
                m.tr("Im Vollbild kannst du zwischen Original, Zoom und Strecken wählen. Die App merkt sich dein Bildformat.",
                    "Choose Original, Zoom or Stretch in full screen. The app remembers your preference."),
                m.tr("Ein neues Symbol kennzeichnet die Videoqualität.",
                    "A new icon identifies the video quality settings."),
                m.tr("Die Wiedergabe wurde bei Verbindungsproblemen verbessert.",
                    "Playback handles connection problems more reliably."),
                if (tv) m.tr("Das überarbeitete Bestätigungsfenster lässt sich mit der Fernbedienung bedienen.",
                    "Use your remote to navigate the redesigned verification window.")
                else m.tr("Das überarbeitete Bestätigungsfenster übernimmt das Design der App.",
                    "The redesigned verification window matches the app’s appearance."),
            )
            NewsSection(
                m.tr("Katalog und Sprachen", "Catalogue and languages"),
                m.tr("Bei Anime, Filmen und Serien kannst du verfügbare Tonspuren direkt im Player wechseln. Wenn bekannt, siehst du auch die Kanalzahl.",
                    "Switch available audio tracks in the player for anime, movies and series. Channel information appears when available."),
                m.tr("Separate Untertitel kannst du über das Untertitelsymbol auswählen oder ausschalten.",
                    "Use the subtitle icon to select or turn off separate subtitles."),
                m.tr("Auf Filmseiten zeigen Länderflaggen die verfügbaren Synchronsprachen.",
                    "Flags on movie pages show the available dubbed languages."),
                m.tr("Die verbesserte Filmsuche lädt beim Scrollen weitere Filme nach.",
                    "The improved movie search loads more titles as you scroll."),
                m.tr("Die Filmsuche versucht es bei kurzen Ausfällen erneut und lädt auch nach Seiten mit doppelten Treffern weiter.",
                    "Movie search retries temporary failures and keeps loading past pages of duplicate results."),
                m.tr("Highlights zeigen wieder verfügbare Titellogos. Für große Bilder bevorzugt die App höhere Auflösungen.",
                    "Highlights show available title logos again. Large images use higher resolutions when available."),
                m.tr("Bei Serverausfällen wechselt die App für Anime und Serien automatisch auf einen Ersatzserver.",
                    "If a server goes offline, the app automatically switches to a backup for anime and series."),
            )
            NewsSection(
                m.tr("Fortschritt und Folgen", "Progress and episodes"),
                m.tr("Nach 90 Sekunden Wiedergabe markiert die App eine Folge als angesehen und hebt sie farblich hervor.",
                    "After 90 seconds of playback, the app marks an episode as watched and highlights it."),
                if (tv) m.tr("Halte OK gedrückt, um eine Folge als angesehen oder nicht angesehen zu markieren.",
                    "Hold OK to mark an episode as watched or unwatched.")
                else m.tr("Halte eine Folge gedrückt, um sie als angesehen oder nicht angesehen zu markieren.",
                    "Touch and hold an episode to mark it as watched or unwatched."),
                m.tr("Vollständig angesehene Filme, Serien und Anime erhalten einen Hinweis auf der Titelseite.",
                    "A badge on the title page shows when you’ve finished a movie, series or anime."),
            )
            NewsSection(
                m.tr("Benachrichtigungen", "Notifications"),
                m.tr("Die Glocke zeigt neue Folgen aus deinen lokalen Abos und verbundenen Konten gemeinsam an.",
                    "The bell shows new episodes from your local subscriptions and connected accounts in one place."),
                m.tr("Auch wenn du einen Titel mehrfach abonniert hast, erhältst du pro Folge nur eine Meldung.",
                    "You get one notification per episode, even if you follow the same title in more than one place."),
            )
            if (tv) NewsSection(
                m.tr("TV-Oberfläche und Bedienung", "TV interface and controls"),
                m.tr("In der überarbeiteten Player-Kopfleiste kannst du Autoplay für die nächste Folge ein- oder ausschalten.",
                    "Turn autoplay for the next episode on or off in the redesigned player toolbar."),
                m.tr("Mit den Pfeiltasten links und rechts spulst du zehn Sekunden zurück oder vor, auch bei ausgeblendeter Steuerung.",
                    "Press left or right to skip back or forward ten seconds, even when the controls are hidden."),
                m.tr("Die Bereichsauswahl steht neben dem Logo. Die Kopfzeile scrollt mit den Highlights.",
                    "The category selector sits beside the logo. The header scrolls with the highlights."),
                m.tr("Die Navigation und die Fokusführung mit der Fernbedienung wurden verbessert.",
                    "Improved remote navigation and focus handling."),
                m.tr("Beim Entfernen eines zuletzt gesehenen Titels bleibt die Bestätigung nach dem Loslassen der OK-Taste geöffnet.",
                    "When removing a recently watched title, the confirmation stays open after you release OK."),
                m.tr("Mit × schließt du die Benachrichtigungen.", "Select × to close notifications."),
                m.tr("Die App prüft Updates auf Android TV 9 und 10 zuverlässiger.",
                    "More reliable update verification on Android TV 9 and 10."),
            )
            NewsSection(
                m.tr("Allgemeine Verbesserungen", "General improvements"),
                m.tr("Die App speichert Titeldaten bis zu 15 Tage, bündelt identische Anfragen und pausiert bei einem Anfragelimit nur den betroffenen Dienst.",
                    "The app caches title details for up to 15 days, combines duplicate requests and pauses only the service that reached its rate limit."),
                m.tr("Wenn deine App aktuell ist, kannst du nach der manuellen Update-Prüfung die Neuerungen erneut lesen.",
                    "When your app is up to date, check for updates to read the release notes again."),
                m.tr("Übersetzungen von Einstellungen und Meldungen wurden verbessert.",
                    "Improved translations for settings and messages."),
                m.tr("Übersichtlichere Dialogfenster und verständlichere Fehlermeldungen.",
                    "Clearer dialogs and easier-to-understand error messages."),
                m.tr("Verschiedene Fehler wurden behoben.", "Various bug fixes."),
            )
        }
    }
}

@Composable
private fun NewsSection(title: String, vararg entries: String) {
    Text(title, color = Ocean, fontSize = 16.sp, fontWeight = FontWeight.Bold)
    entries.forEach { Text(it, color = Color.White, fontSize = 14.sp, lineHeight = 19.sp) }
}
