package de.aniworld.tv;

import android.app.Activity;
import android.app.PictureInPictureParams;
import android.util.Rational;
import android.annotation.SuppressLint;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Insets;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.util.Log;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.window.OnBackInvokedCallback;
import android.window.OnBackInvokedDispatcher;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;


import org.mozilla.geckoview.AllowOrDeny;
import org.mozilla.geckoview.GeckoResult;
import org.mozilla.geckoview.GeckoRuntime;
import org.mozilla.geckoview.GeckoSession;
import org.mozilla.geckoview.GeckoView;
import org.mozilla.geckoview.MediaSession;
import org.mozilla.geckoview.StorageController;
import org.mozilla.geckoview.WebExtension;
import org.mozilla.geckoview.WebRequestError;
import org.mozilla.geckoview.WebResponse;

import java.util.ArrayList;
import java.util.List;

public final class GeckoActivity extends Activity {
    private static final String HOME = "https://aniworld.to/";
    private static final int BACKGROUND = 0xff10131f;
    private static final String UBO_SETTING = "uBlockOriginEnabled";
    private static final String BROWSER_STATE = "geckoBrowserState";
    private static final int MAX_TABS = 8;

    private final List<Tab> tabs = new ArrayList<>();
    private GeckoRuntime runtime;
    private GeckoView browser;
    private StartupScreen startup;
    private View errorPanel;
    private Button retryButton;
    private RemotePointer pointer;
    private GeckoPrompts prompts;
    private UBlockOrigin uBlock;
    private WebExtension navigationExtension;
    private Tab current;
    private GeckoSession.SessionState restoredState;
    private boolean ready;
    private boolean navigationReady;
    private boolean blockerBusy = true;
    private boolean destroyed;
    private boolean mobileLayout;
    private FrameLayout root;
    private Runnable clearMobileBack;
    private LinearLayout mobileToolbar;
    private final List<Button> mobileButtons = new ArrayList<>();
    private AppUpdates updates;
    private PlayerTools playerTools;
    private ImageButton pipButton;
    private String navigationLanguage;
    private int inputGeneration;

