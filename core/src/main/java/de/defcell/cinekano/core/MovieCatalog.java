package de.defcell.cinekano.core;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.jsoup.Jsoup;
import org.jsoup.nodes.*;
import static de.defcell.cinekano.core.Models.*;

public final class MovieCatalog implements CatalogSource {
    private final CatalogHttp http;private volatile Home cached;private volatile long cachedAt;
    public MovieCatalog(CatalogConfig config,HttpTransport transport){http=new CatalogHttp(config,transport);}
    public String id(){return "movies";}public String url(String candidate){return http.url(candidate);}
    public Home home(boolean force)throws IOException{
        if(!force&&cached!=null&&System.currentTimeMillis()-cachedAt<300000)return cached;var r=http.get("/");var d=Jsoup.parse(r.body(),r.url());var cards=CatalogMarkup.cards(d,http,id());if(cards.isEmpty())throw new IOException("Der Filmkatalog konnte nicht gelesen werden.");List<Shelf> shelves=new ArrayList<>();LinkedHashMap<String,Anime> popular=new LinkedHashMap<>();
        for(Element top:d.select("a.top[href]"))for(Anime item:CatalogMarkup.cards(top,http,id()))popular.putIfAbsent(ContentIds.seriesKey(item.url()),item);
        if(!popular.isEmpty())shelves.add(new Shelf("Angesagt",List.copyOf(popular.values())));
        Element recent=d.selectFirst(".homeList");var fresh=recent==null?cards:CatalogMarkup.cards(recent,http,id());
        shelves.add(new Shelf("Neu hinzugefügt",fresh.isEmpty()?cards:fresh));
        Home result=new Home(popular.isEmpty()?cards.subList(0,Math.min(6,cards.size())):popular.values().stream().limit(6).toList(),shelves);cached=result;cachedAt=System.currentTimeMillis();return result;
    }
    public AccountPage browse(String query,String next)throws IOException{
        String initial=query.isBlank()?"/films/":"/index.php?do=search&subaction=search&story="+URLEncoder.encode(query,StandardCharsets.UTF_8);var r=http.get(next==null||next.isBlank()?initial:next);var d=Jsoup.parse(r.body(),r.url());return new AccountPage(CatalogMarkup.cards(d,http,id()),CatalogMarkup.next(d,http));
    }
    private final Map<String,String> genreUrls=new LinkedHashMap<>();
    public synchronized List<Link> genres()throws IOException{
        var r=http.get("/films/");var d=Jsoup.parse(r.body(),r.url());genreUrls.clear();
        for(Element block:d.select(".side-block"))if(CatalogMarkup.text(block,".side-block__title").equalsIgnoreCase("Genres"))
            for(Element a:block.select("a[href]")){String u=http.url(a.absUrl("href"));if(!u.isBlank())genreUrls.put(a.text(),u);}
        return genreUrls.keySet().stream().map(s->new Link(s,s)).toList();
    }
    public synchronized AccountPage browse(String query,String next,String genre)throws IOException{
        if(genre.isBlank())return browse(query,next);if(genreUrls.isEmpty())genres();String initial=genreUrls.get(genre);
        if(initial==null)throw new IOException("Dieses Genre ist nicht verfügbar.");
        var r=http.get(next==null||next.isBlank()?initial:next);var d=Jsoup.parse(r.body(),r.url());
        return new AccountPage(query.isBlank()?CatalogMarkup.cards(d,http,id()):SiteParser.search(CatalogMarkup.cards(d,http,id()),query),CatalogMarkup.next(d,http));
    }
    public Detail detail(String requested)throws IOException{
        var r=http.get(requested);var d=Jsoup.parse(r.body(),r.url());String title=CatalogMarkup.text(d,"h1");if(title.isBlank())throw new IOException("Dieser Film ist gerade nicht verfügbar.");
        String poster=CatalogMarkup.asset(r.url(),CatalogMarkup.meta(d,"og:image"));String description=CatalogMarkup.text(d,".full__desc,.full-text,.fdesc,.full-desc,.text[itemprop=description],[itemprop=description]");if(description.isBlank())description=CatalogMarkup.meta(d,"description");
        Anime item=new Anime(ContentIds.rootUrl(r.url()),title,poster,poster,description,CatalogMarkup.information(d),title,0);return new Detail(item,List.of(),List.of(new Episode(title,r.url(),"1","",!offers(d).isEmpty(),false)));
    }
    private List<Provider> offers(Document d){
        List<Provider> result=new ArrayList<>();Set<String> seen=new HashSet<>();for(Element frame:d.select(".tabs-block__content iframe[src],.tabs-block__content iframe[data-src]")){
            String target=CatalogMarkup.asset(d.baseUri(),frame.hasAttr("data-src")?frame.attr("data-src"):frame.attr("src"));if(target.isBlank()||!seen.add(target))continue;String host=URI.create(target).getHost().toLowerCase(Locale.ROOT);if(host.contains("youtube")||host.contains("youtu.be"))continue;
            String name=host.equals("voe.sx")||host.endsWith(".voe.sx")?"VOE":"Video";result.add(new Provider(name,"Deutsch",target,"de",""));
        }result.sort(Comparator.comparingInt(p->p.name().equals("VOE")?0:1));return result;
    }
    public EpisodePage episode(String requested)throws IOException{var r=http.get(requested);var d=Jsoup.parse(r.body(),r.url());return new EpisodePage(CatalogMarkup.text(d,"h1"),offers(d));}
    public Media resolve(Provider offer)throws IOException{return new StreamResolver(http.transport,http.cookies,http.config.hosts(),http.url("/")).resolve(offer);}
}
