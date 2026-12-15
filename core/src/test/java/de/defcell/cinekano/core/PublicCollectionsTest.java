package de.defcell.cinekano.core;

import java.net.CookieManager;
import java.util.*;
import java.io.IOException;
import org.junit.Test;
import static org.junit.Assert.*;

public class PublicCollectionsTest {
    private static PublicCollections client(String id) {
        return new PublicCollections(new CatalogConfig(id,"https://catalog.example/",Set.of("catalog.example")),new HttpTransport(){
            @Override public Response send(String url,String method,String body,Map<String,String> headers,CookieManager jar){
                assertEquals("GET",method);
                assertNull(body);
                String html;
                if(url.contains("/sammlungen")){
                    assertTrue(url.endsWith("q=A+%26+B"));
                    html = id.equals("anime")
                       ? "<article class='collection-tile'><h2><a href='/sammlung/test-1'>Test</a></h2><p class='collection-tile__stats'>45 Einträge · 4 Follower</p><a href='/user/test'>Demo</a></article>"
                       : "<div class='card-body'><a href='/sammlung/test-1'><h2>Test</h2><div class='small'>45 Einträge · heute</div></a><a href='/user/test'>Demo</a></div>";
                    html+="<a rel='next' href='/sammlungen?page=2'>Next</a>";
                }else {
                    String prefix=id.equals("anime")?"anime":"serie";
                    html="<div><a class='show-card' href='/"+prefix+"/one'><img src='/poster.jpg'></a><h2 title='Show One'></h2></div>"
                        +"<div><a class='show-card' href='/films/12-no.html'><img alt='Other'></a></div><a rel='next' href='/sammlung/test-1?page=2'>Next</a>";
                }
                return new Response(url,200,"text/html",html,null);
            }
        });
    }
    @Test public void readBothProviderFormatsAndKeepPagination() throws Exception{
        for(String id:List.of("anime","series")){
            var source=client(id);
            var d=source.directory("A & B","");
            assertEquals(1,d.entries().size());
            var entry=d.entries().get(0);
            assertEquals("Test",entry.title());
            assertEquals("Demo",entry.author());
            assertEquals("45",entry.count());
            assertTrue(d.next().endsWith("page=2"));
            var p=source.items(entry,"");
            assertEquals(1,p.items().size());
            assertEquals("Show One",p.items().get(0).title());
            assertEquals("https://catalog.example/poster.jpg",p.items().get(0).poster());
            assertTrue(p.nextUrl().endsWith("page=2"));
        }
    }
    @Test public void unrelatedCollectionsCannotBeUsedAsContinuation()throws Exception{
        var source=client("series");
        var entry=source.directory("A & B","").entries().get(0);
        assertThrows(IOException.class,()->source.items(entry,"/sammlung/different-2?page=2"));
    }
}
