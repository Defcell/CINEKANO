package de.defcell.cinekano;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.*;
import java.util.*;
import de.defcell.cinekano.core.Models.Anime;
import de.defcell.cinekano.core.ContentIds;

final class PlaybackStore {
    record Entry(String episode,String title,String poster,String series,String track,String provider,long position,long duration,long updated,String seriesTitle) {
        Entry(String episode,String title,String poster,String series,String track,String provider,long position,long duration,long updated){this(episode,title,poster,series,track,provider,position,duration,updated,"");}
    }
    private final SharedPreferences prefs,seriesPrefs;
    PlaybackStore(Context context,String scope){prefs=context.getSharedPreferences("playback_"+scope,Context.MODE_PRIVATE);seriesPrefs=context.getSharedPreferences("viewing_"+scope,Context.MODE_PRIVATE);}
    Entry get(String episode,String track){for(Entry e:all())if(ContentIds.episodeKey(e.episode()).equals(ContentIds.episodeKey(episode))&&e.track().equals(track))return e;Entry old=last(ContentIds.seriesKey(episode));return old!=null&&ContentIds.episodeKey(old.episode()).equals(ContentIds.episodeKey(episode))&&old.track().equals(track)?old:null;}
    void save(Entry e){
        if(e.position()<1000||e.episode().isBlank())return;
        try{
            JSONObject o=new JSONObject().put("episode",e.episode()).put("title",e.title()).put("poster",e.poster()).put("series",e.series()).put("track",e.track()).put("provider",e.provider()).put("seriesTitle",e.seriesTitle()).put("position",e.position()).put("duration",e.duration()).put("updated",System.currentTimeMillis());
            prefs.edit().putString(ContentIds.episodeKey(e.episode())+"#"+e.track(),o.toString()).apply();
            String key=ContentIds.seriesKey(e.episode());SharedPreferences.Editor metadata=seriesPrefs.edit().putString("last/"+key,o.toString()).putBoolean("started/"+ContentIds.episodeKey(e.episode()),true);if(e.duration()>0&&e.position()>=e.duration()*.9)metadata.putBoolean("seen/"+ContentIds.episodeKey(e.episode()),true);metadata.apply();selectSeason(key,seasonUrl(e.episode()));
            List<Entry> all=all();if(all.size()>40){SharedPreferences.Editor edit=prefs.edit();for(Entry old:all.subList(40,all.size()))edit.remove(ContentIds.episodeKey(old.episode())+"#"+old.track());edit.apply();}
        }catch(JSONException ignored){}
    }
    static String seasonUrl(String url){java.util.regex.Matcher m=java.util.regex.Pattern.compile("^(.*?/staffel-\\d+)").matcher(url);return m.find()?m.group(1):"";}
    void selectSeason(String series,String url){String value=seasonUrl(url);if(!value.isBlank())seriesPrefs.edit().putString("season/"+ContentIds.seriesKey(series),value).apply();}
    String selectedSeason(String series){return seriesPrefs.getString("season/"+ContentIds.seriesKey(series),"");}
    boolean started(String episode){return seriesPrefs.getBoolean("started/"+ContentIds.episodeKey(episode),false)||all().stream().anyMatch(e->ContentIds.episodeKey(e.episode()).equals(ContentIds.episodeKey(episode)));}
    boolean seen(String episode){return seriesPrefs.getBoolean("seen/"+ContentIds.episodeKey(episode),false);}
    Entry last(String series){String key=ContentIds.seriesKey(series);try{String value=seriesPrefs.getString("last/"+key,"");if(!value.isBlank()){JSONObject o=new JSONObject(value);return new Entry(o.getString("episode"),o.getString("title"),o.optString("poster"),o.optString("series"),o.optString("track"),o.optString("provider"),o.getLong("position"),o.optLong("duration"),o.optLong("updated"),o.optString("seriesTitle"));}}catch(JSONException ignored){}return all().stream().filter(e->ContentIds.seriesKey(e.episode()).equals(key)).findFirst().orElse(null);}
    List<Entry> latestBySeries(){LinkedHashMap<String,Entry> latest=new LinkedHashMap<>();for(String key:seriesPrefs.getAll().keySet())if(key.startsWith("last/")){Entry entry=last(key.substring(5));if(entry!=null)latest.put(key.substring(5),entry);}for(Entry entry:all())latest.putIfAbsent(ContentIds.seriesKey(entry.series().isBlank()?entry.episode():entry.series()),entry);List<Entry> result=new ArrayList<>(latest.values());result.sort(Comparator.comparingLong(Entry::updated).reversed());return result;}
    List<Entry> all(){
        List<Entry> result=new ArrayList<>();
        for(Object value:prefs.getAll().values())try{
            JSONObject o=new JSONObject(value.toString());result.add(new Entry(o.getString("episode"),o.getString("title"),o.optString("poster"),o.optString("series"),o.optString("track"),o.optString("provider"),o.getLong("position"),o.optLong("duration"),o.optLong("updated"),o.optString("seriesTitle")));
        }catch(JSONException ignored){}
        result.sort(Comparator.comparingLong(Entry::updated).reversed());return result;
    }
}
