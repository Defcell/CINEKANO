package de.aniworld.tv;

import android.app.Activity;
import android.app.Dialog;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Build;
import android.text.TextUtils;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

final class TvSettingsDialog {
    static final int TOGGLE_AD_BLOCK = 0;
    static final int HOME = 2;
    static final int RELOAD = 3;
    static final int OPEN_BROWSER = 4;
    static final int CHECK_UPDATES = 5;
    static final int PLAYER = 6;

    private static final int FOREGROUND = 0xfff0f5ff;
    private static final int SECONDARY = 0xffb8c5d9;
    private static final int ACCENT = 0xff86dcfc;
    private static final int STROKE = 0xff34435a;

    @FunctionalInterface
    interface ActionListener {
        void onAction(int action);
    }

    @FunctionalInterface
    interface SpeedListener {
        void onSpeedSelected(RemotePointer.Speed speed);
    }

    private final Activity activity;
    private final Dialog dialog;
    private final ActionListener listener;
    private final SpeedListener speedListener;
    private final String host;
    private final boolean adBlockEnabled;
    private final int adBlockLabel;
    private RemotePointer.Speed currentSpeed;
    private boolean choosingSpeed;

    static void show(Activity activity, String host, boolean adBlockEnabled,
            RemotePointer.Speed currentSpeed, ActionListener listener, SpeedListener speedListener) {
        show(activity, host, adBlockEnabled, R.string.settings_ad_block, currentSpeed,
                listener, speedListener);
    }

    static void show(Activity activity, String host, boolean adBlockEnabled,
            int adBlockLabel, RemotePointer.Speed currentSpeed, ActionListener listener,
            SpeedListener speedListener) {
        new TvSettingsDialog(activity, host, adBlockEnabled, adBlockLabel,
                currentSpeed, listener, speedListener).showSettings(false);
    }

    static void showWithFixedFilter(Activity activity, String host,
            RemotePointer.Speed currentSpeed, ActionListener listener, SpeedListener speedListener) {
        new TvSettingsDialog(activity, host, true, 0, currentSpeed, listener, speedListener)
                .showSettings(false);
    }

    private TvSettingsDialog(Activity activity, String host, boolean adBlockEnabled,
            int adBlockLabel, RemotePointer.Speed currentSpeed,
            ActionListener listener, SpeedListener speedListener) {
        this.activity = activity;
        this.host = host;
        this.adBlockEnabled = adBlockEnabled;
        this.adBlockLabel = adBlockLabel;
        this.currentSpeed = currentSpeed;
        this.listener = listener;
        this.speedListener = speedListener;
        dialog = new Dialog(activity, android.R.style.Theme_Material_Dialog_NoActionBar);
        dialog.setCanceledOnTouchOutside(true);
        dialog.setOnKeyListener((ignored, key, event) -> onMenuKey(key, event));
    }

    private void showSettings(boolean focusSpeed) {
        choosingSpeed = false;
        LinearLayout panel = panel(R.string.settings_title);
        if (host != null && !host.isEmpty()) {
            TextView subtitle = new TextView(activity);
            subtitle.setText(host);
            subtitle.setTextSize(15);
            subtitle.setTextColor(SECONDARY);
            subtitle.setSingleLine(true);
            subtitle.setEllipsize(TextUtils.TruncateAt.END);
            subtitle.setPadding(dp(10), dp(3), dp(10), 0);
            panel.addView(subtitle);
        }

        Switch adBlock = adBlockLabel == 0 ? null
                : toggle(adBlockLabel, adBlockEnabled, TOGGLE_AD_BLOCK);
        Button speed = button(activity.getString(R.string.settings_pointer_speed_summary,
                activity.getString(speedLabel(currentSpeed))), this::showSpeedChoices);
        Button player = action(R.string.player_tools, PLAYER);
        Button home = action(R.string.home, HOME);
        Button reload = action(R.string.reload, RELOAD);
        Button browser = action(R.string.open_in_browser, OPEN_BROWSER);
        Button updates = action(R.string.check_updates, CHECK_UPDATES);
        if (adBlock != null) {
            addRow(panel, adBlock, 16);
        }
        addRow(panel, speed, adBlock == null ? 16 : 6);
        addRow(panel, player, 6);
        addDivider(panel);
        addRow(panel, home, 0);
        addRow(panel, reload, 6);
        addRow(panel, browser, 6);
        addRow(panel, updates, 6);
        if (adBlock == null) {
            connectFocus(speed, player, home, reload, browser, updates);
        } else {
            connectFocus(adBlock, speed, player, home, reload, browser, updates);
        }
        showPanel(panel, focusSpeed || adBlock == null ? speed : adBlock);
    }

    private void showSpeedChoices() {
        choosingSpeed = true;
        LinearLayout panel = panel(R.string.settings_pointer_speed);
        RemotePointer.Speed[] speeds = RemotePointer.Speed.values();
        RadioButton[] choices = new RadioButton[speeds.length];
        RadioButton selected = null;
        int[][] states = {new int[]{android.R.attr.state_checked}, new int[0]};
        ColorStateList colors = new ColorStateList(states, new int[]{ACCENT, SECONDARY});
        for (int index = 0; index < speeds.length; index++) {
            RemotePointer.Speed speed = speeds[index];
            RadioButton choice = new RadioButton(activity);
            choice.setText(speedLabel(speed));
            choice.setButtonTintList(colors);
            boolean isCurrent = speed == currentSpeed;
            choice.setChecked(isCurrent);
            styleRow(choice, () -> {
                currentSpeed = speed;
                speedListener.onSpeedSelected(speed);
                showSettings(true);
            });
            addRow(panel, choice, index == 0 ? 16 : 6);
            choices[index] = choice;
            if (isCurrent) {
                selected = choice;
            }
        }
        connectFocus(choices);
        showPanel(panel, selected == null ? choices[0] : selected);
    }

