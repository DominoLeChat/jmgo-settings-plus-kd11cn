package org.settingsplus.core;

import android.content.Context;
import android.content.SharedPreferences;
import org.settingsplus.hw.Middleware;

/** Ready-made backends for the projector service and for app preferences. */
public final class Backends {
    private Backends() { }

    /**
     * TV setting with separate write/read keys. {@code arg} is passed as the third argument of set and the
     * second argument of get: 0 for the basic picture levels, -1 for everything else (as the stock app does).
     */
    public static Item.Backend tv(final int setKey, final int getKey, final int arg) {
        return new Item.Backend() {
            public int read(Context c) { return Middleware.get().tvGet(getKey, arg); }
            public boolean write(Context c, int v) { return Middleware.get().tvSet(setKey, v, arg); }
        };
    }

    /** TV setting using the default argument -1. */
    public static Item.Backend tv(int setKey, int getKey) { return tv(setKey, getKey, -1); }

    /** Basic picture level (argument 0). */
    public static Item.Backend pic(int setKey, int getKey) { return tv(setKey, getKey, 0); }

    /** DLP setting (same key to read and write). */
    public static Item.Backend dlp(final int key) {
        return new Item.Backend() {
            public int read(Context c) { return Middleware.get().dlpGet(key); }
            public boolean write(Context c, int v) { return Middleware.get().dlpSet(key, v) != Middleware.UNAVAILABLE; }
        };
    }

    public static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("settings_plus", Context.MODE_PRIVATE);
    }

    /** App option stored in preferences (booleans stored as 0/1 ints). */
    public static Item.Backend pref(final String key, final int def) {
        return new Item.Backend() {
            public int read(Context c) { return prefs(c).getInt(key, def); }
            public boolean write(Context c, int v) { prefs(c).edit().putInt(key, v).apply(); return true; }
        };
    }

    /**
     * One half of a "size:gain" string setting (HDR and Dolby Vision screen parameters).
     * {@code part} 0 is the screen size in inches, 1 the gain x10. Writing keeps the other half as read.
     */
    public static Item.Backend screenPair(final int key, final int part) {
        return new Item.Backend() {
            public int read(Context c) {
                int[] p = parsePair(Middleware.get().tvGetString(key));
                return p == null ? Middleware.UNAVAILABLE : p[part];
            }
            public boolean write(Context c, int v) {
                Middleware mw = Middleware.get();
                int[] p = parsePair(mw.tvGetString(key));
                if (p == null) return false;
                p[part] = v;
                return mw.tvSetString(key, p[0] + ":" + p[1]) >= 0;
            }
        };
    }

    /** Parses "size:gain" (size 60..300, gain 5..20); null when absent or out of range. */
    public static int[] parsePair(String s) {
        if (s == null || !s.matches("[0-9]{1,3}:[0-9]{1,2}")) return null;
        String[] a = s.split(":");
        int size = Integer.parseInt(a[0]), gain = Integer.parseInt(a[1]);
        if (size < 60 || size > 300 || gain < 5 || gain > 20) return null;
        return new int[]{size, gain};
    }

    /** Parses the Duv string ("-0.012") into thousandths (-12); UNAVAILABLE when unreadable. */
    public static int parseDuv(String s) {
        if (s == null || s.trim().length() == 0) return Middleware.UNAVAILABLE;
        try { return (int) Math.round(Double.parseDouble(s.trim()) * 1000.0); }
        catch (NumberFormatException e) { return Middleware.UNAVAILABLE; }
    }

    /** Formats thousandths as the Duv string the service expects (same as Java/Kotlin Double.toString). */
    public static String formatDuv(int thousandths) { return String.valueOf(thousandths / 1000.0); }
}
