package org.settingsplus.extra;

import java.util.ArrayList;
import java.util.List;

/** Equalizer profile format (pure, unit-tested): "SP1" then one "name|g1|g2|g3|g4|g5" line per profile. */
public final class EqProfiles {
    private EqProfiles() { }

    public static final int BANDS = 5, MIN_DB = -6, MAX_DB = 6, MAX_PROFILES = 24, MAX_NAME = 24;
    static final String FORMAT = "SP1";

    public static String validateName(String name) {
        if (name == null || name.trim().length() == 0) return "Enter a name.";
        String n = name.trim();
        if (n.length() > MAX_NAME) return "At most " + MAX_NAME + " characters.";
        for (int i = 0; i < n.length(); i++) { char ch = n.charAt(i); if (ch < 32 || ch == '|') return "The name cannot contain | or control characters."; }
        return null;
    }

    public static String joinBands(int[] b) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < BANDS; i++) { if (i > 0) sb.append('|'); sb.append(b[i]); }
        return sb.toString();
    }

    public static int[] parseBands(String s) {
        if (s == null) return null;
        String[] a = s.split("\\|");
        if (a.length != BANDS) return null;
        int[] r = new int[BANDS];
        try {
            for (int i = 0; i < BANDS; i++) { r[i] = Integer.parseInt(a[i].trim()); if (r[i] < MIN_DB || r[i] > MAX_DB) return null; }
        } catch (NumberFormatException e) { return null; }
        return r;
    }

    public static List<String[]> parse(String s) {
        List<String[]> out = new ArrayList<>();
        if (s == null || !s.startsWith(FORMAT + "\n")) return out;
        String[] lines = s.split("\n");
        for (int i = 1; i < lines.length && out.size() < MAX_PROFILES; i++) {
            int bar = lines[i].indexOf('|');
            if (bar <= 0) continue;
            String name = lines[i].substring(0, bar), bands = lines[i].substring(bar + 1);
            if (validateName(name) == null && parseBands(bands) != null) out.add(new String[]{name, bands});
        }
        return out;
    }

    public static String serialize(List<String[]> l) {
        StringBuilder sb = new StringBuilder(FORMAT).append('\n');
        for (String[] e : l) sb.append(e[0]).append('|').append(e[1]).append('\n');
        return sb.toString();
    }
}
