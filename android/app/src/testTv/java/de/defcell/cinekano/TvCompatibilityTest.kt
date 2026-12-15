package de.defcell.cinekano

import android.view.KeyEvent
import org.junit.Test
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.annotation.*

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[25],application=PhoneIntegrationTestApp::class,qualifiers="w960dp-h540dp-land-television-mdpi")
@GraphicsMode(GraphicsMode.Mode.LEGACY)
@LooperMode(LooperMode.Mode.PAUSED)
class TvCompatibilityTest {
    @Test fun startsOnApi25AndRemoteMenuOpensSettings(){
        val controller=Robolectric.buildActivity(MainActivity::class.java).setup().visible()
        try{
            val activity=controller.get();assertEquals("de.defcell.cinekano.tv",activity.packageName)
            assertTrue(activity.onKeyDown(KeyEvent.KEYCODE_MENU,KeyEvent(KeyEvent.ACTION_DOWN,KeyEvent.KEYCODE_MENU)))
            val field=MainActivity::class.java.getDeclaredField("model");field.isAccessible=true
            assertEquals("account",(field.get(activity)as PhoneModel).route)
        }finally{controller.pause().stop().destroy()}
    }

    @Test
    @Config(sdk = [30])
    fun fireOs8RevealsTheCatalogueAfterIntro() {
        val app = RuntimeEnvironment.getApplication()
        android.provider.Settings.Global.putFloat(
            app.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f,
        )
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup().visible()
        try {
            val activity = controller.get()
            val root = activity.window.decorView as android.view.ViewGroup
            assertTrue((0 until root.childCount).any { root.getChildAt(it).contentDescription == "CINEKANO" })
            val modelField = MainActivity::class.java.getDeclaredField("model").apply { isAccessible = true }
            val model = modelField.get(activity) as PhoneModel
            awaitPhone { !model.busy && model.home != null }
            val main = org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper())
            repeat(8) {
                root.measure(
                    android.view.View.MeasureSpec.makeMeasureSpec(960, android.view.View.MeasureSpec.EXACTLY),
                    android.view.View.MeasureSpec.makeMeasureSpec(540, android.view.View.MeasureSpec.EXACTLY),
                )
                root.layout(0, 0, 960, 540)
                main.idleFor(java.time.Duration.ofSeconds(2))
            }
            assertFalse(activity.isFinishing)
            assertFalse((0 until root.childCount).any { root.getChildAt(it).contentDescription == "CINEKANO" })
            assertTrue(model.home!!.featured().isNotEmpty())
        } finally {
            controller.pause().stop().destroy()
        }
    }
}
