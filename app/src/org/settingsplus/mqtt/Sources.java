package org.settingsplus.mqtt;

import android.app.ActivityManager;
import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.media.AudioManager;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.Environment;
import android.os.StatFs;
import android.os.SystemClock;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;
import org.settingsplus.feature.AutoRestore;
import org.settingsplus.feature.GamingMode;
import org.settingsplus.hw.Keys;
import org.settingsplus.hw.Middleware;
import org.settingsplus.hw.Projector;

/** Read side of MQTT: every value comes from the same reads the settings screens use. */
final class Sources {
    private static final String[] PICTURE_MODES = new String[24];
    static {
        PICTURE_MODES[Keys.PM_DYNAMIC] = "dynamic"; PICTURE_MODES[Keys.PM_STANDARD] = "standard"; PICTURE_MODES[Keys.PM_SOFT] = "soft";
        PICTURE_MODES[Keys.PM_USER] = "user"; PICTURE_MODES[Keys.PM_GAME] = "game"; PICTURE_MODES[Keys.PM_AUTO] = "auto";
        PICTURE_MODES[Keys.PM_PC] = "pc"; PICTURE_MODES[Keys.PM_VIVID] = "vivid"; PICTURE_MODES[Keys.PM_NATURAL] = "natural";
        PICTURE_MODES[Keys.PM_SPORTS] = "sports"; PICTURE_MODES[Keys.PM_USER1] = "user1"; PICTURE_MODES[Keys.PM_OFFICE] = "office";
        PICTURE_MODES[Keys.PM_CINEMA] = "cinema"; PICTURE_MODES[Keys.PM_MOVIE] = "movie"; PICTURE_MODES[Keys.PM_AI] = "ai";
        PICTURE_MODES[Keys.PM_STANDARD_OVERLAP] = "standard_overlap"; PICTURE_MODES[Keys.PM_GAME_OVERLAP] = "game_overlap";
        PICTURE_MODES[Keys.PM_OFFICE_OVERLAP] = "office_overlap";
    }

    static String pictureModeName(int v) { return v >= 0 && v < PICTURE_MODES.length && PICTURE_MODES[v] != null ? PICTURE_MODES[v] : null; }

    static int pictureModeValue(String name) {
        for (int i = 0; i < PICTURE_MODES.length; i++) if (name.equals(PICTURE_MODES[i])) return i;
        return -1;
    }

    private final Context c;
    private final MqttService svc;

    Sources(Context c, MqttService svc) { this.c = c; this.svc = svc; }

    void newCycle() { }

    static String fmt(double d) {
        if (Math.abs(d - Math.rint(d)) < 0.05) return Long.toString(Math.round(d));
        return String.format(Locale.US, "%.1f", d);
    }

    private static String onOff(boolean b) { return b ? "ON" : "OFF"; }
    private static String sw(int v) { return v == Middleware.UNAVAILABLE ? null : onOff(v == 1); }
    private static String num(int v) { return v == Middleware.UNAVAILABLE ? null : Integer.toString(v); }

