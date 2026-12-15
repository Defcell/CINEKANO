package de.defcell.cinekano.core;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Small bounded HTTPS transport. Redirects are handled explicitly by the caller. */
public class HttpTransport {
    public static final String USER_AGENT="Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36";
    public record Response(String url,int status,String type,String body,String location) {}
    /** The Charset overload of URLEncoder is absent on older Android builds. */
    static String encodeQuery(String value) {
        try {
            return URLEncoder.encode(value, StandardCharsets.UTF_8.name());
        } catch (UnsupportedEncodingException impossible) {
            throw new AssertionError(impossible);
        }
    }

    public static URI https(String value) throws IOException {
        try {
            URI u=URI.create(value);
            String host=u.getHost();
            if(!"https".equalsIgnoreCase(u.getScheme())||host==null||u.getRawUserInfo()!=null||(u.getPort()!=-1&&u.getPort()!=443)||host.equalsIgnoreCase("localhost")||host.endsWith(".local"))throw new IllegalArgumentException();
            return u;
        }catch(IllegalArgumentException e){throw new IOException("Unsichere Zieladresse abgelehnt.");}
    }
    public Response send(String url,String method,String body,Map<String,String> headers,CookieManager jar) throws IOException {
        URI uri=https(url);
        for(InetAddress address:InetAddress.getAllByName(uri.getHost()))if(address.isAnyLocalAddress()||address.isLoopbackAddress()||address.isLinkLocalAddress()||address.isSiteLocalAddress()||address.isMulticastAddress())throw new IOException("Lokales Weiterleitungsziel abgelehnt.");
        HttpURLConnection c=(HttpURLConnection)uri.toURL().openConnection();
        c.setConnectTimeout(15000);c.setReadTimeout(20000);c.setInstanceFollowRedirects(false);
        c.setRequestMethod(method);c.setRequestProperty("User-Agent",USER_AGENT);c.setRequestProperty("Accept","text/html,application/xhtml+xml,application/json;q=0.9,*/*;q=0.8");
        for(var h:headers.entrySet())if(!h.getValue().contains("\r")&&!h.getValue().contains("\n"))c.setRequestProperty(h.getKey(),h.getValue());
        if(jar!=null)synchronized(jar){for(var h:jar.get(uri,Map.of()).entrySet())c.setRequestProperty(h.getKey(),String.join("; ",h.getValue()));}
        try {
            if(body!=null){c.setDoOutput(true);byte[] bytes=body.getBytes(StandardCharsets.UTF_8);c.setFixedLengthStreamingMode(bytes.length);try(OutputStream out=c.getOutputStream()){out.write(bytes);}finally{Arrays.fill(bytes,(byte)0);}}
            int status=c.getResponseCode();
            if(jar!=null)synchronized(jar){jar.put(uri,c.getHeaderFields());}
            String content="";
            String type=Optional.ofNullable(c.getContentType()).orElse("").toLowerCase(Locale.ROOT);
            if(status<300&&(type.startsWith("video/")||type.contains("mpegurl")||type.contains("dash+xml")))return new Response(url,status,type,"",null);
            InputStream raw=status>=400?c.getErrorStream():c.getInputStream();
            if(raw!=null)try(InputStream in=raw){content=new String(SiteClient.readLimited(in,4*1024*1024),StandardCharsets.UTF_8);}
            return new Response(url,status,Optional.ofNullable(c.getContentType()).orElse(""),content,c.getHeaderField("Location"));
        }finally{c.disconnect();}
    }
}
