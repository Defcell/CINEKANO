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
    private const val release = 50
    private const val edition = 4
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
                m.tr("Wiedergabe und Menüs", "Playback and menus"),
                m.tr("Jedes Profil startet im zuletzt geöffneten Bereich (Anime, Serien oder Filme).",
                    "Each profile opens in its last used section (Anime, Series or Movies)."),
                m.tr("Die App liest den Verlauf für „Weiterschauen“ seltener ein und speichert den Wiedergabestand mit weniger Aufwand.",
                    "Continue watching reads your history less often, and saving progress takes less work."),
                m.tr("Sprache, Untertitel und Videoqualität haben jetzt ein einheitliches Auswahlfenster.",
                    "Audio, subtitles and video quality now share the same menu layout."),
            )
            if (tv) {
                NewsSection(
                    m.tr("Fernbedienung", "Remote control"),
                    m.tr("Beim Öffnen einer Staffel ist die erste verfügbare, ungesehene Folge ausgewählt. Sind alle gesehen, startet die Auswahl bei der ersten verfügbaren Folge.",
                        "The season menu selects the first available episode you haven’t watched. If you’ve seen them all, it selects the first available episode."),
                    m.tr("Neben der Folgenliste siehst du die Beschreibung der ausgewählten Folge, wenn sie verfügbar ist.",
                        "When available, a summary of the highlighted episode appears beside the episode list."),
                    m.tr("Update-Dialoge wählen die Hauptaktion vor, zum Beispiel „OK“, wenn die App aktuell ist.",
                        "Update dialogs focus the main action, such as “OK” when the app is up to date."),
                    m.tr("Vom Pfeil der kommenden Saison führt ↑ zum ersten Poster in „Neu bei CINEKANO“.",
                        "Press Up on the upcoming season’s arrow to focus the first poster in “New on CINEKANO”."),
                    m.tr("Kompaktere Fenster und Menüs. Lange Hinweise lassen sich mit den Pfeiltasten lesen.",
                        "More compact menus and dialogs. Use Up and Down to scroll through longer messages."),
                )
            } else {
                NewsSection(
                    m.tr("Android und Tablets", "Android phones and tablets"),
                    m.tr("Große Titelraster bereiten nur die benötigten Reihen vor.",
                        "Large grids prepare rows as they come into view."),
                    m.tr("Die Smartphone-App unterstützt jetzt Android 9 und neuer.",
                        "The phone app now supports Android 9 and later."),
                    m.tr("Das animierte Intro füllt auch im Querformat den Bildschirm.",
                        "The animated intro now fills the screen in landscape too."),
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
