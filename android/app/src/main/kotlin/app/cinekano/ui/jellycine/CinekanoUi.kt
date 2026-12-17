package app.cinekano

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.onPreviewKeyEvent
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
            FlightPages(m) { route ->
                CinekanoDashboardShell(m) {
                    val titleNavigation = if (tvUi) remember { TvTitleNavigation() } else null
                    Box(
                        Modifier.fillMaxSize().onPreviewKeyEvent { event ->
                            titleNavigation?.record(event)
                            false
                        }
                    ) {
                        CompositionLocalProvider(LocalTvTitleNavigation provides titleNavigation) {
                            val pages = rememberSaveableStateHolder()
                            val page = "${m.media}:${route}:${route == "detail" && m.seasonScreen != null}"
                            pages.SaveableStateProvider(page) {
                                when (route) {
                                    "home",
                                    "movies",
                                    "series",
                                    "discover" -> Dashboard(m, play, route == "discover")
                                    "search" -> SearchContainer(m)
                                    else -> {
                                        val isTv = tvUi
                                        val nested = route !in listOf("account", "library")
                                        val backFocus = remember { FocusRequester() }
                                        val titleHeader = isTv && route == "detail" &&
                                            m.seasonScreen == null && !m.busy && m.failure == null && m.detail != null
                                        val tvBack: @Composable () -> Unit = {
                                            LaunchedEffect(backFocus) {
                                                withFrameNanos { }
                                                backFocus.requestFocus()
                                            }
                                            RoundIcon(
                                                "back",
                                                m.tr("Zurück", "Back"),
                                                Modifier.focusRequester(backFocus).testTag("tv-detail-back"),
                                            ) { m.back() }
                                        }
                                        val inset =
                                            WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
                                        LazyColumn(
                                            Modifier.fillMaxSize().testTag("phone-content"),
                                            state = LocalDetailList.current ?: androidx.compose.foundation.lazy.rememberLazyListState(),
                                                contentPadding = PaddingValues(
                                                top = when {
                                                    titleHeader -> 0.dp
                                                    isTv -> 8.dp
                                                    route == "detail" && m.seasonScreen == null &&
                                                        !m.busy && m.failure == null -> 0.dp
                                                    else -> inset + if (nested) 64.dp else 16.dp
                                                },
                                                bottom = if (isTv) 24.dp else 124.dp,
                                            ),
                                        ) {
                                            if (isTv && nested && !titleHeader) item(key = "tv-back") {
                                                Box(Modifier.padding(start = 16.dp, bottom = 6.dp)) { tvBack() }
                                            }
                                            when {
                                                m.failure != null && route == m.route ->
                                                    item {
                                                        PagePadding {
                                                            Text(m.failure!!)
                                                            Action(m.tr("Erneut versuchen", "Try again")) {
                                                                m.refresh()
                                                            }
                                                        }
                                                    }
                                                m.busy && route == m.route ->
                                                    item {
                                                        CircularProgressIndicator(Modifier.padding(16.dp))
                                                    }
                                                else ->
                                                    when (route) {
                                                        "detail" -> {
                                                            val season = m.seasonScreen
                                                            if (season != null)
                                                                seasonDetails(m, season, play)
                                                            else detail(m, play, if (titleHeader) tvBack else null)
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
                                                            TitelRaster(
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
