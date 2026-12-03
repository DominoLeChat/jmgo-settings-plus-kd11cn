package org.settingsplus.mqtt;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.database.ContentObserver;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.Uri;
import android.os.Build;
import android.os.Debug;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.Log;
import java.io.IOException;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * MQTT -> Home Assistant publisher. One network thread ("MqttPub"), blocking select, QoS 0, last value per topic,
 * publish on change only. When the option is disabled nothing is registered and no thread exists.
 * Logcat tag: MqttPub.
 */
public final class MqttService {
    static final String TAG = "MqttPub";
    private static final Charset UTF8 = Charset.forName("UTF-8");
    static final int S_DISABLED = 0, S_WAIT_NET = 1, S_CONNECTING = 2, S_CONNECTED = 3, S_ERROR = 4, S_STANDBY = 5;

    private static MqttService inst;

    final Context app;
    final MqttSettings st;
    private Thread thread;
    private volatile boolean stopFlag;
    private volatile boolean reconfig;
    private final Object lock = new Object();
    private MqttClient client;           // owned by the thread
    private Sources src;
    volatile boolean netOk = true;
    volatile boolean netChanged;
    volatile boolean screenOn = true;
    volatile int state = S_DISABLED;
    volatile String lastError = "";
    private final Set<String> dirty = new LinkedHashSet<>();
    private boolean fullRefresh;
    private final List<Object[]> sched = new ArrayList<>();   // {Long dueMs, String key}
    private final Set<String> warned = new HashSet<>();
    private long lastLevel3;
    private long lastDiag;
    // counters
    private volatile long cpuNs;
    volatile long publishes, reconnects, wakeups, cmdCount, ignoredRetained;
    private long bytesDone;
    private MqttClient testing;
    // registrations
    private BroadcastReceiver screenRx, netRx;
    private ConnectivityManager.NetworkCallback netCb;
    private ContentObserver obsDbl, obsHfr;
    private SharedPreferences.OnSharedPreferenceChangeListener arListener;
    private Handler main;

    private MqttService(Context c) { app = c.getApplicationContext(); st = new MqttSettings(app); main = new Handler(Looper.getMainLooper()); }

    // ---------------------------------------------------------------- public API
    /** Called from App.onCreate: does nothing at all unless the option is enabled. */
    public static synchronized void start(Context c) {
        try {
            if (inst == null) inst = new MqttService(c);
            if (inst.st.enabled()) inst.startThread();
        } catch (Throwable t) { Log.w(TAG, "start failed: " + t); }
    }

    /** Called by the settings page after any change. */
    public static synchronized void applySettings(Context c) {
        try {
            if (inst == null) inst = new MqttService(c);
            if (inst.st.enabled()) { if (inst.thread == null || !inst.thread.isAlive()) inst.startThread(); else { inst.reconfig = true; inst.signal(); } }
            else inst.stopThread();
        } catch (Throwable t) { Log.w(TAG, "apply failed: " + t); }
    }

    /** True when the user enabled MQTT (the background service must then run). */
    public static boolean isEnabled(Context c) {
        return c.getSharedPreferences(MqttSettings.PREFS, Context.MODE_PRIVATE).getBoolean("enabled", false);
    }

    public static synchronized MqttService get(Context c) { if (inst == null) inst = new MqttService(c); return inst; }

    public String statusText() {
        switch (state) {
            case S_CONNECTED: return "connected";
            case S_CONNECTING: return "connecting";
            case S_WAIT_NET: return "disconnected (waiting for network)";
            case S_STANDBY: return "disconnected (standby)";
            case S_ERROR: return "error";
            default: return st.enabled() ? "disconnected" : "disabled";
        }
    }
    public String lastErrorText() { return lastError.length() == 0 ? "none" : lastError; }
    public String countersText() {
        return String.format(Locale.US, "CPU %d ms, published %d, reconnects %d, traffic %d B, wakeups %d, commands %d",
            cpuMs(), publishes, reconnects, totalBytes(), wakeups, cmdCount);
    }

