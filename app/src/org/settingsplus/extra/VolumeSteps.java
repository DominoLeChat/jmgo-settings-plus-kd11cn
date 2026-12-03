package org.settingsplus.extra;

/** Fine-volume arithmetic (pure, unit-tested): 100 fine levels on top of native volume steps of 4. */
public final class VolumeSteps {
    private VolumeSteps() { }

    public static final int MAX = 100, COARSE = 4;

    public static int clamp(int v) { return Math.max(0, Math.min(MAX, v)); }
    /** Native volume used for a fine level: the next multiple of 4 at or above it. */
    public static int nativeFor(int v) { v = clamp(v); return v == 0 ? 0 : Math.min(MAX, (v + COARSE - 1) / COARSE * COARSE); }
    /** Attenuation for a fine level: 0, -6, -4 or -2 dB for 0, 1, 2 or 3 steps above a multiple of 4. */
    public static float gainDb(int v) { v = clamp(v); int r = v % COARSE; return v == 0 || r == 0 ? 0f : r * 2 - 8; }
    /** Fine level matching a native volume set elsewhere (rounded to a multiple of 4). */
    public static int fromNative(int n) { return clamp((clamp(n) + 2) / COARSE * COARSE); }

}
