package de.defcell.cinekano.core;
import java.io.*;
import java.net.*;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;
public class MetadataClientTest {
 @Test public void metadataCarriesTitlesOnlyAndRejectsForeignArtworkHosts()throws Exception{
  final String[] requested={""};
  HttpTransport fake=new HttpTransport(){@Override public Response send(String url,String method,String body,Map<String,String> headers,CookieManager jar){requested[0]=url;assertNull(jar);return new Response(url,200,"application/json","{\"backdrop\":\"https://image.tmdb.org/t/p/w1280/demo.jpg\",\"logo\":\"https://foreign.example/logo.png\"}",null);}};
  var art=new MetadataClient("https://metadata.example/v1/artwork",fake).lookup(List.of("Space & Ocean","Original title"),"tv",2025,true);
  assertTrue(requested[0].contains("title=Space+%26+Ocean"));assertTrue(requested[0].contains("alias=Original+title"));assertFalse(requested[0].contains("apiKey"));assertFalse(art.backdrop().isBlank());assertEquals("",art.logo());
 }
 @Test public void absentEndpointNeverStartsANetworkRequest()throws Exception{
  HttpTransport fake=new HttpTransport(){@Override public Response send(String u,String m,String b,Map<String,String> h,CookieManager j){throw new AssertionError("Unexpected request");}};
  assertEquals("",new MetadataClient("",fake).lookup(List.of("Space"),"tv",0,false).logo());
 }
}
