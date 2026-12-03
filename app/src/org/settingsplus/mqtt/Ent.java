package org.settingsplus.mqtt;

import java.util.ArrayList;
import java.util.List;

/** One Home Assistant entity. {@code stage} = the delivery step that introduces it (B=2 ... G=7). */
final class Ent {
    static final int STAGE = 7;   // build stage: 2=B 3=C 4=D 5=E 6=F 7=G

    final String key, name, group;
    final int stage;
    String comp = "sensor";       // read-only component: sensor | binary_sensor
    String devClass, unit, stateClass, cat, icon;
    double thr = 0;               // publish when |new-last| >= thr (analog values)
    boolean rel;                  // thr is a percentage of the last value
    String ctl;                   // null | switch | select | number
    int level;                    // command level 1..3
    String[] options;
    int min, max;
    boolean sensitive;
    boolean once;                 // published once per connection (versions)
    // runtime
    int fails;
    boolean dead;
    String lastPub;
    double lastNum = Double.NaN;

    Ent(String key, String name, String group, int stage) { this.key = key; this.name = name; this.group = group; this.stage = stage; }

    Ent bin() { comp = "binary_sensor"; return this; }
    Ent dc(String v) { devClass = v; return this; }
    Ent unit(String v) { unit = v; return this; }
    Ent meas() { stateClass = "measurement"; return this; }
    Ent diag() { cat = "diagnostic"; return this; }
    Ent thr(double v) { thr = v; return this; }
    Ent relThr(double pct) { thr = pct; rel = true; return this; }
    Ent sw(int level) { ctl = "switch"; this.level = level; comp = "binary_sensor"; return this; }
    Ent sel(int level, String... o) { ctl = "select"; this.level = level; options = o; return this; }
    Ent num(int level, int lo, int hi) { ctl = "number"; this.level = level; min = lo; max = hi; return this; }
    Ent sens() { sensitive = true; return this; }
    Ent once() { once = true; return this; }
    Ent icon(String v) { icon = v; return this; }

    boolean controllable() { return ctl != null; }

    static final List<Ent> ALL = new ArrayList<>();
    private static Ent add(Ent e) { ALL.add(e); return e; }

    static {
        // --- B: module counters (diagnostic) ---
        add(new Ent("mqtt_cpu_ms", "MQTT module CPU time", "diag", 2).unit("ms").meas().diag().icon("mdi:timer-outline"));
        add(new Ent("mqtt_publishes", "MQTT published messages", "diag", 2).meas().diag().icon("mdi:send"));
        add(new Ent("mqtt_reconnects", "MQTT reconnections", "diag", 2).meas().diag().icon("mdi:connection"));
        add(new Ent("mqtt_bytes", "MQTT traffic", "diag", 2).unit("B").dc("data_size").meas().diag());
        // --- C: gaming mode ---
        add(new Ent("gaming_mode", "Gaming mode", "state", 3).sw(1).icon("mdi:gamepad-variant"));
        // --- D: system group (standard Android APIs; projector temperatures/fans are not exposed to apps) ---
        add(new Ent("memory_available", "Memory available", "system", 4).unit("MB").dc("data_size").meas().relThr(5));
        add(new Ent("memory_total", "Memory total", "system", 4).unit("MB").dc("data_size").diag().once());
        add(new Ent("storage_free", "Storage free", "system", 4).unit("GB").dc("data_size").meas().relThr(5));
        add(new Ent("boot_time", "Last boot", "system", 4).dc("timestamp").diag().once());
        // --- E: state group ---
        add(new Ent("power", "Display", "state", 5).bin().dc("power").icon("mdi:projector"));
        add(new Ent("input_signal", "Input signal", "state", 5).icon("mdi:video-input-component"));
        add(new Ent("input_fps", "Input frame rate", "state", 5).unit("Hz").meas().thr(1));
        add(new Ent("vrr", "VRR", "state", 5).sw(1).icon("mdi:sync"));
        add(new Ent("allm", "ALLM", "state", 5).sw(1).icon("mdi:gamepad-round"));
        add(new Ent("high_refresh", "High refresh rate", "state", 5).sw(1).icon("mdi:refresh"));
        add(new Ent("low_latency", "Low latency", "state", 5).sel(1, "off", "normal", "ultra").icon("mdi:timer-sand"));
        add(new Ent("low_latency_active", "Low latency active", "state", 5).bin().diag());
        add(new Ent("ai_dbl", "AI Dynamic Black Level 2.0", "state", 5).sw(2).icon("mdi:contrast-box"));
        add(new Ent("iris", "Dynamic iris", "state", 5).sw(3).icon("mdi:camera-iris"));
        add(new Ent("contrast_auto", "Contrast Auto", "state", 5).sw(2).icon("mdi:contrast-circle"));
        add(new Ent("picture_mode", "Picture mode", "state", 5).sel(1, "standard", "soft", "vivid", "office", "cinema", "movie", "game", "user").icon("mdi:image-filter-hdr"));
        add(new Ent("memc", "MEMC level", "state", 5).icon("mdi:motion-play"));
        add(new Ent("hdr_detected", "HDR detected", "state", 5).bin().icon("mdi:hdr"));
        add(new Ent("hdr_mapping", "HDR mapping level", "state", 5).icon("mdi:hdr"));
        add(new Ent("cct", "Color temperature", "state", 5).icon("mdi:thermometer-lines"));
        // --- E: automations ---
        add(new Ent("autorestore_memory", "AutoRestore AI DBL memory", "automation", 5).icon("mdi:restore"));
        add(new Ent("autorestore_pending", "AI DBL paused by a blocking condition", "automation", 5).bin().icon("mdi:pause-circle-outline"));
        // --- F: picture levels / volume ---
        add(new Ent("brightness", "Brightness", "picture", 6).meas().thr(2).icon("mdi:brightness-6"));
        add(new Ent("contrast", "Contrast", "picture", 6).meas().thr(2).icon("mdi:contrast"));
        add(new Ent("volume", "Volume", "picture", 6).unit("%").meas().thr(1).num(1, 0, 100).icon("mdi:volume-high"));
        add(new Ent("mute", "Mute", "picture", 6).bin().icon("mdi:volume-off"));
        // --- G: network, versions, sensitive ---
        add(new Ent("wifi_rssi", "Wi-Fi signal", "network", 7).dc("signal_strength").unit("dBm").meas().thr(5).diag());
        add(new Ent("firmware", "Firmware version", "versions", 7).diag().once());
        add(new Ent("dlp_version", "DLP version", "versions", 7).diag().once());
        add(new Ent("dlp_model", "DLP model", "versions", 7).diag().once());
        add(new Ent("apk_version", "Settings+ version", "versions", 7).diag().once());
        add(new Ent("wifi_ssid", "Wi-Fi network", "network", 7).sens().diag());
        add(new Ent("wifi_bssid", "Wi-Fi access point", "network", 7).sens().diag());
        add(new Ent("ip_address", "IP address", "network", 7).sens().diag());
        add(new Ent("foreground_app", "Foreground app", "state", 7).sens().icon("mdi:application"));
    }

    static Ent find(String key) { for (Ent e : ALL) if (e.key.equals(key)) return e; return null; }
}
