package de.aniworld.tv;

import android.app.*;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Build;
import android.view.*;
import android.widget.*;
import java.util.Locale;

/** Shared glass design for TV focus navigation and smartphone touch. */
final class UpdateDialog {
    private UpdateDialog() {}
    static Dialog offer(Activity a, UpdatePolicy.Candidate c, Runnable accept) {
        Dialog d = base(a);
        GlassUi.Panel glass = new GlassUi.Panel(a);
        LinearLayout panel = column(a); int pad=GlassUi.dp(a,24);panel.setPadding(pad,pad,pad,pad);
        LinearLayout mark = new LinearLayout(a); mark.setGravity(Gravity.CENTER_VERTICAL);
        ImageView icon=new ImageView(a);icon.setImageDrawable(GlassUi.glyph(GlassUi.DOWNLOAD));icon.setImageTintList(android.content.res.ColorStateList.valueOf(0xffc2ccff));icon.setPadding(GlassUi.dp(a,9),GlassUi.dp(a,9),GlassUi.dp(a,9),GlassUi.dp(a,9));icon.setBackground(GlassUi.rounded(a,0x38637cf9,14));
        mark.addView(icon,new LinearLayout.LayoutParams(GlassUi.dp(a,40),GlassUi.dp(a,40)));
        TextView label=GlassUi.text(a,"ANIWORLD",12,0xffb6c4ff,true);label.setLetterSpacing(.16f);label.setPadding(GlassUi.dp(a,12),0,0,0);mark.addView(label);panel.addView(mark);gap(a,panel,20);
        panel.addView(GlassUi.text(a,"Ein Update ist da.",28,GlassUi.TEXT,true));gap(a,panel,8);
        panel.addView(GlassUi.text(a,"Version "+c.versionName+" · "+String.format(Locale.GERMAN,"%.1f MB",c.size/1_000_000d),14,GlassUi.MUTED,false));
        if (c.notes!=null&&!c.notes.trim().isEmpty()) {
            gap(a,panel,18);ScrollView scroller=new LimitedScroll(a,Math.min(GlassUi.dp(a,180),Math.max(GlassUi.dp(a,48),a.getResources().getDisplayMetrics().heightPixels/5)));TextView notes=GlassUi.text(a,c.notes.substring(0,Math.min(1800,c.notes.length())),14,GlassUi.MUTED,false);
            notes.setPadding(0,0,GlassUi.dp(a,6),0);scroller.addView(notes);
            panel.addView(scroller,new LinearLayout.LayoutParams(-1,-2));
        }
        gap(a,panel,24);LinearLayout actions=new LinearLayout(a);
        TextView later=GlassUi.button(a,"Später",false,d::dismiss);
        TextView install=GlassUi.button(a,"Installieren",true,()->{d.dismiss();accept.run();});
        later.setId(View.generateViewId());install.setId(View.generateViewId());later.setNextFocusRightId(install.getId());install.setNextFocusLeftId(later.getId());
        LinearLayout.LayoutParams left=new LinearLayout.LayoutParams(0,-2,1);left.rightMargin=GlassUi.dp(a,10);actions.addView(later,left);actions.addView(install,new LinearLayout.LayoutParams(0,-2,1));panel.addView(actions);
        glass.addView(panel);show(a,d,glass);later.requestFocus();return d;
    }
    static final class Download {
        final Dialog dialog;final ProgressBar progress;final TextView status;
        Download(Dialog d,ProgressBar p,TextView t){dialog=d;progress=p;status=t;}
        void setProgress(int value){progress.setProgress(value);status.setText(value+" % geladen");}
    }
    static Download download(Activity a,Runnable cancel) {
        Dialog d=base(a);GlassUi.Panel glass=new GlassUi.Panel(a);LinearLayout panel=column(a);int pad=GlassUi.dp(a,24);panel.setPadding(pad,pad,pad,pad);
        panel.addView(GlassUi.text(a,"Update wird geladen",24,GlassUi.TEXT,true));gap(a,panel,10);
        TextView status=GlassUi.text(a,"Download wird vorbereitet …",14,GlassUi.MUTED,false);panel.addView(status);gap(a,panel,20);
        ProgressBar progress=new ProgressBar(a,null,android.R.attr.progressBarStyleHorizontal);progress.setProgressTintList(android.content.res.ColorStateList.valueOf(GlassUi.ACCENT));progress.setMax(100);panel.addView(progress,new LinearLayout.LayoutParams(-1,GlassUi.dp(a,6)));gap(a,panel,24);
        panel.addView(GlassUi.button(a,"Abbrechen",false,()->{cancel.run();d.dismiss();}));d.setOnCancelListener(ignored->cancel.run());glass.addView(panel);show(a,d,glass);return new Download(d,progress,status);
    }
    static Dialog message(Activity a,String title,String message) {
        Dialog d=base(a);GlassUi.Panel glass=new GlassUi.Panel(a);LinearLayout panel=column(a);int pad=GlassUi.dp(a,24);panel.setPadding(pad,pad,pad,pad);
        panel.addView(GlassUi.text(a,title,23,GlassUi.TEXT,true));gap(a,panel,12);panel.addView(GlassUi.text(a,message,14,GlassUi.MUTED,false));gap(a,panel,22);panel.addView(GlassUi.button(a,"OK",true,d::dismiss));glass.addView(panel);show(a,d,glass);return d;
    }
    private static final class LimitedScroll extends ScrollView {
        private final int maximum;
        LimitedScroll(Activity a,int maximum){super(a);this.maximum=maximum;}
        @Override protected void onMeasure(int width,int height){super.onMeasure(width,MeasureSpec.makeMeasureSpec(maximum,MeasureSpec.AT_MOST));}
    }
    private static Dialog base(Activity a){Dialog d=new Dialog(a);d.requestWindowFeature(Window.FEATURE_NO_TITLE);d.setCanceledOnTouchOutside(true);return d;}
    private static void show(Activity a,Dialog d,GlassUi.Panel panel){
        View content = panel.getChildAt(0);
        panel.removeView(content);
        ScrollView viewport = new ScrollView(a);
        viewport.setFillViewport(false);
        viewport.addView(content);
        panel.addView(viewport, new FrameLayout.LayoutParams(-1, -2));
        d.setContentView(panel);Window w=d.getWindow();if(w==null)return;
        w.setBackgroundDrawable(GlassUi.rounded(a,0x01192332,28));w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);w.setDimAmount(.32f);d.show();
        int width=Math.min(GlassUi.dp(a,480),a.getResources().getDisplayMetrics().widthPixels-GlassUi.dp(a,40));w.setLayout(width,ViewGroup.LayoutParams.WRAP_CONTENT);
        if(Build.VERSION.SDK_INT>=31){WindowManager wm=a.getSystemService(WindowManager.class);if(wm!=null&&wm.isCrossWindowBlurEnabled()){w.setBackgroundBlurRadius(GlassUi.dp(a,28));panel.setTint(0x9420252a);}}
    }
    private static LinearLayout column(Activity a){LinearLayout l=new LinearLayout(a);l.setOrientation(LinearLayout.VERTICAL);return l;}
    private static void gap(Activity a,LinearLayout l,int n){l.addView(new Space(a),new LinearLayout.LayoutParams(1,GlassUi.dp(a,n)));}
}