    /** Test connection from the UI thread's background; result delivered on the main thread. */
    public void testConnection(final Runnable done, final String[] result) {
        new Thread(new Runnable() {
            public void run() {
                MqttClient t = new MqttClient();
                try {
                    if (st.host().length() == 0) throw new IOException("broker host is empty");
                    t.connect(st.host(), st.port(), st.clientId() + "-test", st.user(), st.password(), 30, null, null, false, 6000, null);
                    t.close(true);
                    result[0] = "OK: connected to " + st.host() + ":" + st.port();
                } catch (Throwable e) { result[0] = "Error: " + e.getMessage(); t.close(false); }
                main.post(done);
            }
        }, "MqttTest").start();
    }

    // ---------------------------------------------------------------- counters
    long cpuMs() { return cpuNs / 1000000L; }
    long totalBytes() { MqttClient c = client; return bytesDone + (c == null ? 0 : c.bytesIn + c.bytesOut); }
    void logOnce(String tag, String msg) { if (warned.add(tag)) Log.w(TAG, msg); }

    // ---------------------------------------------------------------- lifecycle
    private synchronized void startThread() {
        if (thread != null && thread.isAlive()) { reconfig = true; signal(); return; }
        stopFlag = false; reconfig = false;
        registerListeners();
        thread = new Thread(new Runnable() { public void run() { loop(); } }, "MqttPub");
        thread.setDaemon(true);
        thread.start();
    }

    private synchronized void stopThread() {
        stopFlag = true;
        signal();
        unregisterListeners();
        state = S_DISABLED;
    }

    void signal() {
        synchronized (lock) { lock.notifyAll(); }
        MqttClient c = client;
        if (c != null) c.wakeup();
    }

    private void mark(String... keys) { synchronized (lock) { for (String k : keys) dirty.add(k); } signal(); }

    // ---------------------------------------------------------------- Android events (cheap: they only mark and wake)
    private void registerListeners() {
        try {
            ConnectivityManager cm = (ConnectivityManager) app.getSystemService(Context.CONNECTIVITY_SERVICE);
            android.net.NetworkInfo ni = cm.getActiveNetworkInfo();
            netOk = ni != null && ni.isConnected();
            netCb = new ConnectivityManager.NetworkCallback() {
                public void onAvailable(Network n) { netOk = true; netChanged = true; mark("wifi_rssi", "wifi_ssid", "wifi_bssid", "ip_address"); }
                public void onLost(Network n) { netOk = false; netChanged = true; signal(); }
            };
            // registerDefaultNetworkCallback is API 24; called by reflection because the app compiles against API 23
            ConnectivityManager.class.getMethod("registerDefaultNetworkCallback", ConnectivityManager.NetworkCallback.class).invoke(cm, netCb);
        } catch (Throwable t) { logOnce("net", "network callback: " + t); netOk = true; }
        try {
            screenRx = new BroadcastReceiver() {
                public void onReceive(Context c, Intent i) {
                    boolean on = Intent.ACTION_SCREEN_ON.equals(i.getAction());
                    screenOn = on;
                    synchronized (lock) { if (on) fullRefresh = true; dirty.add("power"); }
                    signal();
                }
            };
            IntentFilter f = new IntentFilter();
            f.addAction(Intent.ACTION_SCREEN_ON); f.addAction(Intent.ACTION_SCREEN_OFF);
            app.registerReceiver(screenRx, f);
            android.os.PowerManager pm = (android.os.PowerManager) app.getSystemService(Context.POWER_SERVICE);
            screenOn = pm == null || pm.isInteractive();
        } catch (Throwable t) { logOnce("screen", "screen receiver: " + t); }
        try {
            netRx = new BroadcastReceiver() {
                public void onReceive(Context c, Intent i) {
                    String a = i.getAction();
                    if ("android.net.wifi.RSSI_CHANGED".equals(a)) mark("wifi_rssi");
                    else if ("android.media.VOLUME_CHANGED_ACTION".equals(a) || "android.media.STREAM_MUTE_CHANGED_ACTION".equals(a)) mark("volume", "mute");
                }
            };
            IntentFilter f = new IntentFilter();
            f.addAction("android.net.wifi.RSSI_CHANGED");
            f.addAction("android.media.VOLUME_CHANGED_ACTION");
            f.addAction("android.media.STREAM_MUTE_CHANGED_ACTION");
            app.registerReceiver(netRx, f);
        } catch (Throwable t) { logOnce("rx", "event receiver: " + t); }
        try {
            obsDbl = new ContentObserver(main) { public void onChange(boolean s) { mark("ai_dbl", "autorestore_pending"); } };
            obsHfr = new ContentObserver(main) { public void onChange(boolean s) { mark("high_refresh"); } };
            app.getContentResolver().registerContentObserver(Settings.System.getUriFor("dynamic_black_enabled"), false, obsDbl);
            app.getContentResolver().registerContentObserver(Settings.System.getUriFor("jmgo_auto_high_refresh_rate"), false, obsHfr);
        } catch (Throwable t) { logOnce("obs", "content observers: " + t); }
        try {
            arListener = new SharedPreferences.OnSharedPreferenceChangeListener() {
                public void onSharedPreferenceChanged(SharedPreferences p, String k) { mark("autorestore_memory", "autorestore_pending", "ai_dbl"); }
            };
            app.getSharedPreferences(org.settingsplus.feature.AutoRestore.PREFS_NAME, Context.MODE_PRIVATE).registerOnSharedPreferenceChangeListener(arListener);
        } catch (Throwable t) { logOnce("arl", "autorestore listener: " + t); }
    }

