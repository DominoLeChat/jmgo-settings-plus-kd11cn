package org.settingsplus.extra;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Environment;
import android.provider.Settings;
import android.util.Log;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import org.settingsplus.core.Item;
import org.settingsplus.core.Page;
import org.settingsplus.hw.SystemApi;

/**
 * System switches that the original app does not offer. Each one shows the projector's real state and
 * changes nothing until the user flips it. Most go through the projector's own system service.
 */
public final class SystemTweaks {
    private SystemTweaks() { }

    static final String TAG = "SettingsPlus";
    static final String PREFS = "system_tweaks", KEY_OTA = "ota_guard";
    static final String PROP_OTA = "jmgo.update.ota.enable";
    static final String PROP_BPM = "persist.hippo.debug.bpm";
    static final String PROP_ABSVOL = "persist.bluetooth.disableabsvol";
    static final String IFW_RULE = "/data/system/ifw/settingsplus-regional-warning.xml";
    /** Intent Firewall rule that stops the firmware's "region" warning dialog from opening. */
    static final String IFW_XML = "<?xml version='1.0' encoding='utf-8'?><rules><activity block='true' log='false'>"
        + "<component-filter name='com.jmgo.mtc/com.jmgo.module_function.mvvm.v.activity.DialogActivity'/></activity></rules>";

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE); }

    /** At boot: the OTA flag is not persistent, so set it again if the user asked for the guard. */
    public static void restore(final Context c) {
        if (!prefs(c).getBoolean(KEY_OTA, false)) return;
        new Thread(new Runnable() { public void run() {
            Log.i(TAG, "OTA guard at boot: " + SystemApi.setProp(c, PROP_OTA, "0"));
        } }, "ota-guard").start();
    }

    public static Page page() {
        Page p = new Page("system_tweaks", "System tweaks");
        p.intro("Each switch shows the projector's current state. Nothing changes until you flip it.");

        Item ota = new Item("ota_guard", Item.Type.TOGGLE, "Block firmware updates");
        ota.summary("Stops the projector from downloading and offering new firmware. Turn off to update again.");
        ota.backend = new Item.Backend() {
            public int read(Context c) { return "0".equals(SystemApi.prop(PROP_OTA)) ? 1 : 0; }
            public boolean write(Context c, int v) {
                prefs(c).edit().putBoolean(KEY_OTA, v != 0).apply();
                return SystemApi.setProp(c, PROP_OTA, v != 0 ? "0" : "1");
            }
        };
        ota.refused("The projector did not accept the change.");
        p.add(ota);

        Item bpm = new Item("keep_background_apps", Item.Type.TOGGLE, "Keep apps running in the background");
        bpm.summary("Stops the firmware from closing apps you leave (music, downloads). Applies after a restart.");
        bpm.backend = new Item.Backend() {
            public int read(Context c) { return "0".equals(SystemApi.prop(PROP_BPM)) ? 1 : 0; }
            public boolean write(Context c, int v) { return SystemApi.setProp(c, PROP_BPM, v != 0 ? "0" : "1"); }
        };
        bpm.refused("The projector did not accept the change.");
        p.add(bpm);

        Item abs = new Item("bt_absolute_volume", Item.Type.TOGGLE, "Bluetooth volume sync");
        abs.summary("Bluetooth speakers and headphones follow the projector's volume. Applies when the device reconnects.");
        abs.backend = new Item.Backend() {
            public int read(Context c) { return "true".equals(SystemApi.prop(PROP_ABSVOL)) ? 0 : 1; }
            public boolean write(Context c, int v) { return SystemApi.setProp(c, PROP_ABSVOL, v != 0 ? "false" : "true"); }
        };
        abs.refused("The projector did not accept the change.");
        p.add(abs);

        Item warn = new Item("block_region_warning", Item.Type.TOGGLE, "Hide the region warning");
        warn.summary("Stops the firmware's \"region\" warning window from opening. Region Guard answers the checks themselves.");
        warn.backend = new Item.Backend() {
            public int read(Context c) { return SystemApi.fileSize(c, IFW_RULE) > 0 ? 1 : 0; }
            public boolean write(Context c, int v) { return v != 0 ? installRule(c) : SystemApi.deleteFile(c, IFW_RULE) || SystemApi.fileSize(c, IFW_RULE) <= 0; }
        };
        warn.guard = Perms.need("android.permission.WRITE_EXTERNAL_STORAGE");
        warn.refused("The projector did not accept the change.");
        p.add(warn);

        Item usb = new Item("usb_debugging", Item.Type.TOGGLE, "USB debugging");
        usb.summary("Android debugging (ADB). Turning it off also stops wireless ADB.");
        usb.backend = new Item.Backend() {
            public int read(Context c) { return Settings.Global.getInt(c.getContentResolver(), Settings.Global.ADB_ENABLED, 0) != 0 ? 1 : 0; }
            public boolean write(Context c, int v) {
                try { return Settings.Global.putInt(c.getContentResolver(), Settings.Global.ADB_ENABLED, v != 0 ? 1 : 0); }
                catch (SecurityException e) { return false; }
            }
        };
        usb.guard = Perms.need(Perms.WRITE_SECURE);
        p.add(usb);
        return p;
    }

    /** The rule file is written to shared storage, copied into place by the system service, then removed. */
    static boolean installRule(Context c) {
        File tmp = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), ".settingsplus-ifw.xml");
        try {
            FileOutputStream o = new FileOutputStream(tmp);
            try { o.write(IFW_XML.getBytes(StandardCharsets.UTF_8)); } finally { o.close(); }
            tmp.setReadable(true, false);
            SystemApi.copyFile(c, tmp.getAbsolutePath(), IFW_RULE);
            return SystemApi.fileSize(c, IFW_RULE) > 0;
        } catch (Exception e) {
            Log.w(TAG, "region warning rule: " + e);
            return false;
        } finally {
            if (tmp.exists() && !tmp.delete()) Log.w(TAG, "region warning rule: temp file left");
        }
    }
}
