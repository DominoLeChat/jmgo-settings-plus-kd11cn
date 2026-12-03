package org.settingsplus.extra;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.SystemClock;
import android.view.KeyEvent;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import org.settingsplus.core.Item;
import org.settingsplus.core.Page;
import org.settingsplus.hw.Middleware;

/**
 * Remote key bindings: a short and a long press for the settings key and the colour / shortcut keys of the
 * JMGO remote. Each can open an app, run a quick action, do nothing, or keep the projector's default.
 * Works through the remote-keys accessibility service. A key whose two presses are both on "default" is
 * left entirely to the projector.
 */
public final class RemoteKeys {
    private RemoteKeys() { }

    public static final String DEFAULT = "", NONE = "NONE", ACTION = "ACTION:", APP = "APP:";
    static final long LONG_MS = 825, REPEAT_MS = 300;

    /** Normalised key codes: vendor 710..714, settings 605. */
    static final int KARAOKE = 710, CAST = 711, BLUE = 712, GREEN = 713, YELLOW = 714, SETTINGS = 605;
    static final int[] KEYS = {SETTINGS, YELLOW, GREEN, BLUE, CAST, KARAOKE};
    static final String[] KEY_NAMES = {"Settings key", "Yellow key", "Green key", "Blue key", "Cast key", "Karaoke key"};

