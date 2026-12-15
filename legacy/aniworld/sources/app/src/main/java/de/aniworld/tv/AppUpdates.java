package de.aniworld.tv;

import android.app.Activity;
import android.app.Dialog;
import android.content.*;
import android.content.pm.*;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.widget.Toast;
import org.json.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.zip.*;

/** GitHub checks are read-only; downloads and installer launches require an explicit tap. */
final class AppUpdates {
    interface UiReady { boolean ready(); }
    private static final String FEED="https://api.github.com/repos/"+UpdatePolicy.REPOSITORY+"/releases?per_page=30";
    private static final String MANIFEST="AniWorld-update.json";
    private static final long INTERVAL=12*60*60*1000L;
    private final Activity activity;
    private final UiReady uiReady;
    private final SharedPreferences preferences;
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final Handler main=new Handler(Looper.getMainLooper());
    private final File apk,part;
    private volatile boolean closed;
    private boolean foreground,busy,waitingPermission,offered;
    private UpdatePolicy.Candidate available,pending;
    private Dialog activeDialog;
    private final Runnable checkWhenReady=this::showWhenReady;
    private final Runnable automaticCheck=()->check(false);

    AppUpdates(Activity activity,UiReady uiReady) {
        this.activity=activity;this.uiReady=uiReady;
        preferences=activity.getSharedPreferences("app_updates_"+BuildConfig.FLAVOR,0);
        File directory=new File(activity.getCacheDir(),"app-updates");
        apk=new File(directory,"verified-update.apk");part=new File(directory,"download.part");
        try {
            String saved=preferences.getString("pending",null);
            part.delete();
            if(saved==null)apk.delete();
            if(saved!=null){UpdatePolicy.Candidate c=parse(new JSONObject(saved),"");if(valid(c)&&apk.isFile())available=c;else clearPending();}
        } catch(Exception ignored){clearPending();}
    }
    void resume() {
        foreground=true;
        if(waitingPermission) {
            waitingPermission=false;
            if(canInstall())installPending();else toast("Die Installation wurde nicht erlaubt. Du kannst sie später erneut starten.");
        }
        if(available!=null)showWhenReady();
        main.removeCallbacks(automaticCheck);main.postDelayed(automaticCheck,12000);
    }
    void pause(){foreground=false;main.removeCallbacks(automaticCheck);main.removeCallbacks(checkWhenReady);}
    void check(boolean manual) {
        if(busy||closed)return;
        long now=System.currentTimeMillis();
        if(!manual&&now-preferences.getLong("last_attempt",0)<INTERVAL)return;
        preferences.edit().putLong("last_attempt",now).apply();busy=true;
        worker.execute(()->{
            try {
                UpdatePolicy.Candidate result=findUpdate();
                main.post(()->{if(closed)return;busy=false;if(result!=null){available=result;offered=false;showWhenReady();}else if(manual&&alive())toast("Für diese App-Ausgabe ist kein neueres Update verfügbar.");});
            }catch(Exception e){main.post(()->{if(closed)return;busy=false;if(manual&&alive())toast("Updates konnten gerade nicht geprüft werden.");});}
        });
    }
    private boolean valid(UpdatePolicy.Candidate c){return UpdatePolicy.valid(c,BuildConfig.FLAVOR,activity.getPackageName(),BuildConfig.VERSION_CODE,Build.VERSION.SDK_INT);}
    private UpdatePolicy.Candidate findUpdate() throws Exception {
        JSONArray releases=new JSONArray(new String(fetch(FEED,false,2*1024*1024),StandardCharsets.UTF_8));UpdatePolicy.Candidate best=null;
        for(int i=0;i<releases.length();i++) {
            JSONObject release=releases.getJSONObject(i);if(release.optBoolean("draft")||release.optBoolean("prerelease"))continue;
            JSONArray assets=release.getJSONArray("assets");JSONObject manifestAsset=null;
            for(int j=0;j<assets.length();j++)if(MANIFEST.equals(assets.getJSONObject(j).optString("name")))manifestAsset=assets.getJSONObject(j);
            if(manifestAsset==null||manifestAsset.optLong("size")>65536)continue;
            String url=manifestAsset.optString("browser_download_url");
            if(!url.startsWith("https://github.com/"+UpdatePolicy.REPOSITORY+"/releases/download/")||!url.endsWith("/"+MANIFEST))continue;
            try {
                JSONObject manifest=new JSONObject(new String(fetch(url,true,65536),StandardCharsets.UTF_8));
                if(manifest.optInt("schema")!=1||!"aniworld-app".equals(manifest.optString("app")))continue;
                JSONArray builds=manifest.getJSONArray("builds");
                for(int j=0;j<builds.length();j++) {
                    UpdatePolicy.Candidate c=parse(builds.getJSONObject(j),manifest.optString("notes"));
                    if(!valid(c))continue;
                    for(int k=0;k<assets.length();k++) {
                        JSONObject a=assets.getJSONObject(k);String digest=a.isNull("digest")?"":a.optString("digest");
                        if(c.url.equals(a.optString("browser_download_url"))&&c.size==a.optLong("size")
                                &&(digest.isEmpty()||digest.equalsIgnoreCase("sha256:"+c.sha256))
                                &&(best==null||c.versionCode>best.versionCode))best=c;
                    }
                }
            } catch(JSONException ignored){/* A broken release manifest must not hide another valid release. */}
        }
        return best;
    }
    private static UpdatePolicy.Candidate parse(JSONObject b,String notes) {
        return new UpdatePolicy.Candidate(b.optString("variant"),b.optString("packageName"),b.optLong("versionCode"),b.optString("versionName"),b.optInt("minSdk"),b.optString("url"),b.optString("sha256"),b.optLong("size"),notes);
    }
    private void savePending(UpdatePolicy.Candidate c) throws JSONException {
        JSONObject j=new JSONObject();j.put("variant",c.variant);j.put("packageName",c.packageName);j.put("versionCode",c.versionCode);j.put("versionName",c.versionName);j.put("minSdk",c.minSdk);j.put("url",c.url);j.put("sha256",c.sha256);j.put("size",c.size);
        preferences.edit().putString("pending",j.toString()).apply();
    }
    private void clearPending(){preferences.edit().remove("pending").apply();apk.delete();part.delete();}
    private void showWhenReady() {
        main.removeCallbacks(checkWhenReady);
        if(closed||!foreground||available==null||offered)return;
        if(!uiReady.ready()||!activity.hasWindowFocus()||activeDialog!=null){main.postDelayed(checkWhenReady,3000);return;}
        UpdatePolicy.Candidate c=available;offered=true;
        activeDialog=UpdateDialog.offer(activity,c,()->download(c));
        final Dialog dialog=activeDialog;
        dialog.setOnDismissListener(ignored->{if(activeDialog==dialog)activeDialog=null;});
    }
    private void download(UpdatePolicy.Candidate c) {
        if(busy||closed)return;
        busy=true;AtomicBoolean cancelled=new AtomicBoolean();
        UpdateDialog.Download progress=UpdateDialog.download(activity,()->cancelled.set(true));activeDialog=progress.dialog;
        worker.execute(()->{
            try {
                if(!apk.getParentFile().isDirectory()&&!apk.getParentFile().mkdirs())throw new IOException("Der Download-Ordner konnte nicht angelegt werden.");
                if(apk.isFile()&&apk.length()==c.size&&hash(apk).equalsIgnoreCase(c.sha256)) {
                    validateApk(apk,c);
                } else {
                    if(apk.getParentFile().getUsableSpace()<c.size+16*1024*1024L)throw new IOException("Für den Download ist nicht genügend Speicher frei. Bitte gib Speicherplatz frei.");
                    downloadFile(c,cancelled,progress);validateApk(part,c);
                    if(apk.exists()&&!apk.delete())throw new IOException("Das alte Update konnte nicht ersetzt werden.");
                    if(!part.renameTo(apk))throw new IOException("Das Update konnte nicht gespeichert werden.");
                }
                if(cancelled.get()||closed)throw new IOException("Download abgebrochen.");
                savePending(c);
                main.post(()->{if(closed)return;busy=false;dismissDialog();pending=c;if(alive()&&foreground)installPending();else{available=c;offered=false;}});
            } catch(Exception e) {
                part.delete();String message=e.getMessage();
                main.post(()->{if(closed)return;busy=false;dismissDialog();if(alive()&&!cancelled.get())message("Update nicht installiert",message==null?"Der Download ist fehlgeschlagen.":message);});
            }
        });
    }
    private void downloadFile(UpdatePolicy.Candidate c,AtomicBoolean cancelled,UpdateDialog.Download progress)throws Exception {
        HttpURLConnection connection=openDownload(c.url);MessageDigest digest=MessageDigest.getInstance("SHA-256");long total=0;
        try(InputStream in=connection.getInputStream();OutputStream out=new FileOutputStream(part)) {
            byte[] buffer=new byte[32768];int length,previous=-1;
            while((length=in.read(buffer))!=-1) {
                if(cancelled.get()||closed||Thread.currentThread().isInterrupted())throw new IOException("Download abgebrochen.");
                total+=length;if(total>c.size)throw new IOException("Die Dateigröße stimmt nicht überein.");
                out.write(buffer,0,length);digest.update(buffer,0,length);int percent=(int)(total*100/c.size);
                if(percent!=previous){previous=percent;main.post(()->{if(alive()&&activeDialog==progress.dialog)progress.setProgress(percent);});}
            }
        }finally{connection.disconnect();}
        if(total!=c.size||!hex(digest.digest()).equalsIgnoreCase(c.sha256))throw new IOException("Die Prüfsumme stimmt nicht überein. Das Update wurde verworfen.");
    }
    private void validateApk(File file,UpdatePolicy.Candidate c)throws Exception {
        PackageManager pm=activity.getPackageManager();
        int flags=PackageManager.GET_META_DATA|(Build.VERSION.SDK_INT>=28?PackageManager.GET_SIGNING_CERTIFICATES:PackageManager.GET_SIGNATURES);
        PackageInfo archive=pm.getPackageArchiveInfo(file.getAbsolutePath(),flags);PackageInfo own=pm.getPackageInfo(activity.getPackageName(),flags);
        if(archive==null||!activity.getPackageName().equals(archive.packageName))throw new IOException("Dieses Update gehört zu einer anderen App.");
        long code=Build.VERSION.SDK_INT>=28?archive.getLongVersionCode():archive.versionCode;
        if(code!=c.versionCode||code<=BuildConfig.VERSION_CODE)throw new IOException("Die Paketversion stimmt nicht überein.");
        if(archive.applicationInfo==null||archive.applicationInfo.metaData==null||!BuildConfig.FLAVOR.equals(archive.applicationInfo.metaData.getString("de.aniworld.updateVariant")))throw new IOException("Dieses Paket gehört zu einer anderen App-Ausgabe.");
        if(Build.VERSION.SDK_INT>=24&&archive.applicationInfo.minSdkVersion>Build.VERSION.SDK_INT)throw new IOException("Das Update benötigt eine neuere Android-Version.");
        android.content.pm.Signature[] actual=Build.VERSION.SDK_INT>=28?(archive.signingInfo==null?null:archive.signingInfo.getApkContentsSigners()):archive.signatures;
        android.content.pm.Signature[] expected=Build.VERSION.SDK_INT>=28?(own.signingInfo==null?null:own.signingInfo.getApkContentsSigners()):own.signatures;
        if(actual==null||expected==null||actual.length==0||actual.length!=expected.length)throw new IOException("Die App-Signatur konnte nicht bestätigt werden.");
        for(android.content.pm.Signature signature:actual)if(!Arrays.asList(expected).contains(signature))throw new IOException("Die App-Signatur stimmt nicht überein.");
        boolean nativeCode=false,compatible=false;
        try(ZipFile zip=new ZipFile(file)) {
            Enumeration<? extends ZipEntry> entries=zip.entries();
            while(entries.hasMoreElements()) {String name=entries.nextElement().getName();if(name.startsWith("lib/")&&name.endsWith(".so")){nativeCode=true;for(String abi:Build.SUPPORTED_ABIS)if(name.startsWith("lib/"+abi+"/"))compatible=true;}}
        }
        if(nativeCode&&!compatible)throw new IOException("Dieses Paket unterstützt die Architektur des Geräts nicht.");
    }
    private boolean canInstall(){return Build.VERSION.SDK_INT<26||activity.getPackageManager().canRequestPackageInstalls();}
    private void installPending() {
        if(pending==null||!apk.isFile()||!foreground)return;
        if(!canInstall()) {
            waitingPermission=true;
            try{activity.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:"+activity.getPackageName())));}
            catch(ActivityNotFoundException e){waitingPermission=false;message("Installation erlauben","Erlaube AniWorld in den Geräte-Einstellungen die Installation von Apps und starte das Update danach erneut.");}
            return;
        }
        UpdatePolicy.Candidate c=pending;
        if(busy)return;busy=true;
        worker.execute(()->{
            try {
                if(!hash(apk).equalsIgnoreCase(c.sha256))throw new IOException("Die Prüfsumme stimmt nicht mehr überein.");validateApk(apk,c);
                main.post(()->{if(closed)return;busy=false;if(!foreground)return;
                    Uri uri=Uri.parse("content://"+activity.getPackageName()+".updates/verified-update.apk");
                    Intent install=new Intent(Intent.ACTION_VIEW).setDataAndType(uri,"application/vnd.android.package-archive").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    install.setClipData(ClipData.newRawUri("AniWorld Update",uri));
                    try{activity.startActivity(install);pending=null;}catch(ActivityNotFoundException e){message("Installer nicht verfügbar","Auf diesem Gerät konnte kein Paket-Installer geöffnet werden.");}
                });
            }catch(Exception e){main.post(()->{if(closed)return;busy=false;clearPending();if(alive())message("Update nicht installiert","Das Update konnte nicht bestätigt werden. Bitte lade es erneut herunter.");});}
        });
    }
    private static byte[] fetch(String url,boolean asset,int max)throws Exception {
        HttpURLConnection c=asset?openDownload(url):open(url);
        try {
            if(c.getResponseCode()!=200)throw new IOException("GitHub ist gerade nicht erreichbar.");
            try(InputStream in=c.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()) {
                byte[] buffer=new byte[8192];int length;while((length=in.read(buffer))!=-1){if(out.size()+length>max)throw new IOException("Die Update-Antwort ist zu groß.");out.write(buffer,0,length);}return out.toByteArray();
            }
        }finally{c.disconnect();}
    }
    private static HttpURLConnection open(String url)throws Exception {
        HttpURLConnection c=(HttpURLConnection)new URL(url).openConnection();c.setInstanceFollowRedirects(false);c.setConnectTimeout(15000);c.setReadTimeout(20000);
        c.setRequestProperty("User-Agent","AniWorld/"+BuildConfig.VERSION_NAME);c.setRequestProperty("Accept","application/vnd.github+json");return c;
    }
    private static HttpURLConnection openDownload(String value)throws Exception {
        String url=value;
        for(int i=0;i<6;i++) {
            if(!UpdatePolicy.downloadUrl(url))throw new IOException("Unbekannte Update-Adresse.");
            HttpURLConnection c=open(url);int code=c.getResponseCode();if(code==200)return c;
            if(code>=300&&code<400){String location=c.getHeaderField("Location");c.disconnect();if(location==null)break;url=URI.create(url).resolve(location).toString();continue;}
            c.disconnect();throw new IOException("Der Download ist gerade nicht verfügbar ("+code+").");
        }
        throw new IOException("Die Update-Weiterleitung ist ungültig.");
    }
    private static String hash(File file)throws Exception {MessageDigest d=MessageDigest.getInstance("SHA-256");try(InputStream in=new FileInputStream(file)){byte[] b=new byte[32768];int n;while((n=in.read(b))!=-1)d.update(b,0,n);}return hex(d.digest());}
    private static String hex(byte[] value){StringBuilder b=new StringBuilder();for(byte v:value)b.append(String.format(Locale.ROOT,"%02x",v&255));return b.toString();}
    private boolean alive(){return !closed&&!activity.isFinishing()&&!activity.isDestroyed();}
    private void message(String title,String message){if(alive()&&foreground){dismissDialog();activeDialog=UpdateDialog.message(activity,title,message);}}
    private void toast(String message){Toast.makeText(activity,message,Toast.LENGTH_LONG).show();}
    private void dismissDialog(){if(activeDialog!=null){try{activeDialog.dismiss();}catch(IllegalArgumentException ignored){}activeDialog=null;}}
    void close(){closed=true;pause();dismissDialog();worker.shutdownNow();main.removeCallbacksAndMessages(null);}
}
