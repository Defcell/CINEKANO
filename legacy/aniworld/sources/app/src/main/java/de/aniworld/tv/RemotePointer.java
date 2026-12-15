package de.aniworld.tv;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.os.SystemClock;
import android.view.InputDevice;
import android.view.MotionEvent;
import android.view.View;

final class RemotePointer extends View {
    private static final float START_SPEED_DP = 140f;
    private static final float MAX_SPEED_DP = 930f;
    private static final int ACCELERATION_MS = 520;
    private static final int TAP_MOTION_MS = 76;
    private static final int MAX_FRAME_MS = 32;
    private static final int EDGE_SCROLL_INTERVAL_MS = 90;
    private static final String SPEED_PREF = "pointerSpeed";

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final View eventTarget;
    private final SharedPreferences preferences;
    private final int radius;
    private final Runnable motionFrame = this::advanceMotion;
    private float x;
    private float y;
    private Speed speed;
    private Direction direction;
    private boolean directionHeld;
    private boolean framePending;
    private int movementMs;
    private long lastFrameMs;
    private long nextScrollMs;

    RemotePointer(Context context, View eventTarget) {
        super(context);
        this.eventTarget = eventTarget;
        preferences = context.getSharedPreferences("tv_settings", Context.MODE_PRIVATE);
        speed = Speed.fromId(preferences.getString(SPEED_PREF, null));
        radius = dp(8);
        setVisibility(GONE);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    boolean isActive() {
        return getVisibility() == VISIBLE;
    }

    void setSpeed(Speed speed) {
        Speed selected = speed == null ? Speed.MEDIUM : speed;
        if (this.speed != selected) {
            this.speed = selected;
            preferences.edit().putString(SPEED_PREF, selected.id()).apply();
        }
    }

    Speed getSpeed() {
        return speed;
    }

    void setActive(boolean enabled) {
        if (enabled == isActive()) {
            return;
        }
        if (!enabled) {
            stopMotion();
            pointerEvent(MotionEvent.ACTION_HOVER_EXIT, 0, 0);
        }
        setVisibility(enabled ? VISIBLE : GONE);
        if (enabled) {
            bringToFront();
            post(() -> {
                if (isActive()) {
                    pointerEvent(MotionEvent.ACTION_HOVER_MOVE, 0, 0);
                }
            });
        }
    }

    void click() {
        tap(x, y);
    }

    void tap(float x, float y) {
        if (eventTarget.getWidth() == 0 || eventTarget.getHeight() == 0) {
            return;
        }
        x = Math.max(0, Math.min(eventTarget.getWidth() - 1, x));
        y = Math.max(0, Math.min(eventTarget.getHeight() - 1, y));
        long time = SystemClock.uptimeMillis();
        touch(time, MotionEvent.ACTION_DOWN, x, y);
        touch(time, MotionEvent.ACTION_UP, x, y);
    }

    private void touch(long start, int action, float x, float y) {
        MotionEvent event = MotionEvent.obtain(start, SystemClock.uptimeMillis(), action, x, y, 0);
        event.setSource(InputDevice.SOURCE_TOUCHSCREEN);
        eventTarget.dispatchTouchEvent(event);
        event.recycle();
    }

    @Override
    protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
        x = withinBounds(oldWidth <= 0 ? width / 2f : x * width / oldWidth, width);
        y = withinBounds(oldHeight <= 0 ? height / 2f : y * height / oldHeight, height);
    }

    void onDirectionKey(String key, boolean down, int repeatCount) {
        Direction requested = Direction.fromKey(key);
        if (!isActive() || requested == null) {
            return;
        }
        if (!down) {
            if (requested == direction) {
                directionHeld = false;
                if (movementMs >= TAP_MOTION_MS) {
                    stopMotion();
                }
            }
            return;
        }
        if (repeatCount != 0 || (directionHeld && direction == requested)) {
            return;
        }

        direction = requested;
        directionHeld = true;
        movementMs = 0;
        lastFrameMs = SystemClock.uptimeMillis();
        nextScrollMs = 0;
        scheduleFrame();
    }

    void stopMotion() {
        direction = null;
        directionHeld = false;
        if (framePending) {
            removeCallbacks(motionFrame);
            framePending = false;
        }
    }

    @Override
    public void onWindowFocusChanged(boolean hasWindowFocus) {
        super.onWindowFocusChanged(hasWindowFocus);
        if (!hasWindowFocus) {
            stopMotion();
        }
    }

