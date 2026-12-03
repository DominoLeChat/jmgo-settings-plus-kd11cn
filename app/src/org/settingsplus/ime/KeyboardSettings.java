package org.settingsplus.ime;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.provider.Settings;
import android.util.Log;
import org.settingsplus.core.Item;
import org.settingsplus.core.Page;
import org.settingsplus.hw.SystemApi;

/** Page that turns the Settings+ keyboard on (it is never chosen automatically) and back off. */
public final class KeyboardSettings {
    private KeyboardSettings() { }

    static final String TAG = "SettingsPlus";
    static final String KEY_PREVIOUS = "previous_ime";

    static String id(Context c) { return new ComponentName(c, Keyboard.class).flattenToShortString(); }

    static String current(Context c) { return Settings.Secure.getString(c.getContentResolver(), Settings.Secure.DEFAULT_INPUT_METHOD); }

    /** Adds {@code id} to a colon-separated list of enabled keyboards (pure). */
    static String withEnabled(String list, String id) {
        if (list == null || list.isEmpty()) return id;
        for (String s : list.split(":")) if (s.split(";")[0].equals(id)) return list;
        return list + ":" + id;
    }

    static String use(Context c) {
        String mine = id(c), now = current(c);
        if (mine.equals(now)) return "The Settings+ keyboard is already in use.";
        c.getSharedPreferences(Keyboard.PREFS, Context.MODE_PRIVATE).edit().putString(KEY_PREVIOUS, now).apply();
        try {
            String enabled = Settings.Secure.getString(c.getContentResolver(), Settings.Secure.ENABLED_INPUT_METHODS);
            Settings.Secure.putString(c.getContentResolver(), Settings.Secure.ENABLED_INPUT_METHODS, withEnabled(enabled, mine));
            Settings.Secure.putString(c.getContentResolver(), Settings.Secure.DEFAULT_INPUT_METHOD, mine);
        } catch (SecurityException e) {
            Log.i(TAG, "keyboard: no secure settings permission, using the system service");
            SystemApi.setInputMethod(c, mine);
        }
        return mine.equals(current(c)) ? "Settings+ keyboard in use." : "The projector did not switch keyboards. Use Android keyboard settings.";
    }

    static String restore(Context c) {
        String prev = c.getSharedPreferences(Keyboard.PREFS, Context.MODE_PRIVATE).getString(KEY_PREVIOUS, null);
        if (prev == null || prev.isEmpty() || prev.equals(id(c))) return "No previous keyboard saved. Use Android keyboard settings.";
        try { Settings.Secure.putString(c.getContentResolver(), Settings.Secure.DEFAULT_INPUT_METHOD, prev); }
        catch (SecurityException e) { SystemApi.setInputMethod(c, prev); }
        return prev.equals(current(c)) ? "Previous keyboard restored." : "The projector did not switch keyboards. Use Android keyboard settings.";
    }

    public static Page page() {
        Page p = new Page("keyboard", "On-screen keyboard");
        p.intro("A keyboard made for the remote: move with the arrows, OK types. English, French and Russian letters, "
            + "symbols, paste, voice typing and text from your phone.");
        Item st = new Item("keyboard_status", Item.Type.INFO, "Keyboard in use");
        st.info = new Item.Info() { public String text(Context c) {
            String now = current(c);
            if (now == null) return "Unknown";
            return now.equals(id(c)) ? "Settings+ keyboard" : now.split("/")[0];
        } };
        p.add(st);
        Item use = new Item("keyboard_use", Item.Type.ACTION, "Use the Settings+ keyboard");
        use.action = new Item.Action() { public String run(Context c) { return use(c); } };
        p.add(use);
        Item back = new Item("keyboard_restore", Item.Type.ACTION, "Go back to the previous keyboard");
        back.action = new Item.Action() { public String run(Context c) { return restore(c); } };
        p.add(back);
        Item android = new Item("keyboard_android", Item.Type.ACTION, "Android keyboard settings");
        android.action = new Item.Action() { public String run(Context c) {
            c.startActivity(new Intent(Settings.ACTION_INPUT_METHOD_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            return null;
        } };
        p.add(android);
        return p;
    }
}
