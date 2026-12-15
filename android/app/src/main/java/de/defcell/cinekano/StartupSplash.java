package de.defcell.cinekano;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import com.airbnb.lottie.LottieAnimationView;

/** Plays the bundled, device-specific intro once while the home data loads. */
final class StartupSplash {
    private final FrameLayout overlay;
    private final LottieAnimationView logo;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final boolean reducedMotion;
    private boolean ready, ended, paused, closed;

    StartupSplash(Activity activity) {
        reducedMotion = Settings.Global.getFloat(activity.getContentResolver(),
            Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0;
        overlay = new FrameLayout(activity);
        overlay.setBackgroundColor(android.graphics.Color.BLACK);
        overlay.setClickable(true);
        overlay.setFocusable(true);
        overlay.setContentDescription("CINEKANO");
        logo = new LottieAnimationView(activity);
        logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        logo.setImageResource(R.drawable.brand_wordmark);
        overlay.addView(logo, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));
        ((ViewGroup) activity.getWindow().getDecorView()).addView(overlay,
            new FrameLayout.LayoutParams(-1, -1));
        overlay.requestFocus();

        logo.setFailureListener(ignored -> {
            logo.setImageResource(R.drawable.brand_wordmark);
            animationFinished();
        });
        logo.addAnimatorListener(new android.animation.AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(android.animation.Animator animation) {
                animationFinished();
            }
        });
        logo.addLottieOnCompositionLoadedListener(composition -> {
            if (reducedMotion) {
                logo.setProgress(1f);
                animationFinished();
            } else if (!paused) {
                logo.playAnimation();
            }
        });
        logo.setRepeatCount(0);
        logo.setAnimation("brand/intro.json");
        main.postDelayed(() -> { ended = true; ready(); finishIfReady(); }, 12000);
    }

    private void animationFinished() { ended = true; finishIfReady(); }
    void ready() { ready = true; finishIfReady(); }
    private void finishIfReady() {
        if (closed || paused || !ready || !ended) return;
        if (reducedMotion) close();
        else overlay.animate().alpha(0f).setDuration(350).withEndAction(this::close).start();
    }
    void pause() { paused = true; logo.pauseAnimation(); }
    void resume() {
        paused = false;
        if (!reducedMotion && !ended && logo.getComposition() != null) logo.resumeAnimation();
        finishIfReady();
    }
    void close() {
        if (closed) return;
        closed = true;
        main.removeCallbacksAndMessages(null);
        logo.removeAllAnimatorListeners();
        logo.cancelAnimation();
        overlay.animate().cancel();
        if (overlay.getParent() instanceof ViewGroup parent) parent.removeView(overlay);
    }
}
