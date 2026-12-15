package de.defcell.cinekano

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

@Composable
internal fun CinekanoPhone(m: PhoneModel, play: PlayEpisode, updates: () -> Unit) {
    val context = LocalContext.current
    CinekanoTheme(m.phoneBrand) {
        Surface(
            color = MaterialTheme.colorScheme.background,
            modifier = Modifier.fillMaxSize().imePadding(),
        ) {
            CinekanoDashboardShell(m) {
                val pageBackground =
                    if (tvUi)
                        Modifier.background(
                            Brush.verticalGradient(listOf(Color(0xff202d38), TvBackground))
                        )
                    else Modifier.background(
                        Brush.verticalGradient(listOf(Color(m.phoneBrand.top), Color(m.phoneBrand.background)))
                    )
                Box(Modifier.fillMaxSize().then(pageBackground)) {
                    key(m.route, m.media, m.seasonScreen?.url()) {
                        when (m.route) {
                            "home",
                            "movies",
                            "series",
                            "discover" -> Dashboard(m, play, m.route == "discover")
                            "search" -> SearchContainer(m)
                            else -> {
                                val nested = m.route !in listOf("account", "library")
                                val inset =
                                    WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
                                LazyColumn(
                                    Modifier.fillMaxSize().testTag("phone-content"),
                                    contentPadding =
                                        PaddingValues(
                                            top =
                                                if (
                                                    m.route == "detail" &&
                                                        !m.busy &&
                                                        m.failure == null
                                                )
                                                    0.dp
                                                else inset + if (nested) 64.dp else 16.dp,
                                            bottom =
                                                if (BuildConfig.FLAVOR == "tv") 24.dp else 124.dp,
                                        ),
                                ) {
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
                                                "collection" -> collection(m)
                                                "community" -> community(m)
                                                "calendar" -> calendar(m)
                                                "notifications" -> notifications(m, play)
                                                "shelf" -> {
                                                    heading(m.shelfTitle)
                                                    grid(
                                                        m.home
                                                            ?.shelves()
                                                            ?.getOrNull(m.shelfIndex)
                                                            ?.items()
                                                            .orEmpty(),
                                                        m,
                                                    )
                                                }
                                                "login" -> item { LoginForm(m) }
                                                "account" ->
                                                    item { PagePadding { Settings(m, updates) } }
                                            }
                                    }
                                }
                                if (nested)
                                    Box(Modifier.statusBarsPadding().padding(12.dp)) {
                                        RoundIcon("back", m.tr("Zurück", "Back")) { m.back() }
                                    }
                            }
                        }
                    }
                }
            }
            PhoneDialogs(m)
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
    if (BuildConfig.FLAVOR == "tv") TvDashboardContainer(m, content)
    else DashboardContainer(m, content)
}
