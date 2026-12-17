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
    private const val release = 31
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
            NewsSection(
                "Calendar & Discover",
                "Anime and series now have separate calendars in Discover. Filter by All, Today, Tomorrow or a specific day.",
                "Episode cards show artwork, episode details, time and availability. Flags, 🎙️ and 💬 indicate audio and subtitles when known.",
                "Calendars follow the app language. Choose Watched to see your history or use the random button to open a surprise title.",
            )
            NewsSection(
                "Home & lists",
                "Trending ranks the top 10 anime and series and the top 16 movies, even with English account headings. New arrivals appear under New on CINEKANO.",
                "Your watchlist and subscriptions appear near the top of Home without duplicate provider rows. After sign-in, My List shows your account lists. Your local lists remain accessible separately.",
                "Hold a title in Continue watching and confirm to remove it. On phones, this row is hidden on the anime home page after signing in to AniWorld. Find your history under Discover → Watched.",
            )
            NewsSection(
                "Collections & account",
                "Save your own or public collections as favorites. In Settings → Collections on home, add or remove them separately for anime and series.",
                "Settings are the same across all catalogs. AniWorld opens sign-in or account management. SerienStream sign-in is coming soon.",
                "Signing in returns you to Settings. Invalid credentials show an error. On TV, press OK to type your email or password.",
            )
            NewsSection(
                "Covers, search & details",
                "Covers expand into the detail page and fly back when you return. All genres sits next to search. Season pages leave more room for episodes.",
                "On phones, rows stay evenly lit. In three-column grids, covers tilt with your scrolling speed. Tap a title and nearby covers lean toward it.",
                "On TV, use the remote to browse animated rows and five-column grids. Focus follows the cover back. The top three ranks are red and the rest silver.",
                "Highlights, cards and details use available year, rating, runtime and genres from TMDB and Watchmode. Matching now handles differences in season years better.",
            )
            NewsSection(
                "Video settings & player",
                "In Settings → Video settings, choose German or English audio and your preferred resolution. The defaults are German and automatic quality. Availability depends on the stream.",
                "Playback and seek controls stay centered even on the first and last episodes. The info button has been removed.",
            )
            NewsSection(
                "Design & system",
                "The wordmark sits beside the profile. Accounts, languages, collections and color themes with previews share a consistent dialog layout.",
                "System & Info groups refresh, update checks, artwork credits and licenses. This overview appears once after updating.",
                "Phones are supported from Android 13. The TV app starts with a sound intro. Both versions support ARM32 and ARM64.",
            )
        }
    }
}

@Composable
private fun NewsSection(title: String, vararg entries: String) {
    Text(title, color = Ocean, fontSize = 16.sp, fontWeight = FontWeight.Bold)
    entries.forEach { Text(it, color = Color.White, fontSize = 14.sp, lineHeight = 19.sp) }
}
