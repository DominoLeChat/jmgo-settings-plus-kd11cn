package org.settingsplus.extra;

import android.accessibilityservice.AccessibilityService;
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

/** Small volume indicator drawn by the accessibility service (no overlay permission needed). */
final class VolumeOsd {
    private VolumeOsd() { }

    private static final int TYPE_ACCESSIBILITY_OVERLAY = 2032;
    private static final Handler UI = new Handler(Looper.getMainLooper());
    private static View view;
    private static TextView text;
    private static ProgressBar bar;
    private static final Runnable HIDE = new Runnable() { public void run() { hide(); } };

    static void show(final AccessibilityService s, final int level, final int max) {
        UI.post(new Runnable() { public void run() {
            try {
                if (view == null) create(s);
                text.setText("Volume  " + level);
                bar.setMax(max); bar.setProgress(level);
                UI.removeCallbacks(HIDE);
                UI.postDelayed(HIDE, 2000);
            } catch (Throwable t) { android.util.Log.w(FineVolume.TAG, "OSD: " + t); }
        } });
    }

    private static void create(AccessibilityService s) {
        LinearLayout box = new LinearLayout(s);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (16 * s.getResources().getDisplayMetrics().density);
        box.setPadding(pad, pad / 2, pad, pad / 2);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xCC202124); bg.setCornerRadius(pad);
        box.setBackground(bg);
        text = new TextView(s);
        text.setTextColor(0xFFFFFFFF); text.setTextSize(18);
        bar = new ProgressBar(s, null, android.R.attr.progressBarStyleHorizontal);
        box.addView(text);
        box.addView(bar, new LinearLayout.LayoutParams((int) (220 * s.getResources().getDisplayMetrics().density), LinearLayout.LayoutParams.WRAP_CONTENT));
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT, TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE, PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.END;
        lp.x = pad * 2; lp.y = pad * 2;
        ((WindowManager) s.getSystemService(AccessibilityService.WINDOW_SERVICE)).addView(box, lp);
        view = box;
        windowManager = (WindowManager) s.getSystemService(AccessibilityService.WINDOW_SERVICE);
    }

    private static WindowManager windowManager;

    static void hide() {
        if (view != null && windowManager != null) {
            try { windowManager.removeView(view); } catch (Throwable ignored) { }
        }
        view = null; text = null; bar = null;
    }
}
