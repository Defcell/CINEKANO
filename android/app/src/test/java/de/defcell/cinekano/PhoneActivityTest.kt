package de.defcell.cinekano

import android.graphics.Bitmap
import android.graphics.Canvas
import android.provider.Settings
import android.view.View
import android.view.ViewGroup
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.annotation.*
import org.robolectric.shadows.ShadowLooper

class PhoneIntegrationTestApp:CinekanoApp(){override fun onCreate(){
    super.onCreate();PhoneFixture().install(this);Settings.Global.putFloat(contentResolver,Settings.Global.ANIMATOR_DURATION_SCALE,0f)
    // Optional cached public artwork improves the local render; tests do not depend on these files.
    val directory=java.io.File("/tmp/aniworld-native-preview")
    if(java.io.File(directory,"hero.image").isFile){
        val base=de.defcell.cinekano.core.SiteParser.BASE
        val anime=de.defcell.cinekano.core.Models.Anime("$base/anime/overgeared","Overgeared","$base/preview/poster0","$base/preview/wide","Ein neues Abenteuer wartet.","Action · Fantasy · Abenteuer","Overgeared",0,"$base/preview/hero")
        val other=de.defcell.cinekano.core.Models.Anime("$base/anime/slime","That Time I Got Reincarnated as a Slime","$base/preview/poster1","","","")
        val home=de.defcell.cinekano.core.Models.Home(listOf(anime),listOf(de.defcell.cinekano.core.Models.Shelf("Angesagt",listOf(anime,other))))
        val field=de.defcell.cinekano.core.SiteClient::class.java.getDeclaredField("home");field.isAccessible=true;field.set(site,home)
        val images=PhoneArtwork::class.java.getDeclaredField("cache");images.isAccessible=true
        @Suppress("UNCHECKED_CAST") val cache=images.get(PhoneArtwork) as android.util.LruCache<String,Bitmap>
        for((name,size) in listOf("hero" to 1080,"poster0" to 480,"poster1" to 480))android.graphics.BitmapFactory.decodeFile(java.io.File(directory,"$name.image").path)?.let{cache.put("$base/preview/$name#$size",it)}
    }
}}

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35],application=PhoneIntegrationTestApp::class,qualifiers="w411dp-h891dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
class PhoneActivityTest{
    @Test fun launcherRendersComposeWithBrandPaletteAndTheVariantPackage(){
        val controller=Robolectric.buildActivity(MainActivity::class.java).setup().visible()
        try{
            val activity=controller.get();val root=activity.window.decorView
            repeat(30){ShadowLooper.idleMainLooper();root.measure(View.MeasureSpec.makeMeasureSpec(411,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(891,View.MeasureSpec.EXACTLY));root.layout(0,0,411,891);Thread.sleep(10)}
            fun compose(view:View):Boolean=view.javaClass.name.contains("ComposeView")||(view is ViewGroup&&(0 until view.childCount).any{compose(view.getChildAt(it))})
            assertTrue(compose(root));assertEquals("de.defcell.cinekano."+BuildConfig.FLAVOR,activity.packageName)
            assertEquals(0xfffb7185.toInt(),MainActivity.ACCENT);assertEquals(0xff831843.toInt(),MainActivity.PURPLE)
            val image=Bitmap.createBitmap(411,891,Bitmap.Config.ARGB_8888);root.draw(Canvas(image))
            var colored=0
            for(y in 0 until 891 step 3)for(x in 0 until 411 step 3){val p=image.getPixel(x,y);if(android.graphics.Color.red(p)>150&&android.graphics.Color.green(p)>150)colored++}
            assertTrue("The actual Compose surface must be rendered",colored>50)
            java.io.FileOutputStream("/tmp/cinekano-redesign-home.png").use{image.compress(Bitmap.CompressFormat.PNG,100,it)}
            image.recycle()
        }finally{controller.pause().stop().destroy()}
    }
}
