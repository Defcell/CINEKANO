package de.defcell.cinekano.core;

import org.junit.Test;
import java.io.*;
import java.net.CookieManager;
import java.util.*;
import java.util.concurrent.atomic.AtomicLong;
import static org.junit.Assert.*;
import static de.defcell.cinekano.core.Models.*;

public class SiteClientTest {
    private static final String LOGIN="<form action='/login'><input name='_token' value='synthetic'></form>";
    private static final String ACCOUNT="<meta name='csrf-token' content='fresh-synthetic'><nav><a href='/user/synthetic-user'>Me</a></nav><form action='/logout'></form>";
    private static String home(String title){return "<section class='v2-section'><h2>Neu</h2><a class='v2-poster' href='/anime/demo'><h3>"+title+"</h3></a></section>";}
    @Test public void loginVerifiesProtectedPageAndClearsPassword()throws Exception{
        List<String> methods=new ArrayList<>();
        HttpTransport fake=new HttpTransport(){@Override public Response send(String url,String method,String body,Map<String,String> headers,CookieManager jar){methods.add(method);
            if(url.endsWith("/login"))return new Response(url,200,"text/html",method.equals("POST")?ACCOUNT:LOGIN,null);
            if(url.endsWith("/account"))return new Response(url,200,"text/html",ACCOUNT,null);
            assertEquals("fresh-synthetic",headers.get("X-CSRF-TOKEN"));return new Response(url,200,"application/json","{\"active\":true}",null);
        }};
        SiteClient c=new SiteClient(fake,()->1000);char[] password="synthetic-password".toCharArray();c.login("synthetic@example.invalid",password);assertTrue(c.signedIn());for(char p:password)assertEquals('\0',p);
        assertTrue(c.toggleSeries(new Anime(SiteParser.BASE+"/anime/demo","Demo","","","","","",6),false));assertEquals(2,methods.stream().filter("POST"::equals).count());
    }
    @Test public void credentialBodyIsNeverReplayedToForeignRedirect()throws Exception{
        List<String> urls=new ArrayList<>();
        HttpTransport fake=new HttpTransport(){@Override public Response send(String url,String method,String body,Map<String,String> headers,CookieManager jar){urls.add(url);return method.equals("GET")?new Response(url,200,"text/html",LOGIN,null):new Response(url,302,"text/html","","https://foreign.example/login");}};
        SiteClient c=new SiteClient(fake,()->1000);char[] secret="synthetic".toCharArray();try{c.login("test@example.invalid",secret);fail();}catch(IOException expected){}assertFalse(c.signedIn());assertEquals(2,urls.size());assertTrue(urls.stream().allMatch(u->u.startsWith(SiteParser.BASE)));for(char p:secret)assertEquals('\0',p);
    }
    @Test public void catalogRefreshesNewTitlesAndRetainsLastGoodData()throws Exception{
        AtomicLong clock=new AtomicLong(1000);int[] calls={0};
        HttpTransport fake=new HttpTransport(){@Override public Response send(String url,String method,String body,Map<String,String> headers,CookieManager jar){calls[0]++;String page=calls[0]==1?"<a href='/anime/first'>First</a>":calls[0]==2?"<a href='/anime/first'>First</a><a href='/anime/new'>New</a>":"<h1>Unexpected layout</h1>";return new Response(url,200,"text/html",page,null);}};
        SiteClient c=new SiteClient(fake,clock::get);assertEquals(1,c.catalog().size());assertEquals(1,c.catalog().size());assertEquals(1,calls[0]);clock.addAndGet(21_600_001);assertEquals(2,c.catalog().size());assertEquals(2,c.catalog(true).size());assertTrue(c.catalogStale());
    }
    @Test public void protectedHtmlLoginIsNotAnEmptySuccessfulList()throws Exception{
        HttpTransport fake=new HttpTransport(){@Override public Response send(String url,String method,String body,Map<String,String> headers,CookieManager jar){String page=url.contains("watchlist")?LOGIN:url.endsWith("/account")||method.equals("POST")?ACCOUNT:LOGIN;return new Response(url,200,"text/html",page,null);}};
        SiteClient c=new SiteClient(fake,()->1000);c.login("test@example.invalid",new char[]{'x'});try{c.accountList("watchlist","",null);fail();}catch(IOException e){assertTrue(e.getMessage().contains("abgelaufen"));}assertFalse(c.signedIn());
    }
    @Test public void logoutSendsServerFormAndClearsLocalAuthentication()throws Exception{
        List<String> paths=new ArrayList<>();HttpTransport fake=new HttpTransport(){@Override public Response send(String url,String method,String body,Map<String,String> headers,CookieManager jar){paths.add(url);if(url.endsWith("/logout")){assertEquals("POST",method);assertEquals("_token=fresh-synthetic",body);return new Response(url,200,"text/html",LOGIN,null);}return new Response(url,200,"text/html",url.endsWith("/login")&&method.equals("GET")?LOGIN:ACCOUNT,null);}};
        SiteClient c=new SiteClient(fake,()->1000);c.login("test@example.invalid",new char[]{'x'});c.logout();assertFalse(c.signedIn());assertEquals("guest",c.accountScope());assertTrue(paths.stream().anyMatch(p->p.endsWith("/logout")));
    }
    @Test public void collectionEditingUsesObservedMethodOverride()throws Exception{
        boolean[] edited={false};
        HttpTransport fake=new HttpTransport(){@Override public Response send(String url,String method,String body,Map<String,String> headers,CookieManager jar){
            if(url.endsWith("/login")&&method.equals("GET"))return new Response(url,200,"text/html",LOGIN,null);
            if(url.endsWith("/account/collections/9")){
                if(method.equals("POST")){assertTrue(body.contains("_method=PATCH"));assertTrue(body.contains("is_public=0"));edited[0]=true;}
                String form="<form action='/account/collections/9'><input name='_token' value='synthetic-form'><input name='_method' value='PATCH'><input name='title' value='"+(edited[0]?"New":"Old")+"'><textarea name='description'>Description</textarea><input type='checkbox' name='is_public'></form>";
                return new Response(url,200,"text/html",ACCOUNT+form,null);
            }
            return new Response(url,200,"text/html",ACCOUNT,null);
        }};
        SiteClient c=new SiteClient(fake,()->1000);c.login("test@example.invalid",new char[]{'x'});c.editCollection(9,"New","Description",false);assertTrue(edited[0]);assertEquals("New",c.collectionDetails(9).title());
    }

