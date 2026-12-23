package app.cinekano

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
    private const val release = 49
    private const val edition = 2
    internal fun pending(build: Int, previous: Int, installed: Long, updated: Long) =
        build == release && previous < build && (previous > 0 || updated > installed)

    // Older builds never saved a version. Android supplies installation times on first migration.
    @Suppress("DEPRECATION")
    fun check(context: Context): Boolean {
        val prefs = context.getSharedPreferences("release-news", Context.MODE_PRIVATE)
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        val build = BuildConfig.VERSION_CODE
        val show = pending(build, prefs.getInt("seen", 0), info.firstInstallTime, info.lastUpdateTime) ||
            (build == release && prefs.getInt("edition", 0) < edition && info.lastUpdateTime > info.firstInstallTime)
        if (!show) markSeen(context)
        return show
    }

    fun markSeen(context: Context) {
        context.getSharedPreferences("release-news", Context.MODE_PRIVATE)
            .edit().putInt("seen", BuildConfig.VERSION_CODE).putInt("edition", edition).apply()
    }
}

@Composable
internal fun WhatsNew(m: PhoneModel, fromSettings: Boolean = false, dismiss: () -> Unit) {
    var important by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    key(important) {
        ReleaseDialog(m, fromSettings, important) {
            if (important) {
                if (!fromSettings) ReleaseNews.markSeen(m.app)
                dismiss()
            } else {
                important = true
            }
        }
    }
}

