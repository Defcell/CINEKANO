package de.defcell.cinekano;

import android.app.Application;
import android.content.Intent;
import android.os.Looper;
import android.view.*;
import android.widget.*;
import androidx.media3.exoplayer.ExoPlayer;
import de.defcell.cinekano.core.*;
import java.io.IOException;
import java.lang.reflect.Field;
import java.net.CookieManager;
import java.util.Map;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.shadows.ShadowLooper;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,application=CinekanoApp.class)
@GraphicsMode(GraphicsMode.Mode.LEGACY)
@LooperMode(LooperMode.Mode.PAUSED)
public class PlayerUiTest {
    @Test @Config(qualifiers="w411dp-h891dp-mdpi") public void opensSelectedOfferAndConstructsNativePlayer()throws Exception{
        Application app=RuntimeEnvironment.getApplication();
        HttpTransport fake=new HttpTransport(){@Override public Response send(String url,String method,String body,Map<String,String> headers,CookieManager jar)throws IOException{
            if(url.contains("/episode-"))return new Response(url,200,"text/html","<h1>Episode</h1><button data-play-url='/r?t=synthetic' data-provider-name='VOE' data-track-key='de' data-language-label='Deutsch'></button>",null);
            if(url.startsWith(SiteParser.BASE))return new Response(url,302,"text/html","","https://media.example.invalid/demo.mp4");
            return new Response(url,200,"video/mp4","",null);
        }};
        Field client=CinekanoApp.class.getDeclaredField("site");client.setAccessible(true);client.set(app,new SiteClient(fake,System::currentTimeMillis));
        Intent intent=new Intent(app,PlayerActivity.class).putExtra("episode",SiteParser.BASE+"/anime/demo/staffel-1/episode-1").putExtra("title","Demo").putExtra("provider","VOE").putExtra("track","de");
        ActivityController<PlayerActivity> controller=Robolectric.buildActivity(PlayerActivity.class,intent);
        try{
            PlayerActivity activity=controller.create().start().resume().visible().get();
            Field player=PlayerActivity.class.getDeclaredField("player");player.setAccessible(true);
            for(int i=0;i<100&&player.get(activity)==null;i++){Thread.sleep(20);ShadowLooper.idleMainLooper();}
            assertNotNull("Selected source must reach ExoPlayer construction",player.get(activity));
            Field verification=PlayerActivity.class.getDeclaredField("verification");verification.setAccessible(true);assertNull("Ordinary streams must not open verification",verification.get(activity));
            ExoPlayer original=(ExoPlayer)player.get(activity);
            View decor=activity.getWindow().getDecorView();decor.measure(View.MeasureSpec.makeMeasureSpec(411,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(891,View.MeasureSpec.EXACTLY));decor.layout(0,0,411,891);
            Field full=PlayerActivity.class.getDeclaredField("fullscreen");full.setAccessible(true);assertFalse(full.getBoolean(activity));
            Field frameField=PlayerActivity.class.getDeclaredField("videoFrame");frameField.setAccessible(true);View frame=(View)frameField.get(activity);assertTrue(frame.getLayoutParams().height<891);assertEquals(16f/9,frame.getLayoutParams().width/(float)frame.getLayoutParams().height,.02f);
            if(android.os.Build.VERSION.SDK_INT>=35&&BuildConfig.FLAVOR.equals("smartphone")){
                android.graphics.Bitmap image=android.graphics.Bitmap.createBitmap(411,891,android.graphics.Bitmap.Config.ARGB_8888);decor.draw(new android.graphics.Canvas(image));try(var stream=new java.io.FileOutputStream("/tmp/cinekano-player.png")){image.compress(android.graphics.Bitmap.CompressFormat.PNG,100,stream);}image.recycle();
            }
            activity.expand();assertTrue(full.getBoolean(activity));assertSame(original,player.get(activity));
            Field pv=PlayerActivity.class.getDeclaredField("view");pv.setAccessible(true);androidx.media3.ui.PlayerView video=(androidx.media3.ui.PlayerView)pv.get(activity);
            activity.toggleResize();assertEquals(androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_ZOOM,video.getResizeMode());assertSame(original,player.get(activity));
            activity.getOnBackPressedDispatcher().onBackPressed();assertFalse(full.getBoolean(activity));assertFalse(activity.isFinishing());assertSame(original,player.get(activity));assertEquals(androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT,video.getResizeMode());
            if(!BuildConfig.FLAVOR.equals("tv"))assertEquals(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED,activity.getRequestedOrientation());
            controller.pause().stop();assertNull(player.get(activity));
        }finally{controller.destroy();}
    }
    @Test @Config(sdk=35,qualifiers="w411dp-h891dp-mdpi") @GraphicsMode(GraphicsMode.Mode.NATIVE) public void compactPlayerOnAndroid15RendersAndRetainsPlayback()throws Exception{opensSelectedOfferAndConstructsNativePlayer();}

}
