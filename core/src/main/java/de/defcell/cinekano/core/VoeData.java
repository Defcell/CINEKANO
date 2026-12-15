package de.defcell.cinekano.core;

import com.google.gson.*;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Element;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.*;

/** Reads known public player data formats; never evaluates JavaScript. */
public final class VoeData {
    private VoeData(){}
    private static final Pattern DIRECT=Pattern.compile("[\"']hls[\"']\\s*:\\s*[\"']([^\"']+)[\"']");
    public static Optional<String> source(String html){
        for(Element block:Jsoup.parse(html).select("script[type=application/json]")){
            try {
                JsonElement json=JsonParser.parseString(block.data());
                List<JsonElement> items=new ArrayList<>();
                if(json.isJsonArray())json.getAsJsonArray().forEach(items::add);else items.add(json);
                for(JsonElement item:items)if(item.isJsonPrimitive()&&item.getAsJsonPrimitive().isString()){
                    Optional<String> source=decode(item.getAsString());if(source.isPresent())return source;
                }
            }catch(RuntimeException ignored){/* Another JSON block is not necessarily player data. */}
        }
        Matcher old=Pattern.compile("var\\s+a168c\\s*=\\s*['\"]([^'\"]+)['\"]").matcher(html);
        if(old.find()){Optional<String> value=decode(old.group(1));if(value.isPresent())return value;}
        Matcher plain=DIRECT.matcher(html);
        return plain.find()?https(plain.group(1)):Optional.empty();
    }
    public static Optional<String> decode(String value){
        if(value==null||value.length()>2*1024*1024)return Optional.empty();
        try {
            StringBuilder rot=new StringBuilder(value.length());
            for(char c:value.toCharArray())rot.append(c>='a'&&c<='z'?(char)('a'+(c-'a'+13)%26):c>='A'&&c<='Z'?(char)('A'+(c-'A'+13)%26):c);
            String cleaned=rot.toString();for(String junk:List.of("@$","^^","~@","%?","*~","!!","#&"))cleaned=cleaned.replace(junk,"_");
            String first=new String(Base64.getDecoder().decode(cleaned.replace("_","")),StandardCharsets.UTF_8);
            StringBuilder shifted=new StringBuilder(first.length());for(char c:first.toCharArray())shifted.append((char)(c-3));
            String data=new String(Base64.getDecoder().decode(shifted.reverse().toString()),StandardCharsets.UTF_8);
            JsonObject obj=JsonParser.parseString(data).getAsJsonObject();
            return obj.has("source")&&obj.get("source").isJsonPrimitive()?https(obj.get("source").getAsString()):Optional.empty();
        }catch(RuntimeException e){return Optional.empty();}
    }
    private static Optional<String> https(String url){try{return Optional.of(HttpTransport.https(url).toString());}catch(java.io.IOException e){return Optional.empty();}}
}
