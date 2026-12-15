package de.defcell.cinekano.core;

import java.io.*;
import java.net.*;
import java.util.*;

/** Isolated public session, bounded redirects and the catalogue's normal cookie initialization. */
final class CatalogHttp {
    final CatalogConfig config;final HttpTransport transport;final CookieManager cookies=new CookieManager(null,CookiePolicy.ACCEPT_ORIGINAL_SERVER);
    private volatile String origin;
    CatalogHttp(CatalogConfig config,HttpTransport transport){this.config=config;this.transport=transport;origin=config.origin();}
    String url(String candidate){String accepted=config.url(candidate);if(accepted.isBlank())return "";URI u=URI.create(accepted);return URI.create(origin).resolve(u.getRawPath()+(u.getRawQuery()==null?"":"?"+u.getRawQuery())).toString();}
    synchronized HttpTransport.Response get(String candidate) throws IOException {
        String accepted = url(candidate);
        if (accepted.isBlank()) throw new IOException("Ungültige Katalogadresse.");
        String previousOrigin = origin;
        try {
            return fetch(accepted, false);
        } catch (IOException first) {
            if (Thread.currentThread().isInterrupted() || first.getClass() == InterruptedIOException.class
                || !config.id().equals("series")) throw first;
            String alternative = previousOrigin.equals(config.origin())
                ? "https://serienstream.cx/" : config.origin();
            if (!config.hosts().contains(URI.create(alternative).getHost())) throw first;
            origin = alternative;
            try {
                return fetch(accepted, false);
            } catch (IOException second) {
                origin = previousOrigin;
                second.addSuppressed(first);
                throw second;
            }
        }
    }
    void acceptBrowserSession(String from,String header){
        if(header==null||header.length()>16384||header.indexOf('\r')>=0||header.indexOf('\n')>=0)return;
        String accepted=config.url(from);if(accepted.isBlank())return;
        URI uri=URI.create(accepted).resolve("/");
        synchronized(cookies){for(String pair:header.split(";")){
            int split=pair.indexOf('=');if(split<1)continue;
            try{HttpCookie cookie=new HttpCookie(pair.substring(0,split).trim(),pair.substring(split+1).trim());cookie.setDomain(uri.getHost());cookie.setPath("/");cookie.setSecure(true);cookie.setHttpOnly(true);cookie.setVersion(0);for(HttpCookie old:new ArrayList<>(cookies.getCookieStore().get(uri)))if(old.getName().equals(cookie.getName()))cookies.getCookieStore().remove(uri,old);cookies.getCookieStore().add(uri,cookie);}catch(IllegalArgumentException ignored){}
        }}origin=uri.toString();
    }
    private HttpTransport.Response fetch(String candidate,boolean initialized)throws IOException{
        String current=url(candidate);if(current.isBlank())throw new IOException("Ungültige Katalogadresse.");
        for(int hops=0;hops<6;hops++){
            if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
            HttpTransport.Response r=transport.send(current,"GET",null,Map.of(),cookies);
            if(r.status()>=300&&r.status()<400){String next=r.location()==null?"":config.url(URI.create(current).resolve(r.location()).toString());if(next.isBlank())throw new IOException("Unerwartete Katalogweiterleitung.");current=next;continue;}
            if(r.status()==204&&initialized&&URI.create(current).getPath().equals("/index.php")&&"yg=token".equals(URI.create(current).getQuery()))return r;
            if(r.status()!=200)throw new IOException("Katalog gerade nicht erreichbar ("+r.status()+").");
            origin=URI.create(current).resolve("/").toString();
            if(!initialized&&r.body().contains("/index.php?yg=token")&&r.body().contains("location.replace")){
                fetch(origin+"index.php?yg=token",true);return fetch(current,true);
            }
            if(StreamResolver.challenge(r.body()))throw new IOException("Der Katalog verlangt momentan eine zusätzliche Prüfung.");
            return r;
        }throw new IOException("Zu viele Katalogweiterleitungen.");
    }
}
