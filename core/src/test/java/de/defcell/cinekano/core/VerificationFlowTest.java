package de.defcell.cinekano.core;
import org.junit.Test;
import static org.junit.Assert.*;
import java.net.*;
import java.util.*;
import static de.defcell.cinekano.core.Models.*;
public class VerificationFlowTest {
 @Test public void verificationIsRequestedOnlyForTheSourceGateAndForeignCookiesAreRejected()throws Exception{
  HttpTransport fake=new HttpTransport(){@Override public Response send(String u,String m,String b,Map<String,String> h,CookieManager jar){
   if(u.startsWith("https://catalog.example")){
    boolean confirmed=jar.getCookieStore().getCookies().stream().anyMatch(c->c.getName().equals("publicSession")&&c.getValue().equals("verified"));
    return confirmed?new Response(u,302,"text/html","","https://provider.example/e/demo"):new Response(u,200,"text/html","<script>window.parent.postMessage({type:'frameBridge'});</script>",null);
   }
   assertTrue(jar.getCookieStore().getCookies().isEmpty());return new Response(u,200,"application/x-mpegURL","",null);
  }};
  SeriesCatalog source=new SeriesCatalog(new CatalogConfig("series","https://catalog.example/",Set.of("catalog.example")),fake);
  Provider offer=new Provider("VOE","Deutsch","https://catalog.example/r?t=synthetic");
  source.acceptBrowserSession("https://foreign.example/","publicSession=verified");
  try{source.resolve(offer);fail("Expected interactive verification");}catch(StreamResolver.VerificationRequiredException expected){}
  source.acceptBrowserSession("https://catalog.example/","publicSession=verified");
  Media media=source.resolve(offer);assertEquals("https://provider.example/e/demo",media.url());
 }
}
