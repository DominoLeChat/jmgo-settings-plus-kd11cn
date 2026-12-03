package org.settingsplus.extra;

import android.content.ComponentName;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.provider.Settings;
import java.util.ArrayList;
import java.util.List;
import org.settingsplus.core.Item;
import org.settingsplus.core.Page;
import org.settingsplus.hw.Middleware;

/**
 * Screensaver page: Android's own screensaver (Daydream) settings, which the projector does not show.
 * Uses Settings.Secure screensaver_enabled / screensaver_components / sleep_timeout and
 * Settings.System screen_off_timeout (the delay before the screensaver starts).
 */
public final class Screensaver {
    private Screensaver() { }

    static final int NEVER = Integer.MAX_VALUE;
    private static final String PREFS = "screensaver", KEY_SAVED_DELAY = "delay_before_off";
    private static final int DEFAULT_DELAY = 5 * 60000;

    static final int[] DELAYS_MIN = {1, 3, 5, 10, 15, 30, 60};
    static final int[] SLEEP_MIN = {-1, 30, 60, 120, 240, 480, 1440};

    public static Page page() {
        Page p = new Page("screensaver", "Screensaver");
        p.intro("Android screensaver shown when the projector is idle. Needs the permissions given by the installer.");

        Item en = new Item("screensaver_enabled", Item.Type.TOGGLE, "Screensaver");
        en.backend = new Item.Backend() {
            public int read(Context c) {
                return Settings.Secure.getInt(c.getContentResolver(), "screensaver_enabled", 1) != 0
                    && delay(c) != NEVER ? 1 : 0;
            }
            public boolean write(Context c, int v) { return setEnabled(c, v != 0); }
        };
        en.guard = Perms.needSystem(Perms.WRITE_SECURE);
        p.add(en);

        Item which = new Item("screensaver_component", Item.Type.CHOICE, "Choose screensaver");
        which.values = new int[0]; which.labels = new String[0];
        which.choices = new Item.Choices() { public Object[] load(Context c) { return dreamChoices(c); } };
        which.backend = new Item.Backend() {
            public int read(Context c) {
                List<String> ids = dreamIds(c);
                String cur = Settings.Secure.getString(c.getContentResolver(), "screensaver_components");
                if (cur == null) return Middleware.UNAVAILABLE;
                String first = cur.split(",")[0];
                return ids.indexOf(first);
            }
            public boolean write(Context c, int v) {
                List<String> ids = dreamIds(c);
                if (v < 0 || v >= ids.size()) return false;
                return Settings.Secure.putString(c.getContentResolver(), "screensaver_components", ids.get(v));
            }
        };
        which.guard = Perms.need(Perms.WRITE_SECURE);
        p.add(which);

        Item delay = new Item("screensaver_delay", Item.Type.CHOICE, "Start screensaver after");
        delay.values = minutesToMs(DELAYS_MIN); delay.labels = labels(DELAYS_MIN);
        delay.backend = new Item.Backend() {
            public int read(Context c) { return delay(c); }
            public boolean write(Context c, int v) {
                remember(c, v);
                return Settings.System.putInt(c.getContentResolver(), Settings.System.SCREEN_OFF_TIMEOUT, v);
            }
        };
        delay.guard = Perms.needSystem(null);
        p.add(delay);

        Item sleep = new Item("sleep_timeout", Item.Type.CHOICE, "Sleep after inactivity");
        sleep.values = minutesToMs(SLEEP_MIN); sleep.labels = labels(SLEEP_MIN);
        sleep.backend = new Item.Backend() {
            public int read(Context c) {
                long v = Settings.Secure.getLong(c.getContentResolver(), "sleep_timeout", -1);
                return v < 0 ? -1 : (int) Math.min(v, Integer.MAX_VALUE);
            }
            public boolean write(Context c, int v) {
                return Settings.Secure.putLong(c.getContentResolver(), "sleep_timeout", v);
            }
        };
        sleep.guard = Perms.need(Perms.WRITE_SECURE);
        p.add(sleep);

        return p;
    }

    static int delay(Context c) {
        return Settings.System.getInt(c.getContentResolver(), Settings.System.SCREEN_OFF_TIMEOUT, DEFAULT_DELAY);
    }

    private static void remember(Context c, int ms) {
        if (ms > 0 && ms != NEVER) prefs(c).edit().putInt(KEY_SAVED_DELAY, ms).apply();
    }

    /** Off = never start (the delay is set to "never" and the previous one is kept to come back to). */
    static boolean setEnabled(Context c, boolean on) {
        ContentResolver r = c.getContentResolver();
        if (on) {
            int saved = prefs(c).getInt(KEY_SAVED_DELAY, DEFAULT_DELAY);
            boolean a = Settings.Secure.putInt(r, "screensaver_enabled", 1);
            return Settings.System.putInt(r, Settings.System.SCREEN_OFF_TIMEOUT, saved) && a;
        }
        remember(c, delay(c));
        boolean a = Settings.Secure.putInt(r, "screensaver_enabled", 0);
        return Settings.System.putInt(r, Settings.System.SCREEN_OFF_TIMEOUT, NEVER) && a;
    }

    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE); }

    static List<ResolveInfo> dreams(Context c) {
        List<ResolveInfo> l = c.getPackageManager().queryIntentServices(
            new Intent("android.service.dreams.DreamService"), PackageManager.GET_META_DATA);
        return l == null ? new ArrayList<ResolveInfo>() : l;
    }

    static List<String> dreamIds(Context c) {
        List<String> out = new ArrayList<>();
        for (ResolveInfo ri : dreams(c)) out.add(new ComponentName(ri.serviceInfo.packageName, ri.serviceInfo.name).flattenToShortString());
        return out;
    }

    static Object[] dreamChoices(Context c) {
        List<ResolveInfo> l = dreams(c);
        int[] v = new int[l.size()]; String[] s = new String[l.size()];
        PackageManager pm = c.getPackageManager();
        for (int i = 0; i < l.size(); i++) {
            v[i] = i;
            String pkg = l.get(i).serviceInfo.packageName;
            CharSequence label = l.get(i).loadLabel(pm);
            s[i] = friendly(pkg, label == null ? pkg : label.toString());
        }
        return new Object[]{v, s};
    }

    /** English names for the projector's built-in screensavers (their own labels are Chinese). */
    static String friendly(String pkg, String label) {
        if ("com.jmgo.os.dream".equals(pkg)) return "JMGO screensaver";
        if ("com.android.dreams.basic".equals(pkg)) return "Colours";
        if ("com.google.android.apps.tv.dreamx".equals(pkg)) return "Google TV screensaver";
        return label;
    }

    static int[] minutesToMs(int[] min) {
        int[] r = new int[min.length];
        for (int i = 0; i < min.length; i++) r[i] = min[i] < 0 ? -1 : min[i] * 60000;
        return r;
    }

    static String[] labels(int[] min) {
        String[] r = new String[min.length];
        for (int i = 0; i < min.length; i++) r[i] = minutesLabel(min[i]);
        return r;
    }

    static String minutesLabel(int m) {
        if (m < 0) return "Never";
        if (m >= 60 && m % 60 == 0) return (m / 60) + " h";
        return m + " min";
    }
}