@Composable
private fun ReleaseDialog(m: PhoneModel, fromSettings: Boolean, important: Boolean, dismiss: () -> Unit) {
    val tv = tvUi
    val ok = remember { FocusRequester() }
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    CinekanoDialogShell(
        title = if (important) m.tr("Wichtig", "Important") else m.tr("Was ist neu?", "What’s new?"),
        subtitle = "CINEKANO " + BuildConfig.VERSION_NAME +
            if (tv) m.tr("  ·  ↑ ↓ zum Scrollen", "  ·  ↑ ↓ to scroll") else "",
        onDismiss = dismiss,
        buttons = {
            ModernDialogPrimaryButton(if (!important) m.tr("Weiter", "Continue") else if (fromSettings) m.tr("Schließen", "Close") else m.tr("Verstanden", "Got it"),
                modifier = Modifier.focusRequester(ok).testTag(if (important) "dns-ok" else "news-ok").onPreviewKeyEvent { event ->
                    if (!tv || event.key !in listOf(Key.DirectionDown, Key.DirectionUp)) return@onPreviewKeyEvent false
                    val down = event.key == Key.DirectionDown
                    if (!down && scroll.value == 0) return@onPreviewKeyEvent false
                    if (event.type == KeyEventType.KeyDown) {
                        val step = (scroll.viewportSize * .7f).toInt()
                        scope.launch { scroll.animateScrollTo(scroll.value + if (down) step else -step) }
                    }
                    true
                }, onClick = dismiss)
        },
    ) {
        LaunchedEffect(Unit) {
            if (tv) {
                withFrameNanos { }
                ok.requestFocus()
            }
        }
        Column(
            Modifier.heightIn(max = if (tv) 210.dp else 300.dp).verticalScroll(scroll).testTag(if (important) "dns-list" else "news-list"),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (important) {
                Text(
                    m.tr("Um CINEKANO voll zu nutzen, empfehlen wir bei Verbindungsproblemen einen der folgenden DNS-Dienste. Verwende beide Adressen desselben Anbieters.",
                        "To get the most out of CINEKANO, we recommend trying one of these DNS services if you have connection issues. Use both addresses from the same provider."),
                    color = Color.White, fontSize = 14.sp, lineHeight = 19.sp,
                )
                DnsProvider(m, "Google DNS", "8.8.8.8", "8.8.4.4")
                DnsProvider(m, "Cloudflare DNS", "1.1.1.1", "1.0.0.1")
                Text(m.tr("Optional. Die App ändert deine Netzwerkeinstellungen nicht.",
                    "Optional. The app does not change your network settings."),
                    color = Color.LightGray, fontSize = 13.sp, lineHeight = 18.sp)
                return@Column
            }
            NewsSection(
                m.tr("Neue Sprachen für Untertitel verfügbar", "New subtitle languages available"),
                m.tr("Zusätzliche Untertitel können etwas Ladezeit brauchen. Welche Sprachen verfügbar sind, hängt vom Titel und von der Folge ab.",
                    "Additional subtitles may take a little time to load. Available languages vary by title and episode."),
                m.tr("Wähle Synchronfassungen und Untertitel im Sprachdialog. Gespeicherte Sprachflaggen stehen beim erneuten Öffnen der Titelseite bereit.",
                    "Choose dubbed audio and subtitles in the language dialog. Saved language flags are shown when you reopen a title page."),
            )
            NewsSection(
                m.tr("Katalog und Titelseiten", "Catalogue and title pages"),
                m.tr("Staffeln, Filme, Specials und Bonusfolgen stehen auf einer gemeinsamen Anime-Titelseite. Die Suche blendet doppelte Titel aus.",
                    "Seasons, movies, specials and bonus episodes share one anime title page. Search hides duplicate titles."),
                m.tr("Aktuelle und kommende Anime-Saisons haben anklickbare Titelseiten. Watchlist und Abo sind auch vor der ersten Folge verfügbar.",
                    "Current and upcoming anime seasons have browsable title pages. Watchlists and follows are available before the first episode."),
                m.tr("Titelkarten zeigen Bewertungen in der App-Farbe und Folgenzahlen. Fehlende Folgenzahlen werden aus den verfügbaren Staffeln ermittelt.",
                    "Title cards show ratings in the app theme and episode totals. Missing totals are counted from available seasons."),
            )
            NewsSection(
                m.tr("Darstellung und Einstellungen", "Appearance and settings"),
                m.tr("Neue Farbschemata und vier zusätzliche App-Sprachen. Beschreibungen folgen der gewählten App-Sprache, soweit eine Übersetzung verfügbar ist.",
                    "New colour themes and four additional app languages. Descriptions follow your app language when a translation is available."),
                m.tr("Geladene Poster werden wiederverwendet. Weiterschauen zeigt keine Bewertungsabzeichen.",
                    "Loaded posters are reused. Continue watching hides rating badges."),
                m.tr("Die Serien-Anmeldung bleibt beim erneuten Öffnen der App erhalten, solange die Sitzung gültig ist.",
                    "Your series sign-in is restored when you reopen the app while the session is valid."),
            )
            if (tv) {
                NewsSection(
                    m.tr("Bedienung am TV", "Using the TV app"),
                    m.tr("Öffne Staffelfolgen direkt im Player. Die Liste startet bei der ersten ungesehenen Folge und zeigt die Beschreibung zur aktuellen Auswahl.",
                        "Open the season's episodes directly in the player. The list starts at the first unwatched episode and shows the focused episode's summary."),
                    m.tr("Die Sprachauswahl markiert die aktive Spur und überspringt Überschriften. Der Saisonpfeil führt mit der Pfeiltaste nach oben zum ersten Poster der Top 10.",
                        "The language picker marks the active track and skips headings. Pressing Up on the season arrow focuses the first Top 10 poster."),
                    m.tr("Lange Titel scrollen bei Fokus in Weiterschauen. Update-Dialoge fokussieren die Hauptaktion und der manuelle Prüfdialog lässt sich mit dem Steuerkreuz bedienen.",
                        "Long Continue watching titles scroll on focus. Update dialogs focus the primary action, and the directional pad controls manual verification."),
                )
            } else {
                NewsSection(
                    m.tr("Bedienung auf Android", "Using Android"),
                    m.tr("Die Videoseite hat eine kompakte Sprachauswahl und zeigt die aktive Folge mit einem leuchtenden Punkt.",
                        "The video page has a compact language menu and a glowing dot that marks the active episode."),
                )
            }
        }
    }
}

@Composable
private fun NewsSection(title: String, vararg entries: String) {
    Text(title, color = Ocean, fontSize = 16.sp, fontWeight = FontWeight.Bold)
    entries.forEach { Text(it, color = Color.White, fontSize = 14.sp, lineHeight = 19.sp) }
}

@Composable
private fun DnsProvider(m: PhoneModel, name: String, primary: String, secondary: String) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(name, color = Ocean, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(m.tr("Primär", "Primary") to primary, m.tr("Sekundär", "Secondary") to secondary)
                .forEach { (label, address) ->
                    Column(Modifier.weight(1f)) {
                        Text(label, color = Color.LightGray, fontSize = 13.sp)
                        Text(address, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
        }
    }
}
