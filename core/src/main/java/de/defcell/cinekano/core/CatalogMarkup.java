package de.defcell.cinekano.core;

import org.jsoup.nodes.*;
import java.net.URI;
import java.util.*;
import static de.defcell.cinekano.core.Models.*;

final class CatalogMarkup {
    private CatalogMarkup(){}
    static String text(Element e,String selector){Element v=e.selectFirst(selector);return v==null?"":v.text().trim();}
    static String image(Element e){
        Element img=e.selectFirst("img[data-src],img[src]");if(img==null)return "";
        String value=img.hasAttr("data-src")?img.attr("data-src"):img.attr("src");return asset(img.baseUri(),value);
    }
    static String asset(String base,String raw){try{if(raw==null||raw.isBlank())return "";return HttpTransport.https(URI.create(base).resolve(raw).toString()).toString();}catch(Exception ignored){return "";}}
    static String meta(Document d,String name){Element e=d.selectFirst("meta[property='"+name+"'],meta[name='"+name+"']");return e==null?"":e.attr("content");}
    static Element container(Element anchor){
        Element cursor=anchor;
        for(int i=0;i<4&&cursor!=null;i++,cursor=cursor.parent()){
            boolean card=cursor==anchor||cursor.classNames().stream().anyMatch(n->n.equals("card")||n.equals("poster")||n.equals("top")||n.startsWith("card-mini")||n.startsWith("home-hero")||n.equals("show-card")||n.equals("cover-card"));
            if(card&&cursor.selectFirst("img")!=null)return cursor;
        }return anchor;
    }
    static String title(Element a){String t=text(a,".poster__title,.top__title,.slide__title,.show-title,.home-hero-title,h2,h3,h4,h5,h6");if(t.isBlank())t=a.attr("title");if(t.isBlank())t=a.text();if(t.isBlank()){Element img=a.selectFirst("img[alt]");if(img!=null)t=img.attr("alt");}return t;}
    static List<Anime> cards(Element d,CatalogHttp http,String kind){
        LinkedHashMap<String,Anime> all=new LinkedHashMap<>();
        Element area=kind.equals("movies")?d.selectFirst("#dle-content"):d;if(area==null)area=d;
        for(Element a:area.select(kind.equals("movies")?"a[href*='/films/']":"a[href*='/serie/']")){
            String url=http.url(a.absUrl("href"));String id=ContentIds.seriesKey(url);if(id.isBlank())continue;
            if(kind.equals("series")&&!URI.create(url).getPath().matches("/serie/[^/]+/?"))continue;
            Element box=container(a);String title=title(a);if(title.isBlank())title=text(box,".poster__title,.show-title,h2,h3,h4,h5,h6");if(title.isBlank())continue;
            String image=image(box);Anime previous=all.get(id);
            if(previous!=null){if(!image.contains("/channel/")||previous.poster().contains("/channel/"))continue;title=previous.title();}
            java.util.regex.Matcher year=java.util.regex.Pattern.compile("\\b(?:19|20)\\d{2}\\b").matcher(text(box,".poster__subtitle,.poster__year,.year"));String label=year.find()?year.group():"";
            all.put(id,new Anime(ContentIds.rootUrl(url),title,image,previous==null?image:previous.backdrop(),"",label,title,0));
        }return List.copyOf(all.values());
    }
    static String releasedAt(Element row){
        Element date=row.selectFirst("time[datetime],[itemprop=datePublished],.episode-date,.episode-air-date");
        if(date==null)return "";String value=date.hasAttr("datetime")?date.attr("datetime"):date.hasAttr("content")?date.attr("content"):date.text();
        try{return java.time.LocalDate.parse(value.substring(0,10)).toString();}catch(Exception ignored){return value.length()<40?value:"";}
    }
    static String information(Document d){
        Set<String> values=new LinkedHashSet<>();
        for(Element e:d.select("[itemprop=dateCreated],[itemprop=datePublished],[itemprop=genre],.pmovie__year,.pmovie__age,.show-year,.series-genres,.genre-badges,a[href*='/jahr/'],a[href*='/genre/'],.series-hero__meta")){
            String value=e.text().trim();if(!value.isBlank()&&value.length()<180)values.add(value);
        }
        return String.join(" · ",values);
    }
    static String next(Document d,CatalogHttp http){Element a=d.selectFirst("a[rel=next],.pagination__btn-loader a[href],.pnext a[href],.pagination a[aria-label*='Next'],.pagination a[aria-label*='Weiter']");
        if(a==null){Element active=d.selectFirst(".pagination .active,.navigation .current");if(active!=null){Element n=active.nextElementSibling();if(n!=null)a=n.tagName().equals("a")?n:n.selectFirst("a[href]");}}
        if(a==null)for(Element candidate:d.select(".navigation a[href],.pagination a[href]"))if(candidate.text().matches("(?i).*(weiter|next|→|»).*")){a=candidate;break;}
        return a==null?"":http.url(a.absUrl("href"));
    }
}
