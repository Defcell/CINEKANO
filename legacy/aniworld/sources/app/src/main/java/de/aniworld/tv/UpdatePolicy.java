package de.aniworld.tv;

import java.net.URI;
import java.util.regex.Pattern;

/** Update matching is independent of the UI and never switches browser or CPU edition. */
final class UpdatePolicy {
    static final String REPOSITORY = "Defcell/AniWorld-app";
    private static final Pattern SHA = Pattern.compile("[0-9a-fA-F]{64}");
    static final class Candidate {
        final String variant, packageName, versionName, url, sha256, notes;
        final long versionCode, size;
        final int minSdk;
        Candidate(String variant, String pkg, long code, String name, int minSdk, String url, String sha, long size, String notes) {
            this.variant=variant;packageName=pkg;versionCode=code;versionName=name;this.minSdk=minSdk;this.url=url;sha256=sha;this.size=size;this.notes=notes;
        }
    }
    private UpdatePolicy() {}
    static String assetName(String variant) {
        switch (variant) {
            case "firetv32": return "AniWorld-FireTV-armeabi-v7a.apk";
            case "firetv64": return "AniWorld-FireTV-arm64-v8a.apk";
            case "mobile32": return "AniWorld-Android-armeabi-v7a.apk";
            case "mobile64": return "AniWorld-Android-arm64-v8a.apk";
            case "webview": return "AniWorld-WebView.apk";
            default: return "";
        }
    }
    static boolean valid(Candidate c, String variant, String pkg, long installed, int sdk) {
        if (c==null || !variant.equals(c.variant) || !pkg.equals(c.packageName) || c.versionCode<=installed
                || c.minSdk<23 || c.minSdk>sdk || c.versionName==null || c.versionName.trim().isEmpty()
                || c.sha256==null || !SHA.matcher(c.sha256).matches() || c.size<=0 || c.size>350_000_000L) return false;
        try {
            URI u=URI.create(c.url);String file=assetName(variant);
            return !file.isEmpty() && "https".equals(u.getScheme()) && "github.com".equals(u.getHost())
                    && u.getPort()==-1 && u.getRawUserInfo()==null && u.getQuery()==null && u.getFragment()==null
                    && u.getPath().startsWith("/"+REPOSITORY+"/releases/download/")
                    && !u.getPath().contains("/../") && u.getPath().endsWith("/"+file);
        } catch (RuntimeException e) { return false; }
    }
    static boolean downloadUrl(String value) {
        try {
            URI u=URI.create(value);String host=u.getHost();
            return "https".equals(u.getScheme()) && u.getRawUserInfo()==null && (u.getPort()==-1||u.getPort()==443)
                    && ("github.com".equals(host)||"release-assets.githubusercontent.com".equals(host)
                    ||"objects.githubusercontent.com".equals(host)||"github-releases.githubusercontent.com".equals(host));
        } catch (RuntimeException e) { return false; }
    }
}
