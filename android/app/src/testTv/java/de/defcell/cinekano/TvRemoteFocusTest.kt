package de.defcell.cinekano

import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import de.defcell.cinekano.ui.jellycine.AnimatedCard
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

    @Test
    fun horizontalMediaCardsFollowRemoteFocus() {
        androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        compose.setContent {
            LazyRow(Modifier.width(250.dp)) {
                items(8) { index ->
                    AnimatedCard(modifier = Modifier.width(100.dp).testTag("card-$index")) {
                        Text("Title $index")
                    }
                }
            }
        }
        compose.onNodeWithTag("card-0").performSemanticsAction(SemanticsActions.RequestFocus) { it() }
        repeat(5) { index ->
            compose.onNodeWithTag("card-$index").assertIsFocused()
                .performKeyInput { pressKey(Key.DirectionRight) }
        }
        compose.onNodeWithTag("card-5").assertIsFocused().assertIsDisplayed()
            .performKeyInput { pressKey(Key.DirectionLeft) }
        compose.onNodeWithTag("card-4").assertIsFocused()
    }

    @Test
    fun detailBackButtonCanMoveDownIntoContent() {
        val app = RuntimeEnvironment.getApplication()
        PhoneFixture().install(app)
        val model = PhoneModel(app)
        model.navigate("home")
        awaitPhone { !model.busy }
        model.openDetail(model.home!!.featured().first().url())
        awaitPhone { !model.busy && model.detail != null }
        androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        compose.setContent { CinekanoPhone(model, { _, _, _, _, _ -> }, {}) }
        val back = compose.onNodeWithTag("tv-detail-back")
        back.performSemanticsAction(SemanticsActions.RequestFocus) { it() }
        back.assertIsFocused().performKeyInput { pressKey(Key.DirectionDown) }
        back.assertIsNotFocused()
        compose.onAllNodes(isFocused()).assertCountEquals(1)
    }
}
