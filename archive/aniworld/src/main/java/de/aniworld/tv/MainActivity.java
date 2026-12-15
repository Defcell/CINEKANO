package de.aniworld.tv;

import android.app.Activity;
import android.annotation.SuppressLint;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;
import android.os.Message;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.webkit.CookieManager;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.webkit.WebViewCompat;
import androidx.webkit.WebViewFeature;


import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.SequenceInputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class MainActivity extends Activity {
    private static final String HOME = "https://aniworld.to/";
    private static final int BACKGROUND = 0xff10131f;
    private static final String BROWSER_STATE = "browserState";
    private static final String AD_BLOCK_SETTING = "adBlockEnabled";
    private static final String SITE_FILTERS = "adblock-site-rules.txt";
    private static final String REFRESH_FULLSCREEN =
            ";window.AniWorldTvFullscreen && window.AniWorldTvFullscreen.refresh(true);";
    private static final int FILE_CHOOSER = 1;
    private static final int MAX_TABS = 8;

    private final List<BrowserTab> tabs = new ArrayList<>();
    private FrameLayout root;
    private FrameLayout browserLayer;
    private StartupScreen startupScreen;
    private RemotePointer cursor;
    private LinearLayout errorPanel;
    private Button retryButton;
    private View fullscreenView;
    private WebChromeClient.CustomViewCallback fullscreenCallback;
    private ValueCallback<Uri[]> fileChooser;
    private String navigationScript;
    private String cosmeticScript;
    private String pageFixes;
    private volatile AdFilter adFilter;
    private volatile boolean adBlockEnabled;
    private int inputGeneration;
    private boolean destroyed;
    private AppUpdates updates;
    private PlayerTools playerTools;

    @Override
    public void onCreate(Bundle state) {
        super.onCreate(state);
        navigationScript = readScript("tv-navigation.js");
        cosmeticScript = readScript("adblock-cosmetic.js");
        pageFixes = readScript("tv-fullscreen.js") + "\n;" + readScript("hello-porn-filter.js") + "\n;" + readScript("tv-media.js");
        adBlockEnabled = getPreferences(MODE_PRIVATE).getBoolean(AD_BLOCK_SETTING, true);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        root = new FrameLayout(this);
        root.setBackgroundColor(BACKGROUND);
        browserLayer = new FrameLayout(this);
        root.addView(browserLayer, fill());
        startupScreen = new StartupScreen(this);
        root.addView(startupScreen, fill());
        buildErrorPanel();
        cursor = new RemotePointer(this, root);
        cursor.setActive(true);
        root.addView(cursor, fill());
        setContentView(root);
        playerTools = new PlayerTools(this, new PlayerTools.Backend() {
            @Override public void command(String action) { controlMedia(action); }
            @Override public void clearBrowserCache(PlayerTools.Completion completion) {
                BrowserTab tab = currentTab();
                if (tab == null || tab.web == null) { completion.done(false); return; }
                tab.web.clearCache(true);
                completion.done(true);
            }
            @Override public void pictureInPicture() { }
        }, false);
        updates = new AppUpdates(this, () -> startupScreen.getVisibility() != View.VISIBLE && fullscreenView == null);
        hideSystemBars();

        Bundle browserState = state == null ? null : state.getBundle(BROWSER_STATE);
        startupScreen.afterFirstFrame(() -> startBrowser(browserState));
    }

    private void startBrowser(Bundle browserState) {
        if (destroyed || isFinishing()) {
            return;
        }
        try (InputStream site = getAssets().open(SITE_FILTERS)) {
            adFilter = AdFilter.load(site);
        } catch (IOException error) {
            android.util.Log.e("AniWorld", "Could not read the initial ad filters", error);
        }
        openInitialPage(browserState);
        new Thread(this::loadBundledFilters, "aniworld-filters").start();
    }

    private void loadBundledFilters() {
        try (InputStream site = getAssets().open(SITE_FILTERS);
                InputStream upstream = getAssets().open("adblock-rules.txt");
                InputStream rules = new SequenceInputStream(site, upstream)) {
            adFilter = AdFilter.load(rules);
        } catch (IOException error) {
            android.util.Log.e("AniWorld", "Could not read the bundled ad filters", error);
        }
    }

    private void openInitialPage(Bundle browserState) {
        BrowserTab tab = addTab(null);
        if (browserState == null || tab.web.restoreState(browserState) == null) {
            tab.web.loadUrl(HOME);
        }

        if (adFilter == null && adBlockEnabled) {
            Toast.makeText(this, R.string.filters_unavailable, Toast.LENGTH_LONG).show();
        }
        if (!getPreferences(MODE_PRIVATE).getBoolean("controlsShown", false)) {
            Toast.makeText(this, R.string.remote_hint, Toast.LENGTH_LONG).show();
            getPreferences(MODE_PRIVATE).edit().putBoolean("controlsShown", true).apply();
        }
    }

    private FrameLayout.LayoutParams fill() {
        return new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
    }

    private void hideSystemBars() {
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                        | View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) {
            hideSystemBars();
        } else if (cursor != null) {
            cursor.stopMotion();
        }
    }

    @Override
    public void onConfigurationChanged(Configuration configuration) {
        super.onConfigurationChanged(configuration);
        if (fullscreenView != null) {
            layoutFullscreen(fullscreenView);
        }
    }

    private void buildErrorPanel() {
        errorPanel = new LinearLayout(this);
        errorPanel.setGravity(Gravity.CENTER);
        errorPanel.setOrientation(LinearLayout.VERTICAL);
        errorPanel.setPadding(dp(32), dp(24), dp(32), dp(24));
        errorPanel.setBackgroundColor(BACKGROUND);
        errorPanel.setVisibility(View.GONE);

        TextView message = new TextView(this);
        message.setText(R.string.page_unavailable);
        message.setTextSize(24);
        message.setGravity(Gravity.CENTER);
        errorPanel.addView(message);
        retryButton = new Button(this);
        retryButton.setText(R.string.reload);
        retryButton.setOnClickListener(v -> reload());
        errorPanel.addView(retryButton);
        Button homeButton = new Button(this);
        homeButton.setText(R.string.home);
        homeButton.setOnClickListener(v -> goHome());
        errorPanel.addView(homeButton);
        root.addView(errorPanel, fill());
    }

    private String readScript(String asset) {
        try (InputStream input = getAssets().open(asset);
                ByteArrayOutputStream contents = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[4096];
            int length;
            while ((length = input.read(buffer)) != -1) {
                contents.write(buffer, 0, length);
            }
            return contents.toString(StandardCharsets.UTF_8.name());
        } catch (IOException error) {
            throw new IllegalStateException("Missing WebView script " + asset, error);
        }
    }

    private BrowserTab addTab(String openerHost) {
        BrowserTab previous = currentTab();
        if (previous != null && previous.web != null) {
            previous.web.setVisibility(View.GONE);
        }
        BrowserTab tab = new BrowserTab(openerHost);
        tabs.add(tab);
        inputGeneration++;
        createWebView(tab);
        updateErrorPanel();
        return tab;
    }

    private void createWebView(BrowserTab tab) {
        WebView web = new WebView(this);
        tab.web = web;
        tab.failed = false;
        web.setBackgroundColor(BACKGROUND);
        web.setFocusable(true);
        web.setFocusableInTouchMode(true);

        WebSettings settings = web.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setUseWideViewPort(true);
        settings.setLoadWithOverviewMode(true);
        settings.setMediaPlaybackRequiresUserGesture(true);
        settings.setSupportMultipleWindows(true);
        settings.setJavaScriptCanOpenWindowsAutomatically(false);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        CookieManager cookies = CookieManager.getInstance();
        cookies.setAcceptCookie(true);
        cookies.setAcceptThirdPartyCookies(web, true);

        web.setWebViewClient(new PageClient(tab));
        web.setWebChromeClient(new ChromeClient(tab));
        if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            WebViewCompat.addDocumentStartJavaScript(web, pageFixes, Collections.singleton("*"));
        }
        web.setDownloadListener((url, userAgent, disposition, mimeType, size) -> {
            if (isCurrent(tab)) {
                openInBrowser(url);
            }
        });
        browserLayer.addView(web, fill());
        web.requestFocus();
    }

    private BrowserTab currentTab() {
        return tabs.isEmpty() ? null : tabs.get(tabs.size() - 1);
    }

    private boolean isCurrent(BrowserTab tab) {
        return !destroyed && currentTab() == tab;
    }

    private void closeTopTab() {
        if (tabs.size() <= 1) {
            return;
        }
        hideFullscreen();
        dispose(tabs.remove(tabs.size() - 1));
        inputGeneration++;
        BrowserTab tab = currentTab();
        if (tab.web != null) {
            tab.web.setVisibility(View.VISIBLE);
            tab.web.requestFocus();
        }
        updateErrorPanel();
    }

    private void closePopup(BrowserTab tab) {
        if (isCurrent(tab)) {
            closeTopTab();
        } else if (tabs.indexOf(tab) > 0) {
            tabs.remove(tab);
            dispose(tab);
        }
    }

    private void dispose(BrowserTab tab) {
        WebView web = tab.web;
        tab.web = null;
        if (web != null) {
            browserLayer.removeView(web);
            web.destroy();
        }
    }

    private void updateErrorPanel() {
        BrowserTab tab = currentTab();
        boolean show = tab != null && tab.failed;
        boolean wasVisible = errorPanel.getVisibility() == View.VISIBLE;
        errorPanel.setVisibility(show ? View.VISIBLE : View.GONE);
        if (show) {
            startupScreen.finish(false);
            retryButton.requestFocus();
        } else if (wasVisible && tab != null && tab.web != null) {
            tab.web.requestFocus();
        }
    }

    private void goHome() {
        hideFullscreen();
        while (tabs.size() > 1) {
            closeTopTab();
        }
        BrowserTab tab = currentTab();
        preparePage(tab);
        tab.web.loadUrl(HOME);
    }

    private void reload() {
        hideFullscreen();
        BrowserTab tab = currentTab();
        boolean reopen = tab.web == null || tab.failed;
        preparePage(tab);
        if (reopen) {
            tab.web.loadUrl(tab.url);
        } else {
            tab.web.reload();
        }
    }

    private void preparePage(BrowserTab tab) {
        inputGeneration++;
        if (tab.web == null) {
            createWebView(tab);
        }
        tab.failed = false;
        updateErrorPanel();
        tab.web.requestFocus();
    }

    private static boolean isHttpUrl(String url) {
        if (url == null) {
            return false;
        }
        String scheme = Uri.parse(url).getScheme();
        return "https".equalsIgnoreCase(scheme) || "http".equalsIgnoreCase(scheme);
    }

    private static boolean allowedNavigation(Uri uri, boolean mainFrame) {
        if (isHttpUrl(uri.toString()) || "about:blank".equals(uri.toString())) {
            return true;
        }
        String scheme = uri.getScheme();
        return !mainFrame && ("data".equalsIgnoreCase(scheme) || "blob".equalsIgnoreCase(scheme));
    }

    private void openInBrowser(String url) {
        if (!isHttpUrl(url) || SiteContentFilter.blocks(url)) {
            Toast.makeText(this, R.string.browser_unavailable, Toast.LENGTH_SHORT).show();
            return;
        }
        Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
        intent.addCategory(Intent.CATEGORY_BROWSABLE);
        try {
            startActivity(intent);
        } catch (ActivityNotFoundException error) {
            Toast.makeText(this, R.string.browser_unavailable, Toast.LENGTH_SHORT).show();
        }
    }

    private void showMenu() {
        String host = Uri.parse(currentTab().url).getHost();
        TvSettingsDialog.show(this, host, adBlockEnabled && adFilter != null,
                cursor.getSpeed(),
                action -> {
                    switch (action) {
                        case TvSettingsDialog.TOGGLE_AD_BLOCK:
                            toggleAdBlock();
                            break;
                        case TvSettingsDialog.PLAYER:
                            playerTools.show();
                            break;
                        case TvSettingsDialog.HOME:
                            goHome();
                            break;
                        case TvSettingsDialog.RELOAD:
                            reload();
                            break;
                        case TvSettingsDialog.CHECK_UPDATES:
                            updates.check(true);
                            break;
                        case TvSettingsDialog.OPEN_BROWSER:
                            openInBrowser(currentTab().url);
                            break;
                        default:
                            break;
                    }
                }, cursor::setSpeed);
    }

    private void controlMedia(String action) {
        if ("pauseAll".equals(action)) {
            for (BrowserTab tab : tabs) if (tab.web != null) {
                tab.web.evaluateJavascript("window.AniWorldMedia && window.AniWorldMedia.command('pauseAll')", null);
                nativeMediaKey(tab.web, "pause");
            }
            return;
        }
        BrowserTab tab = currentTab();
        if (tab == null || tab.web == null) return;
        String argument = org.json.JSONObject.quote(action);
        tab.web.evaluateJavascript("window.AniWorldMedia && window.AniWorldMedia.command(" + argument + ")", result -> {
            if (!destroyed && isCurrent(tab) && !"true".equals(result)
                    && !nativeMediaKey(tab.web, action))
                Toast.makeText(this, R.string.player_no_video, Toast.LENGTH_SHORT).show();
        });
    }

    private boolean nativeMediaKey(WebView web, String action) {
        if (web == null) return false;
        int key;
        switch (action) {
            case "play": key = KeyEvent.KEYCODE_MEDIA_PLAY; break;
            case "pause": key = KeyEvent.KEYCODE_MEDIA_PAUSE; break;
            case "toggle": key = KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE; break;
            case "backward": key = KeyEvent.KEYCODE_MEDIA_REWIND; break;
            case "forward": key = KeyEvent.KEYCODE_MEDIA_FAST_FORWARD; break;
            default: return false;
        }
        boolean handled = web.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, key));
        web.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, key));
        return handled;
    }

    private void toggleAdBlock() {
        if (adFilter == null) {
            Toast.makeText(this, R.string.filters_unavailable, Toast.LENGTH_SHORT).show();
            return;
        }
        adBlockEnabled = !adBlockEnabled;
        getPreferences(MODE_PRIVATE).edit().putBoolean(AD_BLOCK_SETTING, adBlockEnabled).apply();
        for (BrowserTab tab : tabs) {
            if (tab.web != null && !tab.failed) {
                tab.web.evaluateJavascript(cosmeticScript + cosmeticSetting(), null);
            }
        }
        reload();
    }

    private String cosmeticSetting() {
        return ";window.AniWorldAdCosmetic && window.AniWorldAdCosmetic.setEnabled("
                + (adBlockEnabled && adFilter != null) + ");";
    }

    private boolean blocksAd(BrowserTab tab, Uri uri, boolean mainFrame) {
        AdFilter rules = adFilter;
        String scheme = uri.getScheme();
        String host = uri.getHost();
        if (!adBlockEnabled || rules == null || host == null
                || !("https".equalsIgnoreCase(scheme) || "http".equalsIgnoreCase(scheme))) {
            return false;
        }
        boolean popup = mainFrame && tab.openingPopup;
        String pageHost = popup ? tab.openerHost : Uri.parse(tab.url).getHost();
        return rules.blocks(host, uri.toString(), pageHost, mainFrame, popup);
    }

    private void closeBlockedPopup(BrowserTab tab, WebView view) {
        if (tab.openingPopup && tab.web == view && !destroyed) {
            closePopup(tab);
        }
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (playerTools != null && playerTools.onMediaKey(event)) return true;
        int key = event.getKeyCode();
        boolean down = event.getAction() == KeyEvent.ACTION_DOWN;
        if (key == KeyEvent.KEYCODE_MENU) {
            if (down && event.getRepeatCount() == 0 && currentTab() != null) {
                cursor.stopMotion();
                showMenu();
            }
            return true;
        }
        String direction = directionFor(key);
        boolean select = key == KeyEvent.KEYCODE_DPAD_CENTER
                || key == KeyEvent.KEYCODE_ENTER || key == KeyEvent.KEYCODE_NUMPAD_ENTER;
        if (direction != null) {
            cursor.onDirectionKey(direction, down, event.getRepeatCount());
            return true;
        }
        if (select) {
            if (down && event.getRepeatCount() == 0) {
                cursor.click();
            }
            return true;
        }
        return super.dispatchKeyEvent(event);
    }

    private static String directionFor(int key) {
        switch (key) {
            case KeyEvent.KEYCODE_DPAD_UP: return "up";
            case KeyEvent.KEYCODE_DPAD_DOWN: return "down";
            case KeyEvent.KEYCODE_DPAD_LEFT: return "left";
            case KeyEvent.KEYCODE_DPAD_RIGHT: return "right";
            default: return null;
        }
    }

    @Override
    // This Activity is the TV WebView entry point. The phone flavor launches GeckoActivity.
    @SuppressLint("GestureBackNavigation")
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        BrowserTab tab = currentTab();
        cursor.stopMotion();
        if (hideFullscreen()) {
            return;
        }
        if (tab == null || tab.web == null || tab.failed) {
            backInHistory(tab);
            return;
        }
        WebView web = tab.web;
        int generation = inputGeneration;
        web.evaluateJavascript("window.AniWorldTv && "
                + "(window.AniWorldTv.dismiss() || window.AniWorldTv.finishEditing())", handled -> {
            if (isCurrent(tab) && tab.web == web && generation == inputGeneration
                    && !tab.failed && fullscreenView == null && !"true".equals(handled)) {
                backInHistory(tab);
            }
        });
    }

    private void backInHistory(BrowserTab tab) {
        if (tab != null && tab.web != null && tab.web.canGoBack()) {
            inputGeneration++;
            tab.web.goBack();
        } else if (tabs.size() > 1) {
            closeTopTab();
        } else {
            super.onBackPressed();
        }
    }

    private boolean hideFullscreen() {
        if (fullscreenView == null) {
            return false;
        }
        root.removeView(fullscreenView);
        inputGeneration++;
        fullscreenView = null;
        browserLayer.setVisibility(View.VISIBLE);
        WebChromeClient.CustomViewCallback callback = fullscreenCallback;
        fullscreenCallback = null;
        callback.onCustomViewHidden();
        BrowserTab tab = currentTab();
        if (tab != null && tab.web != null) {
            tab.web.requestFocus();
        }
        hideSystemBars();
        return true;
    }

    private void layoutFullscreen(View view) {
        hideSystemBars();
        view.requestLayout();
        root.requestLayout();
        view.postOnAnimation(() -> {
            if (view == fullscreenView) {
                view.requestLayout();
                root.requestLayout();
                BrowserTab tab = currentTab();
                if (tab != null && tab.web != null) {
                    tab.web.evaluateJavascript(REFRESH_FULLSCREEN, null);
                }
            }
        });
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        BrowserTab tab = currentTab();
        if (tab != null && tab.web != null) {
            Bundle browserState = new Bundle();
            tab.web.saveState(browserState);
            outState.putBundle(BROWSER_STATE, browserState);
        }
        super.onSaveInstanceState(outState);
    }

    @Override
    protected void onPause() {
        if (updates != null) updates.pause();
        cursor.stopMotion();
        for (BrowserTab tab : tabs) {
            if (tab.web != null) {
                tab.web.onPause();
            }
        }
        super.onPause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (updates != null) updates.resume();
        for (BrowserTab tab : tabs) {
            if (tab.web != null) {
                tab.web.onResume();
            }
        }
    }

    @Override
    protected void onStop() {
        if (updates != null) updates.pause();
        super.onStop();
        CookieManager.getInstance().flush();
    }

    @Override
    protected void onDestroy() {
        destroyed = true;
        if (updates != null) updates.close();
        if (playerTools != null) playerTools.close();
        hideFullscreen();
        deliverFileSelection(null);
        for (BrowserTab tab : tabs) {
            dispose(tab);
        }
        tabs.clear();
        super.onDestroy();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == FILE_CHOOSER) {
            deliverFileSelection(WebChromeClient.FileChooserParams.parseResult(resultCode, data));
        }
    }

    private void deliverFileSelection(Uri[] uris) {
        if (fileChooser != null) {
            ValueCallback<Uri[]> callback = fileChooser;
            fileChooser = null;
            callback.onReceiveValue(uris);
        }
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private static final class BrowserTab {
        final String openerHost;
        WebView web;
        volatile String url = HOME;
        volatile boolean openingPopup;
        boolean failed;

        BrowserTab(String openerHost) {
            this.openerHost = openerHost;
            openingPopup = openerHost != null;
        }
    }

    private final class PageClient extends WebViewClient {
        private final BrowserTab tab;

        PageClient(BrowserTab tab) {
            this.tab = tab;
        }

        @Override
        public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
            return omitNavigation(view, request.getUrl(), request.isForMainFrame());
        }

        @Override
        public boolean shouldOverrideUrlLoading(WebView view, String url) {
            return omitNavigation(view, Uri.parse(url), true);
        }

        private boolean omitNavigation(WebView view, Uri uri, boolean mainFrame) {
            if (!allowedNavigation(uri, mainFrame)) {
                return true;
            }
            if (!SiteContentFilter.blocks(uri.toString()) && !blocksAd(tab, uri, mainFrame)) {
                return false;
            }
            if (mainFrame) {
                view.post(() -> closeBlockedPopup(tab, view));
            }
            return true;
        }

        @Override
        public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
            boolean mainFrame = request.isForMainFrame();
            Uri uri = request.getUrl();
            if (!SiteContentFilter.blocks(uri.toString()) && !blocksAd(tab, uri, mainFrame)) {
                return null;
            }
            if (mainFrame) {
                view.post(() -> closeBlockedPopup(tab, view));
            }
            return new WebResourceResponse("text/plain", "UTF-8", 204, "No Content",
                    Collections.emptyMap(), new ByteArrayInputStream(new byte[0]));
        }

        @Override
        public void onPageStarted(WebView view, String url, Bitmap favicon) {
            if (tab.web == view) {
                if (isHttpUrl(url)) {
                    tab.url = url;
                }
                tab.failed = false;
                if (isCurrent(tab)) {
                    inputGeneration++;
                    updateErrorPanel();
                }
            }
        }

        @Override
        public void doUpdateVisitedHistory(WebView view, String url, boolean isReload) {
            if (tab.web == view && isHttpUrl(url)) {
                tab.url = url;
            }
        }

        @Override
        public void onPageCommitVisible(WebView view, String url) {
            if (isCurrent(tab) && tab.web == view && !tab.failed && isHttpUrl(url)) {
                startupScreen.finish(true);
            }
        }

        @Override
        public void onPageFinished(WebView view, String url) {
            if (tab.web == view && !tab.failed) {
                if (isHttpUrl(url)) {
                    tab.openingPopup = false;
                    if (isCurrent(tab) && startupScreen.getVisibility() == View.VISIBLE) {
                        view.postVisualStateCallback(inputGeneration, new WebView.VisualStateCallback() {
                            @Override
                            public void onComplete(long requestId) {
                                if (isCurrent(tab) && tab.web == view && !tab.failed) {
                                    startupScreen.finish(true);
                                }
                            }
                        });
                    }
                }
                view.evaluateJavascript(pageFixes + REFRESH_FULLSCREEN + "\n;" + navigationScript + "\n;"
                        + cosmeticScript + cosmeticSetting(), null);
            }
        }

        @Override
        public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
            if (request.isForMainFrame() && tab.web == view) {
                tab.failed = true;
                if (isCurrent(tab)) {
                    updateErrorPanel();
                }
            }
        }

        @Override
        public boolean onRenderProcessGone(WebView view, RenderProcessGoneDetail detail) {
            if (tab.web == view) {
                if (isCurrent(tab)) {
                    hideFullscreen();
                }
                dispose(tab);
                tab.failed = true;
                if (isCurrent(tab)) {
                    updateErrorPanel();
                }
            }
            return true;
        }
    }

    private final class ChromeClient extends WebChromeClient {
        private final BrowserTab tab;

        ChromeClient(BrowserTab tab) {
            this.tab = tab;
        }

        @Override
        public boolean onCreateWindow(WebView view, boolean isDialog, boolean isUserGesture,
                Message result) {
            if (!isCurrent(tab) || !isUserGesture || tabs.size() >= MAX_TABS) {
                return false;
            }
            hideFullscreen();
            String host = Uri.parse(tab.url).getHost();
            BrowserTab popup = addTab(host);
            WebView.WebViewTransport transport = (WebView.WebViewTransport) result.obj;
            transport.setWebView(popup.web);
            result.sendToTarget();
            return true;
        }

        @Override
        public void onCloseWindow(WebView window) {
            if (tab.web == window) {
                closePopup(tab);
            }
        }

        @Override
        public void onShowCustomView(View view, CustomViewCallback callback) {
            if (fullscreenView != null || !isCurrent(tab)) {
                callback.onCustomViewHidden();
                return;
            }
            fullscreenView = view;
            fullscreenCallback = callback;
            inputGeneration++;
            startupScreen.finish(false);
            browserLayer.setVisibility(View.INVISIBLE);
            root.addView(view, fill());
            cursor.bringToFront();
            view.requestFocus();
            layoutFullscreen(view);
        }

        @Override
        public void onShowCustomView(View view, int requestedOrientation, CustomViewCallback callback) {
            onShowCustomView(view, callback);
        }

        @Override
        public void onHideCustomView() {
            if (isCurrent(tab)) {
                hideFullscreen();
            }
        }

        @Override
        public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> callback,
                FileChooserParams params) {
            if (!isCurrent(tab)) {
                return false;
            }
            deliverFileSelection(null);
            fileChooser = callback;
            try {
                startActivityForResult(params.createIntent(), FILE_CHOOSER);
            } catch (ActivityNotFoundException error) {
                deliverFileSelection(null);
                Toast.makeText(MainActivity.this, R.string.file_chooser_unavailable,
                        Toast.LENGTH_SHORT).show();
            }
            return true;
        }
    }
}
