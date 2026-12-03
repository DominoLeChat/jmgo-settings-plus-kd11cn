package com.jmgo.setting.mqtt;

import android.content.Context;
import android.media.AudioManager;
import java.util.Locale;

/**
 * Write side. Every command goes through the same entry points as the Settings UI (data classes, DLP manager,
 * GamingMode), so the firmware automations and AutoRestore stay in charge. Returns "ok" or a refusal text.
 * Never implemented, by design: fan, dust removal, thresholds, thermal protections, lasers, Region Guard.
 */
final class Cmds {
    private static final String LL = "com.jmgo.setting.data.video.LowLatencyData";
    private static final String TV = "com.jmgo.systemlibrary.tv.ApiTVManager";
    private static final String PIC = "com.jmgo.systemlibrary.tv.ApiPictureManager";
    private static final String DLP = "com.jmgo.systemlibrary.projector.ApiDlpManager";
    private static final String GM = "com.jmgo.setting.recovery.GamingMode";

    static boolean gamingBusy() {
        try { return Boolean.TRUE.equals(Rf.scall(GM, "isBusy")); } catch (Throwable t) { return false; }
    }

    static String exec(Context c, Ent e, String v) throws Exception {
        boolean on = v.equals("ON");
        switch (e.key) {
            case "gaming_mode": {
                int r = Rf.i(Rf.scall(GM, "request", c, on ? 1 : 0), 0);
                return r == 1 ? "ok" : "busy";
            }
            case "vrr": if (gamingBusy()) return "busy"; Rf.call(Rf.kt(LL, c), "changeVrrMode", on ? 1 : 0); return "ok";
            case "allm": if (gamingBusy()) return "busy"; Rf.call(Rf.kt(LL, c), "changeAllmMode", on ? 1 : 0); return "ok";
            case "high_refresh":
                if (gamingBusy()) return "busy";
                Rf.call(Rf.kt("com.jmgo.setting.data.video.AisrData", c), "changeAutoRate", on);
                return "ok";
            case "low_latency": {
                if (gamingBusy()) return "busy";
                Object d = Rf.kt(LL, c);
                if (v.equals("off")) { Rf.call(d, "changeAutoLowLatencyMode", 0); return "ok"; }
                Rf.call(d, "changeAutoLowLatencyLevel", v.equals("ultra") ? 2 : 1);
                if (Rf.i(Rf.scall("com.jmgo.setting.recovery.OemSoundBinderClient", "getTvValue", 0x540, -1), 0) <= 0)
                    Rf.call(d, "changeAutoLowLatencyMode", 2);
                return "ok";
            }
            case "picture_mode": {
                Object en = Rf.enumVal(PIC + "$SYSTEM_PICTURE_MODE", v.toUpperCase(Locale.US));
                if (en == null) return "invalid";
                Rf.call(Rf.kt("com.jmgo.setting.data.video.PictureModeLivedata", c), "setPictureMode", en);
                return "ok";
            }
            case "source": {
                Object en = Rf.enumVal(TV + "$SYS_TV_SOURCE", v);
                if (en == null) return "invalid";
                return Boolean.TRUE.equals(Rf.call(Rf.single(TV, c), "setInputSource", en)) ? "ok" : "refused by firmware";
            }
            case "volume": {
                int pct;
                try { pct = Integer.parseInt(v.trim().split("\\.")[0]); } catch (Exception x) { return "invalid"; }
                if (pct < 0 || pct > 100) return "out of range";
                AudioManager am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
                int max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
                am.setStreamVolume(AudioManager.STREAM_MUSIC, Math.round(pct * max / 100f), 0);
                return "ok";
            }
            case "ai_dbl": {
                // same greying rules as the Video page: blocked while VRR / high refresh rate / office overlap
                if (on) {
                    if (Rf.i(Rf.call(Rf.single(TV, c), "getVrrMode"), 0) == 1) return "blocked: VRR is on";
                    if (Rf.i(Rf.call(Rf.single(PIC, c), "getAutoHighRefreshRate"), 0) == 1) return "blocked: high refresh rate is on";
                    Object pm = Rf.call(Rf.single(PIC, c), "getPictureMode");
                    if (pm != null && ((Enum<?>) pm).name().equals("OFFICEOVERLAP")) return "blocked: office overlap picture mode";
                }
                Rf.call(Rf.kt("com.jmgo.setting.data.video.brightness.BrightnessData", c), "setDynamicBlack", on ? 1 : 0);
                Rf.scall("com.jmgo.setting.recovery.AutoRestore", "userSet", on ? 1 : 0);   // same as the UI switch
                return "ok";
            }
            case "contrast_auto": {
                if (on && Rf.i(Rf.call(Rf.single(DLP, c), "get", 0x214), 0) == 1) return "blocked: dynamic iris is on";
                Rf.call(Rf.single(DLP, c), "set", 0x3b1, on ? 1 : 0);
                return "ok";
            }
            case "iris": {
                if (on && Rf.i(Rf.call(Rf.single(DLP, c), "get", 0x3b1), 0) == 1) return "blocked: Contrast Auto is on";
                Rf.call(Rf.kt("com.jmgo.setting.data.video.ApertureAdjustData", c), "setDAper", on ? 1 : 0);
                return "ok";
            }
            default: return "not supported";
        }
    }
}
