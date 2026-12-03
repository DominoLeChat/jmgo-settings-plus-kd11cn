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
}
