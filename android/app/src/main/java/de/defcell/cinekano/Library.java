package de.defcell.cinekano;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.*;
import java.util.*;
import de.defcell.cinekano.core.Models.Anime;
import de.defcell.cinekano.core.ContentIds;

final class Library {
    private final SharedPreferences preferences;
    Library(Context context){this(context,"guest");}
    Library(Context context,String scope){this(context,scope,false);}
    Library(Context context,String scope,boolean follows){String prefix=follows?"following":"library";preferences=context.getSharedPreferences("guest".equals(scope)?prefix:prefix+"_"+scope,Context.MODE_PRIVATE);}
    void set(Anime anime,boolean on){if(contains(anime.url())!=on)toggle(anime);}
    private String key(String url){return ContentIds.seriesKey(url);}
    boolean contains(String url){return preferences.contains(key(url));}
    void toggle(Anime anime){
        if(key(anime.url()).isBlank())return;
        if(contains(anime.url())){preferences.edit().remove(key(anime.url())).apply();return;}
        try {
            JSONObject json=new JSONObject().put("url",ContentIds.rootUrl(anime.url())).put("title",anime.title()).put("poster",anime.poster()).put("backdrop",anime.backdrop()).put("description",anime.description()).put("label",anime.label()).put("aliases",anime.aliases()).put("seriesId",anime.seriesId());
            preferences.edit().putString(key(anime.url()),json.toString()).apply();
        }catch(JSONException ignored){}
    }
    List<Anime> all(){
        List<Anime> items=new ArrayList<>();
        for(Object value:preferences.getAll().values())try{
            JSONObject j=new JSONObject(value.toString());items.add(new Anime(j.getString("url"),j.getString("title"),j.optString("poster"),j.optString("backdrop"),j.optString("description"),j.optString("label"),j.optString("aliases"),j.optLong("seriesId")));
        }catch(JSONException ignored){}
        items.sort(Comparator.comparing(Anime::title,String.CASE_INSENSITIVE_ORDER));return items;
    }
}
