package org.settingsplus.extra;

import android.content.Context;
import android.content.Intent;
import org.settingsplus.hw.Device;
import org.settingsplus.hw.Keys;
import org.settingsplus.hw.Middleware;

/** "Next active input": HDMI 1 → HDMI 2 → home, skipping HDMI ports without a signal. */
public final class InputCycle {
    private InputCycle() { }

    static final int HOME = 0, HDMI1 = 1, HDMI2 = 4;
    static final int[] ORDER = {HDMI1, HDMI2, HOME};

    static String name(int src) { return src == HDMI1 ? "HDMI 1" : src == HDMI2 ? "HDMI 2" : "Home"; }

    /** Pure: next source after {@code current} among those marked active (home is always active). */
    public static int next(int current, boolean hdmi1Active, boolean hdmi2Active) {
        int idx = 0;
        for (int i = 0; i < ORDER.length; i++) if (ORDER[i] == current) idx = i;
        for (int k = 1; k <= ORDER.length; k++) {
            int cand = ORDER[(idx + k) % ORDER.length];
            if (cand == HOME || (cand == HDMI1 && hdmi1Active) || (cand == HDMI2 && hdmi2Active)) return cand;
        }
        return HOME;
    }

    public static void run(Context c) {
        if (!Device.writesAllowed()) { Osd.message(c, "Not available on this projector"); return; }
        Middleware mw = Middleware.get();
        int cur = mw.tvGet(Keys.GET_INPUT_SOURCE);
        if (cur == Middleware.UNAVAILABLE) { Osd.message(c, "Input source is unavailable"); return; }
        boolean a1 = mw.tvGet(Keys.GET_INPUT_STATE, HDMI1) > 0, a2 = mw.tvGet(Keys.GET_INPUT_STATE, HDMI2) > 0;
        int target = next(cur, a1, a2);
        if (target == HOME) {
            c.startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        }
        mw.tvSet(Keys.SET_INPUT_SOURCE, target, -1);
        Osd.message(c, "Input: " + name(target));
    }
}
