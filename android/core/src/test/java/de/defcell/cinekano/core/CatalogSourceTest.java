package de.defcell.cinekano.core;

import org.junit.Test;
import static org.junit.Assert.*;
import static de.defcell.cinekano.core.Models.*;
import java.net.*;
import java.io.*;
import java.util.*;

public class CatalogSourceTest {
    private CatalogConfig config(String id){return new CatalogConfig(id,"https://catalog.example/",Set.of("catalog.example","next.example"));}
    @Test public void reopeningFullSeriesCatalogueReusesDataAndExplicitRefreshInvalidatesIt()throws Exception{
        java.util.concurrent.atomic.AtomicInteger calls=new java.util.concurrent.atomic.AtomicInteger();
        HttpTransport fake=new HttpTransport(){@Override public Response send(String url,String method,String body,Map<String,String> headers,CookieManager jar){calls.incrementAndGet();return new Response(url,200,"text/html","<a href='/serie/space'><h3>Space</h3></a>",null);}};
        SeriesCatalog source=new SeriesCatalog(config("series"),fake);
        assertEquals(1,source.browse("","").items().size());source.browse("","");assertEquals(1,calls.get());
        source.browse("space","");assertEquals(2,calls.get());
        source.home(true);source.browse("","");assertEquals(4,calls.get());
        source.browse("","/serien?page=2");assertEquals(5,calls.get());
    }
    @Test public void homeShelvesKeepTrendingAndRecentlyAddedSeparate()throws Exception{
        HttpTransport fake=new HttpTransport(){@Override public Response send(String u,String m,String b,Map<String,String> h,CookieManager jar){String html="<section class='trending-widget'><a href='/serie/popular'><h3>Popular</h3></a></section><section class='new-shows-slider'><a href='/serie/new'><h3>New</h3></a></section>";return new Response(u,200,"text/html",html,null);}};
        Home home=new SeriesCatalog(config("series"),fake).home(true);assertEquals("Angesagt",home.shelves().get(0).title());assertEquals("Popular",home.shelves().get(0).items().get(0).title());assertEquals("Neu hinzugefügt",home.shelves().get(1).title());assertEquals("New",home.shelves().get(1).items().get(0).title());
    }
    @Test public void stableIdentitiesSurviveHostRotationAndRetainLegacyKeys(){
        assertEquals(ContentIds.seriesKey("https://catalog.example/serie/space/staffel-2"),ContentIds.seriesKey("https://next.example/serie/space"));
        assertEquals(ContentIds.episodeKey("https://catalog.example/serie/space/staffel-2/episode-3"),ContentIds.episodeKey("https://next.example/serie/space/staffel-2/episode-3"));
        assertNotEquals(ContentIds.episodeKey("https://next.example/serie/space/staffel-2/episode-3"),ContentIds.episodeKey("https://next.example/serie/space/staffel-2/episode-4"));
        assertEquals("movies:42",ContentIds.seriesKey("https://next.example/films/42-film.html"));
        String old=SiteParser.BASE+"/anime/demo/staffel-1/episode-1";assertEquals(SiteParser.seriesKey(old),ContentIds.seriesKey(old));assertEquals(old,ContentIds.episodeKey(old));
    }
    @Test public void movieSessionInitializesAndRotatesOnlyToConfiguredHost()throws Exception{
        List<String> requests=new ArrayList<>();Set<CookieManager> jars=new HashSet<>();
        HttpTransport transport=new HttpTransport(){@Override public Response send(String url,String method,String body,Map<String,String> headers,CookieManager jar){requests.add(url);jars.add(jar);if(url.startsWith("https://catalog.example/"))return new Response(url,302,"text/html","","https://next.example/");if(url.contains("yg=token"))return new Response(url,204,"","",null);if(requests.size()<4)return new Response(url,200,"text/html","<script>fetch('/index.php?yg=token').then(()=>location.replace('/'))</script>",null);return new Response(url,200,"text/html","<a href='/films/42-film.html' class='poster'><img data-src='/cover.webp'><h3 class='poster__title'>A Film</h3></a>",null);}};
        MovieCatalog source=new MovieCatalog(config("movies"),transport);Home home=source.home(true);assertEquals("A Film",home.featured().get(0).title());assertEquals("https://next.example/cover.webp",home.featured().get(0).poster());assertEquals(1,jars.size());assertEquals(4,requests.size());assertEquals("",source.url("https://evil.example/films/42-film.html"));
    }
    @Test public void seriesRowsSeasonsLanguagesAndSearchAreParsedWithoutDuplicateTitles()throws Exception{
        HttpTransport fake=new HttpTransport(){@Override public Response send(String url,String method,String body,Map<String,String> headers,CookieManager jar){String html=url.contains("/suche")?"<div class='card'><a href='/serie/space'><img src='/poster.webp'><h6 class='show-title'>Space</h6></a><a href='/serie/space'>Space</a></div><a rel='next' href='/suche?term=space&page=2'>Next</a>":"<h1>Space</h1><span class='description-text'>Adventure</span><a href='/serie/space/staffel-1'>1</a><a href='/serie/space/staffel-1'>1</a><a href='/serie/space/staffel-2'>2</a><table><tr class='episode-row' onclick=\"window.location='/serie/space/staffel-1/episode-1'\"><th>1</th><td class='episode-title-ger'>Arrival</td><td><svg class='svg-flag-german'></svg></td></tr><tr class='episode-row disabled'><th>2</th><td class='episode-title-ger'>Soon</td></tr></table>";return new Response(url,200,"text/html",html,null);}};
        SeriesCatalog source=new SeriesCatalog(config("series"),fake);Detail d=source.detail("/serie/space/staffel-1");assertEquals(2,d.seasons().size());assertEquals(2,d.episodes().size());assertTrue(d.episodes().get(0).available());assertFalse(d.episodes().get(1).available());assertEquals("🇩🇪",d.episodes().get(0).languages());AccountPage search=source.browse("space","");assertEquals(1,search.items().size());assertTrue(search.nextUrl().contains("page=2"));
    }
    @Test public void moviePaginationExcludesUnrelatedSidebarRecommendations()throws Exception{
        HttpTransport fake=new HttpTransport(){@Override public Response send(String url,String method,String body,Map<String,String> headers,CookieManager jar){return new Response(url,200,"text/html","<main id='dle-content'><a class='poster' href='/films/42-film.html'><h3 class='poster__title'>Chosen film</h3></a></main><aside><a href='/films/99-other.html'>Unrelated recommendation</a></aside><div class='pagination'><div class='pagination__btn-loader'><a href='/films/page/2/'>Weitere Inhalte laden</a></div></div>",null);}};
        AccountPage page=new MovieCatalog(config("movies"),fake).browse("","");assertEquals(1,page.items().size());assertEquals("Chosen film",page.items().get(0).title());assertEquals("https://catalog.example/films/page/2/",page.nextUrl());
    }
    @Test public void redirectsCannotLeaveConfiguredCatalog()throws Exception{
        HttpTransport fake=new HttpTransport(){@Override public Response send(String url,String method,String body,Map<String,String> headers,CookieManager jar){return new Response(url,302,"text/html","","https://untrusted.example/");}};
        try{new SeriesCatalog(config("series"),fake).home(true);fail();}catch(IOException expected){assertTrue(expected.getMessage().toLowerCase().contains("weiterleitung"));}
    }
}
