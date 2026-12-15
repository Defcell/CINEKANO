package de.defcell.cinekano.core;
import java.net.CookieManager;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class CatalogUpdateTest {
    @Test public void actualMovieLoaderExposesFurtherPagesAndGenreSearchKeepsPagination()throws Exception{
        CatalogConfig config=new CatalogConfig("movies","https://catalog.example/",Set.of("catalog.example"));
        HttpTransport transport=new HttpTransport(){@Override public Response send(String u,String m,String b,Map<String,String> h,CookieManager jar){
            String html="<div class='side-block'><div class='side-block__title'>Genres</div><a href='/action/'>Action</a></div><div id='dle-content'><a class='poster' href='/films/42-moon.html'><h3 class='poster__title'>Moon</h3></a></div><div class='pagination__btn-loader'><a href='/action/page/2/'>Weitere Inhalte laden</a></div>";
            return new Response(u,200,"text/html",html,null);
        }};
        MovieCatalog source=new MovieCatalog(config,transport);
        assertEquals("https://catalog.example/action/page/2/",source.browse("","").nextUrl());
        assertEquals("Action",source.genres().get(0).title());assertEquals(1,source.browse("","","Action").items().size());
        assertEquals(1,source.browse("moon","","Action").items().size());
        var unmatched=source.browse("sun","","Action");assertTrue(unmatched.items().isEmpty());assertFalse(unmatched.nextUrl().isBlank());
    }
    @Test public void groupedGenresKeepMembershipAndAliasesSeparate(){
        String html="<div><h3>Action</h3></div><ul class='series-list'><li data-search='Moon Tsuki'><a href='/serie/moon'>Moon</a></li></ul><div><h3>Drama</h3></div><ul class='series-list'><li><a href='/serie/sun'>Sun</a></li></ul>";
        var index=GenreIndex.parse(html,"https://catalog.example",s->s);
        assertEquals(2,index.size());assertEquals(1,GenreIndex.search(index,"Action","").items().size());assertEquals("Moon",GenreIndex.search(index,"Action","tsuki").items().get(0).title());assertTrue(GenreIndex.search(index,"Drama","moon").items().isEmpty());
    }
    @Test public void missingEpisodeDateStaysEmptyAndAvailableDateIsPreserved(){
        var d=org.jsoup.Jsoup.parse("<tr class='episode-row'><time datetime='2026-12-14T20:00:00Z'>Today</time></tr>");
        assertEquals("2026-12-14",CatalogMarkup.releasedAt(d));assertEquals("",CatalogMarkup.releasedAt(org.jsoup.Jsoup.parse("<div>No date</div>")));
    }
}
