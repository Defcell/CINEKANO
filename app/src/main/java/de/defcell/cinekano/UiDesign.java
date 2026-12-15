package de.defcell.cinekano;

import android.app.Activity;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.view.*;
import android.widget.*;
import org.json.*;
import java.nio.charset.StandardCharsets;

final class UiDesign {
    private static DesignProject cached;private static String serialized="",owner="";private static Boolean assetEnabled;
    static void invalidate(){cached=null;}
    static boolean enabled(Context c){if(BuildConfig.STUDIO)return true;if(assetEnabled==null){try(var in=c.getAssets().open("design.json")){assetEnabled=true;}catch(Exception missing){assetEnabled=false;}}return assetEnabled;}
    static DesignProject project(Context c){String raw=BuildConfig.STUDIO?c.getSharedPreferences("design_project",0).getString("json",""):"";if(cached==null||!owner.equals(c.getPackageName())||!serialized.equals(raw)){owner=c.getPackageName();serialized=raw;if(BuildConfig.STUDIO)cached=DesignProject.load(c);else{try(var in=c.getAssets().open("design.json")){cached=DesignProject.parse(new String(de.defcell.cinekano.core.SiteClient.readLimited(in,256000),StandardCharsets.UTF_8));}catch(Exception missing){cached=DesignProject.defaults();}}}return cached;}
    static boolean tv(Context c){return BuildConfig.STUDIO?c.getSharedPreferences("studio",0).getString("profile","phone").equals("tv"):BuildConfig.FLAVOR.equals("tv");}
    static String profile(Context c){return tv(c)?"tv":"phone";}
    static double number(Context c,String key,double fallback){if(!enabled(c))return fallback;double n=project(c).profile(profile(c)).optJSONObject("metrics").optDouble(key,fallback);double lo=0,hi=1000;switch(key){case "fontScale":lo=.65;hi=1.7;break;case "cornerScale":hi=2.5;break;case "margin":lo=4;hi=64;break;case "heroHeight":lo=240;hi=800;break;case "columns":lo=2;hi=6;break;case "navHeight":lo=56;hi=120;break;}return Double.isFinite(n)?Math.max(lo,Math.min(hi,n)):fallback;}
    static void palette(Activity a){MainActivity.BG=0xff000000;MainActivity.PANEL=0xff141414;MainActivity.WHITE=0xfff5f5f7;MainActivity.MUTED=0xffaaaab0;MainActivity.ACCENT=0xfffb7185;MainActivity.PURPLE=0xff831843;}
    static int color(JSONObject object,String key,int fallback){try{String s=object.optString(key);return s.matches("#[a-fA-F0-9]{6}")?Color.parseColor(s):fallback;}catch(Exception invalid){return fallback;}}
    static String title(Context c,String page,String fallback){if(!enabled(c))return fallback;JSONObject p=project(c).page(page);return p==null?fallback:p.optString("title",fallback);}
    static <T extends View>T mark(T view,String key){view.setTag(R.id.studio_key,key);Context context=view.getContext();if(enabled(context)){JSONObject elements=project(context).profile(profile(context)).optJSONObject("elements"),options=elements.optJSONObject(key);if(options!=null){if(view instanceof TextView){TextView text=(TextView)view;if(!(view instanceof EditText)&&options.has("text"))text.setText(options.optString("text"));if(options.has("fontSize"))text.setTextSize((float)(Math.max(8,Math.min(64,options.optDouble("fontSize",14)))*number(context,"fontScale",1)));if(options.has("color"))text.setTextColor(color(options,"color",MainActivity.WHITE));}view.setVisibility(options.optBoolean("visible",true)?View.VISIBLE:View.GONE);if(options.has("padding")){int p=dp(context,Math.max(0,Math.min(64,options.optInt("padding"))));view.setPadding(p,p,p,p);}if(options.has("background")){GradientDrawable bg=new GradientDrawable();bg.setColor(color(options,"background",MainActivity.PANEL));bg.setCornerRadius(dp(context,Math.max(0,Math.min(80,options.optInt("radius",18)))));view.setBackground(bg);}if(options.has("radius")){final int radius=dp(context,Math.max(0,Math.min(80,options.optInt("radius"))));view.setOutlineProvider(new ViewOutlineProvider(){@Override public void getOutline(View v,Outline outline){outline.setRoundRect(0,0,v.getWidth(),v.getHeight(),radius);}});view.setClipToOutline(true);}View.OnAttachStateChangeListener attachment=new View.OnAttachStateChangeListener(){public void onViewAttachedToWindow(View v){ViewGroup.LayoutParams lp=v.getLayoutParams();if(lp!=null){if(options.has("width")){lp.width=dp(context,Math.max(24,Math.min(1000,options.optInt("width"))));if(lp instanceof LinearLayout.LayoutParams)((LinearLayout.LayoutParams)lp).weight=0;}if(options.has("height"))lp.height=dp(context,Math.max(24,Math.min(1000,options.optInt("height"))));if(lp instanceof ViewGroup.MarginLayoutParams){ViewGroup.MarginLayoutParams m=(ViewGroup.MarginLayoutParams)lp;if(options.has("top"))m.topMargin=dp(context,Math.max(-160,Math.min(160,options.optInt("top"))));if(options.has("left"))m.leftMargin=dp(context,Math.max(-160,Math.min(160,options.optInt("left"))));}v.setLayoutParams(lp);}v.removeOnAttachStateChangeListener(this);}public void onViewDetachedFromWindow(View v){}};view.addOnAttachStateChangeListener(attachment);if(view.isAttachedToWindow())attachment.onViewAttachedToWindow(view);}}
        return view;}
    static Activity activity(Context c){while(c instanceof ContextWrapper){if(c instanceof Activity)return (Activity)c;c=((ContextWrapper)c).getBaseContext();}return null;}
    static int dp(Context c,double value){return (int)Math.round(value*c.getResources().getDisplayMetrics().density);}
}