    @Override
    public void onCreate(Bundle saved) {
        super.onCreate(saved);
        mobileLayout = getResources().getBoolean(R.bool.mobile_layout);
        navigationLanguage = "en".equals(getPreferences(MODE_PRIVATE)
                .getString("navigationLanguage", "de")) ? "en" : "de";
        restoredState = saved == null ? null : saved.getParcelable(BROWSER_STATE);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        buildView();
        if (!mobileLayout) {
            playerTools = new PlayerTools(this, new PlayerTools.Backend() {
                @Override public void command(String action) { controlMedia(action); }
                @Override public void clearBrowserCache(PlayerTools.Completion completion) {
                    if (runtime == null) { completion.done(false); return; }
                    runtime.getStorageController().clearData(StorageController.ClearFlags.ALL_CACHES)
                            .accept(ignored -> completion.done(true), error -> completion.done(false));
                }
                @Override public void pictureInPicture() { enterVideoPictureInPicture(true); }
            }, false);
        }
        updates = new AppUpdates(this, () -> startup.getVisibility() != View.VISIBLE && (current == null || !current.fullscreen) && !inPictureInPicture());
        hideSystemBars();
        prompts = new GeckoPrompts(this);
        if (mobileLayout && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            OnBackInvokedCallback callback = this::onBackPressed;
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    OnBackInvokedDispatcher.PRIORITY_DEFAULT, callback);
            clearMobileBack = () -> getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(callback);
        }
        startup.afterFirstFrame(this::startBrowser);
    }

    private void startBrowser() {
        if (!alive()) {
            return;
        }
        runtime = GeckoRuntime.getDefault(getApplicationContext());
        uBlock = new UBlockOrigin(runtime);
        GeckoPageBridge.install(runtime).accept(extension -> {
            if (alive()) {
                navigationExtension = extension;
                navigationReady = true;
                openInitialPage();
            }
        }, error -> {
            if (alive()) {
                Log.e("AniWorld", "Could not start directional navigation", error);
                navigationReady = true;
                openInitialPage();
            }
        });
        getPreferences(MODE_PRIVATE).edit().remove(UBO_SETTING).apply();
        uBlock.initialize().accept(enabled -> initialBlockerResult(enabled, null),
                error -> initialBlockerResult(false, error));
    }

    private void initialBlockerResult(boolean enabled, Throwable error) {
        if (!alive()) {
            return;
        }
        blockerBusy = false;
        if (error != null || !enabled) {
            reportBlockerFailure(error);
        }
        openInitialPage();
    }

    private void openInitialPage() {
        if (ready || blockerBusy || !navigationReady) {
            return;
        }
        ready = true;
        Tab tab = createTab(null);
        tab.session.open(runtime);
        showTab(tab);
        if (restoredState != null) {
            tab.session.restoreState(restoredState);
            restoredState = null;
        } else {
            tab.session.loadUri(HOME);
        }
        if (!mobileLayout && !getPreferences(MODE_PRIVATE).getBoolean("controlsShown", false)) {
            Toast.makeText(this, R.string.remote_hint, Toast.LENGTH_LONG).show();
            getPreferences(MODE_PRIVATE).edit().putBoolean("controlsShown", true).apply();
        }
    }

    private void buildView() {
        root = new FrameLayout(this);
        root.setBackgroundColor(BACKGROUND);
        if (mobileLayout && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            getWindow().setDecorFitsSystemWindows(false);
            WindowManager.LayoutParams attributes = getWindow().getAttributes();
            attributes.layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
            getWindow().setAttributes(attributes);
            root.setOnApplyWindowInsetsListener((view, insets) -> {
                boolean fullscreen = (current != null && current.fullscreen) || inPictureInPicture();
                Insets padding = fullscreen ? Insets.NONE : insets.getInsets(
                        WindowInsets.Type.ime() | WindowInsets.Type.displayCutout()
                                | WindowInsets.Type.systemBars());
                view.setPadding(padding.left, padding.top, padding.right, padding.bottom);
                return WindowInsets.CONSUMED;
            });
        }
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        root.addView(page, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        browser = new GeckoView(this);
        browser.setFocusable(true);
        browser.setFocusableInTouchMode(true);
        browser.coverUntilFirstPaint(BACKGROUND);
        page.addView(browser, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        if (mobileLayout) {
            mobileToolbar = new LinearLayout(this);
            mobileToolbar.setBackgroundColor(0xff1a2537);
            mobileToolbar.setPadding(dp(6), dp(4), dp(6), dp(4));
            addMobileButton(R.string.navigate_back, () -> onBackPressed());
            addMobileButton(R.string.navigate_start, this::goHome);
            page.addView(mobileToolbar, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(56)));
        }
        startup = new StartupScreen(this);
        root.addView(startup, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout errors = new LinearLayout(this);
        errors.setOrientation(LinearLayout.VERTICAL);
        errors.setGravity(Gravity.CENTER);
        errors.setPadding(dp(32), dp(24), dp(32), dp(24));
        errors.setBackgroundColor(BACKGROUND);
        TextView message = new TextView(this);
        message.setText(R.string.page_unavailable);
        message.setTextSize(24);
        message.setTextColor(Color.WHITE);
        message.setGravity(Gravity.CENTER);
        errors.addView(message);
        retryButton = new Button(this);
        retryButton.setText(R.string.reload);
        retryButton.setOnClickListener(v -> reload());
        errors.addView(retryButton);
        Button home = new Button(this);
        home.setText(R.string.home);
        home.setOnClickListener(v -> goHome());
        errors.addView(home);
        errorPanel = errors;
        errors.setVisibility(View.GONE);
        FrameLayout.LayoutParams errorLayout = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        errorLayout.bottomMargin = mobileLayout ? dp(56) : 0;
        root.addView(errors, errorLayout);
        pointer = new RemotePointer(this, root);
        pointer.setActive(!mobileLayout);
        root.addView(pointer, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        if (mobileLayout) {
            pipButton = new ImageButton(this);
            pipButton.setImageResource(R.drawable.ic_pip);
            pipButton.setContentDescription(getString(navigationLabel(R.string.player_pip)));
            pipButton.setBackground(null);
            pipButton.setPadding(dp(12), dp(12), dp(12), dp(12));
            pipButton.setScaleType(android.widget.ImageView.ScaleType.CENTER_INSIDE);
            pipButton.setImageTintList(new android.content.res.ColorStateList(
                    new int[][]{new int[]{android.R.attr.state_pressed}, new int[]{android.R.attr.state_focused}, new int[0]},
                    new int[]{0xffffffff, 0xccffffff, 0x55ffffff}));
            pipButton.setDefaultFocusHighlightEnabled(false);
            pipButton.setOnClickListener(view -> enterVideoPictureInPicture(true));
            FrameLayout.LayoutParams overlay = new FrameLayout.LayoutParams(dp(48), dp(48), Gravity.TOP | Gravity.END);
            overlay.setMargins(dp(12), dp(12), dp(12), 0);
            pipButton.setVisibility(View.GONE);
            root.addView(pipButton, overlay);
        }
        setContentView(root);
    }

    private void hideSystemBars() {
        if (mobileLayout && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            boolean fullscreen = (current != null && current.fullscreen) || inPictureInPicture();
            mobileToolbar.setVisibility(fullscreen ? View.GONE : View.VISIBLE);
            if (pipButton != null) {
                pipButton.setVisibility(fullscreen && !inPictureInPicture() ? View.VISIBLE : View.GONE);
                if (pipButton.getVisibility() == View.VISIBLE) pipButton.bringToFront();
            }
            root.setBackgroundColor(fullscreen ? Color.BLACK : BACKGROUND);
            if (fullscreen) {
                root.setPadding(0, 0, 0, 0);
            }
            WindowInsetsController controller = getWindow().getInsetsController();
            if (controller == null) {
                return;
            }
            controller.setSystemBarsAppearance(0,
                    WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                            | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS);
            controller.setSystemBarsBehavior(
                    WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            if (fullscreen) {
                controller.hide(WindowInsets.Type.systemBars() | WindowInsets.Type.ime());
            } else {
                controller.show(WindowInsets.Type.systemBars());
            }
            root.requestApplyInsets();
            return;
        }
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
    }

    private void addMobileButton(int label, Runnable action) {
        Button button = new Button(this, null, android.R.attr.borderlessButtonStyle);
        button.setTag(label);
        button.setText(navigationLabel(label));
        button.setAllCaps(false);
        button.setTextSize(14);
        button.setTextColor(0xffeef4fa);
        button.setMinWidth(0);
        button.setMinimumWidth(0);
        button.setPadding(dp(4), 0, dp(4), 0);
        button.setEnabled(false);
        button.setOnClickListener(v -> {
            if (current != null) {
                action.run();
            }
        });
        mobileButtons.add(button);
        mobileToolbar.addView(button, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.MATCH_PARENT, 1));
    }

    private int navigationLabel(int label) {
        if ("en".equals(navigationLanguage)) {
            if (label == R.string.navigate_back) return R.string.navigate_back_english;
            if (label == R.string.navigate_start) return R.string.navigate_start_english;
            if (label == R.string.player_pip) return R.string.player_pip_english;
        }
        return label;
    }

    private void updateNavigationLanguage(String language) {
        if (!mobileLayout || !("de".equals(language) || "en".equals(language))) return;
        if (language.equals(navigationLanguage)) return;
        if (!language.equals(navigationLanguage)) {
            navigationLanguage = language;
            getPreferences(MODE_PRIVATE).edit().putString("navigationLanguage", language).apply();
        }
        for (Button button : mobileButtons) {
            button.setText(navigationLabel((Integer) button.getTag()));
        }
        if (pipButton != null) {
            pipButton.setContentDescription(getString(navigationLabel(R.string.player_pip)));
        }
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) {
            hideSystemBars();
        } else if (pointer != null) {
            pointer.stopMotion();
        }
    }

    @Override
    public void onConfigurationChanged(Configuration configuration) {
        super.onConfigurationChanged(configuration);
        if (current != null && current.fullscreen) {
            layoutFullscreen(current);
        } else if (mobileLayout) {
            hideSystemBars();
        }
    }

    private Tab createTab(Tab opener) {
        Tab tab = new Tab(opener);
        tabs.add(tab);
        tab.session.setNavigationDelegate(new Navigation(tab));
        tab.session.setContentDelegate(new Content(tab));
        tab.session.setProgressDelegate(new Progress(tab));
        tab.session.setMediaSessionDelegate(new MediaListener(tab));
        tab.session.setPromptDelegate(prompts);
        if (navigationExtension != null) {
            tab.bridge = new GeckoPageBridge(tab.session, navigationExtension, mobileLayout ? language -> {
                tab.language = language;
                if (isCurrent(tab)) updateNavigationLanguage(language);
            } : null);
        }
        attachBlocker(tab);
        return tab;
    }

    private void attachBlocker(Tab tab) {
        WebExtension extension = uBlock.extension();
        if (extension == null) {
            return;
        }
        tab.session.getWebExtensionController().setTabDelegate(extension,
                new WebExtension.SessionTabDelegate() {
                    @Override
                    public GeckoResult<AllowOrDeny> onCloseTab(WebExtension source, GeckoSession session) {
                        if (tab.opener != null && tabs.contains(tab)) {
                            closeTab(tab);
                            return GeckoResult.allow();
                        }
                        return GeckoResult.deny();
                    }

                    @Override
                    public GeckoResult<AllowOrDeny> onUpdateTab(WebExtension source, GeckoSession session,
                            WebExtension.UpdateTabDetails details) {
                        if (!tabs.contains(tab) || !canNavigate(details.url)) {
                            return GeckoResult.deny();
                        }
                        if (Boolean.TRUE.equals(details.active) && tab.session.isOpen()) {
                            showTab(tab);
                        }
                        return GeckoResult.allow();
                    }
                });
    }

    private void showTab(Tab tab) {
        if (!isCurrent(tab)) {
            browser.releaseSession();
            current = tab;
            browser.setSession(tab.session);
            prompts.setActiveSession(tab.session);
            tab.pending = false;
            inputGeneration++;
        }
        updateErrorPanel();
        if (tab.language != null) updateNavigationLanguage(tab.language);
        for (Button button : mobileButtons) {
            button.setEnabled(true);
        }
        hideSystemBars();
        if (!tab.failed) {
            browser.requestFocus();
        }
    }

    private void closeTab(Tab tab) {
        if (!tabs.remove(tab)) {
            return;
        }
        if (isCurrent(tab)) {
            prompts.setActiveSession(null);
            browser.releaseSession();
            current = null;
        }
        if (tab.bridge != null) {
            tab.bridge.close();
        }
        tab.session.close();
        if (current == null && !tabs.isEmpty()) {
            Tab target = tab.opener;
            if (target == null || !tabs.contains(target)) {
                target = tabs.get(0);
            }
            showTab(target);
        }
    }

    private boolean isCurrent(Tab tab) {
        return !destroyed && current == tab;
    }

    private boolean alive() {
        return !destroyed && !isFinishing();
    }

    private void updateErrorPanel() {
        boolean failed = current != null && current.failed;
        boolean wasVisible = errorPanel.getVisibility() == View.VISIBLE;
        errorPanel.setVisibility(failed ? View.VISIBLE : View.GONE);
        if (failed) {
            startup.finish(false);
            retryButton.requestFocus();
        } else if (wasVisible) {
            browser.requestFocus();
        }
    }

    private void goHome() {
        clearFullscreen();
        for (int index = tabs.size() - 1; index > 0; index--) {
            closeTab(tabs.get(index));
        }
        preparePage();
        current.session.loadUri(HOME);
    }

    private void reload() {
        clearFullscreen();
        boolean retry = current.failed;
        preparePage();
        if (retry) {
            current.session.loadUri(current.url);
        } else {
            current.session.reload();
        }
    }

    private void preparePage() {
        inputGeneration++;
        if (!current.session.isOpen()) {
            browser.releaseSession();
            current.session.open(runtime);
            browser.setSession(current.session);
        }
        current.failed = false;
        updateErrorPanel();
    }

    private void showMenu() {
        if (mobileLayout) {
            return;
        }
        String host = current == null ? Uri.parse(HOME).getHost() : Uri.parse(current.url).getHost();
        TvSettingsDialog.showWithFixedFilter(this, host, pointer.getSpeed(),
                action -> {
                    if (current != null) {
                        switch (action) {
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
                                openInBrowser(current.url);
                                break;
                            default:
                                break;
                        }
                    }
                }, pointer::setSpeed);
    }

    private void controlMedia(String action) {
        if ("pauseAll".equals(action)) {
            for (Tab tab : tabs) {
                if (tab.media != null) tab.media.pause();
                if (tab.bridge != null) tab.bridge.call("media", "pauseAll", null);
            }
            return;
        }
        Tab tab = current;
        if (tab == null) return;
        if (tab.media != null && ("play".equals(action) || "pause".equals(action) || "toggle".equals(action))) {
            if ("pause".equals(action) || ("toggle".equals(action) && tab.mediaPlaying)) tab.media.pause();
            else tab.media.play();
        } else if (tab.bridge != null) {
            tab.bridge.call("media", action, handled -> {
                if (alive() && isCurrent(tab) && !Boolean.TRUE.equals(handled))
                    Toast.makeText(this, R.string.player_no_video, Toast.LENGTH_SHORT).show();
            });
        }
    }

    private boolean inPictureInPicture() {
        return Build.VERSION.SDK_INT >= 26 && isInPictureInPictureMode();
    }

    private void enterVideoPictureInPicture(boolean manual) {
        if (!mobileLayout || Build.VERSION.SDK_INT < 26
                || !getPackageManager().hasSystemFeature(android.content.pm.PackageManager.FEATURE_PICTURE_IN_PICTURE)
                || current == null || !current.fullscreen
                || current.media == null || inPictureInPicture()) {
            if (manual) Toast.makeText(this, R.string.player_pip_unavailable, Toast.LENGTH_LONG).show();
            return;
        }
        try {
            int width = current.videoWidth, height = current.videoHeight;
            if (width <= 0 || height <= 0 || width / (float) height < 1 / 2.39f || width / (float) height > 2.39f) { width = 16; height = 9; }
            if (playerTools != null) playerTools.dismiss();
            if (!enterPictureInPictureMode(new PictureInPictureParams.Builder().setAspectRatio(new Rational(width, height)).build()) && manual)
                Toast.makeText(this, R.string.player_pip_unavailable, Toast.LENGTH_LONG).show();
        } catch (IllegalStateException | SecurityException error) {
            if (manual) Toast.makeText(this, R.string.player_pip_unavailable, Toast.LENGTH_LONG).show();
        }
    }

    @Override protected void onUserLeaveHint() {
        super.onUserLeaveHint();
        if (current != null && current.mediaPlaying) enterVideoPictureInPicture(false);
    }

    @Override public void onPictureInPictureModeChanged(boolean active, Configuration configuration) {
        super.onPictureInPictureModeChanged(active, configuration);
        hideSystemBars();
    }

    private final class MediaListener implements MediaSession.Delegate {
        private final Tab tab;
        MediaListener(Tab tab) { this.tab = tab; }
        @Override public void onActivated(GeckoSession session, MediaSession media) { tab.media = media; }
        @Override public void onDeactivated(GeckoSession session, MediaSession media) {
            if (tab.media == media) { tab.media = null; tab.mediaPlaying = false; }
        }
        @Override public void onPlay(GeckoSession session, MediaSession media) { tab.media = media; tab.mediaPlaying = true; }
        @Override public void onPause(GeckoSession session, MediaSession media) { tab.mediaPlaying = false; }
        @Override public void onStop(GeckoSession session, MediaSession media) { tab.mediaPlaying = false; }
        @Override public void onFullscreen(GeckoSession session, MediaSession media, boolean fullscreen, MediaSession.ElementMetadata element) {
            if (element != null && element.width > 0 && element.height > 0 && element.width <= 16384 && element.height <= 16384) {
                tab.videoWidth = (int) element.width; tab.videoHeight = (int) element.height;
            }
        }
    }

    private void reportBlockerFailure(Throwable error) {
        if (error != null) {
            Log.e("AniWorld", "Could not enable the built-in content filter", error);
        }
        Toast.makeText(this, R.string.ubo_unavailable, Toast.LENGTH_LONG).show();
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (playerTools != null && playerTools.onMediaKey(event)) return true;
        int key = event.getKeyCode();
        boolean down = event.getAction() == KeyEvent.ACTION_DOWN;
        if (key == KeyEvent.KEYCODE_MENU) {
            if (mobileLayout) {
                return true;
            }
            if (down && event.getRepeatCount() == 0) {
                pointer.stopMotion();
                showMenu();
            }
            return true;
        }
        if (mobileLayout) {
            return super.dispatchKeyEvent(event);
        }
        String direction = directionFor(key);
        boolean select = key == KeyEvent.KEYCODE_DPAD_CENTER
                || key == KeyEvent.KEYCODE_ENTER || key == KeyEvent.KEYCODE_NUMPAD_ENTER;
        if (direction != null) {
            pointer.onDirectionKey(direction, down, event.getRepeatCount());
            return true;
        }
        if (select) {
            if (down && event.getRepeatCount() == 0) {
                pointer.click();
            }
            return true;
        }
        return super.dispatchKeyEvent(event);
    }

    private void call(Tab tab, String command, String argument, GeckoPageBridge.Callback response) {
        if (tab.bridge == null) {
            response.onResult(null);
        } else {
            tab.bridge.call(command, argument, response);
        }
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

    private boolean clearFullscreen() {
        if (current == null || !current.fullscreen) {
            return false;
        }
        current.session.exitFullScreen();
        inputGeneration++;
        return true;
    }

    private void layoutFullscreen(Tab tab) {
        hideSystemBars();
        browser.requestLayout();
        browser.postOnAnimation(() -> {
            if (isCurrent(tab)) {
                root.requestApplyInsets();
                root.requestLayout();
                browser.requestLayout();
            }
        });
    }

    @Override
    // Phone gestures use the OnBackInvokedCallback registered in onCreate. TV uses this entry point.
    @SuppressLint("GestureBackNavigation")
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        pointer.stopMotion();
        if (clearFullscreen()) {
            return;
        }
        Tab tab = current;
        if (tab == null || tab.failed) {
            backInHistory(tab);
            return;
        }
        int generation = inputGeneration;
        call(tab, "dismiss", null, handled -> {
            if (isCurrent(tab) && generation == inputGeneration && !tab.failed
                    && !tab.fullscreen && !Boolean.TRUE.equals(handled)) {
                backInHistory(tab);
            }
        });
    }

    private void backInHistory(Tab tab) {
        if (tab != null && tab.canGoBack && tab.session.isOpen()) {
            inputGeneration++;
            tab.session.goBack();
        } else if (tab != null && tab.opener != null) {
            closeTab(tab);
        } else if (mobileLayout) {
            finish();
        } else {
            super.onBackPressed();
        }
    }

    private void openInBrowser(String url) {
        if (isHttp(url) && !SiteContentFilter.blocks(url)) {
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            intent.addCategory(Intent.CATEGORY_BROWSABLE);
            try {
                startActivity(intent);
                return;
            } catch (ActivityNotFoundException ignored) {
                // A TV without a system browser can still use the in-app view.
            }
        }
        Toast.makeText(this, R.string.browser_unavailable, Toast.LENGTH_SHORT).show();
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        Tab tab = current;
        GeckoSession.SessionState sessionState = tab == null ? restoredState : tab.state;
        if (sessionState != null) {
            outState.putParcelable(BROWSER_STATE, sessionState);
        }
        super.onSaveInstanceState(outState);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        if (!prompts.onActivityResult(requestCode, resultCode, data)) {
            super.onActivityResult(requestCode, resultCode, data);
        }
    }

    @Override
    protected void onPause() {
        if (updates != null) updates.pause();
        pointer.stopMotion();
        super.onPause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (updates != null) updates.resume();
        if (mobileLayout && root != null) root.postDelayed(() -> {
            if (alive() && current != null && current.bridge != null) current.bridge.requestLanguage();
        }, 500);
    }

    @Override
    protected void onStop() {
        if (mobileLayout && !inPictureInPicture()) controlMedia("pauseAll");
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        destroyed = true;
        if (updates != null) updates.close();
        if (playerTools != null) playerTools.close();
        if (clearMobileBack != null) {
            clearMobileBack.run();
        }
        prompts.close();
        browser.releaseSession();
        current = null;
        for (Tab tab : tabs) {
            if (tab.bridge != null) {
                tab.bridge.close();
            }
            tab.session.close();
        }
        tabs.clear();
        super.onDestroy();
    }

    private static boolean isHttp(String url) {
        if (url == null) {
            return false;
        }
        String scheme = Uri.parse(url).getScheme();
        return "https".equalsIgnoreCase(scheme) || "http".equalsIgnoreCase(scheme);
    }

    private static boolean canNavigate(String url) {
        if (url == null) {
            return true;
        }
        return !SiteContentFilter.blocks(url) && (isHttp(url) || "about:blank".equals(url)
                || "moz-extension".equalsIgnoreCase(Uri.parse(url).getScheme()));
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private static final class Tab {
        final GeckoSession session = new GeckoSession();
        final Tab opener;
        GeckoPageBridge bridge;
        GeckoSession.SessionState state;
        String url = HOME;
        String language;
        boolean pending;
        boolean canGoBack;
        MediaSession media;
        boolean mediaPlaying;
        int videoWidth = 16, videoHeight = 9;
        boolean fullscreen;
        boolean failed;
        boolean startedWebPage;

        Tab(Tab opener) {
            this.opener = opener;
            pending = opener != null;
        }
    }

    private final class Navigation implements GeckoSession.NavigationDelegate {
        private final Tab tab;

        Navigation(Tab tab) {
            this.tab = tab;
        }

        @Override
        public GeckoResult<AllowOrDeny> onLoadRequest(GeckoSession session, LoadRequest request) {
            if (!canNavigate(request.uri)
                    || (request.target == TARGET_WINDOW_NEW && !request.hasUserGesture)) {
                return GeckoResult.deny();
            }
            if (mobileLayout && request.target != TARGET_WINDOW_NEW) {
                Uri uri = Uri.parse(request.uri);
                if ("https".equalsIgnoreCase(uri.getScheme())
                        && ("aniworld.to".equalsIgnoreCase(uri.getHost())
                        || "www.aniworld.to".equalsIgnoreCase(uri.getHost()))) {
                    String path = uri.getPath();
                    String language = "/locale/en".equals(path) || "/locale/en/".equals(path) ? "en"
                            : "/locale/de".equals(path) || "/locale/de/".equals(path) ? "de" : null;
                    if (language != null) {
                        tab.language = language;
                        if (isCurrent(tab)) updateNavigationLanguage(language);
                    }
                }
            }
            return null;
        }

        @Override
        public GeckoResult<GeckoSession> onNewSession(GeckoSession session, String uri) {
            if (!isCurrent(tab) || tabs.size() >= MAX_TABS || !canNavigate(uri)) {
                return null;
            }
            clearFullscreen();
            return GeckoResult.fromValue(createTab(tab).session);
        }

        @Override
        public GeckoResult<AllowOrDeny> onSubframeLoadRequest(
                GeckoSession session, LoadRequest request) {
            return SiteContentFilter.blocks(request.uri) ? GeckoResult.deny() : null;
        }

        @Override
        public void onLocationChange(GeckoSession session, String url,
                List<GeckoSession.PermissionDelegate.ContentPermission> permissions, Boolean hasGesture) {
            if (isHttp(url)) {
                tab.url = url;
            }
            if (tab.pending && url != null && !"about:blank".equals(url) && tabs.contains(tab)) {
                if (isCurrent(tab.opener) && session.isOpen()) {
                    showTab(tab);
                } else {
                    closeTab(tab);
                }
            }
        }

        @Override
        public void onCanGoBack(GeckoSession session, boolean canGoBack) {
            tab.canGoBack = canGoBack;
        }

        @Override
        public GeckoResult<String> onLoadError(GeckoSession session, String uri, WebRequestError error) {
            if (tab.pending && tabs.contains(tab)) {
                closeTab(tab);
            }
            return null;
        }
    }

    private final class Content implements GeckoSession.ContentDelegate {
        private final Tab tab;

        Content(Tab tab) {
            this.tab = tab;
        }

        @Override
        public void onFirstContentfulPaint(GeckoSession session) {
            if (isCurrent(tab) && tab.startedWebPage && !tab.failed) {
                startup.finish(true);
            }
        }

        @Override
        public void onFullScreen(GeckoSession session, boolean fullscreen) {
            tab.fullscreen = fullscreen;
            if (isCurrent(tab)) {
                inputGeneration++;
                layoutFullscreen(tab);
            }
        }

        @Override
        public void onCloseRequest(GeckoSession session) {
            if (tab.opener != null) {
                closeTab(tab);
            }
        }

        @Override
        public void onCrash(GeckoSession session) {
            tab.failed = true;
            tab.fullscreen = false;
            if (tab.pending) {
                closeTab(tab);
            } else if (isCurrent(tab)) {
                updateErrorPanel();
            }
        }

        @Override
        public void onExternalResponse(GeckoSession session, WebResponse response) {
            if (isCurrent(tab)) {
                openInBrowser(response.uri);
            }
        }
    }

    private final class Progress implements GeckoSession.ProgressDelegate {
        private final Tab tab;

        Progress(Tab tab) {
            this.tab = tab;
        }

        @Override
        public void onPageStart(GeckoSession session, String url) {
            tab.startedWebPage = isHttp(url);
            if (tab.startedWebPage) {
                tab.url = url;
            }
            tab.failed = false;
            if (isCurrent(tab)) {
                inputGeneration++;
                updateErrorPanel();
            }
        }

        @Override
        public void onPageStop(GeckoSession session, boolean success) {
            tab.failed = !success;
            if (isCurrent(tab)) {
                updateErrorPanel();
                if (success && tab.startedWebPage) {
                    startup.finish(true);
                    if (mobileLayout && tab.bridge != null) tab.bridge.requestLanguage();
                }
            }
        }

        @Override
        public void onSessionStateChange(GeckoSession session, GeckoSession.SessionState state) {
            tab.state = state;
        }
    }
}