    /** Maps the codes a remote may send to one code per physical key; 0 for keys not handled here. */
    public static int normalise(int code) {
        switch (code) {
            case 176: case 605: return SETTINGS;
            case 184: case 713: return GREEN;
            case 185: case 714: return YELLOW;
            case 186: case 712: return BLUE;
            case 710: return KARAOKE;
            case 711: return CAST;
            default: return 0;
        }
    }

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("remote_keys", Context.MODE_PRIVATE); }

    static String key(int code, boolean longPress) { return (longPress ? "long_" : "short_") + code; }

    public static String binding(Context c, int code, boolean longPress) {
        // Settings key, as in the earlier patched builds: short press = Settings+, long press = original settings.
        String def = code != SETTINGS ? DEFAULT : longPress ? ACTION + "STOCK_SETTINGS" : ACTION + "OPEN_SETTINGS";
        return prefs(c).getString(key(code, longPress), def);
    }

    /** True when a short press of the settings key opens Settings+ (the default). */
    public static boolean settingsKeyOpensPanel(Context c) {
        return (ACTION + "OPEN_SETTINGS").equals(binding(c, SETTINGS, false));
    }

    // ------------------------------------------------------------------ key handling

    private static HandlerThread thread;
    private static Handler worker;
    private static int pressed;
    private static long pressedAt;
    private static boolean longDone;
    private static Runnable longTask, repeatTask;

    private static synchronized Handler worker() {
        if (worker == null) { thread = new HandlerThread("remote-keys"); thread.start(); worker = new Handler(thread.getLooper()); }
        return worker;
    }

    /** Called by the accessibility service for each key. Returns true when the key is consumed. */
    public static synchronized boolean onKey(final Context c, KeyEvent e) {
        final int code = normalise(e.getKeyCode());
        if (code == 0) return false;
        final String shortB = binding(c, code, false), longB = binding(c, code, true);
        if (DEFAULT.equals(shortB) && DEFAULT.equals(longB)) return false;
        Handler h = worker();
        if (e.getAction() == KeyEvent.ACTION_DOWN) {
            if (e.getRepeatCount() > 0 || pressed == code) return true;
            pressed = code; pressedAt = SystemClock.uptimeMillis(); longDone = false;
            if (Actions.repeatable(actionId(shortB)) && (DEFAULT.equals(longB) || NONE.equals(longB))) {
                longDone = true;   // no long press: repeat the short action while held
                repeatTask = new Runnable() { public void run() { perform(c, shortB); worker().postDelayed(this, REPEAT_MS); } };
                h.post(repeatTask);
            } else if (!DEFAULT.equals(longB) && !NONE.equals(longB)) {
                longTask = new Runnable() { public void run() {
                    synchronized (RemoteKeys.class) { longDone = true; }
                    perform(c, longB);
                    if (Actions.repeatable(actionId(longB))) { repeatTask = this; worker().postDelayed(this, REPEAT_MS); }
                } };
                h.postDelayed(longTask, LONG_MS);
            }
            return true;
        }
        if (e.getAction() == KeyEvent.ACTION_UP) {
            if (pressed != code) return true;
            if (longTask != null) h.removeCallbacks(longTask);
            if (repeatTask != null) h.removeCallbacks(repeatTask);
            longTask = null; repeatTask = null; pressed = 0;
            if (!longDone) {
                final String b = SystemClock.uptimeMillis() - pressedAt >= LONG_MS && !NONE.equals(longB) && !DEFAULT.equals(longB) ? longB : shortB;
                h.post(new Runnable() { public void run() { perform(c, b); } });
            }
            return true;
        }
        return true;
    }

    static String actionId(String b) { return b != null && b.startsWith(ACTION) ? b.substring(ACTION.length()) : null; }

    static void perform(Context c, String b) {
        try {
            if (b == null || DEFAULT.equals(b) || NONE.equals(b)) return;
            if (b.startsWith(ACTION)) { Actions.run(c, actionId(b)); return; }
            if (b.startsWith(APP)) {
                org.settingsplus.ui.PanelWindow.close();
                Intent i = RecentApps.launchIntent(c, b.substring(APP.length()));
                if (i != null) c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); else Osd.message(c, "App not installed");
            }
        } catch (Throwable t) { android.util.Log.w("SettingsPlus.keys", "action " + b + ": " + t); }
    }

    // ------------------------------------------------------------------ settings page

    public static Page page() {
        Page p = new Page("remote_keys", "Remote keys");
        p.intro("Give each key of the remote a short and a long press. Needs the Settings+ remote keys service.");
        p.add(org.settingsplus.key.KeyServiceControl.item());
        for (int k = 0; k < KEYS.length; k++) {
            p.add(bindingItem(KEYS[k], false, KEY_NAMES[k] + ": short press"));
            p.add(bindingItem(KEYS[k], true, KEY_NAMES[k] + ": long press"));
        }
        return p;
    }

    static Item bindingItem(final int code, final boolean longPress, String title) {
        Item i = new Item("key_" + (longPress ? "long_" : "short_") + code, Item.Type.CHOICE, title);
        i.values = new int[0]; i.labels = new String[0];
        i.choices = new Item.Choices() {
            public Object[] load(Context c) {
                List<String[]> o = options(c);
                int[] v = new int[o.size()]; String[] l = new String[o.size()];
                for (int n = 0; n < o.size(); n++) { v[n] = n; l[n] = o.get(n)[1]; }
                return new Object[]{v, l};
            }
        };
        i.backend = new Item.Backend() {
            public int read(Context c) {
                String b = binding(c, code, longPress);
                List<String[]> o = options(c);
                for (int n = 0; n < o.size(); n++) if (o.get(n)[0].equals(b)) return n;
                return Middleware.UNAVAILABLE;
            }
            public boolean write(Context c, int v) {
                List<String[]> o = options(c);
                if (v < 0 || v >= o.size()) return false;
                prefs(c).edit().putString(key(code, longPress), o.get(v)[0]).apply();
                return true;
            }
        };
        return i;
    }

    /** {code, label} pairs: default, nothing, quick actions, then launchable apps sorted by name. */
    static List<String[]> options(Context c) {
        List<String[]> o = new ArrayList<>();
        o.add(new String[]{DEFAULT, "Projector default"});
        o.add(new String[]{NONE, "Do nothing"});
        for (String id : Actions.IDS) o.add(new String[]{ACTION + id, Actions.label(id)});
        PackageManager pm = c.getPackageManager();
        List<String[]> apps = new ArrayList<>();
        List<String> seen = new ArrayList<>();
        for (String cat : new String[]{Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER}) {
            for (ResolveInfo ri : pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(cat), 0)) {
                String pkg = ri.activityInfo.packageName;
                if (seen.contains(pkg) || pkg.equals(c.getPackageName())) continue;
                seen.add(pkg);
                apps.add(new String[]{APP + pkg, "App: " + ri.loadLabel(pm)});
            }
        }
        Collections.sort(apps, new Comparator<String[]>() { public int compare(String[] a, String[] b) { return a[1].compareToIgnoreCase(b[1]); } });
        o.addAll(apps);
        return o;
    }
}
