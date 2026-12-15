package de.defcell.cinekano.core;

import static org.junit.Assert.assertEquals;
import java.net.CookieManager;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.Test;

public class SeriesDomainFallbackTest {
    @Test public void existingLinksUsePrimaryAndRetrySameRequestOnMirror() throws Exception {
        var requests = new ArrayList<String>();
        var transport = new HttpTransport() {
            @Override public Response send(String url, String method, String body,
                    Map<String, String> headers, CookieManager cookies) {
                requests.add(url);
                return new Response(url, url.contains("serienstream.to") ? 503 : 200,
                    "text/html", "<h1>Serien</h1>", null);
            }
        };
        var config = new CatalogConfig("series", "https://serienstream.to/",
            Set.of("serienstream.to", "serienstream.cx"));
        var client = new CatalogHttp(config, transport);
        assertEquals(200, client.get("https://s.to/serie/example/staffel-2?lang=en").status());
        assertEquals(List.of("https://serienstream.to/serie/example/staffel-2?lang=en",
            "https://serienstream.cx/serie/example/staffel-2?lang=en"), requests);
        assertEquals("https://serienstream.cx/serien", client.get("/serien").url());
        assertEquals("", client.url("https://s.to.example/serie/example"));
    }
}
