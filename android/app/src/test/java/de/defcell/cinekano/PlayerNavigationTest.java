package de.defcell.cinekano;

import android.app.Application;
import android.content.Intent;
import android.os.Bundle;
import android.widget.TextView;
import de.defcell.cinekano.core.*;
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
@Config(sdk=34,application=CinekanoApp.class,qualifiers="w411dp-h891dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.LEGACY)
@LooperMode(LooperMode.Mode.PAUSED)
public class PlayerNavigationTest {
    private static final String ROOT=SiteParser.BASE+"/anime/space";
    private static Object field(Object o,String name)throws Exception{Field f=o.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(o);}
    private static void await(java.util.function.BooleanSupplier ready)throws Exception{for(int i=0;i<200;i++){ShadowLooper.idleMainLooper();if(ready.getAsBoolean())return;Thread.sleep(10);}assertTrue("Async navigation missing",ready.getAsBoolean());}
    private void install(Application app)throws Exception{
        HttpTransport fake=new HttpTransport(){@Override public Response send(String url,String method,String body,Map<String,String> headers,CookieManager jar){
            String html;
            if(url.contains("/episode-"))html="<h1>Episode</h1><button data-play-url='/r?t=synthetic' data-provider-name='VOE' data-track-key='de' data-language-label='Deutsch'></button>";
            else if(url.contains("/staffel-")){
                String season=url.endsWith("staffel-2")?"2":"1";
                html="<h1 class='series-hero__title'>Space</h1><nav id='season-nav'><a href='/anime/space/staffel-1'>1</a><a href='/anime/space/staffel-2'>2</a></nav><table>";
                for(int n=1;n<=(season.equals("1")?2:1);n++)html+="<tr class='episode-row' onclick=\"window.location='/anime/space/staffel-"+season+"/episode-"+n+"'\"><th class='episode-number-cell'>"+n+"</th><td><strong class='episode-title-ger'>Episode "+n+"</strong></td></tr>";
                html+="</table>";
            }else if(url.startsWith(SiteParser.BASE))return new Response(url,302,"text/html","","https://video.example/demo.mp4");
            else return new Response(url,200,"video/mp4","",null);
            return new Response(url,200,"text/html",html,null);
        }};
        Field client=CinekanoApp.class.getDeclaredField("site");client.setAccessible(true);client.set(app,new SiteClient(fake,System::currentTimeMillis));
    }
    @Test public void overlayCallbacksCrossSeasonsAndTitleReturnsTheCorrectDetailPage()throws Exception{
        Application app=RuntimeEnvironment.getApplication();install(app);
        Intent original=new Intent(app,PlayerActivity.class).putExtra("episode",ROOT+"/staffel-1/episode-1").putExtra("series",ROOT).putExtra("seriesTitle","Space").putExtra("title","Episode 1").putExtra("track","de").putExtra("language","en");
        ActivityController<PlayerActivity> controller=Robolectric.buildActivity(PlayerActivity.class,original).setup().visible();
        try{
            PlayerActivity a=controller.get();await(a::hasNext);
            assertFalse(a.hasPrevious());a.next();await(a::hasNext);assertEquals(ROOT+"/staffel-1/episode-2",field(a,"episodeUrl"));
            a.expand();a.next();await(()->a.hasPrevious()&&!a.hasNext());assertEquals(ROOT+"/staffel-2/episode-1",field(a,"episodeUrl"));assertTrue(a.expanded());assertEquals(ROOT+"/staffel-2",new PlaybackStore(app,"guest").selectedSeason(ROOT));
            a.expand();a.openTitle();assertTrue(a.isFinishing());assertEquals(android.app.Activity.RESULT_OK,((org.robolectric.shadows.ShadowActivity)org.robolectric.shadow.api.Shadow.extract(a)).getResultCode());assertEquals(ROOT,((org.robolectric.shadows.ShadowActivity)org.robolectric.shadow.api.Shadow.extract(a)).getResultIntent().getStringExtra("openSeries"));
        }finally{controller.pause().stop().destroy();}
    }
}
