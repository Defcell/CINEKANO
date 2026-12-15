package de.defcell.cinekano.core;

import com.google.gson.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Optional public artwork service. No account data, provider URLs or API keys. */
public final class MetadataClient {
    public record Artwork(String backdrop, String logo, String title) {
        public Artwork(String backdrop, String logo) { this(backdrop, logo, ""); }
    }
    private final String endpoint;private final HttpTransport transport;
    public MetadataClient(String endpoint,HttpTransport transport){this.endpoint=endpoint;this.transport=transport;}
    public Artwork lookup(List<String> names,String type,int year,boolean english)throws IOException{
        if(endpoint.isBlank()||names.isEmpty()||names.get(0).isBlank())return new Artwork("","");
        HttpTransport.https(endpoint);
        StringBuilder query=new StringBuilder("?title=").append(encode(names.get(0))).append("&type=").append(type).append("&year=").append(year).append("&language=").append(english?"en-US":"de-DE");
        for(String alias:names.subList(1,Math.min(3,names.size())))query.append("&alias=").append(encode(alias));
        var response=transport.send(endpoint+query,"GET",null,Map.of("Accept","application/json"),null);
        if(response.status()!=200)throw new IOException("Artwork unavailable");
        try{JsonObject data=JsonParser.parseString(response.body()).getAsJsonObject();return new Artwork(image(data,"backdrop"),image(data,"logo"));}catch(RuntimeException e){throw new IOException("Artwork response invalid");}
    }
    private static String encode(String s){return URLEncoder.encode(s,StandardCharsets.UTF_8);}
    private static String image(JsonObject data,String key){try{URI u=HttpTransport.https(data.get(key).getAsString());return u.getHost().equals("image.tmdb.org")&&u.getPath().startsWith("/t/p/")&&u.getQuery()==null?u.toString():"";}catch(Exception ignored){return "";}}
}