    @Test public void jsonMarkupCannotReplaceTheSessionCsrfToken()throws Exception{
        HttpTransport fake=new HttpTransport(){@Override public Response send(String url,String method,String body,Map<String,String> headers,CookieManager jar){
            if(url.endsWith("/login")&&method.equals("GET"))return new Response(url,200,"text/html",LOGIN,null);
            if(url.contains("/series/")){assertEquals("fresh-synthetic",headers.get("X-CSRF-TOKEN"));return new Response(url,200,"application/json","{\"active\":true,\"note\":\"<meta name='csrf-token' content='not-a-token'>\"}",null);}
            return new Response(url,200,"text/html",ACCOUNT,null);
        }};
        SiteClient c=new SiteClient(fake,()->1000);c.login("test@example.invalid",new char[]{'x'});Anime anime=new Anime(SiteParser.BASE+"/anime/demo","Demo","","","","","",6);assertTrue(c.toggleSeries(anime,false));assertTrue(c.toggleSeries(anime,true));
    }

    @Test(timeout=10000) public void oldResponseCannotInvalidateNewLoginOrMarkItsVideos()throws Exception{
        java.util.concurrent.CountDownLatch waiting=new java.util.concurrent.CountDownLatch(1),release=new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.atomic.AtomicInteger users=new java.util.concurrent.atomic.AtomicInteger(),marks=new java.util.concurrent.atomic.AtomicInteger();
        HttpTransport fake=new HttpTransport(){@Override public Response send(String url,String method,String body,Map<String,String> headers,CookieManager jar)throws IOException{
            if(url.contains("watchlist")){waiting.countDown();try{if(!release.await(5,java.util.concurrent.TimeUnit.SECONDS))throw new IOException("timeout");}catch(InterruptedException e){throw new IOException("interrupted");}return new Response(url,401,"application/json","{}",null);}
            if(url.endsWith("/login")&&method.equals("GET"))return new Response(url,200,"text/html",LOGIN,null);
            if(url.endsWith("/login")&&method.equals("POST"))users.incrementAndGet();
            if(url.contains("/api/episodes/watched"))marks.incrementAndGet();
            return new Response(url,200,"text/html",ACCOUNT.replace("synthetic-user","synthetic-user-"+users.get()),null);
        }};
        SiteClient c=new SiteClient(fake,()->1000);c.login("first@example.invalid",new char[]{'x'});String firstScope=c.accountScope();
        java.util.concurrent.ExecutorService pool=java.util.concurrent.Executors.newSingleThreadExecutor();
        try{
            var old=pool.submit(()->c.accountList("watchlist","",null));assertTrue(waiting.await(3,java.util.concurrent.TimeUnit.SECONDS));
            c.logout();c.login("second@example.invalid",new char[]{'y'});release.countDown();
            try{old.get();fail();}catch(java.util.concurrent.ExecutionException expected){assertTrue(expected.getCause() instanceof IOException);}
            assertTrue(c.signedIn());assertNotEquals(firstScope,c.accountScope());c.markSeen(new EpisodePage("Synthetic",List.of(),6,9,1,1),firstScope);assertEquals(0,marks.get());
        }finally{release.countDown();pool.shutdownNow();}
    }

