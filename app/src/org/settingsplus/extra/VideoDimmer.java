package org.settingsplus.extra;

import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.PixelFormat;
import android.os.Build;
import android.os.IBinder;
import android.provider.Settings;
import android.view.View;
import android.view.WindowManager;
import org.settingsplus.core.Item;
import org.settingsplus.feature.Notifications;

/**
 * Video dimmer: a see-through black layer over the whole picture, for a darker image than the lowest
 * brightness level (it does not change the light source). 7 steps of 10 %, off by default.
 * Needs "display over other apps", given by the installer.
 */
public final class VideoDimmer extends Service {
    public static final int STEPS = 7;
    private static final String PREFS = "video_dimmer", KEY_STEP = "step";
    private View layer;

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE); }
    public static int step(Context c) { return Math.max(0, Math.min(STEPS, prefs(c).getInt(KEY_STEP, 0))); }

    public static boolean canDraw(Context c) {
        try { return Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(c); } catch (Throwable t) { return false; }
    }

    public static boolean setStep(Context c, int s) {
        s = Math.max(0, Math.min(STEPS, s));
        if (s > 0 && !canDraw(c)) return false;
        prefs(c).edit().putInt(KEY_STEP, s).apply();
        Intent i = new Intent(c, VideoDimmer.class);
        if (s == 0) c.stopService(i); else Notifications.startForeground(c.getApplicationContext(), i);
        return true;
    }

    /** Restores the dimmer after boot (only if the user left it on). */
    public static void restore(Context c) { if (step(c) > 0) setStep(c, step(c)); }

    public static Item item() {
        Item i = new Item("video_dimmer", Item.Type.CHOICE, "Video dimmer");
        i.values = new int[STEPS + 1]; i.labels = new String[STEPS + 1];
        for (int s = 0; s <= STEPS; s++) { i.values[s] = s; i.labels[s] = s == 0 ? "Off" : (s * 10) + " % darker"; }
        i.summary("Darkens the picture below the lowest brightness, without touching the light source");
        i.backend = new Item.Backend() {
            public int read(Context c) { return step(c); }
            public boolean write(Context c, int v) { return setStep(c, v); }
        };
        i.guard = new Item.Guard() {
            public String check(Context c, int v) { return v > 0 && !canDraw(c) ? Perms.MISSING : null; }
        };
        return i;
    }

    @Override public void onCreate() {
        super.onCreate();
        startForeground(4, Notifications.ongoing(this, "video_dimmer", "Video dimmer", "Video dimmer on"));
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        int s = step(this);
        if (s == 0 || !canDraw(this)) { stopSelf(); return START_NOT_STICKY; }
        try {
            WindowManager wm = (WindowManager) getSystemService(WINDOW_SERVICE);
            if (layer == null) {
                layer = new View(this);
                WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                    WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
                    Build.VERSION.SDK_INT >= 26 ? 2038 /* TYPE_APPLICATION_OVERLAY */ : 2006 /* TYPE_SYSTEM_OVERLAY */,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                    PixelFormat.TRANSLUCENT);
                wm.addView(layer, lp);
            }
            layer.setBackgroundColor((s * 255 / 10) << 24);
        } catch (Throwable t) {
            android.util.Log.w("SettingsPlus.dimmer", "overlay: " + t);
            stopSelf();
        }
        return START_STICKY;
    }

    @Override public void onDestroy() {
        if (layer != null) {
            try { ((WindowManager) getSystemService(WINDOW_SERVICE)).removeView(layer); } catch (Throwable ignored) { }
            layer = null;
        }
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent intent) { return null; }
}