    private void unregisterListeners() {
        try { if (netCb != null) ((ConnectivityManager) app.getSystemService(Context.CONNECTIVITY_SERVICE)).unregisterNetworkCallback(netCb); } catch (Throwable ignored) { }
        try { if (screenRx != null) app.unregisterReceiver(screenRx); } catch (Throwable ignored) { }
        try { if (netRx != null) app.unregisterReceiver(netRx); } catch (Throwable ignored) { }
        try { if (obsDbl != null) app.getContentResolver().unregisterContentObserver(obsDbl); } catch (Throwable ignored) { }
        try { if (obsHfr != null) app.getContentResolver().unregisterContentObserver(obsHfr); } catch (Throwable ignored) { }
        try { if (arListener != null) app.getSharedPreferences(org.settingsplus.feature.AutoRestore.PREFS_NAME, Context.MODE_PRIVATE).unregisterOnSharedPreferenceChangeListener(arListener); } catch (Throwable ignored) { }
        netCb = null; screenRx = null; netRx = null; obsDbl = null; obsHfr = null; arListener = null;
    }

    // ---------------------------------------------------------------- main loop
    private void loop() {
        Log.i(TAG, "thread started");
        long backoff = 5000;
        src = new Sources(app, this);
        while (!stopFlag) {
            if (!st.enabled()) break;
            reconfig = false;
            if (st.host().length() == 0) { state = S_ERROR; lastError = "broker host is empty"; waitUntil(Long.MAX_VALUE / 4, false); continue; }
            if (!netOk) { state = S_WAIT_NET; waitUntil(Long.MAX_VALUE / 4, true); backoff = 5000; continue; }
            if (!screenOn && !st.standbyConnected()) { state = S_STANDBY; waitUntil(Long.MAX_VALUE / 4, false, true); continue; }
            state = S_CONNECTING;
            client = new MqttClient();
            boolean ok = false;
            try {
                session();
                ok = true;
            } catch (Throwable e) {
                lastError = String.valueOf(e.getMessage());
                state = S_ERROR;
                Log.w(TAG, "session ended: " + lastError);
            } finally {
                bytesDone += client.bytesIn + client.bytesOut;
                client.close(false);
                client = null;
            }
            if (stopFlag || !st.enabled()) break;
            if (reconfig || ok) { backoff = 5000; continue; }
            reconnects++;
            long jitter = new Random().nextInt(1000);
            waitUntil(MqttClient.now() + backoff + jitter, true);
            backoff = Math.min(300000, backoff * 2);
        }
        // graceful goodbye if still connected is handled inside session(); here only housekeeping
        state = S_DISABLED;
        Log.i(TAG, "thread stopped");
    }

    private void waitUntil(long deadline, boolean breakOnNet) { waitUntil(deadline, breakOnNet, false); }

