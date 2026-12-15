package de.defcell.cinekano.core;

import java.net.URI;
import java.util.regex.Pattern;

/** Fail closed: unrelated browser-app releases can never become native updates. */
public final class UpdatePolicy {
    private static final Pattern SHA=Pattern.compile("^[a-fA-F0-9]{64}$");
    public record Candidate(String variant,String packageName,long versionCode,String versionName,int minSdk,String url,String sha256,long size,String notes) {}
    private UpdatePolicy(){}
    public static boolean valid(String repository,Candidate c,String variant,String packageName,long installed,int sdk) {
        return c!=null&&variant.equals(c.variant())&&packageName.equals(c.packageName())&&c.versionCode()>installed&&c.minSdk()<=sdk&&c.minSdk()>=("tv".equals(variant)?25:26)&&c.versionName()!=null&&!c.versionName().isBlank()&&c.size()>0&&c.size()<350_000_000L&&c.sha256()!=null&&SHA.matcher(c.sha256()).matches()&&assetUrl(repository,c.url());
    }
    public static boolean assetUrl(String repository,String value){
        try{if(repository==null||!repository.matches("[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+"))return false;URI u=URI.create(value);return "https".equals(u.getScheme())&&"github.com".equals(u.getHost())&&u.getPort()==-1&&u.getUserInfo()==null&&u.getQuery()==null&&u.getFragment()==null&&u.getPath().startsWith("/"+repository+"/releases/download/")&&u.getPath().endsWith(".apk")&&!u.getPath().contains("/../");}catch(Exception e){return false;}
    }
    public static boolean downloadHost(String value){
        try{URI u=URI.create(value);String host=u.getHost();return "https".equals(u.getScheme())&&u.getUserInfo()==null&&(u.getPort()==-1||u.getPort()==443)&&("github.com".equals(host)||"release-assets.githubusercontent.com".equals(host)||"objects.githubusercontent.com".equals(host)||"github-releases.githubusercontent.com".equals(host));}catch(Exception e){return false;}
    }
}
