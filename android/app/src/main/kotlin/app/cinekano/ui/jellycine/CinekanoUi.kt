package app.cinekano

import android.app.Activity
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun CinekanoPhone(
    m: PhoneModel,
    play: PlayEpisode,
    updates: () -> Unit,
    updateDialog: @Composable () -> Unit = {},
) {
    val context = LocalContext.current
    val focusMemory = remember(m.activeProfileId) { TvPageFocusMemory() }
    CinekanoTheme(m.phoneBrand) {
        Surface(
            color = MaterialTheme.colorScheme.background,
            modifier = Modifier.fillMaxSize().imePadding(),
        ) {
            if (m.activeProfile == null) {
                ProfileSetupScreen(
                    m = m,
                    editingProfile = null,
                    isOnboarding = true,
                )
            } else if (m.onboardingProfileChooser) {
                BackHandler {
                    if (!m.back()) {
                        (context as? Activity)?.finish()
                    }
                }
                Box(
                    Modifier.fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                        .windowInsetsPadding(WindowInsets.statusBars)
                ) {
                    when (m.route) {
                        "createProfile" -> {
                            Box(Modifier.fillMaxSize()) {
                                ProfileSetupScreen(
                                    m = m,
                                    editingProfile = null,
                                    isOnboarding = true,
                                    extraTopPadding = 56.dp,
                                    onCancel = { m.back() },
                                )
                                Box(Modifier.padding(top = 12.dp, start = 12.dp)) {
                                    RoundIcon("back", m.tr("Zurück", "Back")) { m.back() }
                                }
                            }
                        }
                        "editProfile" -> {
                            val target =
                                m.editingProfileId?.let { id ->
                                    m.profiles.firstOrNull { it.id == id }
                                } ?: m.activeProfile
                            Box(Modifier.fillMaxSize()) {
                                ProfileSetupScreen(
                                    m = m,
                                    editingProfile = target,
                                    isOnboarding = false,
                                    extraTopPadding = 56.dp,
                                    onCancel = { m.back() },
                                )
                                Box(Modifier.padding(top = 12.dp, start = 12.dp)) {
                                    RoundIcon("back", m.tr("Zurück", "Back")) { m.back() }
                                }
                            }
                        }
                        else -> {
                            ProfilesManagementScreen(
                                m = m,
                                isOnboardingChooser = true,
                            )
                        }
                    }
                }
            } else {
                CompositionLocalProvider(LocalTvFocusMemory provides focusMemory) {
                    FlightPages(m) { route ->
                        CinekanoDashboardShell(m) {
                            val isTv = tvUi
                            val showPinnedBar = !isTv && route != "account"
                            val statusInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
                            val pinnedBarHeight = statusInset + 64.dp
                            var showProfileMenu by remember { mutableStateOf(false) }
                            val titleNavigation = if (isTv) remember { TvTitleNavigation() } else null
                            Box(
                                Modifier.fillMaxSize().onPreviewKeyEvent { event ->
                                    titleNavigation?.record(event)
                                    if (event.type == KeyEventType.KeyDown) focusMemory.cancel()
                                    false
                                }
                            ) {
                                val scrollSpec = LocalBringIntoViewSpec.current
                                CompositionLocalProvider(
                                    LocalTvTitleNavigation provides titleNavigation,
                                    LocalBringIntoViewSpec provides if (isTv && route == "detail") TvDetailScrollSpec else scrollSpec,
                                ) {
                                    val pages = rememberSaveableStateHolder()
                                    val page = "${m.activeProfileId}:${m.media}:${route}"
                                    pages.SaveableStateProvider(page) {
                                        if (route == "detail") {
                                            m.seasonScreen?.let { SeasonPickerDialog(m, it, play) }
                                        }
                                        when (route) {
                                            "home",
                                            "movies",
                                            "series",
                                            "discover" -> Dashboard(m, play, route == "discover")
                                            "search" -> SearchContainer(m)
                                            "profiles",
                                            "createProfile",
                                            "editProfile" -> {
                                                val extraTop = if (isTv) 64.dp else pinnedBarHeight + 52.dp
                                                Box(Modifier.fillMaxSize()) {
                                                    when (route) {
                                                        "profiles" -> ProfilesManagementScreen(m, extraTopPadding = extraTop)
                                                        "createProfile" ->
                                                            ProfileSetupScreen(
                                                                m = m,
                                                                editingProfile = null,
                                                                isOnboarding = false,
                                                                extraTopPadding = extraTop,
                                                                onCancel = { m.back() },
                                                            )
                                                        else -> {
                                                            val target =
                                                                m.editingProfileId?.let { id ->
                                                                    m.profiles.firstOrNull { it.id == id }
                                                                } ?: m.activeProfile
                                                            ProfileSetupScreen(
                                                                m = m,
                                                                editingProfile = target,
                                                                isOnboarding = false,
                                                                extraTopPadding = extraTop,
                                                                onCancel = { m.back() },
                                                            )
                                                        }
                                                    }
                                                    Box(
                                                        Modifier.then(
                                                            if (isTv) Modifier.padding(16.dp)
                                                            else Modifier.padding(top = pinnedBarHeight + 4.dp, start = 12.dp)
                                                        )
                                                    ) {
                                                        RoundIcon("back", m.tr("Zurück", "Back")) { m.back() }
                                                    }
                                                }
                                            }
                                            else -> {
                                            val nested = route !in listOf("account", "library")
                                            val backFocus = remember { FocusRequester() }
                                            val playFocus = remember { FocusRequester() }
                                            val titleHeader = isTv && route == "detail" &&
                                                !m.busy && m.failure == null && m.detail != null
                                            val tvBack: @Composable () -> Unit = {
                                                LaunchedEffect(backFocus) {
                                                    withFrameNanos { }
                                                    // A title page opens on its play button, back is the fallback
                                                    // when there is nothing to play.
                                                    val onPlay = titleHeader &&
                                                        runCatching { playFocus.requestFocus() }.getOrDefault(false)
                                                    if (!onPlay) backFocus.requestFocus()
                                                }
                                                RoundIcon(
                                                    "back",
                                                    m.tr("Zurück", "Back"),
                                                    Modifier.focusRequester(backFocus).testTag("tv-detail-back"),
                                                ) { m.back() }
                                            }
                                            LazyColumn(
                                                Modifier.fillMaxSize().testTag("phone-content"),
                                                state = LocalDetailList.current ?: androidx.compose.foundation.lazy.rememberLazyListState(),
                                                    contentPadding = PaddingValues(
                                                    top = when {
                                                        titleHeader -> 0.dp
                                                        isTv -> 8.dp
                                                        route == "detail" && m.seasonScreen == null &&
                                                            !m.busy && m.failure == null -> 0.dp
                                                        route == "account" -> statusInset + 16.dp
                                                        nested -> pinnedBarHeight + 56.dp
                                                        else -> pinnedBarHeight + 4.dp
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
                                                                detail(m, play, if (titleHeader) tvBack else null, playFocus)
                                                            }
                                                            "listAll" -> listAll(m, isTv)
                                                            "library" -> library(m)
                                                            "localLibrary" -> localLibrary(m)
                                                            "localListAll" -> localListAll(m)
                                                            "collection" -> collection(m)
                                                            "community" -> community(m, isTv)
                                                            "calendar" -> calendar(m, play)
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
                                                            "seriesAccount" -> item { SeriesAccountScreen(m) }
                                                            "account" ->
                                                                item { PagePadding { Settings(m, updates) } }
                                                        }
                                                }
                                            }
                                            if (nested && !isTv) {
                                                Box(Modifier.padding(top = pinnedBarHeight + 4.dp, start = 12.dp)) {
                                                    RoundIcon("back", m.tr("Zurück", "Back")) { m.back() }
                                                }
                                            }
                                            }
                                        }
                                    }
                                }
                                if (showPinnedBar) {
                                    PinnedTopBar(
                                        m = m,
                                        onOpenProfileMenu = { showProfileMenu = true },
                                        modifier = Modifier.align(Alignment.TopStart).zIndex(20f),
                                    )
                                }
                            }
                            if (showProfileMenu) {
                                AccountOverview(m) { showProfileMenu = false }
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

@OptIn(ExperimentalFoundationApi::class)
private object TvDetailScrollSpec : BringIntoViewSpec {
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float {
        val end = offset + size
        return when {
            offset < 0 && end <= containerSize -> offset
            end > containerSize && offset >= 0 -> end - containerSize
            else -> 0f
        }
    }
}
