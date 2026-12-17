package app.cinekano

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal object ReleaseNews {
    private const val release = 30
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
    CinekanoDialogShell(
        title = m.tr("Was ist neu?", "What’s new?"),
        subtitle = "CINEKANO " + BuildConfig.VERSION_NAME,
        onDismiss = dismiss,
        buttons = {
            ModernDialogPrimaryButton(m.tr("Alles klar", "Got it"),
                modifier = Modifier.focusRequester(ok).testTag("news-ok"), onClick = dismiss)
        },
    ) {
        LaunchedEffect(Unit) {
            ReleaseNews.markSeen(m.app)
            if (tv) {
                withFrameNanos { }
                ok.requestFocus()
            }
        }
        val notes = listOf(
            m.tr("Unter Video-Einstellungen kannst du Sprache und Qualität vorwählen. Standard sind Deutsch und automatische Qualität.",
                "Choose audio and quality in Video settings. The defaults are German and automatic quality."),
            m.tr("Cover fliegen zur Detailseite und beim Zurückgehen wieder an ihren Platz.",
                "Covers expand into the detail page and fly back when you return."),
            if (tv) m.tr("Die Fernbedienung steuert die animierten Reihen und das Fünfer-Raster. Nach der Rückkehr liegt der Fokus wieder auf deinem Titel.",
                "Use the remote to browse animated rows and five-column grids. Focus returns to your title.")
            else m.tr("Im Raster kippen Cover beim Scrollen und Antippen. In Ruhe bleiben alle gleich hell. CINEKANO läuft jetzt ab Android 13.",
                "Grid covers tilt when scrolling and tapping. At rest they stay equally bright. Android 13 is now supported."),
            if (tv) m.tr("Das Intro startet mit Ton. In der Anmeldung öffnet OK die Tastatur.",
                "The intro plays with sound. Press OK to type when signing in.")
            else m.tr("Nach der AniWorld-Anmeldung findest du deinen Verlauf unter Entdecken → Gesehen.",
                "After signing in to AniWorld, find your history under Discover → Watched."),
            m.tr("„Alle Genres“ steht neben der Suche. Die Staffelansicht und der Player sind kompakter.",
                "All genres is next to search. Season pages and the player have more space."),
        )
        Column(Modifier.heightIn(max = if (tv) 210.dp else 300.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            notes.forEach { Text("•  $it", color = Color.White, fontSize = 14.sp, lineHeight = 19.sp) }
        }
    }
}
