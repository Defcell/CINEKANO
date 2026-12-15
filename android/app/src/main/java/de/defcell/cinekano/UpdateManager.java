package de.defcell.cinekano;

import android.app.*;
import android.os.*;
import android.content.*;
import android.content.pm.*;
import android.net.Uri;
import android.provider.Settings;
import android.widget.Toast;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import org.json.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.*;
import de.defcell.cinekano.core.SiteClient;
import de.defcell.cinekano.core.UpdatePolicy;
import de.defcell.cinekano.core.UpdatePolicy.Candidate;

final class UpdateManager {
    private static final String REPOSITORY = BuildConfig.FLAVOR.equals("tv") && BuildConfig.UPDATE_REPOSITORY.isBlank()
        ? "Defcell/CINEKANO" : BuildConfig.UPDATE_REPOSITORY;
    private static final String FEED="https://api.github.com/repos/"+REPOSITORY+"/releases?per_page=30";
    private final Activity activity;private final ExecutorService worker=Executors.newSingleThreadExecutor();private final Handler main=new Handler(Looper.getMainLooper());
    private boolean busy;private volatile boolean closed;private android.app.Dialog activeDialog;private File pending;private Candidate candidate;private boolean waitingPermission;
    UpdateManager(Activity activity){this.activity=activity;}
    static boolean configured(){return !REPOSITORY.isBlank();}
    void check(boolean manual){
        if(!configured()){if(manual)Dialogs.builder(activity).setTitle("Updates").setMessage("Der Update-Kanal ist noch nicht aktiviert. Deine Version: "+BuildConfig.VERSION_NAME).setPositiveButton("OK",null).show();return;}if(busy)return;
        long last=activity.getPreferences(0).getLong("updateChecked",0);
        if(!manual&&System.currentTimeMillis()-last<12*60*60*1000L)return;
        busy=true;
        worker.execute(()->{try{
            Candidate update=findUpdate();
            activity.getPreferences(0).edit().putLong("updateChecked",System.currentTimeMillis()).apply();
            main.post(()->{busy=false;if(!alive())return;if(update!=null){if(!BuildConfig.FLAVOR.equals("tv") && activity.getSharedPreferences("preferences",0).getBoolean("autoDownloadUpdates",false))download(update,false);else offer(update);}else if(manual)toast("Du hast die aktuelle native Ausgabe.");});
        }catch(Exception e){main.post(()->{busy=false;if(alive()&&manual)toast("Updates konnten gerade nicht geprüft werden.");});}});
    }
    private Candidate findUpdate() throws Exception {
        JSONArray releases=new JSONArray(new String(fetch(FEED,false,1024*1024),StandardCharsets.UTF_8));Candidate best=null;
        for(int i=0;i<releases.length();i++){
            JSONObject release=releases.getJSONObject(i);if(release.optBoolean("draft")||release.optBoolean("prerelease"))continue;
            JSONArray assets=release.getJSONArray("assets");JSONObject manifestAsset=null;
            for(int j=0;j<assets.length();j++)if("cinekano-update.json".equals(assets.getJSONObject(j).optString("name")))manifestAsset=assets.getJSONObject(j);
            if(manifestAsset==null||manifestAsset.optLong("size")>65536)continue;
            String manifestUrl=manifestAsset.optString("browser_download_url");
            if(!manifestUrl.startsWith("https://github.com/"+REPOSITORY+"/releases/download/"))continue;
            JSONObject manifest;
            try {
                manifest = new JSONObject(new String(fetch(manifestUrl,true,65536),StandardCharsets.UTF_8));
            } catch (IOException | JSONException unusable) {
                continue;
            }
            if(manifest.optInt("schema")!=1||!"cinekano".equals(manifest.optString("app")))continue;
            JSONArray builds=manifest.optJSONArray("builds");if(builds==null)continue;
            for(int j=0;j<builds.length();j++){
                JSONObject b=builds.getJSONObject(j);
                Candidate c=new Candidate(b.optString("variant"),b.optString("packageName"),b.optLong("versionCode"),b.optString("versionName"),b.optInt("minSdk"),b.optString("url"),b.optString("sha256"),b.optLong("size"),manifest.optString("notes"));
                if(!UpdatePolicy.valid(REPOSITORY,c,BuildConfig.FLAVOR,activity.getPackageName(),BuildConfig.VERSION_CODE,Build.VERSION.SDK_INT))continue;
                boolean listed=false;
                for(int k=0;k<assets.length();k++){JSONObject asset=assets.getJSONObject(k);if(c.url().equals(asset.optString("browser_download_url"))&&c.size()==asset.optLong("size")){String digest=asset.optString("digest");listed=digest.isBlank()||digest.equalsIgnoreCase("sha256:"+c.sha256());}}
                if(listed&&(best==null||c.versionCode()>best.versionCode()))best=c;
            }
        }return best;
    }
    private void offer(Candidate c){
        Dialogs.builder(activity).setTitle("Update verfügbar").setMessage("cinekano "+c.versionName()+" ist verfügbar."+(c.notes().isBlank()?"":"\n\n"+c.notes().substring(0,Math.min(1500,c.notes().length())))).setNegativeButton("Später",(d,w)->{}).setPositiveButton("Herunterladen",(d,w)->download(c, !BuildConfig.FLAVOR.equals("tv"))).show();
    }
    private void download(Candidate c){download(c,true);}
    private void download(Candidate c,boolean installAfter){
        if(busy)return;busy=true;candidate=c;
        LinearLayout panel=new LinearLayout(activity);panel.setOrientation(LinearLayout.VERTICAL);int padding=(int)(24*activity.getResources().getDisplayMetrics().density);panel.setPadding(padding,padding,padding,padding);TextView hint=new TextView(activity);hint.setText("Das Paket wird vor der Installation geprüft.");hint.setTextColor(0xffaaaab0);panel.addView(hint);ProgressBar progress=new ProgressBar(activity,null,android.R.attr.progressBarStyleHorizontal);progress.setMax(100);progress.setProgressTintList(android.content.res.ColorStateList.valueOf(MainActivity.ACCENT));panel.addView(progress,new LinearLayout.LayoutParams(-1,padding*2));
        java.util.concurrent.atomic.AtomicBoolean cancelled=new java.util.concurrent.atomic.AtomicBoolean();AlertDialog dialog=Dialogs.builder(activity).setTitle("Update wird geladen").setView(panel).setNegativeButton("Abbrechen",(d,w)->cancelled.set(true)).create();dialog.setOnCancelListener(d->cancelled.set(true));dialog.show();activeDialog=dialog;
        worker.execute(()->{File part=new File(activity.getCacheDir(),"native-update.part");File ready=new File(activity.getCacheDir(),"native-update.apk");try{
            HttpURLConnection connection=openDownload(c.url());
            MessageDigest digest=MessageDigest.getInstance("SHA-256");long total=0;
            try(InputStream in=connection.getInputStream();OutputStream out=new FileOutputStream(part)){
                byte[] buffer=new byte[32768];int length;int previous=-1;
                while((length=in.read(buffer))!=-1){if(cancelled.get()||closed||Thread.currentThread().isInterrupted())throw new IOException("Download abgebrochen.");total+=length;if(total>c.size())throw new IOException("Ungültige Dateigröße.");out.write(buffer,0,length);digest.update(buffer,0,length);int percent=(int)(total*100/c.size());if(percent!=previous){previous=percent;main.post(()->{if(alive())progress.setProgress(percent);});}}
            }finally{connection.disconnect();}
            if(total!=c.size()||!hex(digest.digest()).equalsIgnoreCase(c.sha256()))throw new IOException("Die Prüfsumme stimmt nicht überein.");
            validateApk(part,c);
            if(ready.exists()&&!ready.delete())throw new IOException("Altes Update konnte nicht ersetzt werden.");if(!part.renameTo(ready))throw new IOException("Update konnte nicht gespeichert werden.");
            pending=ready;
            main.post(()->{busy=false;dismissDownload();if(alive()){if(installAfter)install();else Dialogs.builder(activity).setTitle("Update bereit").setMessage("cinekano "+c.versionName()+" wurde heruntergeladen und geprüft.").setNegativeButton("Später",(d,w)->{}).setPositiveButton("Installieren",(d,w)->install()).show();}});
        }catch(Exception e){part.delete();main.post(()->{busy=false;dismissDownload();if(alive()&&!cancelled.get())Dialogs.builder(activity).setTitle("Update nicht installiert").setMessage(e.getMessage()==null?"Der Download ist fehlgeschlagen.":e.getMessage()).setPositiveButton("OK",null).show();});}});
    }
    private void validateApk(File file,Candidate c)throws Exception{
        PackageManager pm=activity.getPackageManager();
        int flags=Build.VERSION.SDK_INT>=28?PackageManager.GET_SIGNING_CERTIFICATES:PackageManager.GET_SIGNATURES;
        PackageInfo apk=pm.getPackageArchiveInfo(file.getAbsolutePath(),flags);PackageInfo own=pm.getPackageInfo(activity.getPackageName(),flags);
        if(apk==null||!activity.getPackageName().equals(apk.packageName))throw new IOException("Das Update gehört zu einer anderen App.");
        long version=Build.VERSION.SDK_INT>=28?apk.getLongVersionCode():apk.versionCode;
        if(version!=c.versionCode())throw new IOException("Die Paketversion stimmt nicht überein.");
        android.content.pm.Signature[] actual=Build.VERSION.SDK_INT>=28?apk.signingInfo.getApkContentsSigners():apk.signatures;
        android.content.pm.Signature[] expected=Build.VERSION.SDK_INT>=28?own.signingInfo.getApkContentsSigners():own.signatures;
        if(actual==null||expected==null||actual.length!=expected.length)throw new IOException("Die Signatur stimmt nicht überein.");
        for(var signature:actual)if(!Arrays.asList(expected).contains(signature))throw new IOException("Die Signatur stimmt nicht überein.");
    }
    private void install(){
        if(pending==null||!pending.exists())return;
        if(Build.VERSION.SDK_INT>=26 && !activity.getPackageManager().canRequestPackageInstalls()){
            waitingPermission=true;
            try{activity.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:"+activity.getPackageName())));}catch(ActivityNotFoundException e){waitingPermission=false;toast("Erlaube cinekano in den Geräte-Einstellungen die Installation von Apps.");}
            return;
        }
        try{
            // Revalidate immediately before handing the APK to Android's installer.
            validateApk(pending,candidate);
            Uri uri=Uri.parse("content://"+activity.getPackageName()+".updates/native-update.apk");
            Intent install=new Intent(Intent.ACTION_VIEW).setDataAndType(uri,"application/vnd.android.package-archive").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            install.setClipData(ClipData.newRawUri("cinekano Update",uri));activity.startActivity(install);pending=null;
        }catch(Exception e){toast("Die Installation konnte nicht geöffnet werden.");}
    }
    void resumeInstall(){if(waitingPermission){waitingPermission=false;if(activity.getPackageManager().canRequestPackageInstalls())install();else toast("Die Installation wurde nicht erlaubt.");}}
    private static byte[] fetch(String url,boolean asset,int max)throws Exception{
        HttpURLConnection c=asset?openDownload(url):open(url);try{if(c.getResponseCode()!=200)throw new IOException("Update-Dienst nicht erreichbar.");try(InputStream in=c.getInputStream()){return SiteClient.readLimited(in,max);}}finally{c.disconnect();}
    }
    private static HttpURLConnection open(String url)throws Exception{
        HttpURLConnection c=(HttpURLConnection)new URL(url).openConnection();c.setInstanceFollowRedirects(false);c.setConnectTimeout(15000);c.setReadTimeout(20000);c.setRequestProperty("User-Agent","CINEKANO/"+BuildConfig.VERSION_NAME);c.setRequestProperty("Accept","application/vnd.github+json");return c;
    }
    private static HttpURLConnection openDownload(String url)throws Exception{
        for(int i=0;i<6;i++){
            if(!UpdatePolicy.downloadHost(url))throw new IOException("Unbekannte Update-Adresse.");
            HttpURLConnection c=open(url);int code=c.getResponseCode();if(code==200)return c;
            if(code>=300&&code<400){String location=c.getHeaderField("Location");c.disconnect();if(location==null)throw new IOException("Ungültige Weiterleitung.");url=URI.create(url).resolve(location).toString();continue;}c.disconnect();throw new IOException("Download nicht verfügbar ("+code+").");
        }throw new IOException("Zu viele Weiterleitungen.");
    }
    private static String hex(byte[] value){StringBuilder b=new StringBuilder();for(byte v:value)b.append(String.format(Locale.ROOT,"%02x",v&255));return b.toString();}
    private boolean alive(){return !closed&&!activity.isFinishing()&&!activity.isDestroyed();}
    private void toast(String message){Toast.makeText(activity,message,Toast.LENGTH_LONG).show();}
    private void dismissDownload(){if(activeDialog!=null){try{activeDialog.dismiss();}catch(IllegalArgumentException ignored){}activeDialog=null;}}
    void close(){closed=true;dismissDownload();worker.shutdownNow();main.removeCallbacksAndMessages(null);}
}
