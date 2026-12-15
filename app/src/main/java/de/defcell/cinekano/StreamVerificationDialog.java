package de.defcell.cinekano;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.webkit.*;
import android.widget.*;
import java.io.ByteArrayInputStream;
import java.net.URI;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.function.Predicate;
import org.json.JSONObject;
import de.defcell.cinekano.core.HttpTransport;
import de.defcell.cinekano.core.Models.Provider;

/** Ephemeral, user-operated verification. No CAPTCHA solving and no JavaScript bridge. */
final class StreamVerificationDialog {
    record Result(String providerUrl,String sourceOrigin,String cookies){}
    private final Activity activity;private final AlertDialog dialog;private final WebView browser;
    private final Handler main=new Handler(Looper.getMainLooper());private final Predicate<String> sourceUrl;
    private final Consumer<Result> success;private final Runnable cancel,error;private final Provider offer;private final LinearLayout contentRoot;
    private final TextView status;private final ProgressBar loading;private final AtomicBoolean captured=new AtomicBoolean();
    private volatile boolean closed,bootstrapped;private boolean shown;private long started;private String origin;
    StreamVerificationDialog(Activity activity,String episode,Provider offer,Predicate<String> sourceUrl,boolean english,Consumer<Result> success,Runnable cancel,Runnable error){
        try{HttpTransport.https(episode);}catch(java.io.IOException e){throw new IllegalArgumentException("Invalid verification address");}if(!sourceUrl.test(episode))throw new IllegalArgumentException("Untrusted verification origin");
        this.activity=activity;this.offer=offer;this.sourceUrl=sourceUrl;this.success=success;this.cancel=cancel;this.error=error;origin=URI.create(episode).resolve("/").toString();
        LinearLayout root=new LinearLayout(activity);contentRoot=root;root.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);root.setOrientation(LinearLayout.VERTICAL);GradientDrawable panel=new GradientDrawable();panel.setColor(0xff141414);panel.setCornerRadius(dp(22));panel.setStroke(dp(1),0xff16435a);root.setBackground(panel);root.setClipToOutline(true);
        TextView heading=text(english?"Quick verification":"Kurze Bestätigung",19);heading.setPadding(dp(18),dp(17),dp(18),dp(7));root.addView(heading);
        status=text(english?"Complete the verification below to continue.":"Bestätige die Prüfung unten, um fortzufahren.",13);status.setTextColor(0xffaaaab0);status.setPadding(dp(18),0,dp(18),dp(12));root.addView(status);
        FrameLayout content=new FrameLayout(activity);root.addView(content,new LinearLayout.LayoutParams(-1,0,1));
        browser=new WebView(activity);browser.setBackgroundColor(0xff141414);browser.setAlpha(0f);content.addView(browser,new FrameLayout.LayoutParams(-1,-1));
        loading=new ProgressBar(activity);loading.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(0xff831843));content.addView(loading,new FrameLayout.LayoutParams(dp(32),dp(32),Gravity.CENTER));
        WebSettings settings=browser.getSettings();settings.setJavaScriptEnabled(true);settings.setDomStorageEnabled(true);settings.setAllowFileAccess(false);settings.setAllowContentAccess(false);settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);settings.setSupportMultipleWindows(false);settings.setJavaScriptCanOpenWindowsAutomatically(false);settings.setSafeBrowsingEnabled(true);settings.setMediaPlaybackRequiresUserGesture(true);
        CookieManager.getInstance().setAcceptThirdPartyCookies(browser,false);
        ServiceWorkerController.getInstance().getServiceWorkerWebSettings().setBlockNetworkLoads(true);
        browser.setWebChromeClient(new WebChromeClient(){@Override public void onPermissionRequest(PermissionRequest request){request.deny();}@Override public boolean onConsoleMessage(ConsoleMessage message){return true;}@Override public boolean onCreateWindow(WebView view,boolean dialog,boolean gesture,android.os.Message result){return false;}});
        browser.setWebViewClient(new WebViewClient(){
            @Override public boolean shouldOverrideUrlLoading(WebView view,WebResourceRequest request){String u=request.getUrl().toString();if(capture(u))return true;return !allowed(u);}
            @Override public WebResourceResponse shouldInterceptRequest(WebView view,WebResourceRequest request){String u=request.getUrl().toString();if(capture(u)||!allowed(u))return new WebResourceResponse("text/plain","UTF-8",new ByteArrayInputStream(new byte[0]));return null;}
            @Override public void onLoadResource(WebView view,String url){capture(url);}
            @Override public void onPageFinished(WebView view,String url){if(closed||captured.get())return;if(sourceUrl.test(url)){origin=URI.create(url).resolve("/").toString();started=android.os.SystemClock.elapsedRealtime();prepare(english);}else if(captchaHost(url)){showChallenge();}}
            @Override public void onReceivedError(WebView view,WebResourceRequest request,WebResourceError error){if(request.isForMainFrame())failed(english);}
            @Override public void onReceivedSslError(WebView view,SslErrorHandler handler,android.net.http.SslError error){handler.cancel();failed(english);}
        });
        LinearLayout buttons=new LinearLayout(activity);buttons.setPadding(dp(10),dp(8),dp(10),dp(10));Button retry=new Button(activity);retry.setText(english?"Reload":"Neu laden");retry.setOnClickListener(v->{bootstrapped=false;shown=false;captured.set(false);browser.setAlpha(0f);loading.setVisibility(View.VISIBLE);browser.loadUrl(episode);});buttons.addView(retry,new LinearLayout.LayoutParams(0,dp(48),1));Button dismiss=new Button(activity);dismiss.setText(english?"Cancel":"Abbrechen");buttons.addView(dismiss,new LinearLayout.LayoutParams(0,dp(48),1));root.addView(buttons);
        dialog=new AlertDialog.Builder(activity).create();dialog.setView(root,0,0,0,0);dialog.setCanceledOnTouchOutside(false);dialog.setOnCancelListener(d->{if(!closed){close();cancel.run();}});dialog.setOnDismissListener(d->close());dismiss.setOnClickListener(v->dialog.cancel());dialog.show();Window window=dialog.getWindow();if(window!=null){window.setBackgroundDrawableResource(android.R.color.transparent);window.addFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE);window.setDimAmount(0f);WindowManager.LayoutParams hidden=window.getAttributes();hidden.alpha=0f;window.setAttributes(hidden);window.setLayout(Math.min(activity.getResources().getDisplayMetrics().widthPixels-dp(activity.getResources().getConfiguration().screenWidthDp<360?8:24),dp(440)),Math.min(activity.getResources().getDisplayMetrics().heightPixels-dp(24),dp(500)));}
        browser.loadUrl(episode);
    }
    private void prepare(boolean en){
        if(closed||captured.get())return;
        String css="html,body{background:#141414!important;margin:0!important;}body>*{visibility:hidden!important}#playerPrepareModal,#playerPrepareModal *{visibility:visible!important}#playerPrepareModal{position:fixed!important;inset:0!important;width:100%!important;height:100%!important;padding:0!important;background:#141414!important}#playerPrepareModal .modal-dialog{margin:0!important;max-width:100%!important}#playerPrepareModal .modal-content{background:#141414!important;color:#f5f5f7!important;border:0!important;box-shadow:none!important}#playerPrepareModal .modal-body{padding:4px!important;max-height:85vh!important;overflow:auto!important}#playerPrepareModal .modal-header,.modal-backdrop{display:none!important}#player-iframe{position:fixed!important;left:-10000px!important;width:1px!important;height:1px!important}#playerPrepareModal button{border-radius:16px!important;background:#fb7185!important;color:black!important}";
        String script="(function(){var gate=document.getElementById('episode-redirect-gate-root'),modal=document.getElementById('playerPrepareModal'),frame=document.getElementById('player-iframe');if(!gate||!modal||!frame){if(document.querySelector('#challenge-form')||(/just a moment|einen moment/i.test(document.title)&&document.querySelector('script[src*=\"challenge-platform\"]')))return 'challenge';return 'wait';}if(gate.dataset.episodeRedirectGateInit!=='1')return 'wait';var style=document.getElementById('cinekano-verification-style');if(!style){style=document.createElement('style');style.id='cinekano-verification-style';var nonce=document.querySelector('meta[property=\"csp-nonce\"]');if(nonce)style.nonce=nonce.nonce||nonce.getAttribute('nonce')||'';style.textContent="+JSONObject.quote(css)+";document.head.appendChild(style);}if(!window.__cinekanoVerificationStarted){var buttons=Array.from(document.querySelectorAll('[data-play-url]'));var selected=buttons.find(b=>b.getAttribute('data-link-id')==="+JSONObject.quote(offer.linkId())+");if(!selected)selected=buttons.find(b=>b.getAttribute('data-provider-name')==="+JSONObject.quote(offer.name())+"&&b.getAttribute('data-language-label')==="+JSONObject.quote(offer.language())+");if(!selected)return 'missing';var target=new URL(selected.getAttribute('data-play-url'),location.href);if(target.origin!==location.origin)return 'missing';window.__cinekanoVerificationStarted=true;frame.src=target.href;}return modal.classList.contains('show')?((gate.dataset.turnstileSitekey||gate.dataset.altchaChallengeUrl)?'visible':'missing'):'waiting';})()";
        bootstrapped=true;
        browser.evaluateJavascript(script,value->{if(closed||captured.get())return;if("\"visible\"".equals(value)||"\"challenge\"".equals(value)){showChallenge();return;}if("\"missing\"".equals(value)||android.os.SystemClock.elapsedRealtime()-started>45000){failed(en);return;}main.postDelayed(()->prepare(en),300);});
    }
    private void showChallenge(){
        shown=true;contentRoot.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);
        Window window=dialog.getWindow();if(window!=null){window.clearFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE);window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);window.setDimAmount(.6f);WindowManager.LayoutParams visible=window.getAttributes();visible.alpha=1f;window.setAttributes(visible);}
        browser.setAlpha(1f);loading.setVisibility(View.GONE);browser.requestFocus();
    }
    static boolean providerEmbed(String raw){try{URI u=HttpTransport.https(raw);if(u.getHost().matches("[0-9.]+")||u.getHost().contains(":"))return false;return u.getPath().matches("/e/[A-Za-z0-9_-]+/?|/embed-[A-Za-z0-9_-]+\\.html");}catch(Exception e){return false;}}
    private boolean capture(String url){if(closed||!bootstrapped||sourceUrl.test(url)||captchaHost(url)||!providerEmbed(url))return false;if(!captured.compareAndSet(false,true))return true;main.post(()->{if(closed)return;String cookies=CookieManager.getInstance().getCookie(origin);Result result=new Result(url,origin,cookies==null?"":cookies);close();success.accept(result);});return true;}
    private static boolean captchaHost(String url){try{return HttpTransport.https(url).getHost().equalsIgnoreCase("challenges.cloudflare.com");}catch(Exception e){return false;}}
    private boolean allowed(String url){return url.equals("about:blank")||url.startsWith("data:")||url.startsWith("blob:")||sourceUrl.test(url)||captchaHost(url);}
    private void failed(boolean en){main.post(()->{if(closed)return;if(!shown){close();error.run();return;}loading.setVisibility(View.GONE);status.setText(en?"Verification could not load. Reload or return to the episode.":"Die Bestätigung konnte nicht geladen werden. Lade sie neu oder gehe zur Folge zurück.");});}
    void close(){if(closed)return;closed=true;main.removeCallbacksAndMessages(null);browser.stopLoading();browser.setWebViewClient(new WebViewClient());browser.loadUrl("about:blank");if(browser.getParent() instanceof android.view.ViewGroup parent)parent.removeView(browser);browser.destroy();if(dialog.isShowing())dialog.dismiss();}
    private TextView text(String value,int sp){TextView t=new TextView(activity);t.setText(value);t.setTextSize(sp);t.setTextColor(Color.WHITE);return t;}
    private int dp(float v){return Math.round(v*activity.getResources().getDisplayMetrics().density);}
}
