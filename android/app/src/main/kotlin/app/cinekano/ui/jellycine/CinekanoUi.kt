package app.cinekano

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

@Composable
internal fun CinekanoPhone(
    m: PhoneModel,
    play: PlayEpisode,
    updates: () -> Unit,
    updateDialog: @Composable () -> Unit = {},
) {
    val context = LocalContext.current
    CinekanoTheme(m.phoneBrand) {
        Surface(
            color = MaterialTheme.colorScheme.background,
            modifier = Modifier.fillMaxSize().imePadding(),
        ) {
            CinekanoDashboardShell(m) {
                Box(Modifier.fillMaxSize().background(Color.Black)) {
                    key(m.route, m.media, m.seasonScreen?.url) {
                        when (m.route) {
                            "home",
                            "movies",
                            "series",
                            "discover" -> Dashboard(m, play, m.route == "discover")
                            "search" -> SearchContainer(m)
                            else -> {
                                val isTv = tvUi
                                val nested = m.route !in listOf("account", "library")
                                val backFocus = remember { FocusRequester() }
                                if (isTv && nested) LaunchedEffect(Unit) { backFocus.requestFocus() }
                                val inset =
                                    WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
                                LazyColumn(
                                    Modifier.fillMaxSize().testTag("phone-content"),
                                    contentPadding = PaddingValues(
                                        top = if (isTv) 8.dp
                                        else if (m.route == "detail" && !m.busy && m.failure == null) 0.dp
                                        else inset + if (nested) 64.dp else 16.dp,
                                        bottom = if (isTv) 24.dp else 124.dp,
                                    ),
                                ) {
                                    if (isTv && nested) item(key = "tv-back") {
                                        Box(Modifier.padding(start = 16.dp, bottom = 6.dp)) {
                                            RoundIcon(
                                                "back",
                                                m.tr("Zurück", "Back"),
                                                Modifier.focusRequester(backFocus).testTag("tv-detail-back"),
                                            ) { m.back() }
                                        }
                                    }
                                    when {
                                        m.failure != null ->
                                            item {
                                                PagePadding {
                                                    Text(m.failure!!)
                                                    Action(m.tr("Erneut versuchen", "Try again")) {
                                                        m.refresh()
                                                    }
                                                }
                                            }
                                        m.busy ->
                                            item {
                                                CircularProgressIndicator(Modifier.padding(16.dp))
                                            }
                                        else ->
                                            when (m.route) {
                                                "detail" -> {
                                                    val season = m.seasonScreen
                                                    if (season != null)
                                                        seasonDetails(m, season, play)
                                                    else detail(m, play)
                                                }
                                                "listAll" -> listAll(m)
                                                "library" -> library(m)
                                                "localLibrary" -> localLibrary(m)
                                                "localListAll" -> localListAll(m)
                                                "collection" -> collection(m)
                                                "community" -> community(m)
                                                "calendar" -> calendar(m)
                                                "notifications" -> notifications(m, play)
                                                "shelf" -> {
                                                    heading(m.shelfTitle)
                                                    grid(
                                                        m.home
                                                            ?.shelves
                                                            ?.getOrNull(m.shelfIndex)
                                                            ?.items
                                                            .orEmpty(),
                                                        m,
                                                    )
                                                }
                                                "login",
                                                "aniworld" -> item { AniWorldAccount(m) }
                                                "account" ->
                                                    item { PagePadding { Settings(m, updates) } }
                                            }
                                    }
                                }
                                if (nested && !tvUi) {
                                    Box(Modifier.statusBarsPadding().padding(12.dp)) {
                                        RoundIcon("back", m.tr("Zurück", "Back")) { m.back() }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            PhoneDialogs(m)
            updateDialog()
            LaunchedEffect(m.notice) {
                if (m.notice.isNotBlank()) {
                    Toast.makeText(context, m.notice, Toast.LENGTH_LONG).show()
                    m.notice = ""
                }
            }
        }
    }
}

@Composable
private fun CinekanoDashboardShell(m: PhoneModel, content: @Composable BoxScope.() -> Unit) {
    if (tvUi) TvDashboardContainer(m, content)
    else DashboardContainer(m, content)
}
