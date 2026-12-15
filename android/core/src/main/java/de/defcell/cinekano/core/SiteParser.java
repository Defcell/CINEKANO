package de.defcell.cinekano.core;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import java.net.URI;
import java.util.*;
import java.util.regex.*;
import static de.defcell.cinekano.core.Models.*;

/** Parses public HTML as data; never executes site scripts, ads or page layouts. */
public final class SiteParser {
    public static final String BASE = "https://aniworld.to";
    private static final Pattern SERIES = Pattern.compile("^/(?:anime/|anime/stream/)[^/]+/?$");
    private static final Pattern EPISODE = Pattern.compile("/(?:episode|episode-)(?:/|\\d)");
    private SiteParser() {}
    public static String siteUrl(String value) {
        if (value == null || value.isBlank()) return "";
        try {
            URI uri = URI.create(BASE + "/").resolve(value.trim());
            if (!"https".equalsIgnoreCase(uri.getScheme()) || !"aniworld.to".equalsIgnoreCase(uri.getHost()) || uri.getRawUserInfo() != null || (uri.getPort() != -1 && uri.getPort() != 443)) return "";
            return uri.toString();
        } catch (IllegalArgumentException ex) { return ""; }
    }
    private static Document doc(String html, String url) {
        Document d = Jsoup.parse(html, url);
        d.select("script,style,noscript,.visually-hidden,.sr-only").remove();
        return d;
    }
    private static String text(Element e, String selector) { Element n=e.selectFirst(selector);return n==null?"":n.text().trim(); }
    /** AniWorld publishes the same media in WebP for older Android decoders. */
    public static String compatibleArtworkUrl(String value) {
        String url = siteUrl(value);
        if (!url.startsWith(BASE + "/media/")) return url;
        return url.replaceAll("([?&]format=)avif(?=&|$)", "$1webp");
    }

    private static String largestImage(Element element, String selector) {
        String best = "";
        double bestSize = 0;
        for (Element source : element.select(selector)) {
            if (source.attr("type").equalsIgnoreCase("image/avif")) continue;
            for (String attr : List.of("srcset", "data-srcset")) {
                for (String candidate : source.attr(attr).split(",")) {
                    String[] parts = candidate.trim().split("\\s+");
                    String url = compatibleArtworkUrl(parts[0]);
                    if (url.isBlank()) continue;
                    double size = 1;
                    if (parts.length > 1) {
                        String descriptor = parts[1];
                        try {
                            if (descriptor.endsWith("w")) size = Double.parseDouble(descriptor.substring(0, descriptor.length() - 1));
                            else if (descriptor.endsWith("x")) size = 1000 * Double.parseDouble(descriptor.substring(0, descriptor.length() - 1));
                        } catch (NumberFormatException ignored) {
                            continue;
                        }
                    }
                    if (size > bestSize) {
                        bestSize = size;
                        best = url;
                    }
                }
            }
        }
        return best;
    }

    private static String image(Element element) {
        String largest = largestImage(element, "picture source, img");
        if (!largest.isBlank()) return largest;
        Element image = element.selectFirst("img");
        if (image == null) return "";
        for (String attr : List.of("data-src", "src")) {
            String url = compatibleArtworkUrl(image.attr(attr));
            if (!url.isEmpty()) return url;
        }
        return "";
    }