    private void waitUntil(long deadline, boolean breakOnNet, boolean breakOnScreen) {
        synchronized (lock) {
            netChanged = false;
            while (!stopFlag && !reconfig) {
                long left = deadline - MqttClient.now();
                if (left <= 0) return;
                if (breakOnNet && netChanged) return;
                if (breakOnScreen && screenOn) return;
                try { lock.wait(Math.min(left, 3600000L)); } catch (InterruptedException e) { return; }
            }
        }
    }

    private long cpuStart;
    private void cpuBegin() { cpuStart = Debug.threadCpuTimeNanos(); }
    private void cpuEnd() { cpuNs += Debug.threadCpuTimeNanos() - cpuStart; }

    private String t(String suffix) { return st.prefix() + "/" + suffix; }

    private void session() throws Exception {
        final MqttClient c = client;
        final String willTopic = t("status");
        cpuBegin();
        c.connect(st.host(), st.port(), st.clientId(), st.user(), st.password(), 90, willTopic, "offline".getBytes(UTF8), true, 8000,
            new MqttClient.Listener() { public void onMessage(String topic, byte[] p, boolean r) { onIncoming(topic, p, r); } });
        state = S_CONNECTED;
        lastError = "";
        Log.i(TAG, "connected to " + st.host() + ":" + st.port());
        for (Ent e : Ent.ALL) { e.lastPub = null; e.lastNum = Double.NaN; }
        publish(willTopic, "online", true);
        publishDiscovery();
        if (st.control()) c.subscribe(t("+/set"));
        long interval = st.intervalSec() * 1000L;
        long nextPoll = MqttClient.now();   // first cycle immediately
        fullRefresh = false;
        boolean standbyAnnounced = false;
        while (!stopFlag && !reconfig && st.enabled()) {
            long now = MqttClient.now();
            if (!netOk) throw new IOException("network lost");
            // standby handling
            if (!screenOn) {
                if (!standbyAnnounced) { refresh(oneKey("power"), true); standbyAnnounced = true; }
                if (!st.standbyConnected()) {
                    publish(willTopic, "offline", true);
                    c.close(true);
                    state = S_STANDBY;
                    cpuEnd();
                    return;
                }
            } else if (standbyAnnounced) { standbyAnnounced = false; fullRefresh = true; }
            // events
            Set<String> d;
            boolean full;
            synchronized (lock) { d = new LinkedHashSet<>(dirty); dirty.clear(); full = fullRefresh; fullRefresh = false; }
            if (full) { nextPoll = now; }
            if (!d.isEmpty()) refresh(d, false);
            // scheduled read-backs after commands
            runScheduled(now);
            // periodic cycle (screen on only)
            if (screenOn && now >= nextPoll) {
                boolean diag = now - lastDiag >= 300000L || lastDiag == 0;
                if (diag) lastDiag = now;
                pollAll(diag);
                nextPoll = MqttClient.now() + interval;
            }
            c.pingIfDue();
            long wait = c.msToPing();
            if (screenOn) wait = Math.min(wait, Math.max(1, nextPoll - MqttClient.now()));
            long sd = nextSched();
            if (sd >= 0) wait = Math.min(wait, Math.max(1, sd - MqttClient.now()));
            cpuEnd();
            c.poll(wait);
            wakeups++;
            cpuBegin();
        }
        // orderly stop / reconfiguration: tell Home Assistant when the option is switched off
        if (!st.enabled() || stopFlag) publish(willTopic, "offline", true);
        c.close(true);
        cpuEnd();
    }

    private Set<String> oneKey(String k) { Set<String> s = new HashSet<>(); s.add(k); return s; }

    // ---------------------------------------------------------------- entities
    private boolean active(Ent e) {
        return e.stage <= Ent.STAGE && !e.dead && st.group(e.group) && (!e.sensitive || st.sensitive());
    }

    boolean canControl(Ent e) {
        if (e.ctl == null || !st.control()) return false;
        int need = e.key.equals("gaming_mode") ? 3 : (e.level == 3 ? 7 : 6);
        if (Ent.STAGE < need) return false;
        if (e.level == 3 && !st.hardware()) return false;
        return true;
    }

