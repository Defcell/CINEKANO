package de.defcell.cinekano.core;

import java.io.*;
import java.net.*;
import java.util.*;
import java.util.regex.*;
import static de.defcell.cinekano.core.Models.*;

/** Resolves the selected offer only. AniWorld cookies never enter the hoster session. */
public final class StreamResolver {
    public static final class VerificationRequiredException extends IOException {
        public VerificationRequiredException(){super("Die Quelle verlangt eine persönliche Bestätigung.");}
    }
    private final HttpTransport transport;
    private final CookieManager siteCookies;
    private final Set<String> ownHosts;private final String origin;private boolean external;
    public StreamResolver(HttpTransport transport,CookieManager siteCookies){this(transport,siteCookies,Set.of(URI.create(SiteParser.BASE).getHost()),SiteParser.BASE+"/");external=false;}
    public StreamResolver(HttpTransport transport,CookieManager cookies,Set<String> ownHosts,String origin){this.transport=transport;this.siteCookies=cookies;this.ownHosts=Set.copyOf(ownHosts);this.origin=origin;this.external=true;}
    public Media resolve(Provider offer) throws IOException {
        String current=offer.url();HttpTransport.https(current);if(current.isBlank())throw new IOException("Ungültiger Anbieterlink.");
        if(!external&&!ownHosts.contains(URI.create(current).getHost()))throw new IOException("Ungültiger Anbieterlink.");
        String referer=origin;
        CookieManager hoster=new CookieManager(null,CookiePolicy.ACCEPT_ORIGINAL_SERVER);
        Set<String> visited=new HashSet<>();
        for(int hops=0;hops<8;hops++){
            if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
            if(!visited.add(current))throw new IOException("Der Anbieter leitet im Kreis weiter.");
            URI uri=HttpTransport.https(current);boolean own=ownHosts.contains(uri.getHost().toLowerCase(Locale.ROOT));
            HttpTransport.Response r=transport.send(current,"GET",null,Map.of("Referer",referer),own?siteCookies:hoster);
            if(r.status()>=300&&r.status()<400){
                if(r.location()==null)throw new IOException("Anbieter-Weiterleitung fehlt.");
                referer=own?origin:current;current=uri.resolve(r.location()).toString();continue;
            }
            if(r.status()==403||challenge(r.body()))throw new IOException("Dieser Anbieter verlangt gerade eine zusätzliche Prüfung. Bitte später oder einen anderen Anbieter versuchen.");
            if(r.status()==404||r.status()==410)throw new IOException("Dieses Video ist beim Anbieter nicht mehr verfügbar.");
            if(r.status()==429)throw new IOException("Der Anbieter begrenzt gerade Anfragen. Bitte später versuchen.");
            if(r.status()>=400)throw new IOException("Der Anbieter ist gerade nicht erreichbar ("+r.status()+").");
            String contentType=r.type().toLowerCase(Locale.ROOT);
            if(contentType.startsWith("video/")||contentType.contains("mpegurl")||contentType.contains("dash+xml"))return new Media(current,referer,mime(contentType,current));
            if(own&&r.body().contains("frameBridge"))throw new VerificationRequiredException();
            Optional<String> source=VoeData.source(r.body());
            if(source.isEmpty())source=SiteParser.media(r.body(),current);
            if(source.isEmpty()&&offer.name().equalsIgnoreCase("Vidmoly")){
                Matcher config=Pattern.compile("\\bfile\\s*:\\s*['\"](https://[^'\"]+\\.m3u8[^'\"]*)['\"]").matcher(r.body());
                if(config.find())source=Optional.of(config.group(1));
            }
            if(source.isPresent()){HttpTransport.https(source.get());return new Media(source.get(),current,mime("",source.get()));}
            Matcher jsRedirect=Pattern.compile("(?:window\\.location(?:\\.href)?|location\\.href)\\s*=\\s*['\"](https://[^'\"<>\\s]+)['\"]").matcher(r.body());
            if(offer.name().equalsIgnoreCase("VOE")&&jsRedirect.find()){
                String next=jsRedirect.group(1);HttpTransport.https(next);
                String oldPath=uri.getPath(),nextPath=URI.create(next).getPath();
                if(oldPath.startsWith("/e/")&&!oldPath.equals(nextPath))throw new IOException("Unerwartete VOE-Weiterleitung.");
                referer=current;current=next;continue;
            }
            throw new IOException(offer.name().equalsIgnoreCase("Filemoon")?"Filemoon verwendet hier ein neues Playerformat. Wähle bitte VOE oder Vidmoly.":"Die native Quelle dieses Anbieters konnte nicht gelesen werden. Wähle einen anderen Anbieter.");
        }
        throw new IOException("Zu viele Anbieter-Weiterleitungen.");
    }
    public static boolean challenge(String html){
        if(!html.trim().startsWith("<"))return false;
        org.jsoup.nodes.Document d=org.jsoup.Jsoup.parse(html);String title=d.title().toLowerCase(Locale.ROOT);
        return title.contains("just a moment")||title.contains("ddos-guard")||d.selectFirst("#challenge-form,.captcha-player,.g-recaptcha")!=null;
    }
    private static String mime(String type,String url){type=type.toLowerCase(Locale.ROOT);String path=URI.create(url).getPath().toLowerCase(Locale.ROOT);if(type.contains("mpegurl")||path.endsWith(".m3u8"))return "application/x-mpegURL";if(type.contains("dash+xml")||path.endsWith(".mpd"))return "application/dash+xml";return type.startsWith("video/")?type:"";}
}
