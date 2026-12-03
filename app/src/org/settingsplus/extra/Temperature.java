package org.settingsplus.extra;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.HandlerThread;
import android.util.Log;
import java.io.BufferedReader;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.FileReader;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.settingsplus.core.Catalog;
import org.settingsplus.core.Item;
import org.settingsplus.core.Page;
import org.settingsplus.hw.Middleware;

/**
 * Temperature monitor, read only: DMD (imaging chip), laser modules, processor, fan speed. Optional
 * history (one sample every 30 s, last 24 h, kept in the app) and an optional on-screen warning above a
 * chosen DMD temperature. Never changes fan, laser or thermal settings: it only reads them.
 */
public final class Temperature {
    private Temperature() { }

    static final String TAG = "SettingsPlus.temp";
    /** DLP string with the chip and laser temperatures (JSON: "dmd_temperatures", "laserN_temperatures"). */
    static final int DLP_TEMPERATURES = 0x105;
    /** DLP fan duty (read only). */
    static final int DLP_FAN_DUTY = 0x70;
    static final String CPU_TEMP = "/sys/class/thermal/thermal_zone0/temp", FAN_TACH = "/sys/class/jmgo_fan/tachometer";
    static final int SAMPLE_S = 30, KEEP = 24 * 3600 / SAMPLE_S;
    static final String PREFS = "temperature", KEY_RECORD = "record", KEY_WARN = "warn_dmd";
    static final int[] WARN_VALUES = {0, 60, 65, 70, 75, 80};

    /** One reading; NaN / -1 when a value is not available. */
    public static final class Reading {
        public long time;
        public double dmd = Double.NaN, laserMax = Double.NaN, cpu = Double.NaN;
        public final Map<Integer, Double> lasers = new TreeMap<>();
        public int fanRpm = -1, fanDuty = -1;
    }

    // ---- pure parsing (unit tested) ---------------------------------------------------------------

    private static final Pattern TEMP = Pattern.compile("\"(dmd|laser(\\d+))_temperatures\"\\s*:\\s*\"?(-?\\d+(?:\\.\\d+)?)");

    /** Fills dmd and lasers from the DLP temperature string. */
    public static void parseTemperatures(String json, Reading r) {
        if (json == null) return;
        Matcher m = TEMP.matcher(json);
        while (m.find()) {
            double v = Double.parseDouble(m.group(3));
            if (v < -40 || v > 200) continue;                     // not a temperature
            if (m.group(2) == null) r.dmd = v; else r.lasers.put(Integer.parseInt(m.group(2)), v);
        }
        for (double v : r.lasers.values()) if (Double.isNaN(r.laserMax) || v > r.laserMax) r.laserMax = v;
    }

    /** Thermal zone value: millidegrees or degrees. */
    public static double parseCpu(String s) {
        if (s == null) return Double.NaN;
        try {
            double v = Double.parseDouble(s.trim());
            return v > 1000 ? v / 1000 : v;
        } catch (NumberFormatException e) { return Double.NaN; }
    }

    /** First number of the tachometer file (rpm), or -1. */
    public static int parseRpm(String s) {
        if (s == null) return -1;
        Matcher m = Pattern.compile("(\\d+)").matcher(s);
        return m.find() ? (int) Math.min(Integer.MAX_VALUE, Long.parseLong(m.group(1))) : -1;
    }

    static String deg(double v) { return Double.isNaN(v) ? "—" : String.format(Locale.ROOT, "%.0f °C", v); }

    // ---- reading ----------------------------------------------------------------------------------

    static String readFile(String path) {
        try (BufferedReader b = new BufferedReader(new FileReader(path))) { return b.readLine(); }
        catch (IOException | SecurityException e) { return null; }
    }

