package org.settingsplus.extra;

/**
 * Dashboard layout: 24 tiles, saved as one line per tile. A tile is "" (empty), "action:ID" (quick
 * action), "app:package" or "metric:NAME". Pure Java (unit tested).
 */
public final class DashboardLayout {
    private DashboardLayout() { }

    public static final int COLUMNS = 6, ROWS = 4, TILES = COLUMNS * ROWS;
    public static final String[] METRICS = {"dmd", "laser", "cpu", "fan", "brightness", "wifi", "bluetooth"};
    static final String[] METRIC_LABELS = {"DMD temperature", "Laser temperature", "Processor temperature", "Fan", "Brightness", "Wi-Fi", "Bluetooth"};

    static final String[] DEFAULT = {
        "action:OPEN_SETTINGS", "action:STOCK_SETTINGS", "action:OPEN_RECENTS", "action:GAMING_MODE_TOGGLE", "action:PHONE_TRANSFER", "action:AIRMOUSE_TOGGLE",
        "action:BRIGHTNESS_DOWN", "action:BRIGHTNESS_UP", "action:APERTURE_DOWN", "action:APERTURE_UP", "action:MEMC_CYCLE", "action:NEXT_ACTIVE_INPUT",
        "metric:dmd", "metric:laser", "metric:cpu", "metric:fan", "metric:wifi", "metric:bluetooth",
    };

    public static String[] defaults() {
        String[] t = new String[TILES];
        for (int i = 0; i < TILES; i++) t[i] = i < DEFAULT.length ? DEFAULT[i] : "";
        return t;
    }

    /** Valid tile, or "" for anything unknown. */
    public static String clean(String tile) {
        if (tile == null) return "";
        if (tile.startsWith("action:")) return Actions.label(tile.substring(7)) != null ? tile : "";
        if (tile.startsWith("app:")) return tile.substring(4).matches("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+)+") ? tile : "";
        if (tile.startsWith("metric:")) { for (String m : METRICS) if (tile.equals("metric:" + m)) return tile; }
        return "";
    }

    public static String[] parse(String saved) {
        if (saved == null || saved.isEmpty()) return defaults();
        String[] lines = saved.split("\n", -1);
        String[] t = new String[TILES];
        for (int i = 0; i < TILES; i++) t[i] = i < lines.length ? clean(lines[i]) : "";
        return t;
    }

    public static String join(String[] tiles) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < TILES; i++) { if (i > 0) b.append('\n'); b.append(i < tiles.length ? clean(tiles[i]) : ""); }
        return b.toString();
    }

    public static String metricLabel(String m) {
        for (int i = 0; i < METRICS.length; i++) if (METRICS[i].equals(m)) return METRIC_LABELS[i];
        return m;
    }
}
