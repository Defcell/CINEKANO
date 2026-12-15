package de.defcell.cinekano.core;
import org.junit.Test;
import static org.junit.Assert.*;
import java.net.CookieManager;
import java.util.*;
public class DirectMetadataClientTest {
 @Test public void sharedIdentifierAndMediaTypeChooseCorrectTitleAndArtwork()throws Exception{
  List<String> calls=new ArrayList<>();HttpTransport fake=new HttpTransport(){@Override public Response send(String u,String m,String b,Map<String,String> h,CookieManager jar){assertNull(jar);calls.add(u);String json;
   if(u.contains("/search/tv"))json="{\"results\":[{\"id\":42,\"name\":\"Space\",\"first_air_date\":\"2025-01-01\"},{\"id\":9,\"name\":\"Space\",\"first_air_date\":\"1990-01-01\"}]}";
   else if(u.contains("/search/"))json="{\"title_results\":[{\"id\":7,\"name\":\"Space\",\"type\":\"tv_series\"}]}";
   else if(u.contains("/details/"))json="{\"tmdb_id\":42}";
   else json="{\"backdrops\":[{\"file_path\":\"/space.jpg\",\"iso_639_1\":null}],\"logos\":[{\"file_path\":\"/title.png\",\"iso_639_1\":\"en\"}]}";
   return new Response(u,200,"application/json",json,null);}};
  var art=new DirectMetadataClient("synthetic","synthetic",fake).lookup(List.of("Space"),"tv",2025,true);assertTrue(art.backdrop().endsWith("/space.jpg"));assertTrue(art.logo().endsWith("/title.png"));assertEquals(4,calls.size());
 }
}