    /** Reads everything once (worker thread). */
    public static Reading read() {
        Reading r = new Reading();
        r.time = System.currentTimeMillis();
        Middleware mw = Middleware.get();
        parseTemperatures(mw.dlpGetString(DLP_TEMPERATURES), r);
        r.cpu = parseCpu(readFile(CPU_TEMP));
        r.fanRpm = parseRpm(readFile(FAN_TACH));
        int duty = mw.dlpGet(DLP_FAN_DUTY);
        r.fanDuty = duty == Middleware.UNAVAILABLE ? -1 : duty;
        return r;
    }

    // ---- history ----------------------------------------------------------------------------------

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE); }
    public static boolean isRecording(Context c) { return prefs(c).getBoolean(KEY_RECORD, false) || warnAt(c) > 0; }
    static int warnAt(Context c) { return prefs(c).getInt(KEY_WARN, 0); }

    static File historyFile(Context c) { return new File(c.getFilesDir(), "temperature.bin"); }

    /** Samples kept as: time (s), dmd, laser max, cpu (tenths of a degree, Short.MIN_VALUE = none), rpm. */
    static synchronized void append(Context c, Reading r) {
        List<long[]> all = load(c);
        all.add(new long[] {r.time / 1000, tenths(r.dmd), tenths(r.laserMax), tenths(r.cpu), r.fanRpm});
        long cut = r.time / 1000 - 24 * 3600;
        while (!all.isEmpty() && (all.get(0)[0] < cut || all.size() > KEEP)) all.remove(0);
        File f = historyFile(c), tmp = new File(f.getPath() + ".tmp");
        try (DataOutputStream o = new DataOutputStream(new FileOutputStream(tmp))) {
            for (long[] s : all) { o.writeInt((int) s[0]); o.writeShort((int) s[1]); o.writeShort((int) s[2]); o.writeShort((int) s[3]); o.writeInt((int) s[4]); }
        } catch (IOException e) { Log.w(TAG, "history: " + e); return; }
        if (!tmp.renameTo(f)) Log.w(TAG, "history: rename failed");
    }

    static long tenths(double v) { return Double.isNaN(v) ? Short.MIN_VALUE : Math.max(-32767, Math.min(32767, Math.round(v * 10))); }

    static synchronized List<long[]> load(Context c) {
        List<long[]> l = new ArrayList<>();
        File f = historyFile(c);
        if (!f.isFile()) return l;
        try (DataInputStream in = new DataInputStream(new FileInputStream(f))) {
            while (in.available() >= 14) l.add(new long[] {in.readInt() & 0xffffffffL, in.readShort(), in.readShort(), in.readShort(), in.readInt()});
        } catch (IOException e) { Log.w(TAG, "history read: " + e); }
        return l;
    }

    /** "max DMD 52 °C · max laser 48 °C · max processor 61 °C" over the last {@code seconds}. */
    public static String summary(List<long[]> samples, long nowS, long seconds) {
        long[] max = {Short.MIN_VALUE, Short.MIN_VALUE, Short.MIN_VALUE};
        int n = 0;
        for (long[] s : samples) {
            if (s[0] < nowS - seconds) continue;
            n++;
            for (int i = 0; i < 3; i++) if (s[i + 1] != Short.MIN_VALUE && s[i + 1] > max[i]) max[i] = s[i + 1];
        }
        if (n == 0) return "No data yet";
        String[] names = {"DMD", "laser", "processor"};
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < 3; i++) {
            if (max[i] == Short.MIN_VALUE) continue;
            if (b.length() > 0) b.append(" · ");
            b.append("max ").append(names[i]).append(' ').append(String.format(Locale.ROOT, "%.0f °C", max[i] / 10.0));
        }
        return b.length() == 0 ? "No data yet" : b.toString();
    }

    // ---- background sampling (inside BackgroundService) -------------------------------------------

    private static HandlerThread thread;
    private static Handler handler;
    private static long lastWarnMs;

    public static synchronized void startSampling(final Context c) {
        if (thread != null || !isRecording(c)) return;
        final Context app = c.getApplicationContext();
        thread = new HandlerThread("temperature");
        thread.start();
        handler = new Handler(thread.getLooper());
        handler.post(new Runnable() { public void run() {
            Reading r = read();
            if (prefs(app).getBoolean(KEY_RECORD, false)) append(app, r);
            int warn = warnAt(app);
            if (warn > 0 && !Double.isNaN(r.dmd) && r.dmd >= warn && r.time - lastWarnMs > 10 * 60 * 1000) {
                lastWarnMs = r.time;
                Osd.message(app, "Projector is warm: DMD " + deg(r.dmd) + " (warning at " + warn + " °C)");
            }
            Handler h = handler;
            if (h != null) h.postDelayed(this, SAMPLE_S * 1000L);
        } });
    }

    public static synchronized void stopSampling() {
        if (thread != null) thread.quitSafely();
        thread = null; handler = null;
    }

    // ---- page -------------------------------------------------------------------------------------

    public static Page page() {
        Page p = new Page("temperature", "Temperatures");
        p.intro("Read only: Settings+ never changes the fan, the lasers or the thermal protection.");
        p.add(Catalog.info("temp_dmd", "DMD chip", new Item.Info() { public String text(Context c) { return deg(read().dmd); } }));
        p.add(Catalog.info("temp_lasers", "Lasers", new Item.Info() {
            public String text(Context c) {
                Reading r = read();
                if (r.lasers.isEmpty()) return "—";
                StringBuilder b = new StringBuilder();
                for (Map.Entry<Integer, Double> e : r.lasers.entrySet()) {
                    if (b.length() > 0) b.append(" · ");
                    b.append('#').append(e.getKey()).append(' ').append(deg(e.getValue()));
                }
                return b.toString();
            }
        }));
        p.add(Catalog.info("temp_cpu", "Processor", new Item.Info() { public String text(Context c) { return deg(read().cpu); } }));
        p.add(Catalog.info("temp_fan", "Fan", new Item.Info() {
            public String text(Context c) {
                Reading r = read();
                String rpm = r.fanRpm >= 0 ? r.fanRpm + " rpm" : "—";
                return r.fanDuty >= 0 ? rpm + " · duty " + r.fanDuty : rpm;
            }
        }));
        Item rec = new Item("temp_record", Item.Type.TOGGLE, "Record history");
        rec.summary("One sample every 30 seconds while the projector is on; the last 24 hours are kept");
        rec.backend = new Item.Backend() {
            public int read(Context c) { return prefs(c).getBoolean(KEY_RECORD, false) ? 1 : 0; }
            public boolean write(Context c, int v) {
                prefs(c).edit().putBoolean(KEY_RECORD, v != 0).apply();
                restartSampling(c);
                return true;
            }
        };
        p.add(rec);
        p.add(Catalog.info("temp_hour", "Last hour", new Item.Info() {
            public String text(Context c) { return summary(load(c), System.currentTimeMillis() / 1000, 3600); }
        }));
        p.add(Catalog.info("temp_day", "Last 24 hours", new Item.Info() {
            public String text(Context c) { return summary(load(c), System.currentTimeMillis() / 1000, 24 * 3600); }
        }));
        Item warn = new Item("temp_warn", Item.Type.CHOICE, "Warn when the DMD reaches");
        warn.values = WARN_VALUES;
        warn.labels = new String[] {"Off", "60 °C", "65 °C", "70 °C", "75 °C", "80 °C"};
        warn.summary("Shows a message on screen (at most every 10 minutes). Needs the remote-keys service for the message.");
        warn.backend = new Item.Backend() {
            public int read(Context c) { return warnAt(c); }
            public boolean write(Context c, int v) {
                prefs(c).edit().putInt(KEY_WARN, v).apply();
                restartSampling(c);
                return true;
            }
        };
        p.add(warn);
        p.add(Catalog.action("temp_clear", "Clear history", new Item.Action() {
            public String run(Context c) { synchronized (Temperature.class) { historyFile(c).delete(); } return "History cleared"; }
        }).confirm("Delete the recorded temperatures?"));
        return p;
    }

    static void restartSampling(Context c) {
        stopSampling();
        org.settingsplus.feature.BackgroundService.sync(c);
        startSampling(c);
    }
}