    /** @return payload, or null when the value is not available right now. */
    String read(Ent e) throws Exception {
        Middleware mw = Middleware.get();
        switch (e.key) {
            case "mqtt_cpu_ms": return Long.toString(svc.cpuMs());
            case "mqtt_publishes": return Long.toString(svc.publishes);
            case "mqtt_reconnects": return Long.toString(svc.reconnects);
            case "mqtt_bytes": return Long.toString(svc.totalBytes());
            case "gaming_mode": return onOff(GamingMode.isOn());
            case "power": return onOff(svc.screenOn);

            // --- system (standard APIs) ---
            case "memory_available": case "memory_total": {
                ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
                ((ActivityManager) c.getSystemService(Context.ACTIVITY_SERVICE)).getMemoryInfo(mi);
                return fmt((e.key.equals("memory_total") ? mi.totalMem : mi.availMem) / (1024.0 * 1024.0));
            }
            case "storage_free": {
                StatFs fs = new StatFs(Environment.getDataDirectory().getPath());
                return fmt(fs.getAvailableBytes() / (1024.0 * 1024.0 * 1024.0));
            }
            case "boot_time": {
                long boot = (System.currentTimeMillis() - SystemClock.elapsedRealtime()) / 60000L * 60000L;
                SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'+00:00'", Locale.US);
                f.setTimeZone(TimeZone.getTimeZone("UTC"));
                return f.format(new Date(boot));
            }

            // --- states ---
            case "input_signal": {
                if (!mw.isSignalLocked()) return "no signal";
                String s = mw.getInputResolution();
                return s == null ? null : s.trim();
            }
            case "input_fps": { int v = mw.getInputFrameRate(); return v > 0 && v != Middleware.UNAVAILABLE ? Integer.toString(v) : null; }
            case "vrr": return sw(Projector.vrr());
            case "allm": return sw(Projector.allm());
            case "high_refresh": return sw(Projector.highRefresh());
            case "low_latency": {
                int mode = Projector.lowLatencyMode(), level = Projector.lowLatencyLevel();
                if (mode == Middleware.UNAVAILABLE) return null;
                return mode == 0 ? "off" : (level == 2 ? "ultra" : "normal");
            }
            case "low_latency_active": return sw(Projector.lowLatencyActive());
            case "ai_dbl": return sw(Projector.aiDbl());
            case "iris": return sw(Projector.iris());
            case "contrast_auto": return sw(Projector.contrastAuto());
            case "picture_mode": return pictureModeName(Projector.pictureMode());
            case "memc": return num(mw.tvGet(Keys.GET_MEMC, 0));
            case "hdr_detected": { int v = mw.tvGet(Keys.GET_HDR_STATUS, 1); return v == Middleware.UNAVAILABLE ? null : onOff(v > 0); }
            case "hdr_mapping": return num(mw.tvGet(Keys.HDR_TONE_MAPPING));
            case "cct": {
                int v = mw.tvGet(Keys.GET_COLOR_TEMP, 0);
                return v == 0 ? "custom" : v == 1 ? "warm" : v == 2 ? "standard" : v == 3 ? "cool" : null;
            }

            // --- automations ---
            case "autorestore_memory": {
                int w = AutoRestore.get(c).wanted();
                return w == 1 ? "on" : (w == 0 ? "off" : "unknown");
            }
            case "autorestore_pending": return onOff(AutoRestore.get(c).isPaused());

            // --- picture / volume ---
            case "brightness": return num(Projector.brightness());
            case "contrast": return num(mw.tvGet(Keys.GET_CONTRAST, 0));
            case "volume": {
                AudioManager am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
                int max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
                return max <= 0 ? null : Integer.toString(Math.round(am.getStreamVolume(AudioManager.STREAM_MUSIC) * 100f / max));
            }
            case "mute": {
                AudioManager am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
                return onOff((Boolean) AudioManager.class.getMethod("isStreamMute", int.class).invoke(am, AudioManager.STREAM_MUSIC));
            }

            // --- network / versions ---
            case "wifi_rssi": { WifiInfo w = wifi(); return w == null || w.getRssi() <= -127 ? null : Integer.toString(w.getRssi()); }
            case "wifi_ssid": { WifiInfo w = wifi(); return w == null ? null : w.getSSID().replace("\"", ""); }
            case "wifi_bssid": { WifiInfo w = wifi(); return w == null ? null : w.getBSSID(); }
            case "ip_address": {
                WifiInfo w = wifi();
                if (w == null) return null;
                int ip = w.getIpAddress();
                return (ip & 0xff) + "." + ((ip >> 8) & 0xff) + "." + ((ip >> 16) & 0xff) + "." + ((ip >> 24) & 0xff);
            }
            case "firmware": return android.os.Build.VERSION.INCREMENTAL;
            case "dlp_version": return trim(mw.dlpGetString(Keys.DLP_FW_VERSION));
            case "dlp_model": return trim(mw.dlpGetString(Keys.DLP_MODEL));
            case "apk_version": {
                android.content.pm.PackageInfo pi = c.getPackageManager().getPackageInfo(c.getPackageName(), 0);
                return pi.versionName + " (" + pi.versionCode + ")";
            }
            case "foreground_app": return foreground();
            default: return null;
        }
    }

    private static String trim(String s) { return s == null || s.trim().length() == 0 ? null : s.trim(); }

    private WifiInfo wifi() {
        WifiManager wm = (WifiManager) c.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
        return wm == null ? null : wm.getConnectionInfo();
    }

    private String foreground() {
        UsageStatsManager u = (UsageStatsManager) c.getSystemService(Context.USAGE_STATS_SERVICE);
        if (u == null) return null;
        long now = System.currentTimeMillis();
        UsageEvents ev = u.queryEvents(now - 10 * 60000L, now);
        UsageEvents.Event e = new UsageEvents.Event();
        String last = null;
        while (ev != null && ev.hasNextEvent()) {
            ev.getNextEvent(e);
            if (e.getEventType() == UsageEvents.Event.MOVE_TO_FOREGROUND) last = e.getPackageName();
        }
        return last;
    }
}
