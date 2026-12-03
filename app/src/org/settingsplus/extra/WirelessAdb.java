package org.settingsplus.extra;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.provider.Settings;
import android.util.Log;
import org.settingsplus.core.Item;
import org.settingsplus.core.Page;
import org.settingsplus.feature.Notifications;

/**
 * Wireless ADB on a fixed port. Android 11+ wireless debugging listens on a random TLS port; this feature
 * switches it on and forwards TCP port {@link #PORT} to it, so `adb connect <projector>:5558` always works
 * (pairing rules of Android still apply). Off by default; when Settings+ switched ADB on, turning the
 * feature off only stops the forwarder and leaves Android's own developer setting as it is.
 */
public final class WirelessAdb {
    private WirelessAdb() { }

    public static final int PORT = 5558;
    static final String TAG = "SettingsPlus.adb";
    private static final String PREFS = "wireless_adb", KEY_ON = "enabled";

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE); }

    public static boolean isEnabled(Context c) { return prefs(c).getBoolean(KEY_ON, false); }

    public static Page page() {
        Page p = new Page("wireless_adb", "Wireless ADB");
        p.intro("For developers: lets a computer on the same network connect with adb on port " + PORT + ".");
        Item t = new Item("wireless_adb", Item.Type.TOGGLE, "Wireless ADB on port " + PORT);
        t.backend = new Item.Backend() {
            public int read(Context c) { return isEnabled(c) ? 1 : 0; }
            public boolean write(Context c, int v) { return v != 0 ? enable(c) : disable(c); }
        };
        t.guard = Perms.need(Perms.WRITE_SECURE);
        t.summary("Off by default. Anyone on your network can then try to connect; Android asks to allow each computer.");
        p.add(t);
        Item port = new Item("wireless_adb_state", Item.Type.INFO, "Wireless debugging");
        port.info = new Item.Info() {
            public String text(Context c) {
                int tls = WirelessAdbService.tlsPort();
                boolean wifi = Settings.Global.getInt(c.getContentResolver(), "adb_wifi_enabled", 0) == 1;
                if (!wifi) return "Off";
                return tls > 0 ? "On · forwarding " + PORT + " → " + tls : "On · waiting for Android";
            }
        };
        p.add(port);
        return p;
    }

    static boolean enable(Context c) {
        if (!Perms.has(c, Perms.WRITE_SECURE)) return false;
        try {
            android.content.ContentResolver r = c.getContentResolver();
            if (Settings.Global.getInt(r, "adb_enabled", 0) != 1) Settings.Global.putInt(r, "adb_enabled", 1);
            if (Settings.Global.getInt(r, "adb_wifi_enabled", 0) != 1) Settings.Global.putInt(r, "adb_wifi_enabled", 1);
            if (Settings.Global.getInt(r, "adb_wifi_enabled", 0) != 1) return false;
        } catch (SecurityException e) { Log.w(TAG, "enable: " + e); return false; }
        prefs(c).edit().putBoolean(KEY_ON, true).apply();
        start(c);
        return true;
    }

    static boolean disable(Context c) {
        prefs(c).edit().putBoolean(KEY_ON, false).apply();
        c.stopService(new Intent(c, WirelessAdbService.class));
        return true;
    }

    /** Starts the forwarder if the feature is on (after boot, after an update, when the toggle is set). */
    public static void start(Context c) {
        if (isEnabled(c)) Notifications.startForeground(c.getApplicationContext(), new Intent(c, WirelessAdbService.class));
    }
}
