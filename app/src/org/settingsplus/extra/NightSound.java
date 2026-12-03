package org.settingsplus.extra;

import android.content.Context;
import android.content.SharedPreferences;
import org.settingsplus.core.Item;
import org.settingsplus.core.Page;

/**
 * Night mode for the projector's speakers: a 3-band compressor narrows the gap between loud scenes and
 * dialogue, a limiter catches peaks, and "Clearer dialogue" lifts the voice range a little. Runs on the
 * shared DSP with the equalizer and fine volume; off by default; inactive on external audio devices.
 */
public final class NightSound {
    private NightSound() { }

    private static final String PREFS = "night_sound", KEY_ON = "enabled", KEY_DIALOGUE = "dialogue";

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE); }
    public static boolean isEnabled(Context c) { return prefs(c).getBoolean(KEY_ON, false); }
    static boolean dialogue(Context c) { return prefs(c).getBoolean(KEY_DIALOGUE, true); }

    /** Re-applies the saved state (app start, route change). */
    public static boolean apply(Context c) {
        boolean on = isEnabled(c) && SharedDsp.internalRoute(c);
        return SharedDsp.setNight(c, on, dialogue(c));
    }

    public static Page page() {
        Page p = new Page("night_sound", "Night mode");
        p.intro("Softens loud scenes and keeps dialogue audible at low volume, on the projector's speakers. "
            + "Works together with the equalizer.");
        Item on = new Item("night_enabled", Item.Type.TOGGLE, "Night mode");
        on.backend = new Item.Backend() {
            public int read(Context c) { return isEnabled(c) ? 1 : 0; }
            public boolean write(Context c, int v) {
                prefs(c).edit().putBoolean(KEY_ON, v != 0).apply();
                org.settingsplus.feature.BackgroundService.sync(c);
                return apply(c) || v == 0;
            }
        };
        on.guard = new Item.Guard() {
            public String check(Context c, int v) {
                if (v == 0) return null;
                if (!SharedDsp.supported()) return "Needs Android 9 or newer.";
                if (!SharedDsp.internalRoute(c)) return "The sound goes to an external device: use its own night mode.";
                return null;
            }
        };
        p.add(on);
        Item d = new Item("night_dialogue", Item.Type.TOGGLE, "Clearer dialogue");
        d.summary("Slightly less bass and more voice range while night mode is on");
        d.backend = new Item.Backend() {
            public int read(Context c) { return dialogue(c) ? 1 : 0; }
            public boolean write(Context c, int v) {
                prefs(c).edit().putBoolean(KEY_DIALOGUE, v != 0).apply();
                return !isEnabled(c) || apply(c);
            }
        };
        p.add(d);
        return p;
    }
}
