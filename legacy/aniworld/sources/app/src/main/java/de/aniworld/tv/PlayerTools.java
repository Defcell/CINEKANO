package de.aniworld.tv;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.KeyEvent;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.io.File;
import java.io.IOException;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Playback-only tools shared by both browser engines. Cache clearing preserves site data. */
final class PlayerTools {
    interface Completion { void done(boolean success); }
    interface Backend {
        void command(String action);
        void clearBrowserCache(Completion completion);
        void pictureInPicture();
    }
    private final Activity activity;
    private final Backend backend;
    private final boolean mobile;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final Runnable expire=this::expireTimer;
    private long deadline;
    private Dialog dialog;
    private boolean closed;

    PlayerTools(Activity activity, Backend backend, boolean mobile) {
        this.activity=activity;this.backend=backend;this.mobile=mobile;
    }
    boolean onMediaKey(KeyEvent event) {
        String action;
        switch(event.getKeyCode()) {
            case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE: action="toggle";break;
            case KeyEvent.KEYCODE_MEDIA_PLAY: action="play";break;
            case KeyEvent.KEYCODE_MEDIA_PAUSE: action="pause";break;
            case KeyEvent.KEYCODE_MEDIA_REWIND: action="backward";break;
            case KeyEvent.KEYCODE_MEDIA_FAST_FORWARD: action="forward";break;
            default:return false;
        }
        if(event.getAction()==KeyEvent.ACTION_DOWN && event.getRepeatCount()==0)backend.command(action);
        return true;
    }
    void show() {
        if(!alive())return;
        LinearLayout panel=panel(activity.getString(R.string.player_tools));
        add(panel,activity.getString(R.string.player_play_pause),()->command("toggle"));
        add(panel,activity.getString(R.string.player_rewind),()->command("backward"));
        add(panel,activity.getString(R.string.player_forward),()->command("forward"));
        add(panel,activity.getString(R.string.player_sleep_summary,timerLabel()),this::showTimer);
        if(mobile && activity.getPackageManager().hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)) {
            add(panel,activity.getString(R.string.player_pip),()->{dismiss();backend.pictureInPicture();});
        }
        add(panel,activity.getString(R.string.player_cache),this::showCache);
        show(panel);
    }
    private void command(String action){dismiss();backend.command(action);}
    private String timerLabel() {
        long remaining=Math.max(0,deadline-SystemClock.elapsedRealtime());
        return remaining==0?activity.getString(R.string.player_sleep_off):activity.getString(R.string.player_sleep_minutes,(remaining+59999)/60000);
    }
    private void showTimer() {
        LinearLayout panel=panel(activity.getString(R.string.player_sleep));
        add(panel,activity.getString(R.string.player_sleep_off),()->{setSleepMinutes(0);show();});
        for(int minutes:new int[]{15,30,45,60,90})add(panel,activity.getString(R.string.player_sleep_minutes,minutes),()->{setSleepMinutes(minutes);show();});
        show(panel);
    }
    void setSleepMinutes(int minutes) {
        if(closed)return;
        if(minutes<0 || minutes>180)throw new IllegalArgumentException("Invalid sleep timer");
        main.removeCallbacks(expire);deadline=minutes==0?0:SystemClock.elapsedRealtime()+minutes*60000L;
        if(deadline!=0)main.postDelayed(expire,minutes*60000L);
    }
    private void expireTimer() {
        if(closed || deadline==0)return;
        long remaining=deadline-SystemClock.elapsedRealtime();
        if(remaining>0){main.postDelayed(expire,remaining);return;}
        deadline=0;backend.command("pauseAll");
        if(alive())Toast.makeText(activity,R.string.player_sleep_finished,Toast.LENGTH_LONG).show();
    }
    private void showCache() {
        LinearLayout panel=panel(activity.getString(R.string.player_cache));
        TextView amount=GlassUi.text(activity,activity.getString(R.string.player_cache_size_pending),14,GlassUi.MUTED,false);
        panel.addView(amount);add(panel,activity.getString(R.string.player_cache_clear),this::confirmCacheClear);
        add(panel,activity.getString(R.string.player_storage_settings),()->{
            dismiss();
            try{activity.startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+activity.getPackageName())));}
            catch(ActivityNotFoundException ignored){Toast.makeText(activity,R.string.player_storage_unavailable,Toast.LENGTH_LONG).show();}
        });
        show(panel);Dialog displayed=dialog;
        worker.execute(()->{
            long bytes=cacheBytes(activity.getCacheDir());
            main.post(()->{if(alive()&&dialog==displayed)amount.setText(activity.getString(R.string.player_cache_size,String.format(Locale.GERMAN,"%.1f",bytes/1_000_000d)));});
        });
    }
    private void confirmCacheClear() {
        dismiss();if(!alive())return;
        dialog=new AlertDialog.Builder(activity).setTitle(R.string.player_cache_clear)
            .setMessage(R.string.player_cache_explanation).setNegativeButton(android.R.string.cancel,null)
            .setPositiveButton(R.string.player_cache_clear,(which,button)->{
                backend.clearBrowserCache(success->{
                    if(closed)return;
                    if(!success){Toast.makeText(activity,R.string.player_cache_failed,Toast.LENGTH_LONG).show();return;}
                    worker.execute(()->{
                        boolean cleared=clearCacheFiles(activity.getCacheDir());
                        main.post(()->{if(alive())Toast.makeText(activity,cleared?R.string.player_cache_cleared:R.string.player_cache_failed,Toast.LENGTH_LONG).show();});
                    });
                });
            }).show();
    }
    static long cacheBytes(File root){return visitCache(root,root,false,0);}
    static boolean clearCacheFiles(File root){return visitCache(root,root,true,0)>=0;}
    private static long visitCache(File root,File file,boolean delete,int depth) {
        if(depth>16)return delete?-1:0;
        try {
            String base=root.getCanonicalPath(),path=file.getCanonicalPath();
            if(!path.equals(base)&&!path.startsWith(base+File.separator))return 0;
        }catch(IOException ignored){return delete?-1:0;}
        if(depth==1&&"app-updates".equals(file.getName()))return 0;
        if(file.isDirectory()) {
            File[] files=file.listFiles();if(files==null)return delete?-1:0;
            long total=0;boolean success=true;
            for(File child:files){long count=visitCache(root,child,delete,depth+1);if(count<0)success=false;else total+=count;}
            if(delete&&depth>0&&!file.delete()&&file.exists())success=false;
            return delete&&!success?-1:total;
        }
        long size=file.length();return delete&&!file.delete()&&file.exists()?-1:size;
    }
    private LinearLayout panel(String title) {
        LinearLayout panel=new LinearLayout(activity);panel.setOrientation(LinearLayout.VERTICAL);
        int pad=GlassUi.dp(activity,22);panel.setPadding(pad,pad,pad,pad);
        TextView label=GlassUi.text(activity,title,25,GlassUi.TEXT,true);label.setPadding(0,0,0,GlassUi.dp(activity,16));panel.addView(label);return panel;
    }
    private void add(LinearLayout panel,String label,Runnable action) {
        TextView button=GlassUi.button(activity,label,false,action);
        LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(-1,-2);params.topMargin=GlassUi.dp(activity,8);panel.addView(button,params);
    }
    private void show(LinearLayout panel) {
        dismiss();if(!alive())return;
        dialog=new Dialog(activity);dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        GlassUi.Panel surface=new GlassUi.Panel(activity);ScrollView scroll=new ScrollView(activity);scroll.addView(panel);surface.addView(scroll);
        dialog.setContentView(surface);dialog.setCanceledOnTouchOutside(true);
        Window window=dialog.getWindow();window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));window.setDimAmount(.55f);dialog.show();
        int width=Math.min(GlassUi.dp(activity,460),activity.getResources().getDisplayMetrics().widthPixels-GlassUi.dp(activity,40));
        int maxHeight=activity.getResources().getDisplayMetrics().heightPixels-GlassUi.dp(activity,48);
        surface.measure(android.view.View.MeasureSpec.makeMeasureSpec(width,android.view.View.MeasureSpec.EXACTLY),android.view.View.MeasureSpec.makeMeasureSpec(maxHeight,android.view.View.MeasureSpec.AT_MOST));
        window.setLayout(width,surface.getMeasuredHeight());
        if(panel.getChildCount()>1)panel.getChildAt(1).requestFocus();
    }
    void dismiss(){if(dialog!=null){dialog.dismiss();dialog=null;}}
    private boolean alive(){return !closed&&!activity.isFinishing()&&!activity.isDestroyed();}
    void close(){closed=true;deadline=0;main.removeCallbacksAndMessages(null);dismiss();worker.shutdownNow();}
}