    private boolean onMenuKey(int key, KeyEvent event) {
        if (key == KeyEvent.KEYCODE_MENU) {
            if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
                dialog.dismiss();
            }
            return true;
        }
        if (key != KeyEvent.KEYCODE_BACK && key != KeyEvent.KEYCODE_ESCAPE) {
            return false;
        }
        if (event.getAction() == KeyEvent.ACTION_UP && !event.isCanceled()) {
            if (choosingSpeed) {
                showSettings(true);
            } else {
                dialog.dismiss();
            }
        }
        return true;
    }

    private LinearLayout panel(int titleResource) {
        LinearLayout panel = new LinearLayout(activity);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(18), dp(18), dp(18), dp(18));
        TextView title = new TextView(activity);
        title.setText(titleResource);
        title.setTextSize(28);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        title.setTextColor(FOREGROUND);
        title.setPadding(dp(10), 0, dp(10), 0);
        panel.addView(title);
        return panel;
    }

    private void showPanel(LinearLayout panel, View initialFocus) {
        ScrollView scroll = new ScrollView(activity);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setClipToOutline(true);
        GradientDrawable surface = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xff1a2537, 0xff121925});
        surface.setCornerRadius(dp(24));
        surface.setStroke(dp(1), STROKE);
        scroll.setBackground(surface);
        scroll.addView(panel, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        dialog.setContentView(scroll);

        Window window = dialog.getWindow();
        window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        window.setDimAmount(0.65f);
        window.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        WindowManager.LayoutParams params = window.getAttributes();
        params.x = dp(28);
        window.setAttributes(params);
        window.getDecorView().setSystemUiVisibility(
                activity.getWindow().getDecorView().getSystemUiVisibility());

        DisplayMetrics display = activity.getResources().getDisplayMetrics();
        int width = Math.min(dp(452), display.widthPixels - dp(56));
        int maxHeight = display.heightPixels - dp(50);
        scroll.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(maxHeight, View.MeasureSpec.AT_MOST));
        dialog.show();
        window.setLayout(width, scroll.getMeasuredHeight());
        initialFocus.requestFocus();
    }

    private Switch toggle(int label, boolean checked, int action) {
        Switch view = new Switch(activity);
        view.setText(label);
        view.setShowText(false);
        view.setChecked(checked);
        view.setSwitchPadding(dp(12));
        int[][] states = {new int[]{android.R.attr.state_checked}, new int[0]};
        view.setThumbTintList(new ColorStateList(states, new int[]{ACCENT, 0xffc1cee0}));
        view.setTrackTintList(new ColorStateList(states, new int[]{0xff327da1, 0xff40516a}));
        styleRow(view, () -> exitToAction(action));
        return view;
    }

    private Button action(int label, int action) {
        return button(activity.getString(label), () -> exitToAction(action));
    }

    private void exitToAction(int action) {
        dialog.dismiss();
        listener.onAction(action);
    }

    private Button button(CharSequence label, Runnable onClick) {
        Button view = new Button(activity);
        view.setText(label);
        view.setAllCaps(false);
        view.setStateListAnimator(null);
        styleRow(view, onClick);
        return view;
    }

    private static int speedLabel(RemotePointer.Speed speed) {
        return switch (speed) {
            case SLOW -> R.string.settings_pointer_speed_slow;
            case MEDIUM -> R.string.settings_pointer_speed_medium;
            case FAST -> R.string.settings_pointer_speed_fast;
        };
    }

    private void styleRow(TextView view, Runnable onClick) {
        view.setId(View.generateViewId());
        view.setFocusable(true);
        view.setTextColor(FOREGROUND);
        view.setTextSize(18);
        view.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        view.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        view.setSingleLine(true);
        view.setEllipsize(TextUtils.TruncateAt.END);
        view.setBackground(rowBackground());
        view.setPaddingRelative(dp(15), 0, dp(15), 0);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            view.setDefaultFocusHighlightEnabled(false);
        }
        view.setOnClickListener(clicked -> onClick.run());
    }

    private void addRow(LinearLayout panel, View row, int gap) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(52));
        params.topMargin = dp(gap);
        panel.addView(row, params);
    }

    private void addDivider(LinearLayout panel) {
        View divider = new View(activity);
        divider.setBackgroundColor(STROKE);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(1));
        params.setMargins(dp(10), dp(12), dp(10), dp(12));
        panel.addView(divider, params);
    }

    private void connectFocus(View... rows) {
        for (int index = 1; index < rows.length; index++) {
            rows[index - 1].setNextFocusDownId(rows[index].getId());
            rows[index - 1].setNextFocusForwardId(rows[index].getId());
            rows[index].setNextFocusUpId(rows[index - 1].getId());
        }
    }

    private StateListDrawable rowBackground() {
        StateListDrawable background = new StateListDrawable();
        background.addState(new int[]{android.R.attr.state_pressed}, rounded(0xff3d6078, ACCENT));
        background.addState(new int[]{android.R.attr.state_focused}, rounded(0xff273f57, ACCENT));
        background.addState(new int[0], rounded(0xff1c293c, Color.TRANSPARENT));
        return background;
    }

    private GradientDrawable rounded(int fill, int stroke) {
        GradientDrawable background = new GradientDrawable();
        background.setColor(fill);
        background.setCornerRadius(dp(12));
        background.setStroke(dp(2), stroke);
        return background;
    }

    private int dp(int value) {
        return Math.round(value * activity.getResources().getDisplayMetrics().density);
    }
}
