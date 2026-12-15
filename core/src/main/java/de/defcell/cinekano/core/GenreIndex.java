package de.defcell.cinekano.core;

import java.util.*;
import java.util.function.Function;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Element;
import static de.defcell.cinekano.core.Models.*;

/** Genre membership comes from the current public catalogue, never from title guesses. */
final class GenreIndex {
    static Map<String,List<Anime>> parse(String html,String base,Function<String,String> safeUrl){
        Map<String,List<Anime>> result=new LinkedHashMap<>();
        for(Element heading:Jsoup.parse(html,base).select("h3")){
            Element list=heading.parent().nextElementSibling();
            if(list==null||!list.hasClass("series-list"))continue;
            List<Anime> titles=new ArrayList<>();
            for(Element a:list.select("a[href]")){
                String url=safeUrl.apply(a.absUrl("href"));if(url.isBlank()||a.text().isBlank())continue;
                Element li=a.closest("li");String aliases=li==null?a.text():li.attr("data-search");
                titles.add(new Anime(ContentIds.rootUrl(url),a.text(),"","","","",aliases,0));
            }
            String genre=heading.text().replace("filter.genre_","").replace('-', ' ');
            if(!titles.isEmpty())result.put(genre,List.copyOf(titles));
        }
        return java.util.Collections.unmodifiableMap(result);
    }
    static List<Link> options(Map<String,List<Anime>> index){return index.keySet().stream().map(s->new Link(s,s)).toList();}
    static AccountPage search(Map<String,List<Anime>> index,String genre,String query){return new AccountPage(query.isBlank()?index.getOrDefault(genre,List.of()):SiteParser.search(index.getOrDefault(genre,List.of()),query),"");}
}
