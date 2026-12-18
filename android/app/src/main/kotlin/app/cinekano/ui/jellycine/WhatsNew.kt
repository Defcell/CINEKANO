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
    private const val release = 37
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
internal fun WhatsNew(m: PhoneModel, dismiss: () -> Unit) {
    val tv = tvUi
    val ok = remember { FocusRequester() }
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    CinekanoDialogShell(
        title = m.tr("Was ist neu?", "What’s new?"),
        subtitle = "CINEKANO " + BuildConfig.VERSION_NAME +
            if (tv) m.tr("  ·  ↑ ↓ zum Blättern", "  ·  ↑ ↓ to scroll") else "",
        onDismiss = dismiss,
        buttons = {
            ModernDialogPrimaryButton(m.tr("Verstanden", "Got it"),
                modifier = Modifier.focusRequester(ok).testTag("news-ok").onPreviewKeyEvent { event ->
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
            ReleaseNews.markSeen(m.app)
            if (tv) {
                withFrameNanos { }
                ok.requestFocus()
            }
        }
        Column(
            Modifier.heightIn(max = if (tv) 210.dp else 300.dp).verticalScroll(scroll).testTag("news-list"),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (tv) {
                NewsSection(
                    m.tr("TV-Hotfix", "TV hotfix"),
                    m.tr(
                        "Play/Pause auf der Fernbedienung steuert die Wiedergabe direkt. Zurück blendet erst die Steuerung aus und verlässt dann den Player.",
                        "Remote Play/Pause controls playback directly. Back hides the controls before leaving the player.",
                    ),
                    m.tr(
                        "Titelseiten öffnen mit Fokus auf Abspielen oder Fortsetzen, wenn eine Wiedergabe möglich ist.",
                        "Title pages open with Play or Resume focused when playback is available.",
                    ),
                    m.tr(
                        "Mit „Karten neigen“ in den Einstellungen bleiben alle Reihen und Raster im aktuellen Profil gerade.",
                        "Turn off Tilt cards in Settings for all rows and grids in the current profile.",
                    ),
                )
            } else {
                NewsSection(
                    "Hotfix",
                    m.tr("Diese Version enthält Korrekturen für die TV-Ausgabe.", "This release includes fixes for the TV edition."),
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