    @Test public void allAccountListsResolveOpenLinksFromOneCachedCatalogue()throws Exception{
        int[] catalogueCalls={0};
        HttpTransport fake=new HttpTransport(){@Override public Response send(String url,String method,String body,Map<String,String> headers,CookieManager jar){
            String content;
            if(url.endsWith("/animes")){catalogueCalls[0]++;content="<a href='/anime/alpha' title='Alpha &amp; Omega'><img src='/poster.jpg'></a><a href='/anime/other'>Other</a>";}
            else if(url.contains("watchlist")||url.contains("subscribed")||url.endsWith("/account/collections/9"))content="<main><div><a href='/anime/alpha'>Open</a><a href='/anime/alpha'>Open</a></div></main>";
            else content=url.endsWith("/login")&&method.equals("GET")?LOGIN:ACCOUNT;
            return new Response(url,200,"text/html",content,null);
        }};
        SiteClient c=new SiteClient(fake,()->1000);c.login("synthetic@example.invalid",new char[]{'x'});
        for(String kind:List.of("watchlist","subscribed")){AccountPage page=c.accountList(kind,"",null);assertEquals(1,page.items().size());assertEquals("Alpha & Omega",page.items().get(0).title());assertEquals(SiteParser.BASE+"/poster.jpg",page.items().get(0).poster());}
        assertEquals("Alpha & Omega",c.collectionItems(9).items().get(0).title());assertEquals(1,catalogueCalls[0]);
    }
    @Test public void listTitlesSurviveAnUnavailableCatalogue()throws Exception{
        HttpTransport fake=new HttpTransport(){@Override public Response send(String url,String method,String body,Map<String,String> headers,CookieManager jar)throws IOException{
            if(url.endsWith("/animes"))throw new IOException("offline");
            String content=url.contains("watchlist")?"<main><article><h3>Actual title</h3><a href='/anime/actual'>Open</a></article><a href='/anime/no-metadata'>Open</a></main>":url.endsWith("/login")&&method.equals("GET")?LOGIN:ACCOUNT;
            return new Response(url,200,"text/html",content,null);
        }};
        SiteClient c=new SiteClient(fake,()->1000);c.login("synthetic@example.invalid",new char[]{'x'});AccountPage page=c.accountList("watchlist","",null);assertEquals("Actual title",page.items().get(0).title());assertEquals("no metadata",page.items().get(1).title());
    }

