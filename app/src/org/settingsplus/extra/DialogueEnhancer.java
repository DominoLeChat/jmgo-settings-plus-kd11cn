package org.settingsplus.extra;

import android.util.Log;

/**
 * The MediaTek dialogue enhancer of the audio chip (levels 0 off to 3 high), reached through the small
 * native bridge app/native/audio_bridge.c. Unavailable (and harmless) when the bridge or the vendor
 * library is missing.
 */
public final class DialogueEnhancer {
    private DialogueEnhancer() { }

    static final String TAG = "SettingsPlus";
    private static boolean loaded;
    private static boolean triedLoad;

    private static native int nativeGet();
    private static native int nativeSet(int level);

    private static synchronized boolean load() {
        if (!triedLoad) {
            triedLoad = true;
            try { System.loadLibrary("settingsplus_audio"); loaded = true; }
            catch (Throwable t) { Log.i(TAG, "dialogue enhancer bridge not loaded: " + t); }
        }
        return loaded;
    }

    /** Current level 0..3, or -1 if unavailable. */
    public static synchronized int read() {
        if (!load()) return -1;
        int v = nativeGet();
        if (v < 0) Log.i(TAG, "dialogue enhancer read rc=" + v);
        return v < 0 ? -1 : v;
    }

    /** Writes the level and reads it back. */
    public static synchronized boolean write(int level) {
        if (!load() || level < 0 || level > 3) return false;
        int rc = nativeSet(level);
        if (rc != 0) { Log.w(TAG, "dialogue enhancer set " + level + " rc=" + rc); return false; }
        return nativeGet() == level;
    }
}
