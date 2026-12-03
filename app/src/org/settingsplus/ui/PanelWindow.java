package org.settingsplus.ui;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.PixelFormat;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.WindowManager;

/**
 * Shows the Settings+ panel in an overlay window, on top of the app or video in front, which keeps
 * running underneath. Needs the "display over other apps" permission (granted by the installer); without
 * it {@link #show} returns false and the caller falls back to {@link MainActivity}.
 * Home, Recents, the screen going off and starting another screen from the panel close it.
 * Every method may be called from any thread.
 */
public final class PanelWindow {
    private PanelWindow() { }

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static Panel panel;
    private static WindowManager wm;
    private static BroadcastReceiver closer;
    private static volatile boolean showing;
    private static volatile long closedAt;

    public static boolean canShow(Context c) {
        try { return Settings.canDrawOverlays(c); } catch (Throwable t) { return false; }
    }

    public static boolean isShowing() { return showing; }

    /** Milliseconds since the panel was last closed (large if never). */
    public static long sinceClosed() { return android.os.SystemClock.uptimeMillis() - closedAt; }

    /** Opens the panel (no-op if open). False if overlays are not allowed. */
    public static boolean show(Context c) {
        final Context app = c.getApplicationContext();
        if (!canShow(app)) return false;
        MAIN.post(new Runnable() { public void run() { showNow(app); } });
        return true;
    }

    /** Opens the panel, or closes it if it is open (the remote's settings key). */
    public static boolean toggle(Context c) {
        if (showing) { close(); return true; }
        return show(c);
    }

    public static void close() { MAIN.post(new Runnable() { public void run() { closeNow(); } }); }

    private static void showNow(Context app) {
        if (panel != null) return;
        wm = (WindowManager) app.getSystemService(Context.WINDOW_SERVICE);
        Panel p = new Panel(app, new Panel.Host() {
            public void close() { closeNow(); }
            public boolean overlay() { return true; }
        });
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN | WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.START | Gravity.TOP;
        lp.windowAnimations = android.R.style.Animation_Dialog;
        lp.setTitle("Settings+");
        try {
            wm.addView(p.view(), lp);
        } catch (RuntimeException e) {
            android.util.Log.w("SettingsPlus", "overlay refused, opening the activity", e);
            p.destroy();
            app.startActivity(new Intent(app, MainActivity.class).putExtra(MainActivity.EXTRA_NO_OVERLAY, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            return;
        }
        panel = p;
        showing = true;
        closer = new BroadcastReceiver() {
            @Override public void onReceive(Context c, Intent i) { closeNow(); }
        };
        IntentFilter f = new IntentFilter(Intent.ACTION_CLOSE_SYSTEM_DIALOGS);
        f.addAction(Intent.ACTION_SCREEN_OFF);
        try { app.registerReceiver(closer, f); } catch (RuntimeException e) { closer = null; }
        p.onShown();
    }

    private static void closeNow() {
        if (panel == null) return;
        Panel p = panel;
        panel = null;
        showing = false;
        closedAt = android.os.SystemClock.uptimeMillis();
        if (closer != null) { try { p.view().getContext().getApplicationContext().unregisterReceiver(closer); } catch (RuntimeException ignored) { } closer = null; }
        try { wm.removeViewImmediate(p.view()); } catch (RuntimeException ignored) { }
        p.destroy();
    }
}
