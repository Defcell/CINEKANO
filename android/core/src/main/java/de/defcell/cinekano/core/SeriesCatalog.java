package de.defcell.cinekano.core;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.*;
import org.jsoup.Jsoup;
import org.jsoup.nodes.*;
import static de.defcell.cinekano.core.Models.*;

/** Native catalogue, season and episode parsing with a separate public session. */
public final class SeriesCatalog implements CatalogSource {
    private final CatalogHttp http;private volatile Home cached;private volatile long cachedAt;
    private AccountPage cachedCatalog;private long catalogAt;
    public SeriesCatalog(CatalogConfig config,HttpTransport transport){http=new CatalogHttp(config,transport);}
    public String id(){return "series";}public String url(String candidate){return http.url(candidate);}
    public synchronized Home home(boolean force)throws IOException{
        if(force){cachedCatalog=null;catalogAt=0;}
        if(!force&&cached!=null&&System.currentTimeMillis()-cachedAt<300000)return cached;var r=http.get("/");var d=Jsoup.parse(r.body(),r.url());var cards=CatalogMarkup.cards(d,http,id());if(cards.isEmpty())throw new IOException("Der Serienkatalog konnte nicht gelesen werden.");
        List<Shelf> shelves=new ArrayList<>();
        Element trending=d.selectFirst(".trending-widget"),recent=d.selectFirst(".new-shows-slider");
        if(trending!=null){var items=CatalogMarkup.cards(trending,http,id());if(!items.isEmpty())shelves.add(new Shelf("Angesagt",items));}
        if(recent!=null){var items=CatalogMarkup.cards(recent,http,id());if(!items.isEmpty())shelves.add(new Shelf("Neu hinzugefügt",items));}
        if(shelves.isEmpty())shelves.add(new Shelf("Serien entdecken",cards));
        Home result=new Home(cards.subList(0,Math.min(6,cards.size())),shelves);cached=result;cachedAt=System.currentTimeMillis();return result;
    }
    public synchronized AccountPage browse(String query,String next)throws IOException{
        boolean complete=query.isBlank()&&(next==null||next.isBlank());
        long age=System.currentTimeMillis()-catalogAt;
        if(complete&&cachedCatalog!=null&&age>=0&&age<300000)return cachedCatalog;
        var r=http.get(next==null||next.isBlank()?(query.isBlank()?"/serien":"/suche?term="+URLEncoder.encode(query,StandardCharsets.UTF_8)):next);var d=Jsoup.parse(r.body(),r.url());
        AccountPage page=new AccountPage(CatalogMarkup.cards(d,http,id()),CatalogMarkup.next(d,http));
        if(complete){cachedCatalog=page;catalogAt=System.currentTimeMillis();}
        return page;
    }
    private Map<String,List<Anime>> genreIndex;
    public synchronized List<Link> genres()throws IOException{
        var r=http.get("/serien?by=genre");genreIndex=GenreIndex.parse(r.body(),r.url(),this::url);return GenreIndex.options(genreIndex);
    }
    public synchronized AccountPage browse(String query,String next,String genre)throws IOException{
        if(genre.isBlank())return browse(query,next);if(genreIndex==null)genres();return GenreIndex.search(genreIndex,genre,query);
    }
    public Detail detail(String requested)throws IOException{
        var r=http.get(requested);Document d=Jsoup.parse(r.body(),r.url());String title=CatalogMarkup.text(d,"h1");if(title.isBlank())throw new IOException("Dieser Titel ist gerade nicht verfügbar.");
        String root=ContentIds.rootUrl(r.url()),poster="";for(Element img:d.select("img[data-src],img[src]")){String raw=img.hasAttr("data-src")?img.attr("data-src"):img.attr("src");if(raw.contains("/channel/")){poster=CatalogMarkup.asset(r.url(),raw);break;}}
        String backdrop=CatalogMarkup.asset(r.url(),CatalogMarkup.meta(d,"og:image"));if(poster.isBlank())poster=backdrop;
        Anime anime=new Anime(root,title,poster,backdrop,CatalogMarkup.text(d,".description-text"),CatalogMarkup.information(d),title,0);
        Map<String,Link> seasons=new LinkedHashMap<>();for(Element a:d.select("a[href*=staffel-]")){String u=url(a.absUrl("href"));Matcher n=Pattern.compile("/staffel-(\\d+)$").matcher(u);if(n.find()&&ContentIds.seriesKey(u).equals(ContentIds.seriesKey(root)))seasons.put(u,new Link("Staffel "+n.group(1),u));}
        List<Link> ordered=new ArrayList<>(seasons.values());ordered.sort(Comparator.comparingInt(a->number(a.url(),"staffel")));
        List<Episode> episodes=new ArrayList<>();Set<String> seen=new HashSet<>();
        for(Element row:d.select(".episode-row")){
            String target=row.hasAttr("href")?row.absUrl("href"):"";if(target.isBlank()){Element a=row.selectFirst("a[href*=episode-]");if(a!=null)target=a.absUrl("href");}
            if(target.isBlank()){Matcher m=Pattern.compile("(?:window\\.)?location(?:\\.href)?\\s*=\\s*['\"]([^'\"]+)['\"]").matcher(row.attr("onclick"));if(m.find())target=m.group(1);}
            target=url(target);String n=CatalogMarkup.text(row,".episode-number-cell,th");if(n.isBlank())n=String.valueOf(number(target,"episode"));
            String ep=CatalogMarkup.text(row,".episode-title-ger");if(ep.isBlank())ep=CatalogMarkup.text(row,".episode-title-eng,.episode-title-cell");
            String key=target.isBlank()?n:target;if(!seen.add(key))continue;
            boolean available=!target.isBlank()&&!row.hasClass("disabled")&&!row.hasClass("unavailable")&&!row.hasAttr("data-unavailable");
            String lang=row.select(".svg-flag-german").isEmpty()?"":"🇩🇪";if(!row.select(".svg-flag-english").isEmpty())lang+=" 🇬🇧";
            episodes.add(new Episode(ep.isBlank()?"Episode "+n:ep,target,n,lang.trim(),available,false,CatalogMarkup.releasedAt(row)));
        }return new Detail(anime,ordered,episodes);
    }
    static int number(String url,String field){Matcher m=Pattern.compile("/"+field+"-(\\d+)").matcher(url);return m.find()?Integer.parseInt(m.group(1)):0;}
    public EpisodePage episode(String requested)throws IOException{
        var r=http.get(requested);Document d=Jsoup.parse(r.body(),r.url());List<Provider> offers=new ArrayList<>();
        for(Element b:d.select("[data-play-url]")){String target=url(b.attr("data-play-url"));if(target.isBlank())continue;String lang=b.attr("data-language-label"),track=lang.toLowerCase(Locale.ROOT).contains("engl")?"en":"de";if(lang.toLowerCase(Locale.ROOT).contains("untertitel"))track=track.equals("en")?"ja+en":"ja+de";offers.add(new Provider(b.attr("data-provider-name"),lang,target,track,b.attr("data-link-id")));}
        offers.sort(Comparator.comparingInt(p->p.name().equalsIgnoreCase("VOE")?0:1));return new EpisodePage(CatalogMarkup.text(d,"h1"),offers,0,0,number(r.url(),"staffel"),number(r.url(),"episode"));
    }
    @Override public void acceptBrowserSession(String origin,String cookies){http.acceptBrowserSession(origin,cookies);}
    public Media resolve(Provider offer)throws IOException{return new StreamResolver(http.transport,http.cookies,http.config.hosts(),http.url("/")).resolve(offer);}
}
