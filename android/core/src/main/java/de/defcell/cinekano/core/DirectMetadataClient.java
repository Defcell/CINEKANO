package de.defcell.cinekano.core;

import com.google.gson.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.*;

/** Private-build API adapter. Account cookies and stream addresses are never sent. */
public final class DirectMetadataClient {
    private final String tmdb,watchmode;private final HttpTransport transport;
    public DirectMetadataClient(String tmdb,String watchmode,HttpTransport transport){this.tmdb=tmdb;this.watchmode=watchmode;this.transport=transport;}
    private static String text(JsonObject o,String key){JsonElement v=o.get(key);return v==null||v.isJsonNull()?"":v.getAsString();}
    private static String normalized(String s){return Normalizer.normalize(s,Normalizer.Form.NFKD).replaceAll("\\p{M}","").toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]","");}
    private JsonObject get(String base,String path,Map<String,String> values)throws IOException{
        StringJoiner q=new StringJoiner("&");values.forEach((k,v)->q.add(URLEncoder.encode(k,StandardCharsets.UTF_8)+"="+URLEncoder.encode(v,StandardCharsets.UTF_8)));
        var r=transport.send(base+path+"?"+q,"GET",null,Map.of("Accept","application/json"),null);
        if(r.status()!=200)throw new IOException("Metadata temporarily unavailable");
        try{return JsonParser.parseString(r.body()).getAsJsonObject();}catch(RuntimeException e){throw new IOException("Invalid metadata response");}
    }
    private JsonObject search(String path,Map<String,String> values)throws IOException{Map<String,String> q=new HashMap<>(values);q.put("api_key",tmdb);return get("https://api.themoviedb.org/3",path,q);}
    private JsonObject watch(String path,Map<String,String> values)throws IOException{Map<String,String> q=new HashMap<>(values);q.put("apiKey",watchmode);return get("https://api.watchmode.com/v1",path,q);}
    private static JsonArray array(JsonObject data,String key){return data.has(key)&&data.get(key).isJsonArray()?data.getAsJsonArray(key):new JsonArray();}
    private static String image(String path,String size){return path.matches("/[A-Za-z0-9._-]+")?"https://image.tmdb.org/t/p/"+size+path:"";}
    private static String watchImage(String value) {
        try {
            URI uri = HttpTransport.https(value);
            return "image.tmdb.org".equalsIgnoreCase(uri.getHost()) && uri.getPath().startsWith("/t/p/")
                && uri.getQuery() == null ? uri.toString() : "";
        } catch (IOException ignored) { return ""; }
    }
    public MetadataClient.Artwork lookup(List<String> names,String type,int year,boolean english)throws IOException{
        if((tmdb.isBlank()&&watchmode.isBlank())||names.isEmpty()||!Set.of("tv","movie").contains(type))return new MetadataClient.Artwork("","");
        Set<String> wanted=new HashSet<>();names.forEach(n->wanted.add(normalized(n)));Map<String,JsonObject> candidates=new LinkedHashMap<>();
        String language=english?"en-US":"de-DE";
        for(String name:tmdb.isBlank()?List.<String>of():names.stream().limit(3).toList()){
            JsonObject data=search("/search/"+type,Map.of("query",name,"language",language,"include_adult","false"));
            for(JsonElement value:array(data,"results")){
                JsonObject item=value.getAsJsonObject();String date=text(item,type.equals("movie")?"release_date":"first_air_date");
                if(year>0&&date.matches("\\d{4}.*")&&Math.abs(Integer.parseInt(date.substring(0,4))-year)>1)continue;
                if(List.of("title","name","original_title","original_name").stream().anyMatch(k->wanted.contains(normalized(text(item,k)))))candidates.put(text(item,"id"),item);
            }if(!candidates.isEmpty())break;
        }
        Map<String, String> watchTitles = new LinkedHashMap<>();
        if (!watchmode.isBlank()) try {
            Set<String> confirmed = new LinkedHashSet<>();
            Map<String, JsonObject> watchMatches = new LinkedHashMap<>();
            for (String name : names.stream().limit(3).toList()) {
                var results = watch("/search/", Map.of("search_field", "name", "search_value", name));
                int checked = 0;
                for (JsonElement value : array(results, "title_results")) {
                    JsonObject item = value.getAsJsonObject();
                    if (!normalized(name).equals(normalized(text(item, "name")))) continue;
                    boolean movie = text(item, "type").equals("movie");
                    if (movie != type.equals("movie")) continue;
                    String releaseYear = text(item, "year");
                    if (year > 0 && releaseYear.matches("\\d{4}")
                        && Math.abs(Integer.parseInt(releaseYear) - year) > 1) continue;
                    if (++checked > 3) break;
                    String id = text(item, "id");
                    if (!id.matches("\\d+")) continue;
                    String shared = text(item, "tmdb_id");
                    JsonObject detail = null;
                    if (shared.isBlank() || candidates.isEmpty()) {
                        detail = watch("/title/" + id + "/details/", Map.of());
                        shared = text(detail, "tmdb_id");
                    }
                    if (!shared.isBlank()) {
                        confirmed.add(shared);
                        watchTitles.putIfAbsent(shared, text(item, "name"));
                    }
                    if (detail != null) watchMatches.put(id, detail);
                }
                if (confirmed.stream().anyMatch(candidates::containsKey)) break;
                if (candidates.isEmpty() && watchMatches.size() == 1) break;
            }
            if (confirmed.stream().anyMatch(candidates::containsKey)) candidates.keySet().retainAll(confirmed);
            if (candidates.isEmpty() && watchMatches.size() == 1) {
                JsonObject result = watchMatches.values().iterator().next();
                String image = watchImage(text(result, "backdrop"));
                if (image.isBlank()) image = watchImage(text(result, "poster"));
                String title = text(result, "title");
                if (title.isBlank()) title = watchTitles.getOrDefault(text(result, "tmdb_id"), "");
                return new MetadataClient.Artwork(image, "", title);
            }
        } catch (IOException | RuntimeException ignored) {
            // An unavailable optional API must not discard catalogue or TMDB artwork.
        }
        if(candidates.size()!=1)return new MetadataClient.Artwork("","");
        String id=candidates.keySet().iterator().next();if(!id.matches("\\d+"))return new MetadataClient.Artwork("","");
        var pictures=search("/"+type+"/"+id+"/images",Map.of("include_image_language",(english?"en":"de")+",en,null"));
        String backdrop=image(text(candidates.get(id),"backdrop_path"),"original"),logo="";int rank=99;
        for(JsonElement value:array(pictures,"backdrops")){JsonObject item=value.getAsJsonObject();if(text(item,"iso_639_1").isBlank()){backdrop=image(text(item,"file_path"),"original");break;}if(backdrop.isBlank())backdrop=image(text(item,"file_path"),"original");}
        for(JsonElement value:array(pictures,"logos")){JsonObject item=value.getAsJsonObject();String lang=text(item,"iso_639_1"),path=text(item,"file_path");int score=lang.equals(english?"en":"de")?0:lang.equals("en")?1:2;if(score<rank&&path.endsWith(".png")){logo=image(path,"w500");rank=score;}}
        String title = watchTitles.getOrDefault(id, "");
        if (title.isBlank()) title = text(candidates.get(id), type.equals("movie") ? "title" : "name");
        return new MetadataClient.Artwork(backdrop, logo, title);
    }
}
