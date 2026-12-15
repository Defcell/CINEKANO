package de.defcell.cinekano.core;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import java.util.function.LongSupplier;
import com.google.gson.*;
import static de.defcell.cinekano.core.Models.*;
import de.defcell.cinekano.core.Models.Collection;

/** Session-bound AniWorld data client. No password or cookies are written to disk. */
public final class SiteClient {
    private volatile Runnable sessionChanged=()->{};private long sessionIssuedAt;
    private volatile CookieManager cookies=new CookieManager(null,CookiePolicy.ACCEPT_ORIGINAL_SERVER);
    private final HttpTransport transport;
    private final LongSupplier clock;
    private volatile boolean signedIn;
    private volatile String csrf="",profile="",language="de";
    private volatile List<Anime> catalog;
    private volatile Home home;
    private volatile long homeAt,catalogAt;
    private volatile boolean homeStale,catalogStale;
    public record Response(String url,String html,int status) {}
    public SiteClient(){this(new HttpTransport(),System::currentTimeMillis);}
    public SiteClient(HttpTransport transport,LongSupplier clock){this.transport=transport;this.clock=clock;}
    public boolean signedIn(){return signedIn;}
    public boolean homeStale(){return homeStale;}
    public boolean catalogStale(){return catalogStale;}
    public synchronized String accountScope(){
        if(!signedIn)return "guest";
        try{byte[] bytes=MessageDigest.getInstance("SHA-256").digest(profile.getBytes(StandardCharsets.UTF_8));StringBuilder key=new StringBuilder();for(int i=0;i<10;i++)key.append(String.format(Locale.ROOT,"%02x",bytes[i]));return key.toString();}
        catch(Exception e){return "account";}
    }
    public void language(String value){String lang="en".equals(value)?"en":"de";if(!lang.equals(language)){language=lang;homeAt=0;catalogAt=0;}}
    public Home home()throws IOException{return home(false);}
    public Home home(boolean force)throws IOException{
        Home cached=home;if(!force&&cached!=null&&fresh(homeAt,300_000))return cached;
        try{
            Home next=SiteParser.home(get(SiteParser.BASE+"/").html());
            if(next.shelves().isEmpty())throw new IOException("Die Startseite konnte nicht gelesen werden. Bitte später erneut versuchen.");
            home=next;homeAt=clock.getAsLong();homeStale=false;return next;
        }catch(IOException e){if(cached!=null){homeStale=true;return cached;}throw e;}
    }
    public List<Anime> catalog()throws IOException{return catalog(false);}
    public List<Anime> catalog(boolean force)throws IOException{
        List<Anime> cached=catalog;if(!force&&cached!=null&&fresh(catalogAt,21_600_000))return cached;
        try{
            List<Anime> next=SiteParser.catalog(get(SiteParser.BASE+"/animes").html());
            if(next.isEmpty())throw new IOException("Der Katalog konnte nicht geladen werden. Deine gespeicherten Daten bleiben erhalten.");
            catalog=next;catalogAt=clock.getAsLong();catalogStale=false;return next;
        }catch(IOException e){if(cached!=null){catalogStale=true;return cached;}throw e;}
    }
    private Map<String,List<Anime>> genreIndex;
    public synchronized List<Link> genres()throws IOException{
        genreIndex=GenreIndex.parse(get(SiteParser.BASE+"/animes?by=genre").html(),SiteParser.BASE,SiteParser::siteUrl);
        return GenreIndex.options(genreIndex);
    }
    public synchronized AccountPage browseGenre(String query,String genre)throws IOException{
        if(genreIndex==null)genres();return GenreIndex.search(genreIndex,genre,query);
    }
    private boolean fresh(long at,long ttl){long age=clock.getAsLong()-at;return at>0&&age>=0&&age<ttl;}
    public String cover(Anime anime)throws IOException{
        if(!anime.poster().isBlank())return anime.poster();
        try{JsonObject result=JsonParser.parseString(get(SiteParser.BASE+"/api/search/suggest?term="+enc(anime.title())).html()).getAsJsonObject();for(JsonElement value:result.getAsJsonArray("shows")){JsonObject item=value.getAsJsonObject();if(SiteParser.seriesKey(SiteParser.siteUrl(string(item,"url"))).equals(SiteParser.seriesKey(anime.url()))){String poster=string(item,"poster");if(poster.matches("[A-Za-z0-9._-]+"))return SiteParser.BASE+"/media/images/channel/desktop/"+poster;String safe=SiteParser.siteUrl(poster);if(!safe.isBlank())return safe;}}}catch(RuntimeException ignored){}
        return detail(anime.url()).anime().poster();
    }
    public Detail detail(String url)throws IOException{
        Response r=get(url);Detail d=SiteParser.detail(r.html(),r.url());
        if(d.anime().title().isBlank())throw new IOException("Diese Serie konnte nicht gelesen werden.");return d;
    }
    public EpisodePage episode(String url)throws IOException{Response r=get(url);return SiteParser.episode(r.html(),r.url());}
    public synchronized void login(String email,char[] password)throws IOException{
        cookies=new CookieManager(null,CookiePolicy.ACCEPT_ORIGINAL_SERVER);signedIn=false;profile="";csrf="";home=null;homeAt=0;
        try{
            LoginForm form=SiteParser.loginForm(get(SiteParser.BASE+"/login").html());
            String body="_token="+enc(form.token())+"&email="+enc(email)+"&password="+enc(new String(password));
            Response result=siteRequest(form.action(),body,false,false,SiteParser.BASE+"/login");
            if(result.status()>=400||!SiteParser.authenticated(result.html())){
                Response check=get(SiteParser.BASE+"/account");
                if(!SiteParser.authenticated(check.html()))throw new IOException(SiteParser.loginError(result.html()));
                result=check;
            }
            // Validate against the protected dashboard even if the redirect landed on a public page.
            Response account=get(SiteParser.BASE+"/account");
            if(!SiteParser.authenticated(account.html())||account.url().contains("/login"))throw new IOException("Die Anmeldung wurde nicht bestätigt.");
            profile=SiteParser.accountProfile(account.html());if(profile.isBlank())profile=UUID.randomUUID().toString();
            signedIn=true;sessionIssuedAt=System.currentTimeMillis();homeAt=0;
        }catch(IllegalArgumentException ex){throw new IOException("Das Anmeldeformular konnte nicht gelesen werden.");}
        finally{Arrays.fill(password,'\0');if(!signedIn){cookies.getCookieStore().removeAll();csrf="";}sessionChanged.run();}
    }
    public synchronized void logout()throws IOException{
        try{
            if(signedIn){ensureCsrf();siteRequest(SiteParser.BASE+"/logout","_token="+enc(csrf),false,false,SiteParser.BASE+"/account");}
        }finally{cookies=new CookieManager(null,CookiePolicy.ACCEPT_ORIGINAL_SERVER);signedIn=false;csrf="";profile="";home=null;homeAt=0;sessionChanged.run();}
    }
    public AccountPage accountList(String kind,String query,String nextUrl)throws IOException{
        requireLogin();String suffix=switch(kind){case "subscribed"->"subscribed";case "watch-history"->"watch-history";default->"watchlist";};
        String url=SiteParser.BASE+"/account/"+suffix+"?per=50&q="+enc(query==null?"":query);
        if(nextUrl!=null&&!nextUrl.isBlank()){
            String safe=SiteParser.siteUrl(nextUrl);
            if(safe.isBlank()||!URI.create(safe).getPath().equals("/account/"+suffix))throw new IOException("Ungültige nächste Listenseite.");url=safe;
        }
        Response r=authorized(url);return accountTitles(SiteParser.accountList(r.html(),url));
    }
    private AccountPage accountTitles(AccountPage page){
        if(page.items().isEmpty())return page;
        Map<String,Anime> names=new HashMap<>();
        // One cached catalogue lookup serves the entire page, rather than one
        // extra detail request per entry. Membership comes only from the account page.
        try{for(Anime anime:catalog())names.put(SiteParser.seriesKey(anime.url()),anime);}catch(IOException ignored){}
        List<Anime> items=new ArrayList<>();
        for(Anime raw:page.items()){
            Anime known=names.get(SiteParser.seriesKey(raw.url()));
            String title=known==null?raw.title():known.title();
            if(title.isBlank()){String path=URI.create(SiteParser.seriesKey(raw.url())).getPath();title=path.substring(path.lastIndexOf('/')+1).replace('-', ' ');}
            String poster=raw.poster().isBlank()&&known!=null?known.poster():raw.poster();
            items.add(new Anime(raw.url(),title,poster,raw.backdrop(),raw.description(),raw.label(),known==null?title:known.aliases(),raw.seriesId(),raw.portraitBackdrop()));
        }
        return new AccountPage(items,page.nextUrl());
    }
    public Membership membership(Anime anime)throws IOException{
        String key=SiteParser.seriesKey(anime.url());return new Membership(containsOnServer("watchlist",key),containsOnServer("subscribed",key));
    }
    public boolean toggleSeries(Anime anime,boolean subscription)throws IOException{
        requireLogin();if(anime.seriesId()<=0)throw new IOException("Die Serienkennung fehlt. Bitte die Serie neu laden.");ensureCsrf();
        String path="/series/"+anime.seriesId()+(subscription?"/favorite/toggle":"/watch-later/toggle");
        JsonObject obj=jsonObject(siteRequest(SiteParser.BASE+path,"",true,true,anime.url()));
        Boolean active=booleanValue(obj.get("active"));if(active!=null)return active;
        // Never repeat a toggle when a response shape changes: read the actual list.
        return containsOnServer(subscription?"subscribed":"watchlist",SiteParser.seriesKey(anime.url()));
    }
    private boolean containsOnServer(String kind,String key)throws IOException{
        String url=SiteParser.BASE+"/account/"+kind+"?per=250";
        for(int page=0;page<50;page++){Response r=authorized(url);AccountPage list=SiteParser.accountList(r.html(),url);if(list.items().stream().anyMatch(a->SiteParser.seriesKey(a.url()).equals(key)))return true;if(list.nextUrl().isBlank())return false;url=list.nextUrl();}throw new IOException("Die Liste ist zu groß. Bitte erneut laden.");
    }
    private static Boolean booleanValue(JsonElement value){if(value==null||!value.isJsonPrimitive())return null;String raw=value.getAsString();if(raw.equalsIgnoreCase("true")||raw.equals("1"))return true;if(raw.equalsIgnoreCase("false")||raw.equals("0"))return false;return null;}
    public List<Collection> collections()throws IOException{
        requireLogin();Response r=authorized(SiteParser.BASE+"/api/collections/my?term=");
        try{
            JsonArray array=JsonParser.parseString(r.html()).getAsJsonArray();List<Collection> result=new ArrayList<>();
            for(JsonElement item:array){JsonObject o=item.getAsJsonObject();result.add(new Collection(o.get("id").getAsLong(),o.get("title").getAsString(),o.get("items_count").getAsInt()));}return result;
        }catch(RuntimeException e){throw new IOException("Die Sammlungen konnten nicht gelesen werden.");}
    }
    public Set<Long> collectionsFor(long seriesId)throws IOException{
        requireLogin();JsonObject obj=jsonObject(authorized(SiteParser.BASE+"/api/collections/for-series/"+seriesId));
        Set<Long> result=new HashSet<>();try{for(JsonElement e:obj.getAsJsonArray("collection_ids"))result.add(e.getAsLong());}catch(RuntimeException e){throw new IOException("Die Zuordnung konnte nicht gelesen werden.");}return result;
    }
    public void collectionMembership(long collectionId,long seriesId,boolean on)throws IOException{
        requireLogin();ensureCsrf();if(collectionId<=0||seriesId<=0)throw new IOException("Ungültige Sammlung.");
        String body=new Gson().toJson(Map.of("collection_id",collectionId,"series_id",seriesId,"on",on));
        JsonObject result=jsonObject(siteRequest(SiteParser.BASE+"/api/collections/toggle",body,true,true,SiteParser.BASE+"/account/collections"));
        if(!result.has("ok")||!result.get("ok").getAsBoolean())throw new IOException("Die Sammlung wurde nicht bestätigt.");
    }
    public AccountPage collectionItems(long id)throws IOException{
        requireLogin();if(id<=0)throw new IOException("Ungültige Sammlung.");String url=SiteParser.BASE+"/account/collections/"+id;return accountTitles(SiteParser.accountList(authorized(url).html(),url));
    }
    public Collection createCollection(String title,String description)throws IOException{
        requireLogin();validateCollection(title,description);Set<Long> previous=new HashSet<>();for(Collection c:collections())previous.add(c.id());
        authorized(SiteParser.BASE+"/account/collections");ensureCsrf();
        siteRequest(SiteParser.BASE+"/account/collections","_token="+enc(csrf)+"&title="+enc(title.trim())+"&description="+enc(description.trim()),false,true,SiteParser.BASE+"/account/collections");
        for(Collection c:collections())if(!previous.contains(c.id())&&c.title().equals(title.trim()))return c;
        throw new IOException("Die neue Sammlung wurde nicht eindeutig bestätigt. Bitte die Liste neu laden.");
    }
    public CollectionDetails collectionDetails(long id)throws IOException{
        String html=authorized(SiteParser.BASE+"/account/collections/"+id).html();org.jsoup.nodes.Element form=collectionForm(html,id,false);
        org.jsoup.nodes.Element title=form.selectFirst("input[name=title]"),description=form.selectFirst("textarea[name=description],input[name=description]"),visibility=form.selectFirst("input[name=is_public]");
        return new CollectionDetails(id,title==null?"":title.val(),description==null?"":description.val(),visibility!=null&&visibility.hasAttr("checked"));
    }
    public void editCollection(long id,String title,String description,boolean isPublic)throws IOException{
        validateCollection(title,description);String url=SiteParser.BASE+"/account/collections/"+id;String html=authorized(url).html();org.jsoup.nodes.Element form=collectionForm(html,id,false);
        String body=formFields(form)+"&title="+enc(title.trim())+"&description="+enc(description.trim())+"&is_public="+(isPublic?"1":"0");
        siteRequest(url,body,false,true,url);CollectionDetails check=collectionDetails(id);
        if(!check.title().equals(title.trim())||!check.description().equals(description.trim())||check.isPublic()!=isPublic)throw new IOException("Die Änderung wurde nicht eindeutig bestätigt. Bitte die Sammlung neu laden.");
    }
    public void deleteCollection(long id)throws IOException{
        String url=SiteParser.BASE+"/account/collections/"+id;String html=authorized(url).html();org.jsoup.nodes.Element form=collectionForm(html,id,true);
        siteRequest(url,formFields(form),false,true,url);if(collections().stream().anyMatch(c->c.id()==id))throw new IOException("Das Entfernen wurde nicht bestätigt. Bitte die Liste neu laden.");
    }
    private static void validateCollection(String title,String description)throws IOException{if(title==null||title.trim().isEmpty()||title.length()>160||description==null||description.length()>500)throw new IOException("Name: 1–160 Zeichen; Beschreibung: höchstens 500 Zeichen.");}
    private static org.jsoup.nodes.Element collectionForm(String html,long id,boolean deletion)throws IOException{
        for(org.jsoup.nodes.Element form:org.jsoup.Jsoup.parse(html).select("form[action]")){
            if(!SiteParser.siteUrl(form.attr("action")).equals(SiteParser.BASE+"/account/collections/"+id))continue;
            org.jsoup.nodes.Element method=form.selectFirst("input[name=_method]");String override=method==null?"":method.val().toUpperCase(Locale.ROOT);
            if(deletion?override.equals("DELETE"):(override.equals("PUT")||override.equals("PATCH"))&&form.selectFirst("input[name=title]")!=null)return form;
        }throw new IOException("Dieses Sammlungsformular konnte nicht sicher gelesen werden.");
    }
    private static String formFields(org.jsoup.nodes.Element form)throws IOException{
        org.jsoup.nodes.Element token=form.selectFirst("input[name=_token]"),method=form.selectFirst("input[name=_method]");
        if(token==null||token.val().isBlank()||method==null)throw new IOException("Das Formular muss neu geladen werden.");
        return "_token="+enc(token.val())+"&_method="+enc(method.val());
    }
    public Map<String,List<CalendarEpisode>> calendar()throws IOException{
        Response response=get(SiteParser.BASE+"/api/calendar");
        try{
            JsonObject data=JsonParser.parseString(response.html()).getAsJsonObject();Map<String,List<CalendarEpisode>> days=new TreeMap<>();
            for(var day:data.entrySet()){
                List<CalendarEpisode> entries=new ArrayList<>();
                for(JsonElement value:day.getValue().getAsJsonArray()){
                    JsonObject e=value.getAsJsonObject();String url=SiteParser.siteUrl(string(e,"url"));
                    entries.add(new CalendarEpisode(day.getKey(),string(e,"time"),string(e,"title"),url,SiteParser.siteUrl(e.has("cover_url")?string(e,"cover_url"):string(e,"poster")),string(e,"language"),e.has("released")&&e.get("released").getAsBoolean()));
                }days.put(day.getKey(),entries);
            }return days;
        }catch(RuntimeException e){throw new IOException("Der Kalender konnte nicht gelesen werden.");}
    }
    private static String string(JsonObject obj,String key){JsonElement e=obj.get(key);return e==null||e.isJsonNull()?"":e.getAsString();}
    public void markSeen(EpisodePage page)throws IOException{markSeen(page,accountScope());}
    public synchronized void markSeen(EpisodePage page,String expectedScope)throws IOException{
        requireLogin();if(!accountScope().equals(expectedScope)||page.seriesId()<=0||page.episodeId()<=0)return;ensureCsrf();
        String body=new Gson().toJson(Map.of("series_id",page.seriesId(),"episode_id",page.episodeId(),"season_no",page.seasonNumber(),"episode_no",page.episodeNumber(),"seen",true));
        jsonObject(siteRequest(SiteParser.BASE+"/api/episodes/watched",body,true,true,SiteParser.BASE+"/"));
    }
    private JsonObject jsonObject(Response r)throws IOException{try{return JsonParser.parseString(r.html()).getAsJsonObject();}catch(RuntimeException e){throw new IOException("Unerwartete Antwort. Bitte die Daten neu laden.");}}
    private void requireLogin()throws IOException{if(!signedIn)throw new IOException("Bitte melde dich mit deinem AniWorld-Konto an.");}
    private void ensureCsrf()throws IOException{if(csrf.isBlank())authorized(SiteParser.BASE+"/account");if(csrf.isBlank())throw new IOException("Die Sitzung muss neu angemeldet werden.");}
    private Response authorized(String url)throws IOException{
        requireLogin();Response r=get(url);
        boolean loginForm=r.html().trim().startsWith("<")&&org.jsoup.Jsoup.parse(r.html()).selectFirst("form[action='/login'],form[action='https://aniworld.to/login']")!=null;
        if(URI.create(r.url()).getPath().equals("/login")||loginForm){signedIn=false;sessionChanged.run();throw new IOException("Deine Sitzung ist abgelaufen. Bitte erneut anmelden.");}return r;
    }
    public Response get(String url)throws IOException{return siteRequest(url,null,false,false,SiteParser.BASE+"/");}
    private Response siteRequest(String initial,String body,boolean ajax,boolean write,String referer)throws IOException{
        String current=initial;CookieManager session=cookies;
        for(int hops=0;hops<6;hops++){
            if(SiteParser.siteUrl(current).isBlank())throw new IOException("Fremde AniWorld-Weiterleitung abgelehnt.");
            Map<String,String> headers=new HashMap<>();headers.put("Accept-Language",language.equals("en")?"en-US,en;q=0.9":"de-DE,de;q=0.9");headers.put("Referer",referer);
            if(ajax){headers.put("Accept","application/json");headers.put("X-Requested-With","XMLHttpRequest");if(!csrf.isBlank())headers.put("X-CSRF-TOKEN",csrf);}
            if(body!=null){headers.put("Origin",SiteParser.BASE);headers.put("Content-Type",write&&body.startsWith("{")?"application/json":"application/x-www-form-urlencoded; charset=UTF-8");}
            HttpTransport.Response r=transport.send(current,body==null?"GET":"POST",body,headers,session);
            if(session!=cookies)throw new IOException("Das Konto wurde gewechselt. Bitte die Daten neu laden.");
            if(r.status()>=300&&r.status()<400){
                if(r.location()==null)throw new IOException("Ungültige Weiterleitung.");
                if(body!=null&&(r.status()==307||r.status()==308))throw new IOException("Diese Anmeldeweiterleitung wird nicht unterstützt.");
                current=URI.create(current).resolve(r.location()).toString();body=null;continue;
            }
            if(r.status()==401||r.status()==419){signedIn=false;throw new IOException("Die Sitzung ist abgelaufen. Bitte erneut anmelden.");}
            if(r.status()==403||StreamResolver.challenge(r.body()))throw new IOException("Die Website verlangt gerade eine zusätzliche Prüfung. Bitte später erneut versuchen.");
            if(r.status()==429)throw new IOException("Zu viele Anfragen. Bitte etwas warten.");
            if(r.status()>=400&&!(r.status()==422&&!write))throw new IOException("Die Website ist gerade nicht erreichbar ("+r.status()+").");
            // JSON fields may contain markup-like user text. Only HTML responses supply CSRF metadata.
            String token=r.type().toLowerCase(Locale.ROOT).contains("html")?SiteParser.csrf(r.body()):"";if(!token.isBlank())csrf=token;
            if(signedIn)sessionChanged.run();return new Response(current,r.body(),r.status());
        }
        throw new IOException("Zu viele Weiterleitungen.");
    }
    public CommentsPage comments(long seriesId,long episodeId,int page)throws IOException{
        if(seriesId<=0&&episodeId<=0)throw new IOException("Kommentare noch nicht verfügbar.");Response r=get(SiteParser.BASE+(episodeId>0?"/api/episodes/"+episodeId:"/api/series/"+seriesId)+"/comments?sort=newest&page="+Math.max(1,page));
        try{JsonObject data=JsonParser.parseString(r.html()).getAsJsonObject();List<Comment> comments=new ArrayList<>();for(JsonElement value:data.getAsJsonArray("data")){JsonObject item=value.getAsJsonObject(),user=item.has("user")&&item.get("user").isJsonObject()?item.getAsJsonObject("user"):new JsonObject();String author=string(user,"username");if(author.isBlank())author=string(user,"name");String body=org.jsoup.Jsoup.parse(string(item,"body")).text();Boolean spoiler=booleanValue(item.get("spoiler"));if(spoiler==null)spoiler=booleanValue(item.get("spoiler_requested"));comments.add(new Comment(item.get("id").getAsLong(),author,body,Boolean.TRUE.equals(spoiler)));}int current=data.has("current_page")?data.get("current_page").getAsInt():page,last=data.has("last_page")?data.get("last_page").getAsInt():page;return new CommentsPage(comments,current<last?current+1:0);}catch(RuntimeException invalid){throw new IOException("Kommentare konnten nicht gelesen werden.");}
    }
    public synchronized void postComment(long episodeId,String text,boolean spoiler,String expectedScope)throws IOException{
        requireLogin();if(!accountScope().equals(expectedScope))throw new IOException("Das Konto wurde gewechselt.");if(episodeId<=0||text==null||text.trim().isBlank()||text.length()>5000)throw new IOException("Kommentar ungültig (maximal 5000 Zeichen).");ensureCsrf();String body=new Gson().toJson(Map.of("body",text.trim(),"spoiler",spoiler));jsonObject(siteRequest(SiteParser.BASE+"/api/episodes/"+episodeId+"/comments",body,true,true,SiteParser.BASE+"/"));
    }
    public void onSessionChanged(Runnable listener){sessionChanged=listener==null?()->{}:listener;}
    public synchronized void validateSession()throws IOException{if(signedIn)authorized(SiteParser.BASE+"/account");}
    /** Sensitive runtime data. The Android layer encrypts this snapshot; never log it. */
    public synchronized String exportSession(){
        if(!signedIn)return "";long now=System.currentTimeMillis(),limit=sessionIssuedAt+30L*86400000;if(limit<=now)return "";
        JsonObject state=new JsonObject();state.addProperty("issued",sessionIssuedAt);state.addProperty("profile",profile);state.addProperty("csrf",csrf);JsonArray list=new JsonArray();
        synchronized(cookies){for(HttpCookie cookie:cookies.getCookieStore().getCookies()){
            String domain=cookie.getDomain();if(domain!=null&&!domain.equalsIgnoreCase("aniworld.to")&&!domain.equalsIgnoreCase(".aniworld.to"))continue;
            if(cookie.hasExpired())continue;JsonObject value=new JsonObject();value.addProperty("name",cookie.getName());value.addProperty("value",cookie.getValue());value.addProperty("domain",domain==null?"aniworld.to":domain);value.addProperty("path",cookie.getPath()==null?"/":cookie.getPath());value.addProperty("httpOnly",cookie.isHttpOnly());value.addProperty("expiry",cookie.getMaxAge()<0?limit:Math.min(limit,now+cookie.getMaxAge()*1000L));list.add(value);
        }}state.add("cookies",list);return list.isEmpty()?"":state.toString();
    }
    public synchronized boolean restoreSession(String value){
        if(value==null||value.isBlank()||value.length()>65536)return false;
        try{JsonObject state=JsonParser.parseString(value).getAsJsonObject();long now=System.currentTimeMillis(),issued=state.get("issued").getAsLong();if(issued>now||now-issued>30L*86400000)return false;
            CookieManager restored=new CookieManager(null,CookiePolicy.ACCEPT_ORIGINAL_SERVER);JsonArray list=state.getAsJsonArray("cookies");if(list.size()>100)return false;
            for(JsonElement entry:list){JsonObject c=entry.getAsJsonObject();String domain=string(c,"domain");long expiry=c.get("expiry").getAsLong();if((!domain.equalsIgnoreCase("aniworld.to")&&!domain.equalsIgnoreCase(".aniworld.to"))||expiry<=now)continue;
                HttpCookie cookie=new HttpCookie(string(c,"name"),string(c,"value"));cookie.setDomain(domain);String path=string(c,"path");cookie.setPath(path.startsWith("/")?path:"/");cookie.setSecure(true);cookie.setHttpOnly(c.has("httpOnly")&&c.get("httpOnly").getAsBoolean());cookie.setMaxAge(Math.max(1,(Math.min(expiry,issued+30L*86400000)-now)/1000));restored.getCookieStore().add(URI.create(SiteParser.BASE),cookie);
            }if(restored.getCookieStore().getCookies().isEmpty())return false;String restoredProfile=string(state,"profile"),token=string(state,"csrf");if(restoredProfile.isBlank()||restoredProfile.length()>1000||token.length()>4096)return false;cookies=restored;profile=restoredProfile;csrf=token;sessionIssuedAt=issued;signedIn=true;return true;
        }catch(RuntimeException invalid){return false;}
    }
    public Media resolve(Provider provider)throws IOException{return new StreamResolver(transport,cookies).resolve(provider);}
    public static byte[] readLimited(InputStream in,int max)throws IOException{
        ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] buffer=new byte[8192];int count;
        while((count=in.read(buffer))!=-1){if(out.size()+count>max)throw new IOException("Antwort ist zu groß.");out.write(buffer,0,count);}return out.toByteArray();
    }
    private static String enc(String s){try{return URLEncoder.encode(s,"UTF-8");}catch(UnsupportedEncodingException e){throw new AssertionError(e);}}
}
