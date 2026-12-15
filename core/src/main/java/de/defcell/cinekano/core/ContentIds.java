package de.defcell.cinekano.core;

import java.net.URI;
import java.util.regex.*;

/** Stable storage identity, independent of the public catalogue's current hostname. */
public final class ContentIds {
    private ContentIds() {}
    public static String seriesKey(String value){
        if(value==null)return "";
        if(value.startsWith("series:")||value.startsWith("movies:"))return value;
        String legacy=SiteParser.seriesKey(value);if(!legacy.isBlank())return legacy;
        try{String path=URI.create(value).getPath();
            Matcher series=Pattern.compile("^/serie/([^/]+)").matcher(path);
            if(series.find())return "series:"+series.group(1);
            Matcher movie=Pattern.compile("^/films/(\\d+)-[^/]+\\.html$").matcher(path);
            if(movie.find())return "movies:"+movie.group(1);
        }catch(IllegalArgumentException ignored){}return "";
    }
    public static String episodeKey(String value){
        String root=seriesKey(value);if(root.isBlank())return "";
        if(root.startsWith("series:")){Matcher m=Pattern.compile("/staffel-(\\d+)/episode-(\\d+)").matcher(value);return m.find()?root+"/"+m.group(1)+"/"+m.group(2):root;}
        return root.startsWith("movies:")?root:value;
    }
    public static String rootUrl(String value){
        try{URI u=URI.create(value);String p=u.getPath();Matcher m=Pattern.compile("^(/serie/[^/]+)").matcher(p);if(m.find())return u.resolve(m.group(1)).toString();
            String legacy=SiteParser.seriesKey(value);if(!legacy.isBlank())return legacy;
            return seriesKey(value).startsWith("movies:")?u.resolve(p).toString():"";
        }catch(Exception ignored){return "";}
    }
}
