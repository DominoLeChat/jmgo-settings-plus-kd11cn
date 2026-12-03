package org.settingsplus.extra;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;
import org.settingsplus.hw.Middleware;
import org.settingsplus.hw.SystemApi;

/**
 * The MediaTek "AI vocal separation" (AIVS) of the audio chip: separate levels for voices and for the
 * rest (music, effects). "AI night" uses it to keep voices at full level and the rest at 35 %, together
 * with the firmware's automatic volume control (AVC). The firmware's own values are saved before the
 * first change and written back when both options are off. Blocking calls: use a worker thread.
 */
public final class AiSound {
    private AiSound() { }

    static final String TAG = "SettingsPlus";
    static final String P_ENABLE = "vendor.mtk.aivs.debug.enable";
    static final String P_VOICE = "vendor.mtk.aivs.debug.voice.percentage";
    static final String P_MUSIC = "vendor.mtk.aivs.debug.accomp.percentage";
    /** Automatic volume control: written with key 0x1f, read with 0x407. */
    static final int AVC_SET = 0x1f, AVC_GET = 0x407;
    static final int NIGHT_VOICE = 100, NIGHT_MUSIC = 35;

    static final String PREFS = "ai_sound", KEY_VOCAL = "vocal", KEY_VOICE = "voice", KEY_MUSIC = "music", KEY_NIGHT = "night",
        KEY_ORIG = "orig_mix", KEY_AVC = "orig_avc";

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE); }
    public static boolean vocalOn(Context c) { return prefs(c).getBoolean(KEY_VOCAL, false); }
    public static boolean nightOn(Context c) { return prefs(c).getBoolean(KEY_NIGHT, false); }
    static int voice(Context c) { return prefs(c).getInt(KEY_VOICE, 100); }
    static int music(Context c) { return prefs(c).getInt(KEY_MUSIC, 100); }

    /** True if the firmware exposes the AIVS properties. */
    public static boolean available() {
        return !SystemApi.prop(P_VOICE).isEmpty() || !SystemApi.prop(P_ENABLE).isEmpty();
    }

    /** The mix to apply, {voice, music}, or null when both options are off. */
    static int[] wanted(boolean night, boolean vocal, int voice, int music) {
        if (night) return new int[] {NIGHT_VOICE, NIGHT_MUSIC};
        if (vocal) return new int[] {clamp(voice), clamp(music)};
        return null;
    }

    static int clamp(int v) { return Math.max(0, Math.min(100, v)); }

    /** Brings the chip in line with the saved options. Returns true if every value reads back. */
    public static synchronized boolean apply(Context c) {
        SharedPreferences p = prefs(c);
        boolean ok = true;
        int[] mix = wanted(nightOn(c), vocalOn(c), voice(c), music(c));
        if (mix != null) {
            if (!p.contains(KEY_ORIG)) {
                String orig = SystemApi.prop(P_ENABLE) + "," + SystemApi.prop(P_VOICE) + "," + SystemApi.prop(P_MUSIC);
                p.edit().putString(KEY_ORIG, orig).commit();
            }
            ok &= SystemApi.setProp(c, P_VOICE, String.valueOf(mix[0]));
            ok &= SystemApi.setProp(c, P_MUSIC, String.valueOf(mix[1]));
            ok &= SystemApi.setProp(c, P_ENABLE, "1");
        } else if (p.contains(KEY_ORIG)) {
            String[] o = p.getString(KEY_ORIG, ",,").split(",", -1);
            if (o.length == 3) {
                if (!o[1].isEmpty()) ok &= SystemApi.setProp(c, P_VOICE, o[1]);
                if (!o[2].isEmpty()) ok &= SystemApi.setProp(c, P_MUSIC, o[2]);
                ok &= SystemApi.setProp(c, P_ENABLE, o[0].isEmpty() ? "0" : o[0]);
            }
            if (ok) p.edit().remove(KEY_ORIG).commit();
        }
        ok &= applyAvc(c);
        Log.i(TAG, "ai sound: mix=" + (mix == null ? "firmware" : mix[0] + "/" + mix[1]) + " ok=" + ok);
        return ok;
    }

    static boolean applyAvc(Context c) {
        SharedPreferences p = prefs(c);
        Middleware m = Middleware.get();
        if (nightOn(c)) {
            int now = m.tvGet(AVC_GET);
            if (now == Middleware.UNAVAILABLE) return false;
            if (!p.contains(KEY_AVC)) p.edit().putInt(KEY_AVC, now).commit();
            return now == 1 || m.tvSet(AVC_SET, 1, -1);
        }
        if (!p.contains(KEY_AVC)) return true;
        int orig = p.getInt(KEY_AVC, 0);
        boolean ok = m.tvGet(AVC_GET) == orig || m.tvSet(AVC_SET, orig, -1);
        if (ok) p.edit().remove(KEY_AVC).commit();
        return ok;
    }

    static boolean set(Context c, String key, boolean on) {
        prefs(c).edit().putBoolean(key, on).commit();
        return apply(c);
    }

    static boolean level(Context c, String key, int v) {
        prefs(c).edit().putInt(key, clamp(v)).commit();
        return !vocalOn(c) || nightOn(c) || apply(c);
    }
}
