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
}
