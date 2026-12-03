package com.jmgo.setting.update;

/** Version comparisons. Pure Java (unit-tested on the JVM). */
public final class Versions {
    private Versions() {}

    /** True only if {@code remote} is strictly higher: Android refuses equal or lower codes on update. */
    public static boolean isNewer(long remote, long installed) { return remote > installed; }

    /**
     * Compares dotted numeric versions such as firmware "1.1.52.6". Missing parts count as 0;
     * a non-numeric part makes the whole string compare as unknown (returns {@code null}).
     */
    public static Integer compareDotted(String a, String b) {
        if (a == null || b == null) return null;
        String[] x = a.trim().split("\\."), y = b.trim().split("\\.");
        int n = Math.max(x.length, y.length);
        for (int i = 0; i < n; i++) {
            Long p = part(x, i), q = part(y, i);
            if (p == null || q == null) return null;
            int c = Long.compare(p, q);
            if (c != 0) return c;
        }
        return 0;
    }

    private static Long part(String[] s, int i) {
        if (i >= s.length) return 0L;
        if (!s[i].matches("[0-9]{1,9}")) return null;
        return Long.parseLong(s[i]);
    }
}