    @Test public void sessionRestoresCookiesAndRealmWithoutSavingPassword()throws Exception{
        HttpTransport fake=new HttpTransport(){@Override public Response send(String url,String method,String body,Map<String,String> headers,CookieManager jar){if(method.equals("POST")){java.net.HttpCookie cookie=new java.net.HttpCookie("session","synthetic-cookie");cookie.setDomain("aniworld.to");cookie.setPath("/");cookie.setHttpOnly(true);cookie.setSecure(true);jar.getCookieStore().add(java.net.URI.create(SiteParser.BASE),cookie);}return new Response(url,200,"text/html",url.endsWith("/login")&&method.equals("GET")?LOGIN:ACCOUNT,null);}};
        SiteClient first=new SiteClient(fake,()->1000);first.login("synthetic@example.invalid","synthetic-password".toCharArray());String state=first.exportSession();assertFalse(state.isBlank());assertFalse(state.contains("synthetic-password"));SiteClient restored=new SiteClient(fake,()->1000);assertTrue(restored.restoreSession(state));assertEquals(first.accountScope(),restored.accountScope());restored.validateSession();restored.logout();assertEquals("",restored.exportSession());assertFalse(new SiteClient().restoreSession(state.replace("aniworld.to","foreign.invalid")));
    }
    @Test public void toggleAcceptsNumericFlagsAndVerifiesAmbiguousResponseWithoutRetoggling()throws Exception{
        int[] writes={0};HttpTransport fake=new HttpTransport(){@Override public Response send(String url,String method,String body,Map<String,String> headers,CookieManager jar){if(url.contains("/series/")){writes[0]++;return new Response(url,200,"application/json",writes[0]==1?"{\"active\":1}":"{\"ok\":true}",null);}String content=url.contains("watchlist")?"<main><a href='/anime/demo'>Open</a></main>":url.endsWith("/login")&&method.equals("GET")?LOGIN:ACCOUNT;return new Response(url,200,"text/html",content,null);}};
        SiteClient c=new SiteClient(fake,()->1000);c.login("synthetic@example.invalid",new char[]{'x'});Anime anime=new Anime(SiteParser.BASE+"/anime/demo","Demo","","","","","",6);assertTrue(c.toggleSeries(anime,false));assertTrue(c.toggleSeries(anime,false));assertEquals(2,writes[0]);
    }
    @Test public void commentsAreReadableButGuestCannotPostAndWritesUseEpisodeContract()throws Exception{
        int[] posts={0};HttpTransport fake=new HttpTransport(){@Override public Response send(String url,String method,String body,Map<String,String> headers,CookieManager jar){if(url.contains("/comments")){if(method.equals("POST")){posts[0]++;assertTrue(url.endsWith("/api/episodes/9/comments"));assertTrue(body.contains("\"spoiler\":true"));assertTrue(body.contains("hello"));return new Response(url,200,"application/json","{\"id\":1}",null);}return new Response(url,200,"application/json","{\"current_page\":1,\"last_page\":2,\"data\":[{\"id\":1,\"body\":\"<p>Text</p>\",\"spoiler\":true,\"user\":{\"username\":\"Example\"}}]}",null);}return new Response(url,200,"text/html",url.endsWith("/login")&&method.equals("GET")?LOGIN:ACCOUNT,null);}};
        SiteClient c=new SiteClient(fake,()->1000);assertEquals("Text",c.comments(6,0,1).items().get(0).body());assertEquals(2,c.comments(6,0,1).nextPage());try{c.postComment(9,"hello",true,"guest");fail();}catch(IOException expected){}assertEquals(0,posts[0]);c.login("synthetic@example.invalid",new char[]{'x'});c.postComment(9,"hello",true,c.accountScope());assertEquals(1,posts[0]);
    }

}
