package org.settingsplus.extra;

import android.content.Context;
import android.content.pm.PackageManager;
import android.provider.Settings;
import org.settingsplus.core.Item;

/** Permission checks for the extras. The installer grants these with adb (see app/permissions.txt). */
public final class Perms {
    private Perms() { }

    public static final String WRITE_SECURE = "android.permission.WRITE_SECURE_SETTINGS";
    public static final String MISSING = "Permission missing: run the Settings+ installer again from your computer.";

    public static boolean has(Context c, String perm) {
        return c.checkSelfPermission(perm) == PackageManager.PERMISSION_GRANTED;
    }

    public static boolean canWriteSystem(Context c) {
        try { return Settings.System.canWrite(c); } catch (Throwable t) { return false; }
    }

    /** Guard refusing a write while {@code perm} is not granted. */
    public static Item.Guard need(final String perm) {
        return new Item.Guard() {
            public String check(Context c, int v) { return has(c, perm) ? null : MISSING; }
        };
    }

    /** Guard for Settings.System writes (WRITE_SETTINGS app-op) and, optionally, a runtime permission. */
    public static Item.Guard needSystem(final String alsoPerm) {
        return new Item.Guard() {
            public String check(Context c, int v) {
                if (!canWriteSystem(c)) return MISSING;
                return alsoPerm == null || has(c, alsoPerm) ? null : MISSING;
            }
        };
    }
}
