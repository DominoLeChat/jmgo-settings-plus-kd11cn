package org.settingsplus.extra;

import android.accessibilityservice.AccessibilityService;
import android.content.Context;
import android.content.SharedPreferences;
import android.media.AudioManager;
import android.util.Log;
import android.view.KeyEvent;
import org.settingsplus.core.Item;
import org.settingsplus.hw.Device;

/**
 * Fine volume: 100 volume steps instead of 25 on the projector's speakers. The projector's own volume
 * moves in steps of 4; the steps in between are made by attenuating the sound by 2, 4 or 6 dB with the
 * shared DSP. Works through the Settings+ accessibility service (which sees the volume keys); falls back
 * to the normal volume when the sound goes to an external device or the DSP is not available.
 */
public final class FineVolume {
    private FineVolume() { }

    static final String TAG = "SettingsPlus.volume";
    private static final String PREFS = "fine_volume", KEY_ON = "enabled", KEY_LEVEL = "level";
    private static int level = -1;

    public static final int MAX = VolumeSteps.MAX;

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE); }
    public static boolean isEnabled(Context c) { return prefs(c).getBoolean(KEY_ON, false); }

    public static Item item() {
        Item t = new Item("fine_volume", Item.Type.TOGGLE, "Fine volume (100 steps)");
        t.summary("Needs the Settings+ remote keys service (Accessibility). Projector speakers only.");
        t.backend = new Item.Backend() {
            public int read(Context c) { return isEnabled(c) ? 1 : 0; }
            public boolean write(Context c, int v) { setEnabled(c, v != 0); return true; }
        };
        t.guard = new Item.Guard() {
            public String check(Context c, int v) {
                if (v == 0) return null;
                if (!SharedDsp.supported()) return "Needs Android 9 or newer.";
                if (!Device.isSupportedModel()) return "Only on the KD11CN.";
                return null;
            }
        };
        return t;
    }

    static void setEnabled(Context c, boolean on) {
        prefs(c).edit().putBoolean(KEY_ON, on).apply();
        if (!on) { SharedDsp.setInputGain(c, false, 0f); level = -1; }
    }

    /** Called by the accessibility service for every key. Returns true when the key was handled here. */
    public static boolean onKey(AccessibilityService s, KeyEvent e) {
        int k = e.getKeyCode();
        if (k != KeyEvent.KEYCODE_VOLUME_UP && k != KeyEvent.KEYCODE_VOLUME_DOWN) return false;
        if (!isEnabled(s) || !SharedDsp.supported()) return false;
        AudioManager am = (AudioManager) s.getSystemService(Context.AUDIO_SERVICE);
        if (am.getStreamMaxVolume(AudioManager.STREAM_MUSIC) != MAX || !SharedDsp.internalRoute(s)) {
            if (level >= 0) { SharedDsp.setInputGain(s, false, 0f); level = -1; }
            return false;
        }
        if (e.getAction() != KeyEvent.ACTION_DOWN) return true;
        int nat = am.getStreamVolume(AudioManager.STREAM_MUSIC);
        if (level < 0) level = prefs(s).getInt(KEY_LEVEL, VolumeSteps.fromNative(nat));
        if (VolumeSteps.nativeFor(level) != nat) level = VolumeSteps.fromNative(nat);    // changed by another app or the OEM UI
        int next = VolumeSteps.clamp(level + (k == KeyEvent.KEYCODE_VOLUME_UP ? 1 : -1));
        if (!apply(s, am, next)) return false;
        level = next;
        prefs(s).edit().putInt(KEY_LEVEL, level).apply();
        Osd.show(s, "Volume  " + level, level, MAX);
        return true;
    }

    private static boolean apply(Context c, AudioManager am, int v) {
        float g = VolumeSteps.gainDb(v);
        int nat = VolumeSteps.nativeFor(v);
        // Lower the gain first when the native volume goes up, so the sound never jumps.
        if (!SharedDsp.setInputGain(c, true, g)) {
            Log.w(TAG, "DSP lost, back to normal volume");
            SharedDsp.setInputGain(c, false, 0f);
            return false;
        }
        if (am.getStreamVolume(AudioManager.STREAM_MUSIC) != nat) am.setStreamVolume(AudioManager.STREAM_MUSIC, nat, 0);
        return true;
    }
}
