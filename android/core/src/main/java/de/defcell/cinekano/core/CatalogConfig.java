package de.defcell.cinekano.core;

import java.net.URI;
import java.util.*;

public record CatalogConfig(String id,String origin,Set<String> hosts) {
    public CatalogConfig { hosts=Set.copyOf(hosts); }
    public String url(String value){
        if(value==null||value.isBlank())return "";
        try{URI u=HttpTransport.https(URI.create(origin).resolve(value).toString());return hosts.contains(u.getHost().toLowerCase(Locale.ROOT))?u.toString():"";}catch(Exception ignored){return "";}
    }
}
