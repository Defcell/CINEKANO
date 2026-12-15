package de.defcell.cinekano;

import android.content.Context;
import org.json.*;
import java.util.*;

/** Portable design only: no account, cookies, passwords, watch history or executable code. */
final class DesignProject {
    static final String SCHEMA="cinekano-design";
    final JSONObject data;
    DesignProject(JSONObject json){data=json;}
    static DesignProject defaults(){try{
        JSONObject root=new JSONObject().put("format",SCHEMA).put("schema",1).put("name","Mein cinekano Design");JSONObject profiles=new JSONObject();
        for(String profile:List.of("phone","tv"))profiles.put(profile,new JSONObject().put("colors",new JSONObject().put("background","#000000").put("panel","#141414").put("primary","#FB7185").put("secondary","#831843").put("text","#F5F5F7").put("muted","#AAAAB0")).put("metrics",new JSONObject().put("fontScale",1).put("cornerScale",1).put("margin",profile.equals("tv")?32:20).put("heroHeight",profile.equals("tv")?360:540).put("columns",3).put("navHeight",72)).put("elements",new JSONObject()));
        root.put("profiles",profiles);JSONArray pages=new JSONArray();for(String[] p:new String[][]{{"anime","Anime"},{"movies","Filme"},{"series","Serien"},{"settings","Einstellungen"}})pages.put(new JSONObject().put("id",p[0]).put("title",p[1]).put("blocks",new JSONArray()));root.put("pages",pages);return new DesignProject(root);
    }catch(JSONException impossible){throw new IllegalStateException(impossible);}}
    static DesignProject load(Context c){try{return parse(c.getSharedPreferences("design_project",0).getString("json",""));}catch(Exception ignored){return defaults();}}
    static DesignProject parse(String text)throws JSONException{
        if(text==null||text.length()>256000)throw new JSONException("Datei zu groß");JSONObject root=new JSONObject(text);if(!SCHEMA.equals(root.optString("format"))||root.optInt("schema")!=1)throw new JSONException("Kein cinekano Design");JSONArray pages=root.getJSONArray("pages");if(pages.length()>40)throw new JSONException("Maximal 40 Seiten");Set<String> ids=new HashSet<>();int nodes=0;
        for(int i=0;i<pages.length();i++){JSONObject page=pages.getJSONObject(i);String id=page.getString("id");if(!id.matches("[A-Za-z0-9_-]{1,60}")||!ids.add(id)||page.optString("title").length()>100)throw new JSONException("Ungültige Seite");JSONArray blocks=page.getJSONArray("blocks");if(blocks.length()>80)throw new JSONException("Maximal 80 Elemente je Seite");for(int j=0;j<blocks.length();j++){JSONObject block=blocks.getJSONObject(j);if(!List.of("heading","text","button","spacer").contains(block.optString("type"))||block.optString("text").length()>3000)throw new JSONException("Ungültiges Element");nodes++;}}
        if(nodes>400||!ids.containsAll(List.of("anime","movies","series","settings")))throw new JSONException("Ungültige Seitenstruktur");JSONObject profiles=root.getJSONObject("profiles");for(String name:List.of("phone","tv")){JSONObject profile=profiles.getJSONObject(name),colors=profile.getJSONObject("colors"),metrics=profile.getJSONObject("metrics"),elements=profile.getJSONObject("elements");for(String key:List.of("background","panel","primary","secondary","text","muted"))if(!colors.getString(key).matches("#[A-Fa-f0-9]{6}"))throw new JSONException("Ungültige Farbe");if(elements.length()>200)throw new JSONException("Zu viele Anpassungen");for(Iterator<String> keys=metrics.keys();keys.hasNext();){String key=keys.next();double n=metrics.getDouble(key);if(!Double.isFinite(n)||Math.abs(n)>2000)throw new JSONException("Ungültiger Wert");}}
        for(int i=0;i<pages.length();i++)for(int j=0;j<pages.getJSONObject(i).getJSONArray("blocks").length();j++){JSONObject block=pages.getJSONObject(i).getJSONArray("blocks").getJSONObject(j);String target=block.optString("target","anime");if(block.optString("type").equals("button")&&!ids.contains(target)&&!List.of("search","library","notifications").contains(target))throw new JSONException("Button-Ziel fehlt");}
        return new DesignProject(root);
    }
    void save(Context c){c.getSharedPreferences("design_project",0).edit().putString("json",data.toString()).apply();}
    String export(){try{return data.toString(2);}catch(JSONException impossible){return data.toString();}}
    JSONObject profile(String name){return data.optJSONObject("profiles").optJSONObject(name);}
    JSONArray pages(){return data.optJSONArray("pages");}
    JSONObject page(String id){JSONArray all=pages();for(int i=0;i<all.length();i++)if(all.optJSONObject(i).optString("id").equals(id))return all.optJSONObject(i);return null;}
    JSONObject addPage(String title)throws JSONException{if(pages().length()>=40)throw new JSONException("Maximal 40 Seiten");JSONObject page=new JSONObject().put("id","page_"+UUID.randomUUID().toString().substring(0,8)).put("title",title).put("blocks",new JSONArray());pages().put(page);return page;}
    JSONObject addBlock(String page,String type,String text,String target)throws JSONException{JSONArray blocks=page(page).getJSONArray("blocks");if(blocks.length()>=80)throw new JSONException("Maximal 80 Elemente");JSONObject block=new JSONObject().put("id",UUID.randomUUID().toString()).put("type",type).put("text",text).put("target",target).put("size",type.equals("heading")?26:15).put("height",type.equals("spacer")?24:52);blocks.put(block);return block;}
    void moveBlock(String page,int index,int delta)throws JSONException{JSONArray blocks=page(page).getJSONArray("blocks");int to=index+delta;if(to<0||to>=blocks.length())return;Object a=blocks.get(index),b=blocks.get(to);blocks.put(index,b);blocks.put(to,a);}
    void removePage(String id)throws JSONException{if(List.of("anime","movies","series","settings").contains(id))throw new JSONException("Standardseiten bleiben erhalten");for(int i=0;i<pages().length();i++)if(pages().getJSONObject(i).getString("id").equals(id)){pages().remove(i);break;}for(int i=0;i<pages().length();i++){JSONArray blocks=pages().getJSONObject(i).getJSONArray("blocks");for(int j=0;j<blocks.length();j++)if(blocks.getJSONObject(j).optString("target").equals(id))blocks.getJSONObject(j).put("target","anime");}}
}
