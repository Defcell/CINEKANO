package de.defcell.cinekano

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.annotation.*

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35],application=CinekanoApp::class,qualifiers="w960dp-h540dp-land-television-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
class TvRemoteFocusTest {
    @get:Rule val compose=createComposeRule()
    @Test fun remoteCenterKeyOpensTheFocusedCatalogue(){
        val app=RuntimeEnvironment.getApplication();PhoneFixture().install(app)
        val model=PhoneModel(app);model.navigate("home");awaitPhone{!model.busy}
        androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        compose.setContent{CinekanoPhone(model,{_,_,_,_,_->},{})}
        val home = compose.onNodeWithTag("nav-home")
        home.performSemanticsAction(SemanticsActions.RequestFocus) { it() }
        home.assertIsFocused()
        home.performKeyInput { pressKey(Key.DirectionRight) }
        home.assertIsNotFocused()
        val movies=compose.onNodeWithTag("tv-category-movies")
        movies.performSemanticsAction(SemanticsActions.RequestFocus){it()}
        movies.assertIsFocused()
        movies.performKeyInput{pressKey(Key.DirectionCenter)}
        awaitPhone{model.media=="movies"&&!model.busy};compose.waitForIdle()
        assertEquals("Ocean Film",model.home!!.featured().first().title())
    }
}
