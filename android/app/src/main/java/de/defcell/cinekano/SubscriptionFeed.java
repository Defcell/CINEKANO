package de.defcell.cinekano;

import android.content.Context;
import android.content.SharedPreferences;
import de.defcell.cinekano.core.SiteClient;
import de.defcell.cinekano.core.SiteParser;
import static de.defcell.cinekano.core.Models.*;
import java.util.*;
import org.json.*;

/** In-app inbox; checked on launch/return and refresh, no background polling service. */
final class SubscriptionFeed {
    record Notice(String id,String title,String episode,String poster,boolean unread){}
    private final SharedPreferences prefs;
    SubscriptionFeed(Context c,String scope){prefs=c.getSharedPreferences("episodes_inbox_"+scope,Context.MODE_PRIVATE);}
    List<Notice> notices(){List<Notice> result=new ArrayList<>();try{JSONArray a=new JSONArray(prefs.getString("notices","[]"));for(int i=0;i<a.length();i++){JSONObject o=a.getJSONObject(i);result.add(new Notice(o.getString("id"),o.getString("title"),o.getString("episode"),o.optString("poster"),o.optBoolean("unread")));}}catch(JSONException ignored){}return result;}
    int unread(){return (int)notices().stream().filter(Notice::unread).count();}
    void read(){try{JSONArray a=new JSONArray(prefs.getString("notices","[]"));for(int i=0;i<a.length();i++)a.getJSONObject(i).put("unread",false);prefs.edit().putString("notices",a.toString()).apply();}catch(JSONException ignored){}}
    void reset(String series){prefs.edit().remove("known/"+SiteParser.seriesKey(series)).apply();}
    void scan(List<Anime> following,Map<String,List<CalendarEpisode>> calendar){
        LinkedHashMap<String,Notice> inbox=new LinkedHashMap<>();for(Notice n:notices())inbox.put(n.id(),n);Set<String> previousIds=new HashSet<>(inbox.keySet());SharedPreferences.Editor edit=prefs.edit();String today=java.time.LocalDate.now().toString();
        for(Anime anime:following){String root=SiteParser.seriesKey(anime.url()),key="known/"+root;boolean initialized=prefs.contains(key);Set<String> known=new HashSet<>(prefs.getStringSet(key,Set.of()));
            for(var day:calendar.entrySet())if(day.getKey().compareTo(today)<=0)for(CalendarEpisode episode:day.getValue())if(episode.released()&&root.equals(SiteParser.seriesKey(episode.url()))){String id=episode.url();if(!known.contains(id)&&initialized)inbox.put(id,new Notice(id,anime.title(),episode.url(),anime.poster(),true));known.add(id);}
            edit.putStringSet(key,known);
        }
        List<Notice> sorted=new ArrayList<>();for(Notice n:inbox.values())if(!previousIds.contains(n.id()))sorted.add(0,n);for(Notice n:inbox.values())if(previousIds.contains(n.id()))sorted.add(n);try{JSONArray a=new JSONArray();for(Notice n:sorted.subList(0,Math.min(100,sorted.size())))a.put(new JSONObject().put("id",n.id()).put("title",n.title()).put("episode",n.episode()).put("poster",n.poster()).put("unread",n.unread()));edit.putString("notices",a.toString());}catch(JSONException ignored){}edit.apply();
    }
}
