package org.settingsplus.extra;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.ArrayList;
import java.util.List;
import org.settingsplus.core.Catalog;
import org.settingsplus.core.Item;
import org.settingsplus.core.Page;
import org.settingsplus.hw.Middleware;

/**
 * 5-band equalizer (60 Hz … 14 kHz, ±6 dB) on the projector's speakers, with up to 24 named profiles.
 * Runs on the shared DSP; off by default; inactive while the sound goes to an external device.
 */
public final class Equalizer {
    private Equalizer() { }

    public static final int BANDS = EqProfiles.BANDS, MIN_DB = EqProfiles.MIN_DB, MAX_DB = EqProfiles.MAX_DB,
        MAX_PROFILES = EqProfiles.MAX_PROFILES;
    private static final String PREFS = "equalizer", KEY_ON = "enabled", KEY_BANDS = "bands", KEY_PROFILES = "profiles";
    static final String[] BAND_NAMES = {"60 Hz", "230 Hz", "910 Hz", "3.6 kHz", "14 kHz"};

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE); }
    public static boolean isEnabled(Context c) { return prefs(c).getBoolean(KEY_ON, false); }

    public static int[] bands(Context c) { int[] b = EqProfiles.parseBands(prefs(c).getString(KEY_BANDS, "")); return b != null ? b : new int[BANDS]; }

    /** Re-applies the saved equalizer (app start, route change). */
    public static boolean apply(Context c) {
        boolean on = isEnabled(c) && SharedDsp.internalRoute(c);
        return SharedDsp.setEq(c, on, bands(c));
    }

    public static Page page() {
        Page p = new Page("equalizer", "Equalizer");
        p.intro("Applies to the projector's speakers. Profiles store the five bands under a name.");
        Item on = new Item("eq_enabled", Item.Type.TOGGLE, "Equalizer");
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
                if (!SharedDsp.internalRoute(c)) return "The sound goes to an external device: use its own equalizer.";
                return null;
            }
        };
        p.add(on);
        for (int i = 0; i < BANDS; i++) {
            final int band = i;
            Item s = new Item("eq_band_" + i, Item.Type.SLIDER, BAND_NAMES[i]);
            s.min = MIN_DB; s.max = MAX_DB; s.unit = " dB";
            s.backend = new Item.Backend() {
                public int read(Context c) { return bands(c)[band]; }
                public boolean write(Context c, int v) {
                    int[] b = bands(c); b[band] = Math.max(MIN_DB, Math.min(MAX_DB, v));
                    prefs(c).edit().putString(KEY_BANDS, EqProfiles.joinBands(b)).apply();
                    return !isEnabled(c) || apply(c);
                }
            };
            p.add(s);
        }
        Item load = new Item("eq_profile", Item.Type.CHOICE, "Load profile");
        load.values = new int[0]; load.labels = new String[0];
        load.choices = new Item.Choices() { public Object[] load(Context c) { return profileChoices(c); } };
        load.backend = new Item.Backend() {
            public int read(Context c) {
                List<String[]> l = profiles(c);
                String cur = EqProfiles.joinBands(bands(c));
                for (int i = 0; i < l.size(); i++) if (l.get(i)[1].equals(cur)) return i;
                return Middleware.UNAVAILABLE;
            }
            public boolean write(Context c, int v) {
                List<String[]> l = profiles(c);
                if (v < 0 || v >= l.size()) return false;
                prefs(c).edit().putString(KEY_BANDS, l.get(v)[1]).apply();
                return !isEnabled(c) || apply(c);
            }
        };
        p.add(load);
        Item save = new Item("eq_save", Item.Type.TEXT, "Save as profile");
        save.text = new Item.Text() {
            public String get(Context c) { return ""; }
            public String set(Context c, String name) { return saveProfile(c, name); }
        };
        p.add(save);
        Item del = new Item("eq_delete", Item.Type.CHOICE, "Delete profile");
        del.values = new int[0]; del.labels = new String[0];
        del.choices = load.choices;
        del.backend = new Item.Backend() {
            public int read(Context c) { return Middleware.UNAVAILABLE; }
            public boolean write(Context c, int v) {
                List<String[]> l = profiles(c);
                if (v < 0 || v >= l.size()) return false;
                l.remove(v);
                prefs(c).edit().putString(KEY_PROFILES, EqProfiles.serialize(l)).apply();
                return true;
            }
        };
        del.verify = false;
        p.add(del);
        p.add(Catalog.action("eq_flat", "Reset to flat", new Item.Action() {
            public String run(Context c) {
                prefs(c).edit().putString(KEY_BANDS, EqProfiles.joinBands(new int[BANDS])).apply();
                apply(c);
                return "All bands at 0 dB";
            }
        }));
        return p;
    }

    // ---- profiles: "SP1" then one "name|g1|g2|g3|g4|g5" line each (pure, unit-tested) ----

    static List<String[]> profiles(Context c) { return EqProfiles.parse(prefs(c).getString(KEY_PROFILES, "")); }

    static Object[] profileChoices(Context c) {
        List<String[]> l = profiles(c);
        int[] v = new int[l.size()]; String[] s = new String[l.size()];
        for (int i = 0; i < l.size(); i++) { v[i] = i; s[i] = l.get(i)[0]; }
        return new Object[]{v, s};
    }

    static String saveProfile(Context c, String name) {
        String err = EqProfiles.validateName(name);
        if (err != null) return err;
        name = name.trim();
        List<String[]> l = profiles(c);
        String bands = EqProfiles.joinBands(bands(c));
        for (String[] e : l) if (e[0].equalsIgnoreCase(name)) { e[1] = bands; prefs(c).edit().putString(KEY_PROFILES, EqProfiles.serialize(l)).apply(); return null; }
        if (l.size() >= MAX_PROFILES) return "At most " + MAX_PROFILES + " profiles: delete one first.";
        l.add(new String[]{name, bands});
        prefs(c).edit().putString(KEY_PROFILES, EqProfiles.serialize(l)).apply();
        return null;
    }

}
