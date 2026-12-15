package de.defcell.cinekano

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.annotation.*

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = CinekanoApp::class, qualifiers = "w411dp-h891dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
class PhoneComposeTest {
    @get:Rule val compose = createComposeRule()
    private lateinit var model: PhoneModel
    private lateinit var root: android.view.View

    private fun start() {
        val app = RuntimeEnvironment.getApplication()
        PhoneFixture().install(app)
        model = PhoneModel(app)
        model.navigate("home")
        awaitPhone { !model.busy }
        compose.setContent {
            root = androidx.compose.ui.platform.LocalView.current.rootView
            CinekanoPhone(model, { _, _, _, _, _ -> }, {})
        }
    }

    private fun capture(name: String) {
        compose.waitForIdle()
        val image =
            android.graphics.Bitmap.createBitmap(
                root.width,
                root.height,
                android.graphics.Bitmap.Config.ARGB_8888,
            )
        compose.runOnIdle { root.draw(android.graphics.Canvas(image)) }
        java.io.File("/tmp/cinekano-$name.png").outputStream().use {
            image.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    @Test
    fun nativeMovieAndSeriesCataloguesHaveSearchAndSharedHeader() {
        start()
        capture("dashboard")
        compose.onNodeWithTag("categories").performClick()
        compose.onNodeWithTag("category-movies").performClick()
        awaitPhone { !model.busy }
        compose.waitForIdle()
        assertEquals("Ocean Film", model.home!!.featured().first().title())
        compose.onNodeWithText("Coming soon").assertDoesNotExist()
        compose.onNodeWithTag("nav-library").assertExists()
        compose.onNodeWithContentDescription("Suche").performClick()
        awaitPhone { !model.searchLoading }
        compose.waitForIdle()
        compose.onNodeWithText("Ocean Film").assertExists()
        capture("suggestions")
        compose.onNodeWithTag("nav-movies").performClick()
        awaitPhone { !model.busy }
        compose.onNodeWithTag("categories").performClick()
        compose.onNodeWithTag("category-series").performClick()
        awaitPhone { !model.busy }
        compose.waitForIdle()
        assertEquals("Ocean Series", model.home!!.featured().first().title())
        compose.onNodeWithTag("nav-account").performClick()
        compose.onNodeWithText("Ocean · OLED").assertDoesNotExist()
        compose.onNodeWithText("Farbschema").assertExists()
        compose.onNodeWithTag("login-password").assertDoesNotExist()
    }

    @Test
    fun searchAndGuestWatchlistShowAnimeTitlesAndNoProviderSelector() {
        start()
        compose.onNodeWithContentDescription("Suche").performClick()
        awaitPhone { !model.busy }
        compose.waitForIdle()
        compose.onNodeWithTag("anime-search").performTextInput("Ocean")
        compose.waitUntil(5000) { model.matches.isNotEmpty() }
        capture("search")
        compose.onNodeWithText("Ocean Adventure").assertExists()
        compose.onNodeWithText("Ocean Adventure").performClick()
        awaitPhone { model.detail != null }
        compose.waitForIdle()
        capture("detail")
        compose.onNodeWithTag("phone-content").performScrollToNode(hasText("Staffel 1"))
        compose.onNodeWithText("Staffel 1").performClick()
        compose.onNodeWithText("The Beginning", substring = true).assertExists()
        capture("season")
        compose.onNodeWithContentDescription("Zurück").performClick()
        compose.onNodeWithTag("phone-content").performScrollToNode(hasText("Staffeln"))
        compose.onNodeWithContentDescription("Watchlist").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Gemerkt").assertExists()
        compose.onNodeWithText("VOE", substring = true).assertDoesNotExist()
        compose.onNodeWithContentDescription("Zurück").performClick()
        awaitPhone { !model.busy }
        compose.onNodeWithTag("nav-library").performClick()
        capture("library")
        compose.onNodeWithText("Ocean Adventure").assertExists()
    }

    @Test
    fun highlightsSwipeWithoutArrowButtonsOrNumericCounter() {
        start()
        val first = model.home!!.featured().first()
        val second =
            de.defcell.cinekano.core.Models.Anime(
                first.url() + "-second",
                "Second highlight",
                "",
                "",
                "",
                "",
            )
        model.site.javaClass.getDeclaredField("home").apply {
            isAccessible = true
            set(
                model.site,
                de.defcell.cinekano.core.Models.Home(listOf(first, second), emptyList()),
            )
        }
        model.navigate("home")
        awaitPhone { !model.busy }
        compose.waitForIdle()
        compose.onNodeWithTag("highlight-pager").performTouchInput {
            swipeLeft(startX = width * .90f, endX = width * .20f, durationMillis = 700)
        }
        compose.mainClock.advanceTimeBy(1100)
        compose.waitForIdle()
        assertEquals(1, model.heroIndex)
        compose.onNodeWithText("IM SPOTLIGHT").assertDoesNotExist()
        compose.onNodeWithText("1 / 2").assertDoesNotExist()
    }

    @Test
    fun accountSheetRoutesToAnimeServicesAndLogin() {
        start()
        compose.onNodeWithContentDescription("Profil").performClick()
        compose.onNodeWithText("Benachrichtigungen").assertExists()
        compose.onNodeWithText("Kalender").assertExists()
        compose.onNodeWithText("Konto").performClick()
        compose.onNodeWithText("Konto verbinden").performClick()
        compose.onNodeWithTag("login-password").assertExists()
        compose.onNodeWithTag("login-email").assertExists()
        capture("login")
    }

    @Test
    fun changingAppLanguageTranslatesNavigation() {
        start()
        compose.onNodeWithTag("nav-account").performClick()
        capture("settings")
        compose.onNodeWithText("Sprache").performScrollTo().performClick()
        compose.onNodeWithText("English").performClick()
        compose.onNodeWithTag("nav-account").assertTextContains("Settings")
        assertTrue(model.en)
    }

    @Test
    fun smartphoneThemeSelectionPersistsAndUpdatesTheScreen() {
        start()
        compose.onNodeWithTag("nav-account").performClick()
        compose.onNodeWithText("Farbschema").performScrollTo().performClick()
        compose.onNodeWithText("Green").performScrollTo().performClick()
        assertEquals(PhoneBrand.GREEN, model.phoneBrand)
        assertEquals(PhoneBrand.GREEN, PhoneBrand.read(RuntimeEnvironment.getApplication()))
        compose.onNodeWithText("Green").assertExists()
    }

    @Test
    fun publicCollectionCanBeStarredAndReopenedFromLists() {
        start()
        compose.onNodeWithTag("nav-library").performClick()
        compose.onNodeWithText("Öffentliche Sammlungen").performScrollTo().performClick()
        awaitPhone { !model.community.loading }
        compose.onNodeWithContentDescription("Als Favorit speichern").performClick()
        capture("community")
        compose.onNodeWithContentDescription("Zurück").performClick()
        compose.onNodeWithText("Gespeicherte Sammlungen").performScrollTo().performClick()
        compose.onNodeWithText("Ocean Picks").performClick()
        awaitPhone { !model.community.loading }
        compose.onNodeWithText("Ocean").assertExists()
        compose.onNodeWithContentDescription("Aus Favoriten entfernen").performClick()
        assertTrue(model.community.saved.isEmpty())
    }

    @Test
    fun discoverShowsProfileAndSwitchesToLocalLists() {
        start()
        compose.onNodeWithTag("nav-discover").performClick()
        awaitPhone { !model.busy }
        compose.onNodeWithContentDescription("Profil").assertExists()
        compose.onNodeWithText("Favoriten").performClick()
        compose.onNodeWithText("Watchlist").assertExists()
        capture("discover")
    }

    @Test
    fun qualityDialogUsesSelectedEntry() {
        val picker = TrackPicker()
        var choice = -1
        picker.show(false, listOf("Auto", "Test quality"), 0) { choice = it }
        compose.setContent { picker.Content(true) }
        compose.onNodeWithText("Test quality").performClick()
        assertEquals(1, choice)
        compose.onNodeWithText("Test quality").assertDoesNotExist()
    }
}
