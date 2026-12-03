package org.settingsplus.feature;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.widget.Toast;
import org.settingsplus.hw.Device;
import org.settingsplus.hw.Projector;

/**
 * One switch for gaming: VRR + high refresh rate + ALLM + HDMI low latency (ultra, all HDMI sources).
 *
 * <p>Order matters on firmware 1.1.52.6: high refresh rate cannot be switched off while VRR is on, and
 * ALLM is refused while VRR/high refresh rate are on with game low latency active. Switching off therefore
 * goes VRR, high refresh rate, ALLM, low latency, and re-checks high refresh rate up to 3 times.
 * Never writes thermal, fan or laser values. Log tag {@code GamingMode}.
 */
public final class GamingMode {
    private static final String TAG = "GamingMode";
    private static volatile boolean busy;

    private GamingMode() { }

    public static boolean isBusy() { return busy; }

    /** True when every gaming setting is at its target value. */
    public static boolean isOn() {
        return Projector.vrr() == 1 && Projector.highRefresh() == 1 && Projector.allm() == 1
            && Projector.lowLatencyMode() > 0 && Projector.lowLatencyLevel() == 2;
    }

    /** Toggles (on = null) or sets the mode in the background. @return false if a previous run is still going. */
    public static synchronized boolean request(final Context c, final Boolean on) {
        if (busy) return false;
        if (!Device.writesAllowed()) { toast(c, Device.refusalReason()); return true; }
        busy = true;
        new Thread(new Runnable() {
            public void run() {
                try {
                    boolean target = on != null ? on : !isOn();
                    log("before", target);
                    if (target) switchOn(); else switchOff();
                    boolean ok = target ? isOn() : isOff();
                    log("after", target);
                    toast(c, "Gaming mode " + (target ? "ON" : "OFF") + (ok ? "" : " (partial)"));
                } catch (Throwable t) {
                    Log.w(TAG, "failed", t);
                } finally { busy = false; }
            }
        }, "GamingMode").start();
        return true;
    }

    static boolean isOff() {
        return Projector.vrr() != 1 && Projector.highRefresh() != 1 && Projector.allm() != 1 && Projector.lowLatencyMode() <= 0;
    }

    private static void switchOn() {
        int vrr = Projector.vrr(), hfr = Projector.highRefresh(), allm = Projector.allm(), game = Projector.gameLowLatency();
        if (allm != 1 && game > 0 && (vrr == 1 || hfr == 1)) {
            Log.i(TAG, "prelude: the firmware would refuse ALLM, switching high refresh rate and VRR off first");
            Projector.setHighRefresh(false); pause(600);
            Projector.setVrr(false); pause(700);
        }
        if (Projector.allm() != 1) { Projector.setAllm(true); pause(400); }
        if (Projector.lowLatencyLevel() != 2) { Projector.setLowLatencyLevel(2); pause(300); }
        if (Projector.lowLatencyMode() <= 0) { Projector.setLowLatencyMode(2); pause(300); }
        if (Projector.vrr() != 1) { Projector.setVrr(true); pause(700); }
        if (Projector.highRefresh() != 1) { Projector.setHighRefresh(true); pause(500); }
    }

    private static void switchOff() {
        if (Projector.vrr() == 1) { Projector.setVrr(false); pause(700); }
        if (Projector.highRefresh() == 1) { Projector.setHighRefresh(false); pause(600); }
        if (Projector.allm() == 1) { Projector.setAllm(false); pause(400); }
        if (Projector.lowLatencyMode() > 0) { Projector.setLowLatencyMode(0); pause(400); }
        for (int i = 0; i < 3 && Projector.highRefresh() == 1; i++) {
            Log.i(TAG, "retry: high refresh rate still on after OFF");
            if (Projector.vrr() == 1) { Projector.setVrr(false); pause(700); }
            Projector.setHighRefresh(false); pause(800);
        }
    }

    private static void log(String when, boolean target) {
        Log.i(TAG, when + " (target " + (target ? "ON" : "OFF") + "): vrr=" + Projector.vrr() + " highRefresh="
            + Projector.highRefresh() + " allm=" + Projector.allm() + " lowLatencyMode=" + Projector.lowLatencyMode()
            + " level=" + Projector.lowLatencyLevel() + " active=" + Projector.lowLatencyActive());
    }

    private static void pause(long ms) { try { Thread.sleep(ms); } catch (InterruptedException ignored) { } }

    static void toast(final Context c, final String msg) {
        if (msg == null) return;
        new Handler(Looper.getMainLooper()).post(new Runnable() {
            public void run() { Toast.makeText(c.getApplicationContext(), msg, Toast.LENGTH_SHORT).show(); }
        });
    }
}
