package de.defcell.cinekano.core;

import java.io.*;
import java.util.*;
import java.util.regex.*;
import static de.defcell.cinekano.core.Models.*;

/** Resolves actual available neighbours, including across season boundaries. */
public final class EpisodeNavigator {
    public record Neighbours(Episode previous,Episode next){}
    private final CatalogSource source;
    private final Map<String,Detail> cache=new LinkedHashMap<>(8,.75f,true){@Override protected boolean removeEldestEntry(Map.Entry<String,Detail> e){return size()>8;}};
    public EpisodeNavigator(CatalogSource source){this.source=source;}
    private Detail detail(String url)throws IOException{Detail d=cache.get(url);if(d==null){d=source.detail(url);cache.put(url,d);}return d;}
    private static String season(String url){Matcher m=Pattern.compile("^(.*?/staffel-\\d+)").matcher(url);return m.find()?m.group(1):"";}
    private static int number(String url){Matcher m=Pattern.compile("/staffel-(\\d+)").matcher(url);return m.find()?Integer.parseInt(m.group(1)):0;}
    public Neighbours around(String current)throws IOException{
        if(source.id().equals("movies"))return new Neighbours(null,null);
        String season=season(source.url(current));if(season.isBlank())return new Neighbours(null,null);
        Detail page=detail(season);List<Episode> episodes=page.episodes().stream().filter(Episode::available).toList();
        int index=-1;for(int i=0;i<episodes.size();i++)if(ContentIds.episodeKey(episodes.get(i).url()).equals(ContentIds.episodeKey(current))){index=i;break;}
        if(index<0)return new Neighbours(null,null);
        Episode previous=index>0?episodes.get(index-1):null,next=index+1<episodes.size()?episodes.get(index+1):null;
        List<Link> seasons=page.seasons().stream().filter(s->!season(s.url()).isBlank()).distinct().sorted(Comparator.comparingInt(s->number(s.url()))).toList();
        int active=-1;for(int i=0;i<seasons.size();i++)if(number(seasons.get(i).url())==number(season)){active=i;break;}
        if(active>=0){
            if(previous==null)for(int i=active-1;i>=0;i--){List<Episode> other=detail(seasons.get(i).url()).episodes().stream().filter(Episode::available).toList();if(!other.isEmpty()){previous=other.get(other.size()-1);break;}}
            if(next==null)for(int i=active+1;i<seasons.size();i++){List<Episode> other=detail(seasons.get(i).url()).episodes().stream().filter(Episode::available).toList();if(!other.isEmpty()){next=other.get(0);break;}}
        }
        return new Neighbours(previous,next);
    }
}
