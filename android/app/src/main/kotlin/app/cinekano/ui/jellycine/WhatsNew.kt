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
    private const val release = 38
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
        title = "What’s new?",
        subtitle = "CINEKANO " + BuildConfig.VERSION_NAME +
            if (tv) "  ·  ↑ ↓ to scroll" else "",
        onDismiss = dismiss,
        buttons = {
            ModernDialogPrimaryButton("Got it",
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
                    "TV playback and controls",
                    "Skip 10 seconds with Left or Right while the player controls are hidden.",
                    "Enable Autoplay to continue to the next episode. The player also offers a Stretch mode.",
                    "Holding OK to remove a title leaves the confirmation open after release.",
                    "In-app updates support signature verification on Android 9 and 10.",
                )
            } else {
                NewsSection(
                    "Player and language",
                    "The full-screen player now offers Original, Zoom, and Stretch.",
                    "More settings and messages follow your app language.",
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
