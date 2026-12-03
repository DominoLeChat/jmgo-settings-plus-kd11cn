package org.settingsplus.mqtt;

import android.content.Context;
import android.media.AudioManager;
import org.settingsplus.feature.AutoRestore;
import org.settingsplus.feature.GamingMode;
import org.settingsplus.hw.Device;
import org.settingsplus.hw.Keys;
import org.settingsplus.hw.Middleware;
import org.settingsplus.hw.Projector;

/**
 * Write side of MQTT. Commands follow the same rules as the settings screens (blocking conditions,
 * mutual exclusions, Gaming mode busy). Returns "ok" or a refusal text.
 * Never implemented, by design: fan, thresholds, thermal protections, lasers.
 */
final class Cmds {
    private Cmds() { }

    static String exec(Context c, Ent e, String v) throws Exception {
        if (!e.key.equals("volume") && !Device.writesAllowed()) return "denied: " + Device.refusalReason();
        boolean on = v.equals("ON");
        Middleware mw = Middleware.get();
        switch (e.key) {
            case "gaming_mode": return GamingMode.request(c, on) ? "ok" : "busy";
            case "vrr": if (GamingMode.isBusy()) return "busy"; Projector.setVrr(on); return "ok";
            case "allm": if (GamingMode.isBusy()) return "busy"; Projector.setAllm(on); return "ok";
            case "high_refresh":
                if (GamingMode.isBusy()) return "busy";
                if (!on && Projector.vrr() == 1) return "blocked: VRR is on";
                Projector.setHighRefresh(on);
                return "ok";
            case "low_latency": {
                if (GamingMode.isBusy()) return "busy";
                if (v.equals("off")) { Projector.setLowLatencyMode(0); return "ok"; }
                Projector.setLowLatencyLevel(v.equals("ultra") ? 2 : 1);
                if (Projector.lowLatencyMode() <= 0) Projector.setLowLatencyMode(2);
                return "ok";
            }
            case "picture_mode": {
                int m = Sources.pictureModeValue(v.toLowerCase(java.util.Locale.US));
                if (m < 0) return "invalid";
                Projector.setPictureMode(m);
                return Projector.pictureMode() == m ? "ok" : "refused by firmware";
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
                if (on) { String why = Projector.aiDblBlocker(); if (why != null) return "blocked: " + why; }
                Projector.setAiDbl(on);
                AutoRestore.get(c).userSet(on ? 1 : 0);
                return "ok";
            }
            case "contrast_auto":
                if (on && Projector.iris() == 1) return "blocked: dynamic iris is on";
                mw.dlpSet(Keys.DLP_CONTRAST_AUTO, on ? 1 : 0);
                return "ok";
            case "iris":
                if (on && Projector.contrastAuto() == 1) return "blocked: Contrast Auto is on";
                mw.dlpSet(Keys.DLP_DYNAMIC_IRIS, on ? 1 : 0);
                return "ok";
            default: return "not supported";
        }
    }
}
