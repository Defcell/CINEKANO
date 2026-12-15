package de.defcell.cinekano;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.widget.ImageView;
import de.defcell.cinekano.core.Models.Anime;
import java.util.concurrent.ConcurrentHashMap;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.*;
import de.defcell.cinekano.core.SiteClient;
import de.defcell.cinekano.core.SiteParser;

final class Images {
    private final ExecutorService metadata=Executors.newFixedThreadPool(2);private final ConcurrentHashMap<String,CompletableFuture<String>> covers=new ConcurrentHashMap<>();private volatile boolean closed;
    private final ExecutorService pool=Executors.newFixedThreadPool(3);
    private final Handler main=new Handler(Looper.getMainLooper());
    private final LruCache<String,Bitmap> cache=new LruCache<>(24*1024*1024) {
        @Override protected int sizeOf(String key,Bitmap image){return image.getAllocationByteCount();}
    };
    void poster(ImageView view,Anime anime,SiteClient site,int size){
        if(!anime.poster().isBlank()){view.getContext().getSharedPreferences("public_covers",0).edit().putString(SiteParser.seriesKey(anime.url()),anime.poster()).apply();load(view,anime.poster(),size);return;}String key=SiteParser.seriesKey(anime.url());view.setTag("cover:"+key);
        android.view.ViewTreeObserver.OnPreDrawListener listener=new android.view.ViewTreeObserver.OnPreDrawListener(){@Override public boolean onPreDraw(){android.graphics.Rect visible=new android.graphics.Rect();if(closed||!view.isShown()||!view.getGlobalVisibleRect(visible))return true;if(view.getViewTreeObserver().isAlive())view.getViewTreeObserver().removeOnPreDrawListener(this);if(!("cover:"+key).equals(view.getTag()))return true;
            android.content.SharedPreferences prefs=view.getContext().getSharedPreferences("public_covers",0);String cached=prefs.getString(key,"");if(!cached.isBlank()){load(view,cached,size);return true;}
            CompletableFuture<String> future=covers.computeIfAbsent(key,unused->{CompletableFuture<String> job=new CompletableFuture<>();metadata.execute(()->{try{job.complete(site.cover(anime));}catch(Exception error){job.complete("");}});return job;});future.thenAccept(url->main.post(()->{if(closed||!("cover:"+key).equals(view.getTag())||url.isBlank())return;prefs.edit().putString(key,url).apply();load(view,url,size);}));return true;}};view.getViewTreeObserver().addOnPreDrawListener(listener);
    }
    void load(ImageView view,String url,int size){
        if(closed)return;String safe=SiteParser.siteUrl(url);String key=safe+"#"+size;view.setTag(key);
        if(safe.isBlank())return;
        Bitmap cached=cache.get(key);if(cached!=null){view.setImageBitmap(cached);return;}
        pool.execute(()->{
            HttpURLConnection c=null;
            try {
                c=(HttpURLConnection)new URL(safe).openConnection();c.setInstanceFollowRedirects(false);c.setConnectTimeout(12000);c.setReadTimeout(15000);
                c.setRequestProperty("User-Agent","cinekano/0.2.0 Android");
                if(c.getResponseCode()!=200)return;
                byte[] bytes;try(var in=c.getInputStream()){bytes=SiteClient.readLimited(in,6*1024*1024);}
                BitmapFactory.Options opts=new BitmapFactory.Options();opts.inJustDecodeBounds=true;BitmapFactory.decodeByteArray(bytes,0,bytes.length,opts);
                if(opts.outWidth<=0||opts.outHeight<=0)return;
                opts.inSampleSize=1;while(Math.max(opts.outWidth,opts.outHeight)/opts.inSampleSize>size*2)opts.inSampleSize*=2;
                opts.inJustDecodeBounds=false;Bitmap bitmap=BitmapFactory.decodeByteArray(bytes,0,bytes.length,opts);if(bitmap==null)return;
                cache.put(key,bitmap);
                main.post(()->{if(key.equals(view.getTag()))view.setImageBitmap(bitmap);});
            }catch(Exception ignored){/* Keep the title and placeholder visible on image failures. */}
            finally {if(c!=null)c.disconnect();}
        });
    }
    void close(){closed=true;metadata.shutdownNow();pool.shutdownNow();main.removeCallbacksAndMessages(null);}
}
