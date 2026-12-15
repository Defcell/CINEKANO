package de.defcell.cinekano.core;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.jsoup.Jsoup;
import org.jsoup.nodes.*;
import de.defcell.cinekano.core.Models.Anime;
import de.defcell.cinekano.core.Models.AccountPage;

/** Only the providers' public collection directories. Never uses the signed-in client. */
public final class PublicCollections {
    public record Entry(String url, String title, String author, String count) {}
    public record Directory(List<Entry> entries, String next) {}
    private final CatalogHttp http;
    private final String prefix;

    PublicCollections(CatalogConfig config, HttpTransport transport) {
        http = new CatalogHttp(config, transport);
        prefix = config.id().equals("anime") ? "/anime/" : "/serie/";
    }

    private Document read(String url, String path) throws IOException {
        String accepted = http.url(url);
        if (accepted.isEmpty() || !URI.create(accepted).getPath().equals(path))
            throw new IOException("Ungültige Adresse der Sammlung.");
        var response = http.get(accepted);
        if (!URI.create(response.url()).getPath().equals(path))
            throw new IOException("Sammlung nicht verfügbar.");
        return Jsoup.parse(response.body(), response.url());
    }

    private String next(Document doc) {
        Element link = doc.selectFirst("a[rel=next][href]");
        if (link == null) return "";
        String url = http.url(link.absUrl("href"));
        if (url.isEmpty()) return "";
        URI next = URI.create(url);
        if (!next.getPath().equals(URI.create(doc.location()).getPath())
                || url.equals(doc.location()) || next.getQuery() == null
                || !next.getQuery().matches("(?:.*&)?page=[0-9]+(?:&.*)?")) return "";
        return url;
    }

    public Directory directory(String term, String page) throws IOException {
        String path = "/sammlungen";
        String initial = term.isBlank() ? path : path + "?sort=followers&q="
                + URLEncoder.encode(term.trim(), StandardCharsets.UTF_8);
        var doc = read(page.isBlank() ? initial : page, path);
        var result = new LinkedHashMap<String,Entry>();
        for (var link : doc.select("a[href*='/sammlung/']")) {
            String url = http.url(link.absUrl("href"));
            if (url.isBlank() || !URI.create(url).getPath().matches("/sammlung/[^/]+")) continue;
            Element tile = link.closest(".collection-tile,.card-body");
            if (tile == null) continue;
            Element name = link.selectFirst("h2");
            String title = (name == null ? link : name).text().trim();
            if (title.isBlank()) continue;
            Element owner = tile.selectFirst("a[href*='/user/']");
            Element stats = tile.selectFirst(".collection-tile__stats,div.small");
            String count = stats == null ? "" : stats.text().split(" · ")[0].replaceAll("[^0-9]","");
            result.putIfAbsent(url, new Entry(url,title,owner == null ? "" : owner.text(),count));
        }
        if (result.isEmpty() && doc.selectFirst("input[name=q]") == null)
            throw new IOException("Sammlungen konnten nicht geladen werden.");
        return new Directory(List.copyOf(result.values()),next(doc));
    }

    public AccountPage items(Entry collection, String page) throws IOException {
        String url = http.url(collection.url());
        String path = URI.create(url).getPath();
        if (!path.matches("/sammlung/[^/]+")) throw new IOException("Ungültige Sammlung.");
        var doc = read(page.isBlank() ? url : page, path);
        var result = new LinkedHashMap<String,Anime>();
        for (Element link : doc.select("a.show-card[href]")) {
            String target = http.url(link.absUrl("href"));
            if (target.isBlank() || !URI.create(target).getPath().matches(prefix+"[^/]+/?")) continue;
            Element heading = link.parent().selectFirst("h2[title],h6[title]");
            Element image = link.selectFirst("img");
            String title = heading == null ? "" : heading.attr("title").trim();
            if (title.isEmpty() && image != null) title = image.attr("alt").trim();
            if (title.isBlank()) continue;
            String poster = image == null ? "" : http.url(image.absUrl(image.hasAttr("data-src")?"data-src":"src"));
            result.putIfAbsent(target,new Anime(target,title,poster,"","",""));
        }
        if (result.isEmpty() && doc.selectFirst(".collection-hero__title,.collection-header-title") == null)
            throw new IOException("Sammlung konnte nicht gelesen werden.");
        return new AccountPage(List.copyOf(result.values()),next(doc));
    }
}
