package de.defcell.cinekano;

import android.animation.*;
import android.app.Activity;
import android.graphics.Color;
import android.graphics.BitmapFactory;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.view.animation.PathInterpolator;
import android.widget.*;
import android.webkit.WebView;
import com.airbnb.lottie.*;

/** Bundled native intro; content loads underneath, then the logo dissolves softly. */
final class StartupSplash {
    private final FrameLayout overlay;private final LottieAnimationView logo;private final ImageView fallback;private final Handler main=new Handler(Looper.getMainLooper());private final boolean reducedMotion;
    private WebView tvIntro;
    private ValueAnimator transition;private boolean ready,ended,fading,closed,paused,pendingExit;
    StartupSplash(Activity activity){
        overlay=new FrameLayout(activity);overlay.setBackgroundColor(Color.BLACK);overlay.setClickable(true);overlay.setFocusable(true);overlay.setContentDescription("CINEKANO");
        logo=new LottieAnimationView(activity);logo.setScaleType(ImageView.ScaleType.FIT_CENTER);logo.setRenderMode(RenderMode.AUTOMATIC);logo.setRepeatCount(ValueAnimator.INFINITE);logo.setContentDescription("CINEKANO");
        int width=Math.min(activity.getResources().getDisplayMetrics().widthPixels-dp(activity,36),dp(activity,BuildConfig.FLAVOR.equals("tv")?640:380));FrameLayout.LayoutParams size=new FrameLayout.LayoutParams(width,Math.round(width*9f/16),Gravity.CENTER);overlay.addView(logo,size);
        fallback=new ImageView(activity);fallback.setImageResource(R.drawable.brand_wordmark);fallback.setScaleType(ImageView.ScaleType.FIT_CENTER);fallback.setVisibility(View.GONE);overlay.addView(fallback,new FrameLayout.LayoutParams(width,Math.round(width*.30f),Gravity.CENTER));
        reducedMotion=Settings.Global.getFloat(activity.getContentResolver(),Settings.Global.ANIMATOR_DURATION_SCALE,1f)==0;
        logo.setFailureListener(error->{ended=true;logo.setVisibility(View.GONE);fallback.setVisibility(View.VISIBLE);if(ready)fade();});
        logo.addAnimatorListener(new AnimatorListenerAdapter(){@Override public void onAnimationRepeat(Animator animator){if(ready)fade();}@Override public void onAnimationEnd(Animator animator){ended=true;if(ready)fade();}});
        logo.addLottieOnCompositionLoadedListener(composition->{if(reducedMotion){logo.setProgress(1f);ended=true;if(ready)fade();}else if(!paused)logo.playAnimation();});
        ((ViewGroup)activity.getWindow().getDecorView()).addView(overlay,new FrameLayout.LayoutParams(-1,-1));overlay.requestFocus();
        if (BuildConfig.FLAVOR.equals("tv") || BuildConfig.FLAVOR.equals("smartphone")) {
            boolean phone = BuildConfig.FLAVOR.equals("smartphone");
            PhoneBrand brand = phone ? PhoneBrand.read(activity) : PhoneBrand.BLUE;
            overlay.setBackgroundColor(brand.background);
            logo.setVisibility(View.GONE);
            int wordmark = activity.getResources().getIdentifier("tv_brand_wordmark", "drawable", activity.getPackageName());
            if (wordmark != 0) fallback.setImageResource(wordmark);
            if (phone) {
                try (var wordmarkAsset = activity.getAssets().open(brand.assetFolder() + "/wordmark.png")) {
                    fallback.setImageBitmap(BitmapFactory.decodeStream(wordmarkAsset));
                } catch (java.io.IOException ignored) {}
            }
            fallback.setVisibility(View.VISIBLE);
            if (!reducedMotion) {
                try {
                    tvIntro = new WebView(activity);
                    tvIntro.setFocusable(false);
                    tvIntro.getSettings().setBlockNetworkLoads(true);
                    tvIntro.getSettings().setAllowFileAccess(false);
                    tvIntro.getSettings().setAllowContentAccess(false);
                    tvIntro.setBackgroundColor(brand.background);
                    if (phone) {
                        tvIntro.getSettings().setJavaScriptEnabled(true);
                        tvIntro.getSettings().setMediaPlaybackRequiresUserGesture(false);
                        tvIntro.setWebViewClient(new android.webkit.WebViewClient() {
                            @Override public boolean shouldOverrideUrlLoading(WebView view, android.webkit.WebResourceRequest request) {
                                return true;
                            }
                        });
                    }
                    overlay.addView(tvIntro, new FrameLayout.LayoutParams(-1, -1));
                    tvIntro.loadUrl(phone ? "file:///android_asset/" + brand.assetFolder() + "/intro.html" : "file:///android_asset/brand/blue.html");
                } catch (RuntimeException unavailable) {
                    removeTvIntro();
                }
            }
            main.postDelayed(() -> { removeTvIntro(); ended = true; if (ready) fade(); },
                tvIntro == null ? 0 : 3900);
        } else {
            logo.setAnimation("brand/cinekano_intro_blitz.json");
        }
        main.postDelayed(()->{ready=true;fade();},12000);
    }
    private void removeTvIntro() {
        if (tvIntro == null) return;
        overlay.removeView(tvIntro);
        tvIntro.destroy();
        tvIntro = null;
    }
    void ready(){if(closed||ready)return;ready=true;if(tvIntro!=null)return;if(reducedMotion||ended||logo.getVisibility()!=View.VISIBLE)fade();}
    private void fade(){
        if(closed||fading)return;if(paused){pendingExit=true;return;}fading=true;main.removeCallbacksAndMessages(null);logo.pauseAnimation();if(logo.getComposition()!=null)logo.setProgress(1f);
        transition=ValueAnimator.ofFloat(0,1);transition.setDuration(reducedMotion?0:1100);transition.setInterpolator(new PathInterpolator(.2f,0,.2f,1));transition.addUpdateListener(animator->{float t=(float)animator.getAnimatedValue();overlay.setBackgroundColor(Color.argb(Math.round(255*(1-t)),0,0,0));View art=logo.getVisibility()==View.VISIBLE?logo:fallback;art.setAlpha(1-t);art.setScaleX(1+.07f*t);art.setScaleY(1+.07f*t);if(Build.VERSION.SDK_INT>=31)Api31.blur(art,Math.max(.01f,dp(art.getContext(),14)*t));});transition.addListener(new AnimatorListenerAdapter(){@Override public void onAnimationEnd(Animator animator){close();}});transition.start();
    }
    void pause(){paused=true;logo.pauseAnimation();if(transition!=null)transition.pause();}
    void resume(){paused=false;if(pendingExit){pendingExit=false;fade();}else if(transition!=null)transition.resume();else if(!ended&&!reducedMotion&&logo.getComposition()!=null)logo.resumeAnimation();}
    void close(){if(closed)return;closed=true;removeTvIntro();main.removeCallbacksAndMessages(null);logo.removeAllAnimatorListeners();logo.cancelAnimation();if(transition!=null){transition.removeAllListeners();transition.cancel();}if(Build.VERSION.SDK_INT>=31){Api31.clear(logo);Api31.clear(fallback);}if(overlay.getParent() instanceof ViewGroup)((ViewGroup)overlay.getParent()).removeView(overlay);}
    private static int dp(android.content.Context c,int value){return Math.round(value*c.getResources().getDisplayMetrics().density);}
    @androidx.annotation.RequiresApi(31) private static final class Api31{static void blur(View v,float radius){v.setRenderEffect(android.graphics.RenderEffect.createBlurEffect(radius,radius,android.graphics.Shader.TileMode.CLAMP));}static void clear(View v){v.setRenderEffect(null);}}
}