    @Override
    protected void onVisibilityChanged(View changedView, int visibility) {
        super.onVisibilityChanged(changedView, visibility);
        if (visibility != VISIBLE) {
            stopMotion();
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        stopMotion();
        super.onDetachedFromWindow();
    }

    private void scheduleFrame() {
        if (!framePending) {
            framePending = true;
            postOnAnimation(motionFrame);
        }
    }

    private void advanceMotion() {
        framePending = false;
        if (direction == null || !isActive() || !hasWindowFocus()) {
            stopMotion();
            return;
        }

        long now = SystemClock.uptimeMillis();
        int elapsedMs = (int) Math.min(MAX_FRAME_MS, now - lastFrameMs);
        lastFrameMs = now;
        if (!directionHeld) {
            elapsedMs = Math.min(elapsedMs, TAP_MOTION_MS - movementMs);
        }
        movementMs += elapsedMs;
        float progress = Math.min(1f, (float) movementMs / ACCELERATION_MS);
        float speedDp = START_SPEED_DP + (MAX_SPEED_DP - START_SPEED_DP) * progress * progress;
        float step = speedDp * speed.multiplier * getResources().getDisplayMetrics().density
                * elapsedMs / 1000f;
        float oldX = x;
        float oldY = y;
        x = withinBounds(x + direction.horizontal * step, getWidth());
        y = withinBounds(y + direction.vertical * step, getHeight());
        if (x != oldX || y != oldY) {
            pointerEvent(MotionEvent.ACTION_HOVER_MOVE, 0, 0);
            invalidate();
        } else if (elapsedMs > 0 && now >= nextScrollMs && (directionHeld || nextScrollMs == 0)) {
            nextScrollMs = now + EDGE_SCROLL_INTERVAL_MS;
            pointerEvent(MotionEvent.ACTION_SCROLL, 3 * direction.horizontal, -3 * direction.vertical);
        }

        if (directionHeld || movementMs < TAP_MOTION_MS) {
            scheduleFrame();
        } else {
            stopMotion();
        }
    }

    private float withinBounds(float position, int extent) {
        float margin = Math.min(radius, extent / 2f);
        return Math.max(margin, Math.min(extent - margin, position));
    }

    private void pointerEvent(int action, float horizontal, float vertical) {
        MotionEvent.PointerProperties pointer = new MotionEvent.PointerProperties();
        pointer.id = 0;
        pointer.toolType = MotionEvent.TOOL_TYPE_MOUSE;
        MotionEvent.PointerCoords position = new MotionEvent.PointerCoords();
        position.x = x;
        position.y = y;
        position.setAxisValue(MotionEvent.AXIS_HSCROLL, horizontal);
        position.setAxisValue(MotionEvent.AXIS_VSCROLL, vertical);
        long time = SystemClock.uptimeMillis();
        MotionEvent event = MotionEvent.obtain(time, time, action, 1,
                new MotionEvent.PointerProperties[]{pointer},
                new MotionEvent.PointerCoords[]{position},
                0, 0, 1, 1, 0, 0, InputDevice.SOURCE_MOUSE, 0);
        eventTarget.dispatchGenericMotionEvent(event);
        event.recycle();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        paint.setColor(Color.BLACK);
        canvas.drawCircle(x, y, radius + dp(2), paint);
        paint.setColor(Color.WHITE);
        canvas.drawCircle(x, y, radius, paint);
        paint.setColor(0xff1683a6);
        canvas.drawCircle(x, y, radius - dp(3), paint);
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    enum Speed {
        SLOW("slow", 0.62f), MEDIUM("medium", 1f), FAST("fast", 1.45f);

        private final String id;
        private final float multiplier;

        Speed(String id, float multiplier) {
            this.id = id;
            this.multiplier = multiplier;
        }

        String id() {
            return id;
        }

        static Speed fromId(String id) {
            for (Speed speed : values()) {
                if (speed.id.equals(id)) {
                    return speed;
                }
            }
            return MEDIUM;
        }
    }

    private enum Direction {
        UP(0, -1), DOWN(0, 1), LEFT(-1, 0), RIGHT(1, 0);

        final int horizontal;
        final int vertical;

        Direction(int horizontal, int vertical) {
            this.horizontal = horizontal;
            this.vertical = vertical;
        }

        static Direction fromKey(String key) {
            switch (key) {
                case "up": return UP;
                case "down": return DOWN;
                case "left": return LEFT;
                case "right": return RIGHT;
                default: return null;
            }
        }
    }
}
