package org.settingsplus.feature;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.SystemClock;
import android.util.Log;
import org.settingsplus.hw.Device;
import org.settingsplus.hw.Keys;
import org.settingsplus.hw.Middleware;
import org.settingsplus.hw.Projector;

/**
 * AI Dynamic Black Level 2.0 "AutoRestore".
 *
 * <p>The firmware switches AI DBL off when VRR, high refresh rate or low latency become active (or in the
 * office overlap picture mode) and never switches it back. AutoRestore remembers the user's choice and turns
 * AI DBL on again about 3 s after <em>all</em> blocking conditions are gone.
 *
 * <p>Safety rules: polling is read-only (every 1.5 s); nothing is restored if the user switched AI DBL off,
 * if the dynamic iris was switched off meanwhile, if Contrast Auto was enabled meanwhile or if the brightness changed meanwhile;
 * at most 3 attempts. Log tag {@code AutoRestore}.
 */
public final class AutoRestore {
    private static final String TAG = "AutoRestore";
    public static final String PREFS_NAME = "autorestore";
    static final String PREFS = PREFS_NAME;
    private static final long PERIOD_MS = 1500, SETTLE_MS = 3000;
    private static final int C_VRR = 1, C_HFR = 2, C_LOW_LATENCY = 4, C_OFFICE = 8, C_UNREADABLE = 16;

    private static AutoRestore instance;

    private final SharedPreferences sp;
    private HandlerThread thread;
    private Handler handler;
    // persisted
    private int want, lastDbl, lastIris, snapBrightness, snapContrastAuto;
    private boolean paused;
    // runtime
    private long clearSince;
    private int tries;
    private boolean verifying;

    public static synchronized AutoRestore get(Context c) {
        if (instance == null) instance = new AutoRestore(c.getApplicationContext());
        return instance;
    }

    private AutoRestore(Context c) {
        sp = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        want = sp.getInt("want", -1);
        lastDbl = sp.getInt("lastDbl", -1);
        lastIris = sp.getInt("lastIris", -1);
        paused = sp.getBoolean("paused", false);
        snapBrightness = sp.getInt("snapBrightness", Middleware.UNAVAILABLE);
        snapContrastAuto = sp.getInt("snapContrastAuto", 0);
    }

    public static boolean enabled(Context c) {
        return org.settingsplus.core.Backends.prefs(c).getInt("autorestore_enabled", 1) == 1;
    }

    /** User's remembered choice: 1 on, 0 off, -1 unknown. */
    public int wanted() { return want; }

    /** True while AI DBL is off only because of a blocking condition and will be restored. */
    public boolean isPaused() { return paused; }

    public synchronized void start() {
        if (thread != null) return;
        thread = new HandlerThread("AutoRestore");
        thread.start();
        handler = new Handler(thread.getLooper());
        handler.post(tick);
        Log.i(TAG, "started");
    }

    public synchronized void stop() {
        if (thread == null) return;
        handler.removeCallbacksAndMessages(null);
        thread.quitSafely();
        thread = null; handler = null;
        Log.i(TAG, "stopped");
    }

    /** Called when the user switches AI DBL in this app (or via MQTT): that is the new choice. */
    public synchronized void userSet(int value) {
        want = value; lastDbl = value; paused = false; tries = 0; verifying = false;
        save();
        Log.i(TAG, "user choice: AI DBL " + (value == 1 ? "on" : "off"));
    }

    private final Runnable tick = new Runnable() {
        public void run() {
            try { step(); } catch (Throwable t) { Log.w(TAG, "step failed: " + t); }
            Handler h = handler;
            if (h != null) h.postDelayed(this, PERIOD_MS);
        }
    };

    private static int conditions() {
        int c = 0;
        int vrr = Projector.vrr(), hfr = Projector.highRefresh(), ll = Projector.lowLatencyActive(), pm = Projector.pictureMode();
        if (vrr == Middleware.UNAVAILABLE || hfr == Middleware.UNAVAILABLE || ll == Middleware.UNAVAILABLE || pm == Middleware.UNAVAILABLE) c |= C_UNREADABLE;
        if (vrr == 1) c |= C_VRR;
        if (hfr == 1) c |= C_HFR;
        if (ll == 1) c |= C_LOW_LATENCY;
        if (pm == Keys.PM_OFFICE_OVERLAP) c |= C_OFFICE;
        return c;
    }

    private synchronized void step() {
        int dbl = Projector.aiDbl(), iris = Projector.iris();
        if (dbl < 0 || iris < 0) return;                 // unreadable: do nothing
        if (want == -1) {                                // first run: current state is the user's choice
            want = dbl; lastDbl = dbl; lastIris = iris; save();
            Log.i(TAG, "baseline: AI DBL " + dbl + ", iris " + iris);
            return;
        }
        if (verifying) {
            verifying = false;
            if (dbl == 1) { Log.i(TAG, "restore verified"); paused = false; tries = 0; lastDbl = 1; save(); return; }
            if (++tries >= 3) { Log.i(TAG, "restore did not stick after 3 attempts: giving up"); paused = false; tries = 0; save(); }
        }
        if (lastIris == 1 && iris == 0 && paused) { Log.i(TAG, "dynamic iris switched off: restore cancelled"); paused = false; }
        lastIris = iris;

        if (dbl != lastDbl) {
            int cond = conditions();
            if (lastDbl == 1 && dbl == 0) {
                if (want == 1 && (cond & ~C_UNREADABLE) != 0) {
                    paused = true;
                    snapBrightness = Projector.brightness();
                    snapContrastAuto = Projector.contrastAuto();
                    Log.i(TAG, "AI DBL switched off by the firmware (conditions=" + cond + "): will restore");
                } else if (!paused) {
                    want = 0;
                    Log.i(TAG, "AI DBL switched off with no blocking condition: taken as the user's choice");
                }
            } else if (dbl == 1) {
                want = 1; paused = false;
            }
            lastDbl = dbl;
            save();
        }

        if (!paused || dbl == 1) { clearSince = 0; return; }
        if (conditions() != 0) { clearSince = 0; return; }
        long now = SystemClock.elapsedRealtime();
        if (clearSince == 0) { clearSince = now; return; }
        if (now - clearSince < SETTLE_MS) return;
        clearSince = 0;
        if (Projector.contrastAuto() == 1 && snapContrastAuto != 1) { Log.i(TAG, "Contrast Auto was enabled: no restore"); paused = false; save(); return; }
        int b = Projector.brightness();
        if (snapBrightness != Middleware.UNAVAILABLE && b != snapBrightness) { Log.i(TAG, "brightness changed: no restore"); paused = false; save(); return; }
        if (!Device.writesAllowed()) return;
        Log.i(TAG, "all blocking conditions gone: switching AI DBL on again");
        Projector.setAiDbl(true);
        verifying = true;
    }

    private void save() {
        sp.edit().putInt("want", want).putInt("lastDbl", lastDbl).putInt("lastIris", lastIris).putBoolean("paused", paused)
            .putInt("snapBrightness", snapBrightness).putInt("snapContrastAuto", snapContrastAuto).apply();
    }
}
