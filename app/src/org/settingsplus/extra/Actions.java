package org.settingsplus.extra;

import android.content.Context;
import android.content.Intent;
import org.settingsplus.feature.GamingMode;
import org.settingsplus.hw.Device;
import org.settingsplus.hw.Keys;
import org.settingsplus.hw.Middleware;
import org.settingsplus.key.StockMenu;
import org.settingsplus.ui.MainActivity;
import org.settingsplus.ui.PanelWindow;

/** Quick actions that can be put on remote keys. Ids are stored in preferences: never rename them. */
public final class Actions {
    private Actions() { }

    public static final String[] IDS = {
        "OPEN_SETTINGS", "STOCK_SETTINGS", "OPEN_RECENTS", "GAMING_MODE_TOGGLE", "MEMC_CYCLE", "NEXT_ACTIVE_INPUT",
        "BRIGHTNESS_UP", "BRIGHTNESS_DOWN", "SMART_BRIGHTNESS_UP", "SMART_BRIGHTNESS_DOWN", "APERTURE_UP", "APERTURE_DOWN",
        "DIMMER_TOGGLE", "AIRMOUSE_TOGGLE", "PHONE_TRANSFER", "OPEN_DASHBOARD"};
    static final String[] LABELS = {
        "Open Settings+", "Original JMGO settings", "Recent apps", "Gaming mode on/off", "Motion smoothing: next level",
        "Next active input", "Brightness +", "Brightness -", "Smart brightness +", "Smart brightness -", "Iris: open one step",
        "Iris: close one step", "Video dimmer on/off", "Air mouse on/off", "Send from phone", "Dashboard"};

    public static String label(String id) {
        for (int i = 0; i < IDS.length; i++) if (IDS[i].equals(id)) return LABELS[i];
        return null;
    }

    /** Actions repeated while the key is held. */
    public static boolean repeatable(String id) {
        return id != null && (id.startsWith("BRIGHTNESS_") || id.startsWith("SMART_BRIGHTNESS_") || id.startsWith("APERTURE_"));
    }

    /** Runs an action (worker thread). Returns false for an unknown id. */
    public static boolean run(Context c, String id) {
        if (id == null) return false;
        switch (id) {
            case "OPEN_SETTINGS":
                // Like the original quick menu: the panel opens over the picture; the same key closes it.
                StockMenu.keyHandled();
                StockMenu.dismiss(c);
                if (!PanelWindow.toggle(c))
                    c.startActivity(new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT));
                return true;
            case "STOCK_SETTINGS":
                if (!StockMenu.openOriginal(c)) Osd.message(c, "Original settings not found");
                return true;
            case "OPEN_RECENTS": PanelWindow.close(); RecentApps.open(c); return true;
            case "GAMING_MODE_TOGGLE": GamingMode.request(c, null); return true;
            case "MEMC_CYCLE": memcCycle(c); return true;
            case "NEXT_ACTIVE_INPUT": InputCycle.run(c); return true;
            case "BRIGHTNESS_UP": Light.stepBrightness(c, +1); return true;
            case "BRIGHTNESS_DOWN": Light.stepBrightness(c, -1); return true;
            case "SMART_BRIGHTNESS_UP": Light.stepSmart(c, +1); return true;
            case "SMART_BRIGHTNESS_DOWN": Light.stepSmart(c, -1); return true;
            case "APERTURE_UP": Light.stepIris(c, +1); return true;
            case "APERTURE_DOWN": Light.stepIris(c, -1); return true;
            case "DIMMER_TOGGLE": {
                boolean on = VideoDimmer.step(c) == 0;
                if (!VideoDimmer.setStep(c, on ? 3 : 0)) { Osd.message(c, Perms.MISSING); return true; }
                Osd.message(c, on ? "Video dimmer 30 %" : "Video dimmer off");
                return true;
            }
            case "AIRMOUSE_TOGGLE": org.settingsplus.mouse.AirMouse.toggle(c); return true;
            case "PHONE_TRANSFER": PanelWindow.close(); org.settingsplus.transfer.PhoneTransfer.open(c); return true;
            case "OPEN_DASHBOARD": PanelWindow.close(); Dashboard.open(c); return true;
            default: return false;
        }
    }

    static final String[] MEMC_NAMES = {"Off", "Low", "Medium", "High"};

    static void memcCycle(Context c) {
        if (!Device.writesAllowed()) { Osd.message(c, "Not available on this projector"); return; }
        Middleware mw = Middleware.get();
        int cur = mw.tvGet(Keys.GET_MEMC, 0);
        if (cur == Middleware.UNAVAILABLE) { Osd.message(c, "Motion smoothing is unavailable"); return; }
        int next = (Math.max(0, cur) + 1) % 4;
        mw.tvSet(Keys.SET_MEMC, next, 0);
        int back = mw.tvGet(Keys.GET_MEMC, 0);
        Osd.message(c, "Motion smoothing: " + (back >= 0 && back < 4 ? MEMC_NAMES[back] : "?"));
    }
}
