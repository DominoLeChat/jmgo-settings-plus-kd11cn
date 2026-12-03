package org.settingsplus.feature;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;
import java.text.DateFormat;
import java.util.Date;
import java.util.Map;
import org.settingsplus.core.Catalog;
import org.settingsplus.core.Item;
import org.settingsplus.hw.Device;
import org.settingsplus.hw.Middleware;

/**
 * Saves the projector's picture, light and sound values into the app's preferences, and writes them back.
 * Because the snapshot lives in SharedPreferences, the app backup (Updates &amp; backup) includes it.
 * Only items marked {@link Item#profile} are saved; rules (guards) still apply on restore.
 */
public final class ProjectorProfile {
    private static final String PREFS = "projector_profile";
    private static final String TAG = "SettingsPlus";

    private ProjectorProfile() { }

    public static String save(Context c) {
        SharedPreferences.Editor e = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear();
        int n = 0;
        for (Item i : Catalog.allItems()) {
            if (!i.profile || i.backend == null) continue;
            int v = i.backend.read(c);
            if (v == Middleware.UNAVAILABLE) continue;
            e.putInt("v." + i.id, v);
            n++;
        }
        e.putLong("saved_at", System.currentTimeMillis()).apply();
        return n == 0 ? "Nothing could be read from the projector." : n + " values saved.";
    }

    public static String restore(Context c) {
        String why = Device.refusalReason();
        if (why != null) return why;
        SharedPreferences sp = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        if (!sp.contains("saved_at")) return "No saved projector settings yet.";
        Map<String, ?> all = sp.getAll();
        int written = 0, skipped = 0;
        for (Item i : Catalog.allItems()) {        // menu order: picture mode first, then its levels
            Object o = all.get("v." + i.id);
            if (!(o instanceof Integer) || i.backend == null) continue;
            int v = (Integer) o;
            if (i.backend.read(c) == v) continue;
            if (i.guard != null && i.guard.check(c, v) != null) { skipped++; continue; }
            if (i.backend.write(c, v)) {
                written++;
                if (i.after != null) i.after.run(c, v);
            } else skipped++;
            try { Thread.sleep(80); } catch (InterruptedException ignored) { }
        }
        Log.i(TAG, "profile restore: written=" + written + " skipped=" + skipped);
        return written + " values restored" + (skipped > 0 ? ", " + skipped + " skipped" : "") + ".";
    }

    public static String describe(Context c) {
        long t = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong("saved_at", 0);
        return t == 0 ? "Nothing saved yet" : "Saved " + DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(new Date(t));
    }
}