    private static String backdrop(Element element) {
        String wide = largestImage(element, "source[media*=min-width]");
        return wide.isBlank() ? image(element) : wide;
    }
    private static Anime card(Element a) {
        String title=text(a,".v2-poster__title,.home-hero-title,h3,h2");
        if(title.isEmpty())title=a.attr("title");
        if(title.isEmpty()) {Element i=a.selectFirst("img"); if(i!=null) title=i.attr("alt");}
        if(title.isEmpty())title=a.text();
        Element item=a.closest(".series-item");
        String aliases=item==null?title:item.attr("data-search");
        return new Anime(siteUrl(a.attr("href")),title,image(a),"","","",aliases,0);
    }
    public static Home home(String html) {
        Document d=doc(html,BASE);
        List<Anime> featured=new ArrayList<>();
        for(Element a:d.select("a.home-hero-overlay")) {
            Element slide=a.parent();
            featured.add(new Anime(siteUrl(a.attr("href")),text(a,".home-hero-title"),"",backdrop(slide),"",text(a,".home-hero-subtitle"),text(a,".home-hero-title"),0,image(slide)));
        }
        List<Shelf> shelves=new ArrayList<>();
        for(Element section:d.select("section.v2-section")) {
            LinkedHashMap<String,Anime> cards=new LinkedHashMap<>();
            // Use one active shelf per section: tab panes repeat the same titles.
            Element pane=section.selectFirst(".tab-pane.active");
            for(Element a:(pane==null?section:pane).select("a.v2-poster")) {
                Anime item=card(a);if(!item.url().isEmpty()&&!item.title().isEmpty())cards.putIfAbsent(item.url(),item);
            }
            if(!cards.isEmpty())shelves.add(new Shelf(text(section,"h2"),new ArrayList<>(cards.values())));
        }
        if(shelves.isEmpty()) {
            List<Anime> fallback=catalog(html);
            if(!fallback.isEmpty())shelves.add(new Shelf("Entdecken",fallback.subList(0,Math.min(30,fallback.size()))));
        }
        if(featured.isEmpty()&&!shelves.isEmpty())featured.addAll(shelves.get(0).items().subList(0,Math.min(5,shelves.get(0).items().size())));
        return new Home(featured,shelves);
    }
    public static List<Anime> catalog(String html) {
        Document d=doc(html,BASE);
        LinkedHashMap<String,Anime> result=new LinkedHashMap<>();
        for(Element a:d.select("a[href]")) {
            String url=siteUrl(a.attr("href"));
            if(url.isEmpty()||!SERIES.matcher(URI.create(url).getPath()).matches())continue;
            Anime item=card(a);
            if(!item.title().isEmpty() && !item.title().equals("Jetzt anschauen"))result.putIfAbsent(url,item);
        }
        return List.copyOf(result.values());
    }
    public static List<Anime> search(List<Anime> items,String query) {
        String q=java.text.Normalizer.normalize(query,java.text.Normalizer.Form.NFKC).toLowerCase(Locale.ROOT).trim();
        if(q.isEmpty())return List.of();
        List<Anime> result=new ArrayList<>();
        for(Anime a:items)if(java.text.Normalizer.normalize(a.title()+" "+a.aliases(),java.text.Normalizer.Form.NFKC).toLowerCase(Locale.ROOT).contains(q))result.add(a);
        return result;
    }
    public static Detail detail(String html,String url) {
        Document d=doc(html,url);
        String title=text(d,".series-hero__title,h1");
        Element cover=d.selectFirst(".series-hero__poster,.seriesCoverBox");
        Element bg=d.selectFirst(".series-backdrop,.backdrop-picture");
        String description=text(d,"[data-desc-text],.series-desc,.seri_des");
        if(description.isEmpty()){Element m=d.selectFirst("meta[name=description]");if(m!=null)description=m.attr("content");}
        String poster=cover==null?"":image(cover);
        long seriesId=0;Matcher id=Pattern.compile("[\"']seriesId[\"']\\s*:\\s*(\\d+)").matcher(html);if(id.find())try{seriesId=Long.parseLong(id.group(1));}catch(NumberFormatException ignored){}
        Anime anime=new Anime(seriesKey(url),title,poster,bg==null?poster:backdrop(bg),description,text(d,".series-hero__meta"),title,seriesId);
        java.util.TreeMap<Integer,Link> seasonMap=new java.util.TreeMap<>();String seriesRoot=seriesKey(url);
        for(Element a:d.select("#season-nav a[href],select[name=season] option[value],select[id*=season] option[value],[data-season-url]")){
            String raw=a.hasAttr("data-season-url")?a.attr("data-season-url"):a.tagName().equals("option")?a.val():a.attr("href"),u=siteUrl(raw);if(u.isBlank()||!seriesKey(u).equals(seriesRoot))continue;
            Matcher number=Pattern.compile("/staffel-(\\d+)(?:/|$)").matcher(URI.create(u).getPath());int n;if(number.find())n=Integer.parseInt(number.group(1));else if(a.text().trim().matches("(?i)(staffel |season )?1"))n=1;else continue;
            seasonMap.putIfAbsent(n,new Link(n==0?"Filme & Specials":"Staffel "+n,seriesRoot+"/staffel-"+n));
        }
        if(seasonMap.isEmpty()){Matcher number=Pattern.compile("/staffel-(\\d+)").matcher(url);if(number.find()){int n=Integer.parseInt(number.group(1));seasonMap.put(n,new Link(n==0?"Filme & Specials":"Staffel "+n,seriesRoot+"/staffel-"+n));}}
        List<Link> seasons=new ArrayList<>(seasonMap.values());
        List<Episode> episodes=new ArrayList<>();
        for(Element row:d.select("tr.episode-row")) {
            Matcher m=Pattern.compile("['\"]([^'\"]+)['\"]").matcher(row.attr("onclick"));
            String link=m.find()?siteUrl(m.group(1)):"";
            if(link.isEmpty()){Element a=row.selectFirst("a[href]");if(a!=null)link=siteUrl(a.attr("href"));}
            String number=text(row,".episode-number-cell");
            String name=text(row,".episode-title-ger");if(name.isEmpty())name=text(row,".episode-title-eng");
            boolean available=!link.isEmpty()&&!row.hasClass("disabled")&&!row.hasClass("is-unreleased")&&!row.hasClass("upcoming")&&!"0".equals(row.attr("data-released"))&&row.selectFirst(".episode-unavailable,[aria-disabled=true]")==null;
            Element seen=row.selectFirst("[data-seen],[data-watched],.is-seen,.is-watched,.seen-eye.active");boolean watched=seen!=null&&(seen.hasClass("is-seen")||seen.hasClass("is-watched")||seen.hasClass("active")||"1".equals(seen.attr("data-seen"))||"true".equals(seen.attr("data-seen"))||"1".equals(seen.attr("data-watched")));
            episodes.add(new Episode(name.isEmpty()?"Episode "+number:name,link,number,text(row,".episode-language-cell"),available,watched,CatalogMarkup.releasedAt(row)));
        }
        if(episodes.isEmpty()) for(Element a:d.select("#episode-nav a[href]")) {
            String u=siteUrl(a.attr("href"));if(!u.isEmpty())episodes.add(new Episode("Episode "+a.text(),u,a.text(),""));
        }
        return new Detail(anime,seasons,episodes);
    }
    public static EpisodePage episode(String html,String url) {
        Document d=doc(html,url);
        LinkedHashMap<String,Provider> providers=new LinkedHashMap<>();
        for(Element p:d.select("[data-play-url]")) {
            String u=siteUrl(p.attr("data-play-url"));
            String key=p.attr("data-link-id");String track=p.attr("data-track-key");if(track.isBlank())track=p.attr("data-language-label");
            if(!u.isEmpty())providers.putIfAbsent((key.isBlank()?u:key)+"#"+track,new Provider(p.attr("data-provider-name"),p.attr("data-language-label"),u,track,key));
        }
        List<Provider> result=new ArrayList<>(providers.values());result.sort(Comparator.comparingInt(p->p.name().equalsIgnoreCase("VOE")?0:p.name().equalsIgnoreCase("Vidmoly")?1:2));
        Matcher series=Pattern.compile("[\"']seriesId[\"']\\s*:\\s*(\\d+)").matcher(html);
        Matcher episode=Pattern.compile("[\"']episodeId[\"']\\s*:\\s*(\\d+)").matcher(html);
        Matcher numbers=Pattern.compile("/staffel-(\\d+)/episode-(\\d+)").matcher(url);
        int season=0,number=0;if(numbers.find()){season=Integer.parseInt(numbers.group(1));number=Integer.parseInt(numbers.group(2));}
        return new EpisodePage(text(d,".episode-title,h1"),result,series.find()?Long.parseLong(series.group(1)):0,episode.find()?Long.parseLong(episode.group(1)):0,season,number);
    }
    public static LoginForm loginForm(String html) {
        Document d=doc(html,BASE+"/login");
        Element form=d.selectFirst("form[action='/login'],form[action='https://aniworld.to/login']");
        if(form==null)throw new IllegalArgumentException("Anmeldeformular nicht verfügbar.");
        Element token=form.selectFirst("input[name=_token]");
        if(token==null||token.val().isBlank())throw new IllegalArgumentException("Anmeldeschutz nicht verfügbar.");
        return new LoginForm(siteUrl(form.attr("action")),token.val());
    }
    public static boolean authenticated(String html) {
        Document d=doc(html,BASE);
        return d.selectFirst("[data-auth='1'],form[action='/logout'],form[action='https://aniworld.to/logout']")!=null;
    }
    public static String loginError(String html) {
        String e=text(doc(html,BASE),".invalid-feedback,.alert-danger,[role=alert]");
        return e.isBlank()?"Anmeldung nicht bestätigt. Bitte Zugangsdaten prüfen; möglicherweise verlangt die Website eine zusätzliche Prüfung.":e;
    }
    public static String csrf(String html){Element e=Jsoup.parse(html).selectFirst("meta[name=csrf-token]");if(e!=null&&!e.attr("content").isBlank())return e.attr("content");Element input=Jsoup.parse(html).selectFirst("input[name=_token]");return input==null?"":input.val();}
    public static String seriesKey(String value){String url=siteUrl(value);if(url.isBlank())return "";Matcher m=Pattern.compile("^(https://aniworld\\.to/anime/(?:stream/)?[^/?#]+)").matcher(url);return m.find()?m.group(1):url;}
    public static String accountProfile(String html){Document d=Jsoup.parse(html,BASE);Element nav=d.selectFirst("header,nav");Element e=(nav==null?d:nav).selectFirst("a[href^=/user/]");return e==null?"":e.attr("href");}
    public static AccountPage accountList(String html,String url){
        Document d=doc(html,url);Element main=d.selectFirst("main,.account-content,#content");if(main==null)main=d.body();
        LinkedHashMap<String,Anime> items=new LinkedHashMap<>();
        for(Element a:main.select("a[href]")){
            String u=siteUrl(a.attr("href"));if(u.isBlank()||!SERIES.matcher(URI.create(u).getPath()).matches())continue;
            Anime anime=accountCard(a,main);String key=seriesKey(u);Anime previous=items.get(key);
            if(previous==null||accountScore(anime)>accountScore(previous))items.put(key,anime);
        }
        String next="";Element n=main.selectFirst("a[rel=next]");
        if(n==null)for(Element a:main.select("a[href]"))if(a.text().trim().matches("(?i)(next|weiter|nächste|›|»)")){n=a;break;}
        if(n!=null){String candidate=siteUrl(n.attr("href"));if(!candidate.isBlank()&&URI.create(candidate).getPath().equals(URI.create(url).getPath()))next=candidate;}
        return new AccountPage(new ArrayList<>(items.values()),next);
    }
    private static boolean actionLabel(String title){return title==null||title.isBlank()||title.trim().matches("(?i)(open|öffnen|ansehen|anschauen|jetzt anschauen|watch|view|play|details|mehr|more|serie ansehen|view series|remove|entfernen)");}
    private static int accountScore(Anime anime){return (actionLabel(anime.title())?0:4)+(anime.poster().isBlank()?0:1);}
    private static Anime accountCard(Element link,Element boundary){
        Anime direct=card(link);String title=actionLabel(direct.title())?"":direct.title(),poster=direct.poster();String key=seriesKey(direct.url());
        // Account pages put the title/cover beside a separate "Open" link.
        // Never climb into a container belonging to another series.
        Element row=link;
        for(int depth=0;depth<6&&row!=null&&row!=boundary;depth++,row=row.parent()){
            Set<String> keys=new HashSet<>();for(Element anchor:row.select("a[href]")){String u=siteUrl(anchor.attr("href"));if(!u.isBlank()&&SERIES.matcher(URI.create(u).getPath()).matches())keys.add(seriesKey(u));}
            if(keys.size()>1||(!keys.isEmpty()&&!keys.contains(key)))break;
            if(title.isBlank())for(Element element:row.select("[data-series-title],.series-title,.series-name,.card-title,.title,h2,h3,h4,a[title],img[alt]")){
                String value=element.hasAttr("data-series-title")?element.attr("data-series-title"):element.tagName().equals("img")?element.attr("alt"):element.tagName().equals("a")&&element.hasAttr("title")?element.attr("title"):element.text();
                if(!actionLabel(value)){title=value.trim();break;}
            }
            if(poster.isBlank())poster=image(row);
            if(!title.isBlank()&&!poster.isBlank())break;
        }
        return new Anime(direct.url(),title,poster,"","","",title,0);
    }
    /** Only explicit HTML5 media sources. No script evaluation or protection bypass. */
    public static Optional<String> media(String html,String pageUrl) {
        Document d=doc(html,pageUrl);
        for(Element e:d.select("video[src],video source[src]")) {
            try {
                URI u=URI.create(pageUrl).resolve(e.attr("src"));
                if("https".equalsIgnoreCase(u.getScheme())&&u.getHost()!=null&&u.getRawUserInfo()==null)return Optional.of(u.toString());
            } catch(IllegalArgumentException ignored){}
        }
        return Optional.empty();
    }
}
