package org.settingsplus.hw;

import android.os.Build;

/**
 * Which projector we run on, and whether hardware writes are allowed.
 *
 * <p>Writes are only sent on the model and firmware this app was built and tested for. On any other
 * device the app still opens (read-only), so a user can see what it would do without risk.
 */
public final class Device {
    private Device() { }

    public static final String MODEL = "KD11CN";
    public static final String MIN_FIRMWARE = "1.1.52.6";

    public static String model() { return Build.MODEL; }
    public static String firmware() { return Build.VERSION.INCREMENTAL; }

    public static boolean isSupportedModel() {
        return MODEL.equalsIgnoreCase(Build.MODEL) || MODEL.equalsIgnoreCase(Build.DEVICE);
    }

    public static boolean isSupportedFirmware() { return compareVersions(firmware(), MIN_FIRMWARE) >= 0; }

    /** Hardware writes allowed: right model, firmware at least {@link #MIN_FIRMWARE}, service present. */
    public static boolean writesAllowed() {
        return isSupportedModel() && isSupportedFirmware() && Middleware.get().available();
    }

    /** Why writes are refused, or null. */
    public static String refusalReason() {
        if (!isSupportedModel()) return "This app only changes settings on a JMGO " + MODEL + " (this device: " + Build.MODEL + ").";
        if (!isSupportedFirmware()) return "Firmware " + firmware() + " is older than " + MIN_FIRMWARE + ".";
        if (!Middleware.get().available()) return "The projector service is not reachable.";
        return null;
    }

    /** Compares dotted numeric versions ("1.1.52.6"). Non-numeric parts count as 0. */
    public static int compareVersions(String a, String b) {
        String[] x = a == null ? new String[0] : a.split("\\.");
        String[] y = b == null ? new String[0] : b.split("\\.");
        for (int i = 0; i < Math.max(x.length, y.length); i++) {
            int p = i < x.length ? parse(x[i]) : 0, q = i < y.length ? parse(y[i]) : 0;
            if (p != q) return p < q ? -1 : 1;
        }
        return 0;
    }

    private static int parse(String s) {
        try { return Integer.parseInt(s.replaceAll("[^0-9].*$", "")); } catch (NumberFormatException e) { return 0; }
    }
}