    private String compFor(Ent e) { return canControl(e) ? e.ctl : (e.ctl != null ? (e.ctl.equals("switch") ? "binary_sensor" : "sensor") : e.comp); }

    private String cfgTopic(String comp, String key) { return st.discovery() + "/" + comp + "/jmgo_" + st.devId() + "/" + key + "/config"; }

    private void publishDiscovery() throws Exception {
        SharedPreferences p = st.p;
        Set<String> old = new HashSet<>(p.getStringSet("disc_topics", new HashSet<String>()));
        Set<String> now = new HashSet<>();
        JSONObject dev = new JSONObject();
        dev.put("identifiers", new JSONArray().put("jmgo_" + st.devId()));
        dev.put("name", "JMGO Projector");
        dev.put("manufacturer", "JMGO");
        dev.put("model", "KD11CN");
        dev.put("sw_version", Build.DISPLAY);
        for (Ent e : Ent.ALL) {
            if (!active(e)) continue;
            String comp = compFor(e);
            String ct = cfgTopic(comp, e.key);
            JSONObject o = new JSONObject();
            o.put("name", e.name);
            o.put("unique_id", "jmgo_" + st.devId() + "_" + e.key);
            o.put("state_topic", t(e.key + "/state"));
            o.put("availability_topic", t("status"));
            o.put("payload_available", "online");
            o.put("payload_not_available", "offline");
            o.put("device", dev);
            if (e.icon != null) o.put("icon", e.icon);
            if (e.cat != null) o.put("entity_category", e.cat);
            if (e.devClass != null && !comp.equals("switch") && !comp.equals("select") && !comp.equals("number")) o.put("device_class", e.devClass);
            if (comp.equals("sensor") || comp.equals("number")) {
                if (e.unit != null) o.put("unit_of_measurement", e.unit);
                if (e.stateClass != null && comp.equals("sensor")) o.put("state_class", e.stateClass);
            }
            if (comp.equals("binary_sensor")) { o.put("payload_on", "ON"); o.put("payload_off", "OFF"); }
            if (comp.equals("switch")) {
                o.put("command_topic", t(e.key + "/set")); o.put("payload_on", "ON"); o.put("payload_off", "OFF");
                o.put("state_on", "ON"); o.put("state_off", "OFF");
            }
            if (comp.equals("select")) {
                o.put("command_topic", t(e.key + "/set"));
                JSONArray a = new JSONArray(); for (String s : e.options) a.put(s); o.put("options", a);
            }
            if (comp.equals("number")) {
                o.put("command_topic", t(e.key + "/set")); o.put("min", e.min); o.put("max", e.max); o.put("step", 1); o.put("mode", "slider");
            }
            publish(ct, o.toString(), true);
            now.add(ct);
        }
        // remove entities that are no longer published (disabled group, masked, read-only <-> control change)
        for (String ot : old) if (!now.contains(ot)) publish(ot, "", true);
        p.edit().putStringSet("disc_topics", now).apply();
    }

    private void publish(String topic, String payload, boolean retain) throws IOException {
        client.publish(topic, payload.getBytes(UTF8), retain);
        publishes++;
    }

    private void pollAll(boolean diag) throws Exception {
        src.newCycle();
        for (Ent e : Ent.ALL) {
            if (!active(e)) continue;
            if (e.group.equals("diag") && !diag) continue;
            if (e.once && e.lastPub != null) continue;
            readPublish(e, false);
        }
    }

    private void refresh(Set<String> keys, boolean force) throws Exception {
        src.newCycle();
        for (String k : keys) {
            Ent e = Ent.find(k);
            if (e != null && active(e)) readPublish(e, force);
        }
    }

