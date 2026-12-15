package de.aniworld.tv;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Matches the subset of ABP network rules that WebView request metadata can identify. */
final class AdFilter {
    private static final int RESOURCE = 1;
    private static final int DOCUMENT = 2;
    private static final int POPUP = 4;
    private static final int TOKEN_LENGTH = 5;
    private static final int MAX_URL_LENGTH = 16384;
    private static final String SEPARATOR = "(?:[^A-Za-z0-9_%.\\-]|$)";

    private final RuleIndex blocking = new RuleIndex();
    private final RuleIndex exceptions = new RuleIndex();
    private final RuleIndex documentExceptions = new RuleIndex();

    private AdFilter() {
    }

    static AdFilter load(InputStream source) throws IOException {
        AdFilter filter = new AdFilter();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(source, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                Rule rule = Rule.parse(line);
                if (rule == null) {
                    continue;
                }
                (rule.exception ? filter.exceptions : filter.blocking).add(rule);
                if (rule.exception && rule.hostOnly && (rule.requiredTypes & DOCUMENT) != 0
                        && (rule.excludedTypes & DOCUMENT) == 0) {
                    filter.documentExceptions.add(rule);
                }
            }
        }
        return filter;
    }

    boolean blocks(String host, String url, String pageHost, boolean mainFrame, boolean popup) {
        String requestHost = normalizeHost(host);
        if (requestHost.isEmpty() || url == null || url.length() > MAX_URL_LENGTH
                || !(url.regionMatches(true, 0, "https://", 0, 8)
                || url.regionMatches(true, 0, "http://", 0, 7))) {
            return false;
        }
        Request request = new Request(requestHost, url, normalizeHost(pageHost), mainFrame, popup);
        if (!blocking.matches(request) || exceptions.matches(request)) {
            return false;
        }
        if (!request.pageHost.isEmpty() && (!mainFrame || popup)) {
            Request page = new Request(request.pageHost, "https://" + request.pageHost + "/",
                    request.pageHost, true, false);
            return !documentExceptions.matches(page);
        }
        return true;
    }

    private static String normalizeHost(String host) {
        if (host == null || host.isEmpty()) {
            return "";
        }
        String result = host.toLowerCase(Locale.ROOT);
        return result.endsWith(".") ? result.substring(0, result.length() - 1) : result;
    }

    private static boolean hostMatches(String host, String domain) {
        return host.equals(domain) || host.endsWith("." + domain);
    }

    /**
     * Equal hosts and parent/child names are a first-party match. Different final
     * two labels are third-party. Leave ambiguous shared suffixes undecided.
     */
    private static int party(String host, String pageHost) {
        if (pageHost.isEmpty()) {
            return 0;
        }
        if (hostMatches(host, pageHost) || hostMatches(pageHost, host)) {
            return 1;
        }
        return suffixPair(host).equals(suffixPair(pageHost)) ? 0 : 2;
    }

    private static String suffixPair(String host) {
        int lastDot = host.lastIndexOf('.');
        int previousDot = host.lastIndexOf('.', lastDot - 1);
        return host.substring(previousDot + 1);
    }

    private static final class Request {
        final String host;
        final String url;
        final String lowerUrl;
        final String hostTail;
        final String pageHost;
        final int types;
        final int party;

        Request(String host, String url, String pageHost, boolean mainFrame, boolean popup) {
            this.host = host;
            this.url = url;
            lowerUrl = url.toLowerCase(Locale.ROOT);
            hostTail = afterHost(url, lowerUrl, host);
            this.pageHost = pageHost;
            types = mainFrame ? DOCUMENT | (popup ? POPUP : 0) : RESOURCE;
            party = party(host, pageHost);
        }

        private static String afterHost(String url, String lowerUrl, String host) {
            int schemeEnd = url.indexOf("://");
            if (schemeEnd < 0) {
                return null;
            }
            int start = schemeEnd + 3;
            int end = start;
            while (end < url.length() && "/?#".indexOf(url.charAt(end)) < 0) {
                end++;
            }
            int userInfoEnd = url.lastIndexOf('@', end - 1);
            if (userInfoEnd >= start) {
                start = userInfoEnd + 1;
            }
            // URL host syntax is ASCII here, so use the indices of the original URL.
            int hostEnd = start + host.length();
            if (hostEnd > end || hostEnd > lowerUrl.length() || !lowerUrl.startsWith(host, start)) {
                return null;
            }
            if (hostEnd < end && url.charAt(hostEnd) == '.') {
                hostEnd++;
            }
            if (hostEnd < end && url.charAt(hostEnd) != ':') {
                return null;
            }
            return url.substring(hostEnd);
        }
    }

    private static final class RuleIndex {
        final Map<String, List<Rule>> byHost = new HashMap<>();
        final Map<String, List<Rule>> byToken = new HashMap<>();

        void add(Rule rule) {
            Map<String, List<Rule>> index = rule.host.isEmpty() ? byToken : byHost;
            String key = rule.host.isEmpty() ? rule.token : rule.host;
            List<Rule> bucket = index.get(key);
            if (bucket == null) {
                bucket = new ArrayList<>();
                index.put(key, bucket);
            }
            bucket.add(rule);
        }

        boolean matches(Request request) {
            if (request.hostTail != null) {
                String domain = request.host;
                while (true) {
                    if (bucketMatches(byHost.get(domain), request)) {
                        return true;
                    }
                    int dot = domain.indexOf('.');
                    if (dot < 0) {
                        break;
                    }
                    domain = domain.substring(dot + 1);
                }
            }
            if (!byToken.isEmpty()) {
                for (int i = 0; i <= request.lowerUrl.length() - TOKEN_LENGTH; i++) {
                    if (bucketMatches(byToken.get(request.lowerUrl.substring(i, i + TOKEN_LENGTH)), request)) {
                        return true;
                    }
                }
            }
            return false;
        }

        private static boolean bucketMatches(List<Rule> bucket, Request request) {
            if (bucket != null) {
                for (Rule rule : bucket) {
                    if (rule.matches(request)) {
                        return true;
                    }
                }
            }
            return false;
        }
    }

    private static final class Rule {
        final boolean exception;
        final String host;
        final String token;
        final Pattern[] expression;
        final boolean hostOnly;
        final boolean untargetedHostPopup;
        final int requiredTypes;
        final int excludedTypes;
        final int requiredParty;
        final List<String> includeDomains;
        final List<String> excludeDomains;

        Rule(boolean exception, String host, String token, Pattern[] expression, boolean hostOnly,
                boolean untargetedHostPopup, Options options) {
            this.exception = exception;
            this.host = host;
            this.token = token;
            this.expression = expression;
            this.hostOnly = hostOnly;
            this.untargetedHostPopup = untargetedHostPopup;
            requiredTypes = options.requiredTypes;
            excludedTypes = options.excludedTypes;
            requiredParty = options.requiredParty;
            includeDomains = options.includeDomains;
            excludeDomains = options.excludeDomains;
        }

        static Rule parse(String rawRule) {
            String line = rawRule.trim();
            if (line.startsWith("\ufeff")) {
                line = line.substring(1);
            }
            if (line.isEmpty() || line.startsWith("!") || line.startsWith("[") || line.startsWith("#")
                    || line.contains("##") || line.contains("#@#") || line.contains("#?#")
                    || line.contains("#$#") || line.contains("#@?#") || line.contains("#@$#")
                    || line.contains("#%#") || line.length() > 1024) {
                return null;
            }
            boolean exception = line.startsWith("@@");
            if (exception) {
                line = line.substring(2);
            }
            int optionsStart = line.indexOf('$');
            String pattern = optionsStart < 0 ? line : line.substring(0, optionsStart);
            if (pattern.isEmpty() || (pattern.startsWith("/") && pattern.endsWith("/"))) {
                return null;
            }
            Options options = Options.parse(optionsStart < 0 ? "" : line.substring(optionsStart + 1));
            if (options == null) {
                return null;
            }

            String host = "";
            if (pattern.startsWith("||")) {
                int end = 2;
                while (end < pattern.length() && isHostCharacter(pattern.charAt(end))) {
                    end++;
                }
                host = normalizeHost(pattern.substring(2, end));
                pattern = pattern.substring(end);
                if (host.indexOf('.') <= 0 || !isDomainName(host) || pattern.startsWith("*")) {
                    return null;
                }
            }
            boolean hostOnly = !host.isEmpty() && (pattern.isEmpty() || "^".equals(pattern));
            String token = host.isEmpty() ? indexToken(pattern) : "";
            if (host.isEmpty() && token.isEmpty()) {
                return null;
            }
            Pattern[] expression = hostOnly ? null : compile(pattern, !host.isEmpty(), options.matchCase);
            return new Rule(exception, host, token, expression, hostOnly,
                    hostOnly && optionsStart < 0, options);
        }

        boolean matches(Request request) {
            if ((excludedTypes & request.types) != 0
                    || (requiredTypes != 0 && (requiredTypes & request.types) == 0)) {
                return false;
            }
            if (requiredTypes == 0 && request.types != RESOURCE
                    && ((request.types & POPUP) == 0 || !(untargetedHostPopup || exception))) {
                return false;
            }
            if (requiredParty != 0 && requiredParty != request.party) {
                return false;
            }
            if (!includeDomains.isEmpty() && !matchesDomain(request.pageHost, includeDomains)) {
                return false;
            }
            if (!excludeDomains.isEmpty() && (request.pageHost.isEmpty()
                    || matchesDomain(request.pageHost, excludeDomains))) {
                return false;
            }
            if (hostOnly) {
                return true;
            }
            String target = host.isEmpty() ? request.url : request.hostTail;
            int offset = 0;
            for (Pattern segment : expression) {
                Matcher matcher = segment.matcher(target);
                if (!matcher.find(offset)) {
                    return false;
                }
                offset = matcher.end();
            }
            return true;
        }

        private static boolean matchesDomain(String host, List<String> domains) {
            for (String domain : domains) {
                if (hostMatches(host, domain)) {
                    return true;
                }
            }
            return false;
        }

        private static String indexToken(String pattern) {
            int start = 0;
            int bestStart = 0;
            int bestLength = 0;
            for (int i = 0; i <= pattern.length(); i++) {
                if (i == pattern.length() || "*^|".indexOf(pattern.charAt(i)) >= 0) {
                    if (i - start > bestLength) {
                        bestLength = i - start;
                        bestStart = start;
                    }
                    start = i + 1;
                }
            }
            if (bestLength < TOKEN_LENGTH) {
                return "";
            }
            int tokenStart = bestStart + (bestLength - TOKEN_LENGTH) / 2;
            return pattern.substring(tokenStart, tokenStart + TOKEN_LENGTH).toLowerCase(Locale.ROOT);
        }

        // Each wildcard permits any gap. Find the earliest match for each segment
        // so a URL cannot make a regex engine backtrack through overlapping wildcards.
        private static Pattern[] compile(String pattern, boolean hostAnchored, boolean matchCase) {
            StringBuilder output = new StringBuilder();
            List<Pattern> segments = new ArrayList<>();
            int flags = matchCase ? 0 : Pattern.CASE_INSENSITIVE;
            int start = 0;
            int end = pattern.length();
            if (hostAnchored) {
                output.append('^');
            } else if (pattern.startsWith("|")) {
                output.append('^');
                start++;
            }
            boolean anchoredEnd = end > start && pattern.endsWith("|");
            if (anchoredEnd) {
                end--;
            }
            int literal = start;
            for (int i = start; i < end; i++) {
                char character = pattern.charAt(i);
                if (character != '*' && character != '^') {
                    continue;
                }
                if (i > literal) {
                    output.append(Pattern.quote(pattern.substring(literal, i)));
                }
                if (character == '*') {
                    if (output.length() > 0) {
                        segments.add(Pattern.compile(output.toString(), flags));
                        output.setLength(0);
                    }
                } else {
                    output.append(SEPARATOR);
                }
                literal = i + 1;
            }
            if (end > literal) {
                output.append(Pattern.quote(pattern.substring(literal, end)));
            }
            if (anchoredEnd) {
                output.append('$');
            }
            if (output.length() > 0) {
                segments.add(Pattern.compile(output.toString(), flags));
            }
            return segments.toArray(new Pattern[0]);
        }
    }

    private static final class Options {
        int requiredTypes;
        int excludedTypes;
        int requiredParty;
        boolean matchCase;
        List<String> includeDomains = Collections.emptyList();
        List<String> excludeDomains = Collections.emptyList();

        static Options parse(String value) {
            Options result = new Options();
            if (value.isEmpty()) {
                return result;
            }
            for (String option : value.split(",", -1)) {
                switch (option) {
                    case "document":
                        result.requiredTypes |= DOCUMENT;
                        break;
                    case "popup":
                        result.requiredTypes |= POPUP;
                        break;
                    case "~document":
                        result.excludedTypes |= DOCUMENT;
                        break;
                    case "~popup":
                        result.excludedTypes |= POPUP;
                        break;
                    case "third-party":
                    case "3p":
                        if (result.requiredParty == 1) {
                            return null;
                        }
                        result.requiredParty = 2;
                        break;
                    case "~third-party":
                    case "~3p":
                    case "first-party":
                    case "1p":
                        if (result.requiredParty == 2) {
                            return null;
                        }
                        result.requiredParty = 1;
                        break;
                    case "match-case":
                        result.matchCase = true;
                        break;
                    default:
                        if (!option.startsWith("domain=") || !result.addDomains(option.substring(7))) {
                            return null;
                        }
                        break;
                }
            }
            return result;
        }

        private boolean addDomains(String value) {
            for (String entry : value.split("\\|", -1)) {
                boolean exclude = entry.startsWith("~");
                String domain = normalizeHost(exclude ? entry.substring(1) : entry);
                if (!isDomainName(domain)) {
                    return false;
                }
                if (exclude) {
                    if (excludeDomains.isEmpty()) {
                        excludeDomains = new ArrayList<>();
                    }
                    excludeDomains.add(domain);
                } else {
                    if (includeDomains.isEmpty()) {
                        includeDomains = new ArrayList<>();
                    }
                    includeDomains.add(domain);
                }
            }
            return true;
        }
    }

    private static boolean isDomainName(String domain) {
        if (domain.isEmpty() || domain.startsWith(".") || domain.endsWith(".") || domain.contains("..")) {
            return false;
        }
        for (int i = 0; i < domain.length(); i++) {
            if (!isHostCharacter(domain.charAt(i))) {
                return false;
            }
        }
        return true;
    }

    private static boolean isHostCharacter(char character) {
        return character >= 'a' && character <= 'z'
                || character >= 'A' && character <= 'Z'
                || character >= '0' && character <= '9'
                || character == '.' || character == '-' || character == '_';
    }
}
