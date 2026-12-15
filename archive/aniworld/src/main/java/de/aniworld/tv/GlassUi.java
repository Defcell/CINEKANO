package de.aniworld.tv;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.*;
import android.view.*;
import android.widget.*;

/** AniWorld update dialog surfaces and accessible buttons. */
final class GlassUi {
    static final int ACCENT = 0xff637cf9;
    static final int TEXT = 0xfff5f7ff;
    static final int MUTED = 0xffbac6e0;
    static final int DOWNLOAD = 3;
    private GlassUi() {}
    static int dp(Context c, float n) { return Math.round(n * c.getResources().getDisplayMetrics().density); }
    static final class Panel extends FrameLayout {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private int tint = 0xa420252a;
        Panel(Context context) {
            super(context); setWillNotDraw(false); setElevation(dp(context, 12));
            setOutlineProvider(new ViewOutlineProvider() {
                @Override public void getOutline(View view, Outline outline) {
                    outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), dp(context, 28));
                }
            });
            setClipToOutline(true);
        }
        void setTint(int value) { tint = value; invalidate(); }
        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float radius = dp(getContext(), 28), inset = dp(getContext(), 1) / 2f;
            rect.set(inset, inset, getWidth() - inset, getHeight() - inset);
            paint.setStyle(Paint.Style.FILL); paint.setShader(null); paint.setColor(tint);
            canvas.drawRoundRect(rect, radius, radius, paint);
            paint.setShader(new LinearGradient(0, 0, getWidth(), getHeight(),
                    new int[]{0x2affffff, 0x06ffffff, 0x12637cf9}, null, Shader.TileMode.CLAMP));
            canvas.drawRoundRect(rect, radius, radius, paint);
            paint.setShader(new LinearGradient(0, 0, 0, getHeight(),
                    new int[]{0x88ffffff, 0x16ffffff, 0x48ffffff}, null, Shader.TileMode.CLAMP));
            paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(dp(getContext(), 1));
            canvas.drawRoundRect(rect, radius, radius, paint);
            paint.setShader(null); paint.setStyle(Paint.Style.FILL);
        }
    }
    static TextView text(Context c, String value, int size, int color, boolean bold) {
        TextView t = new TextView(c); t.setText(value); t.setTextSize(size); t.setTextColor(color);
        t.setTypeface(Typeface.create(bold ? "sans-serif-medium" : "sans-serif", bold ? Typeface.BOLD : Typeface.NORMAL));
        t.setLineSpacing(dp(c, 2), 1.05f); return t;
    }
    static Drawable background(Context c, boolean primary) {
        StateListDrawable states = new StateListDrawable();
        GradientDrawable focus = rounded(c, primary ? 0xf0637cf9 : 0x70495fba, 18);
        focus.setStroke(dp(c, 2), 0xffd0d9ff);
        states.addState(new int[]{android.R.attr.state_focused}, focus);
        states.addState(new int[]{android.R.attr.state_pressed}, rounded(c, 0xc0637cf9, 18));
        GradientDrawable normal = rounded(c, primary ? 0xe6637cf9 : 0x23637cf9, 18);
        normal.setStroke(dp(c, 1), primary ? 0x668fa2ff : 0x308fa2ff);
        states.addState(new int[0], normal); return states;
    }
    static GradientDrawable rounded(Context c, int color, int radius) {
        GradientDrawable d = new GradientDrawable(); d.setColor(color); d.setCornerRadius(dp(c, radius)); return d;
    }
    static TextView button(Context c, String label, boolean primary, Runnable click) {
        TextView b = text(c, label, 15, TEXT, true); b.setGravity(Gravity.CENTER);
        b.setPadding(dp(c, 18), dp(c, 14), dp(c, 18), dp(c, 14)); b.setMinHeight(dp(c, 50));
        b.setBackground(background(c, primary)); b.setFocusable(true); b.setClickable(true);
        b.setOnClickListener(v -> click.run()); return b;
    }
    static Drawable glyph(int kind) { return new Icon(kind); }
    private static final class Icon extends Drawable {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int kind;
        Icon(int kind) { this.kind = kind; paint.setColor(TEXT); paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(1.9f); paint.setStrokeCap(Paint.Cap.ROUND); paint.setStrokeJoin(Paint.Join.ROUND); }
        @Override public void draw(Canvas canvas) {
            Rect b = getBounds(); canvas.save(); canvas.translate(b.left, b.top); canvas.scale(b.width()/24f,b.height()/24f);
            Path p = new Path();
            p.moveTo(12,3);p.lineTo(12,15);p.moveTo(7,10);p.lineTo(12,15);p.lineTo(17,10);
            p.moveTo(5,17);p.lineTo(5,21);p.lineTo(19,21);p.lineTo(19,17);
            canvas.drawPath(p,paint);canvas.restore();
        }
        @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); invalidateSelf(); }
        @Override public void setColorFilter(ColorFilter filter) { paint.setColorFilter(filter); invalidateSelf(); }
        @Override public int getIntrinsicWidth() { return 24; }
        @Override public int getIntrinsicHeight() { return 24; }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
}
