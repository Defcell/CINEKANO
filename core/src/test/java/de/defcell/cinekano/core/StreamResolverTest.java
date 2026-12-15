package de.defcell.cinekano.core;

import org.junit.Test;
import java.io.*;
import java.net.CookieManager;
import java.util.*;
import static org.junit.Assert.*;
import static de.defcell.cinekano.core.Models.*;

public class StreamResolverTest {
    private static final String ENCODED="DQAkGUfmI112EIgyn1R2HmqLAyO3BTkzo1H2Mzf0AH9ir0czq0yXnT84oTIhHGICrKW9MacIF2qlGJkFoSt1KUkMAzI9GKkb";
    @Test public void decodesKnownDataWithoutExecutingScripts(){
        assertEquals("https://cdn.example/master.m3u8?sample=1",VoeData.source("<script type='application/json'>[\""+ENCODED+"\"]</script>").orElseThrow());
        assertTrue(VoeData.source("<script>eval('do something')</script>").isEmpty());
        assertTrue(VoeData.decode("invalid").isEmpty());assertTrue(VoeData.decode("A".repeat(2*1024*1024+1)).isEmpty());
        assertTrue(VoeData.source("<script>'hls': 'http://unsafe.example/a.m3u8'</script>").isEmpty());
    }
    @Test public void followsExplicitVoeRedirectAndIsolatesSessionCookies()throws Exception{
        CookieManager siteJar=new CookieManager();List<CookieManager> jars=new ArrayList<>();List<String> urls=new ArrayList<>();
        HttpTransport fake=new HttpTransport(){@Override public Response send(String url,String method,String body,Map<String,String> headers,CookieManager jar){
            urls.add(url);jars.add(jar);assertEquals("GET",method);assertNull(body);
            if(url.startsWith(SiteParser.BASE))return new Response(url,302,"text/html","","https://voe.sx/e/demo");
            if(url.contains("voe.sx"))return new Response(url,200,"text/html","<script>window.location.href='https://mirror.example/e/demo'</script>",null);
            return new Response(url,200,"text/html","<script type='application/json'>\""+ENCODED+"\"</script>",null);
        }};
        Media result=new StreamResolver(fake,siteJar).resolve(new Provider("VOE","Deutsch",SiteParser.BASE+"/r?t=synthetic"));
        assertEquals("https://cdn.example/master.m3u8?sample=1",result.url());assertEquals("https://mirror.example/e/demo",result.referer());assertEquals("application/x-mpegURL",result.mimeType());
        assertEquals(3,urls.size());assertSame(siteJar,jars.get(0));assertNotSame(siteJar,jars.get(1));assertSame(jars.get(1),jars.get(2));
    }
    @Test public void doesNotTreatVerificationPageAsVideo()throws Exception{
        HttpTransport fake=new HttpTransport(){@Override public Response send(String url,String method,String body,Map<String,String> headers,CookieManager jar){return new Response(url,403,"text/html","<title>Just a moment...</title>",null);}};
        try{new StreamResolver(fake,new CookieManager()).resolve(new Provider("VOE","de",SiteParser.BASE+"/r?t=private-synthetic"));fail();}catch(IOException e){assertFalse(e.getMessage().contains("private-synthetic"));assertTrue(e.getMessage().contains("Prüfung"));}
        assertFalse(StreamResolver.challenge("{\"comment\":\"captcha-player\"}"));assertFalse(StreamResolver.challenge("<h1>Video</h1><p>ddos-guard is discussed in a comment</p>"));
    }
    @Test public void localNetworkRedirectIsRejectedBeforeConnection()throws Exception{
        try{new HttpTransport().send("https://127.0.0.1/", "GET",null,Map.of(),null);fail();}catch(IOException e){assertTrue(e.getMessage().contains("Lokales"));}
    }
    @Test public void providerTrackIdentityAndPriorityArePreserved(){
        String html="<button data-play-url='/r?t=one' data-link-id='1' data-provider-name='Filemoon' data-track-key='de' data-language-label='Deutsch'></button><button data-play-url='/r?t=two' data-link-id='2' data-provider-name='VOE' data-track-key='ja+de' data-language-label='Untertitel'></button><button data-play-url='/r?t=one' data-link-id='1' data-provider-name='Filemoon' data-track-key='de'></button>";
        var offers=SiteParser.episode(html,SiteParser.BASE+"/anime/a/staffel-0/episode-1").providers();assertEquals(2,offers.size());assertEquals("VOE",offers.get(0).name());assertEquals("ja+de",offers.get(0).trackKey());
    }
}
