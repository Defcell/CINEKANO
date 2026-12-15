package de.defcell.cinekano.core;

import static org.junit.Assert.*;
import org.junit.Test;
import java.net.CookieManager;
import java.util.List;
import java.util.Map;

public class TvArtworkTest {
    @Test public void existingAniWorldAvifLinksCanBeDecodedOnOldAndroid() {
        assertEquals("https://aniworld.to/media/images/channel/demo?format=webp",
            SiteParser.compatibleArtworkUrl("https://aniworld.to/media/images/channel/demo?format=avif"));
        assertEquals("", SiteParser.compatibleArtworkUrl("https://aniworld.to.example/media/demo?format=avif"));
    }

    @Test public void watchmodeCanUseCustomAliasAndReturnArtworkWithoutTmdbKey() throws Exception {
        HttpTransport fake = new HttpTransport() {
            @Override public Response send(String url, String method, String body,
                    Map<String, String> headers, CookieManager cookies) {
                String json = url.contains("search_value=Custom+Name") ?
                    "{\"title_results\":[{\"id\":12,\"name\":\"Custom Name\",\"type\":\"tv_series\",\"year\":2025}]}" :
                    url.contains("/title/12/details/") ?
                    "{\"tmdb_id\":52,\"backdrop\":\"https://image.tmdb.org/t/p/w1280/demo.jpg\"}" :
                    "{\"title_results\":[]}";
                return new Response(url, 200, "application/json", json, null);
            }
        };
        var result = new DirectMetadataClient("", "synthetic", fake)
            .lookup(List.of("Catalogue Name", "Custom Name"), "tv", 2025, false);
        assertEquals("https://image.tmdb.org/t/p/w1280/demo.jpg", result.backdrop());
        assertEquals("Custom Name", result.title());
    }
}
