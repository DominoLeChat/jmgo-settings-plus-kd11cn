package org.settingsplus.key;

import android.content.Context;
import android.content.Intent;
import android.provider.Settings;
import org.settingsplus.core.Backends;
import org.settingsplus.core.Item;

/**
 * Turns the Settings+ remote-keys accessibility service on or off. It is on by default (the remote's
 * settings key opens Settings+, as in the earlier patched builds); the user can turn it off in
 * Settings+ > Automation or Android's Accessibility settings. Other enabled services are kept.
 * Writing the list needs WRITE_SECURE_SETTINGS (granted by the installer).
 */
public final class KeyServiceControl {
    private KeyServiceControl() { }

    static final String WANTED = "key_service_wanted";
    static final String LIST = "enabled_accessibility_services";

    public static String component(Context c) { return c.getPackageName() + "/" + SettingsKeyService.class.getName(); }

    private static String shortComponent(Context c) { return c.getPackageName() + "/.key.SettingsKeyService"; }

    public static boolean enabled(Context c) {
        String s;
        try { s = Settings.Secure.getString(c.getContentResolver(), LIST); } catch (Throwable t) { return false; }
        return contains(s, component(c)) || contains(s, shortComponent(c));
    }

    static boolean contains(String list, String comp) {
        if (list == null) return false;
        for (String x : list.split(":")) if (x.trim().equalsIgnoreCase(comp)) return true;
        return false;
    }

    /** The list with {@code comp} added or removed; other entries kept in order. */
    static String edit(String list, String comp, String alias, boolean on) {
        StringBuilder b = new StringBuilder();
        boolean present = false;
        if (list != null) for (String x : list.split(":")) {
            String t = x.trim();
            if (t.length() == 0) continue;
            boolean mine = t.equalsIgnoreCase(comp) || t.equalsIgnoreCase(alias);
            if (mine) { if (!on || present) continue; present = true; }
            if (b.length() > 0) b.append(':');
            b.append(t);
        }
        if (on && !present) { if (b.length() > 0) b.append(':'); b.append(comp); }
        return b.toString();
    }

    public static boolean wanted(Context c) { return Backends.prefs(c).getInt(WANTED, 1) == 1; }

    /** Records the user's choice and applies it. False if Android refused the change. */
    public static boolean set(Context c, boolean on) {
        Backends.prefs(c).edit().putInt(WANTED, on ? 1 : 0).apply();
        return apply(c, on);
    }

    private static boolean apply(Context c, boolean on) {
        if (enabled(c) == on) return true;
        try {
            String cur = Settings.Secure.getString(c.getContentResolver(), LIST);
            Settings.Secure.putString(c.getContentResolver(), LIST, edit(cur, component(c), shortComponent(c), on));
            if (on) Settings.Secure.putInt(c.getContentResolver(), Settings.Secure.ACCESSIBILITY_ENABLED, 1);
            return true;
        } catch (Throwable t) {
            // No WRITE_SECURE_SETTINGS: ask the firmware's own accessibility helper (used by the original apps).
            try {
                c.sendBroadcast(new Intent("action.jmgo.request.accessibility.service")
                    .putExtra("compontentNameStr", component(c)).putExtra("enabled", on));
            } catch (Throwable ignored) { }
            return false;
        }
    }

    /** At app start and after boot: puts the service back if the user wants it and something removed it. */
    public static void ensure(Context c) {
        try { if (wanted(c) && !enabled(c)) apply(c, true); } catch (Throwable ignored) { }
    }

    /** Settings row. */
    public static Item item() {
        Item i = new Item("key_service", Item.Type.TOGGLE, "Settings key opens Settings+");
        i.summary("Remote keys service: the settings key, key actions, fine volume, recent apps and air mouse");
        i.backend = new Item.Backend() {
            public int read(Context c) { return enabled(c) ? 1 : 0; }
            public boolean write(Context c, int v) { set(c, v == 1); return true; }
        };
        i.refusedMessage = "Android refused: run the Settings+ installer again from your computer, or enable \"Settings+ remote keys\" in Accessibility.";
        return i;
    }
}