    private void readPublish(Ent e, boolean force) throws Exception {
        String v = null;
        try { v = src.read(e); } catch (Throwable t) { if (t instanceof IOException) throw (IOException) t; logOnce("read:" + e.key, "read " + e.key + " failed: " + t); }
        if (v == null) {
            if (e.lastPub == null && ++e.fails >= 3) {          // never readable: mask it (and remove its discovery entry)
                e.dead = true;
                Log.i(TAG, "entity masked (no value): " + e.key);
                for (String comp : new String[]{"sensor", "binary_sensor", "switch", "select", "number"}) publish(cfgTopic(comp, e.key), "", true);
            }
            return;
        }
        e.fails = 0;
        if (e.thr > 0 && !force && e.lastPub != null) {
            try {
                double n = Double.parseDouble(v), last = e.lastNum;
                double lim = e.rel ? Math.abs(last) * e.thr / 100.0 : e.thr;
                if (!Double.isNaN(last) && Math.abs(n - last) < lim) return;
            } catch (NumberFormatException ignored) { }
        }
        if (!force && v.equals(e.lastPub)) return;
        try { e.lastNum = Double.parseDouble(v); } catch (NumberFormatException x) { e.lastNum = Double.NaN; }
        e.lastPub = v;
        publish(t(e.key + "/state"), v, !e.group.equals("diag"));
    }

    // ---------------------------------------------------------------- commands
    private void schedule(long delayMs, String key) { sched.add(new Object[]{MqttClient.now() + delayMs, key}); }
    private long nextSched() { long m = -1; for (Object[] s : sched) { long d = (Long) s[0]; if (m < 0 || d < m) m = d; } return m; }
    private void runScheduled(long now) throws Exception {
        Set<String> due = new LinkedHashSet<>();
        for (int i = sched.size() - 1; i >= 0; i--) if ((Long) sched.get(i)[0] <= now) { due.add((String) sched.get(i)[1]); sched.remove(i); }
        if (due.isEmpty()) return;
        Set<String> keys = new LinkedHashSet<>();
        for (String k : due) {
            if (k.equals("*gaming")) { keys.add("gaming_mode"); keys.add("vrr"); keys.add("allm"); keys.add("high_refresh"); keys.add("low_latency"); keys.add("low_latency_active"); keys.add("ai_dbl"); keys.add("autorestore_pending"); }
            else keys.add(k);
        }
        refresh(keys, true);
    }

    private void onIncoming(String topic, byte[] payload, boolean retained) {
        try {
            if (retained) { ignoredRetained++; return; }            // retained commands are never executed
            if (!st.control()) return;
            String pre = st.prefix() + "/";
            if (!topic.startsWith(pre) || !topic.endsWith("/set")) return;
            String key = topic.substring(pre.length(), topic.length() - 4);
            Ent e = Ent.find(key);
            String v = new String(payload, UTF8).trim();
            String res;
            if (e == null || !canControl(e)) res = "denied";
            else {
                res = validate(e, v);
                if (res == null) {
                    long now = MqttClient.now();
                    if (e.level == 3 && now - lastLevel3 < 5000) res = "rate limited";
                    else {
                        if (e.level == 3) lastLevel3 = now;
                        String norm = normalize(e, v);
                        res = Cmds.exec(app, e, norm);
                        cmdCount++;
                        Log.i(TAG, "command " + key + "=" + norm + " -> " + res);
                    }
                }
            }
            publish(t(key + "/result"), res, false);
            if (e != null) {
                if (e.key.equals("gaming_mode")) { schedule(2000, "*gaming"); schedule(5000, "*gaming"); schedule(9000, "*gaming"); }
                else { schedule(1000, e.key); schedule(4000, e.key); }
            }
        } catch (Throwable t) { Log.w(TAG, "command failed: " + t); }
    }

    private static String normalize(Ent e, String v) {
        if (e.ctl.equals("switch")) return v.toUpperCase(Locale.US);
        if (e.ctl.equals("select")) { for (String o : e.options) if (o.equalsIgnoreCase(v)) return o; }
        return v;
    }

    private static String validate(Ent e, String v) {
        if (e.ctl.equals("switch")) return (v.equalsIgnoreCase("ON") || v.equalsIgnoreCase("OFF")) ? null : "invalid";
        if (e.ctl.equals("select")) { for (String o : e.options) if (o.equalsIgnoreCase(v)) return null; return "invalid"; }
        if (e.ctl.equals("number")) {
            try { double d = Double.parseDouble(v); return (d < e.min || d > e.max) ? "out of range" : null; } catch (NumberFormatException x) { return "invalid"; }
        }
        return "invalid";
    }
}
