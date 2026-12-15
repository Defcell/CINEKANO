package de.aniworld.tv;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.Build;
import android.view.View;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.widget.FrameLayout;

final class StartupScreen extends FrameLayout {
    private static final int BACKGROUND = 0xff192332;

    private final Artwork artwork;
    private final ValueAnimator logoPulse;
    private boolean finished;
    private Runnable firstFrameAction;
    private final Runnable dispatchFirstFrame = () -> {
        Runnable action = firstFrameAction;
        firstFrameAction = null;
        if (action != null && getVisibility() == VISIBLE && isAttachedToWindow()) {
            action.run();
        }
    };
    private boolean firstFrameDrawn;
    private boolean callbackRegistered;
    private boolean fading;

    StartupScreen(Context context) {
        super(context);
        setBackgroundColor(BACKGROUND);
        setClickable(true);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
        setContentDescription(context.getString(R.string.startup_loading));

        artwork = new Artwork(context);
        addView(artwork, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        logoPulse = ValueAnimator.ofFloat(0f, 1f);
        logoPulse.setDuration(1100);
        logoPulse.setRepeatCount(ValueAnimator.INFINITE);
        logoPulse.setRepeatMode(ValueAnimator.REVERSE);
        logoPulse.setInterpolator(new AccelerateDecelerateInterpolator());
        logoPulse.addUpdateListener(animation -> {
            float progress = (float) animation.getAnimatedValue();
            float scale = .98f + .04f * progress;
            artwork.setScaleX(scale);
            artwork.setScaleY(scale);
            artwork.setAlpha(.82f + .18f * progress);
        });
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        updateLogoAnimation();
    }

    @Override
    protected void onVisibilityChanged(View changedView, int visibility) {
        super.onVisibilityChanged(changedView, visibility);
        updateLogoAnimation();
    }

    @Override
    protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        updateLogoAnimation();
    }

    private void updateLogoAnimation() {
        if (logoPulse == null) {
            return;
        }
        if (!finished && isAttachedToWindow() && isShown()
                && getWindowVisibility() == VISIBLE && animationsEnabled()) {
            if (!logoPulse.isStarted()) {
                logoPulse.start();
            }
        } else {
            stopLogoAnimation();
        }
    }

    private void stopLogoAnimation() {
        if (logoPulse == null) {
            return;
        }
        logoPulse.cancel();
    }

    void afterFirstFrame(Runnable action) {
        if (callbackRegistered || fading || getVisibility() != VISIBLE) {
            return;
        }
        callbackRegistered = true;
        firstFrameAction = action;
        if (firstFrameDrawn) {
            post(dispatchFirstFrame);
        }
    }

    @Override
    protected void dispatchDraw(Canvas canvas) {
        super.dispatchDraw(canvas);
        if (!firstFrameDrawn) {
            firstFrameDrawn = true;
            if (firstFrameAction != null) {
                post(dispatchFirstFrame);
            }
        }
    }

    void finish(boolean animate) {
        if (getVisibility() != VISIBLE) {
            return;
        }

        finished = true;
        stopLogoAnimation();
        cancelFirstFrameAction();
        setClickable(false);
        if (!animate || !isShown() || !animationsEnabled()) {
            animate().cancel();
            hide();
        } else if (!fading) {
            fading = true;
            animate().alpha(0f).setDuration(180).withEndAction(this::hide).start();
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        stopLogoAnimation();
        cancelFirstFrameAction();
        if (fading) {
            animate().cancel();
            hide();
        }
        super.onDetachedFromWindow();
    }

    private void cancelFirstFrameAction() {
        removeCallbacks(dispatchFirstFrame);
        firstFrameAction = null;
    }

    private void hide() {
        setVisibility(GONE);
        setAlpha(1f);
        fading = false;
    }

    private static boolean animationsEnabled() {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.O || ValueAnimator.areAnimatorsEnabled();
    }

    private static final class Artwork extends View {
        private final Bitmap image;
        private final RectF bounds = new RectF();
        private final Paint imagePaint = new Paint(Paint.FILTER_BITMAP_FLAG);
        private final Paint edgePaint = new Paint();

        Artwork(Context context) {
            super(context);
            image = BitmapFactory.decodeResource(getResources(), R.drawable.startup_artwork);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        @Override
        protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
            super.onSizeChanged(width, height, oldWidth, oldHeight);
            if (image == null || width == 0 || height == 0) {
                bounds.setEmpty();
                return;
            }

            float scale = Math.min(width * .86f / image.getWidth(),
                    height * .88f / image.getHeight());
            float imageWidth = image.getWidth() * scale;
            float imageHeight = image.getHeight() * scale;
            float left = (width - imageWidth) / 2f;
            float top = (height - imageHeight) / 2f;
            bounds.set(left, top, left + imageWidth, top + imageHeight);
            int transparent = BACKGROUND & 0x00ffffff;
            edgePaint.setShader(new LinearGradient(0f, top, 0f, bounds.bottom,
                    new int[]{BACKGROUND, transparent, transparent, BACKGROUND},
                    new float[]{0f, .20f, .80f, 1f}, Shader.TileMode.CLAMP));
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            if (!bounds.isEmpty()) {
                canvas.drawBitmap(image, null, bounds, imagePaint);
                canvas.drawRect(bounds, edgePaint);
            }
        }
    }
}
