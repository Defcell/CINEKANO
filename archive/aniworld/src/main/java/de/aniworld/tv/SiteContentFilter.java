package de.aniworld.tv;

import java.io.UnsupportedEncodingException;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URLDecoder;
import java.util.regex.Pattern;

/** Site-specific exclusions shared by both TV browser engines. */
final class SiteContentFilter {
    private static final Pattern BRAND_HOST = Pattern.compile(
            "(^|\\.)(hello[.-]?porn)(\\.|$)", Pattern.CASE_INSENSITIVE);
    private static final Pattern BRAND_PATH = Pattern.compile(
            "(^|[^a-z0-9])hello[._ -]?porn($|[^a-z0-9])", Pattern.CASE_INSENSITIVE);

    private SiteContentFilter() {}

    static boolean blocks(String url) {
        URI target = parseHttp(url);
        if (target == null) {
            return false;
        }
        if (hasBrand(target)) {
            return true;
        }

        // Match direct redirect targets in query values without blocking a normal text search.
        String query = target.getRawQuery();
        if (query != null) {
            for (String parameter : query.split("&")) {
                int equals = parameter.indexOf('=');
                if (equals >= 0) {
                    URI destination = parseHttp(decode(parameter.substring(equals + 1)));
                    if (destination != null && hasBrand(destination)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private static URI parseHttp(String value) {
        if (value == null) {
            return null;
        }
        String input = value.trim();
        if (input.startsWith("//")) {
            input = "https:" + input;
        }
        try {
            URI uri = new URI(input);
            String scheme = uri.getScheme();
            if (uri.getHost() == null
                    || !("http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme))) {
                return null;
            }
            return uri;
        } catch (URISyntaxException ignored) {
            return null;
        }
    }

    private static boolean hasBrand(URI url) {
        return BRAND_HOST.matcher(url.getHost()).find()
                || BRAND_PATH.matcher(url.getPath()).find();
    }

    private static String decode(String encoded) {
        try {
            return URLDecoder.decode(encoded, "UTF-8");
        } catch (IllegalArgumentException | UnsupportedEncodingException ignored) {
            return encoded;
        }
    }
}
