package org.settingsplus.extra;

import android.accessibilityservice.AccessibilityService;
import android.content.Context;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

/**
 * Small on-screen indicator (volume, brightness, iris, input...). Drawn by the remote-keys accessibility
 * service when it runs (no overlay permission needed); a toast otherwise.
 */
public final class Osd {
    private Osd() { }

    private static final int TYPE_ACCESSIBILITY_OVERLAY = 2032;
    private static final Handler UI = new Handler(Looper.getMainLooper());
    private static AccessibilityService service;
    private static WindowManager windowManager;
    private static View view;
    private static TextView text;
    private static ProgressBar bar;
    private static final Runnable HIDE = new Runnable() { public void run() { hide(); } };

    /** Called by the accessibility service when it connects / is destroyed. */
    public static void attach(AccessibilityService s) { service = s; }
    public static void detach() { UI.post(HIDE); service = null; }

    /** Shows {@code label}; with {@code max > 0} also a bar at {@code value / max}. */
    public static void show(final Context c, final String label, final int value, final int max) {
        UI.post(new Runnable() { public void run() {
            AccessibilityService s = service;
            if (s == null) { Toast.makeText(c.getApplicationContext(), label, Toast.LENGTH_SHORT).show(); return; }
            try {
                if (view == null) create(s);
                text.setText(label);
                bar.setVisibility(max > 0 ? View.VISIBLE : View.GONE);
                if (max > 0) { bar.setMax(max); bar.setProgress(Math.max(0, Math.min(max, value))); }
                UI.removeCallbacks(HIDE);
                UI.postDelayed(HIDE, 2000);
            } catch (Throwable t) {
                android.util.Log.w("SettingsPlus.osd", "overlay: " + t);
                Toast.makeText(c.getApplicationContext(), label, Toast.LENGTH_SHORT).show();
            }
        } });
    }

    public static void message(Context c, String label) { show(c, label, 0, 0); }

    private static void create(AccessibilityService s) {
        float d = s.getResources().getDisplayMetrics().density;
        int pad = (int) (16 * d);
        LinearLayout box = new LinearLayout(s);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(pad, pad / 2, pad, pad / 2);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xCC202124); bg.setCornerRadius(pad);
        box.setBackground(bg);
        text = new TextView(s);
        text.setTextColor(0xFFFFFFFF); text.setTextSize(18);
        bar = new ProgressBar(s, null, android.R.attr.progressBarStyleHorizontal);
        box.addView(text);
        box.addView(bar, new LinearLayout.LayoutParams((int) (220 * d), LinearLayout.LayoutParams.WRAP_CONTENT));
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT, TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE, PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.END;
        lp.x = pad * 2; lp.y = pad * 2;
        windowManager = (WindowManager) s.getSystemService(Context.WINDOW_SERVICE);
        windowManager.addView(box, lp);
        view = box;
    }

    static void hide() {
        if (view != null && windowManager != null) {
            try { windowManager.removeView(view); } catch (Throwable ignored) { }
        }
        view = null; text = null; bar = null;
    }
}
