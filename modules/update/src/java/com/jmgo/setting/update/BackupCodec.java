package com.jmgo.setting.update;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Pattern;

/**
 * Settings backup file format (Java properties, UTF-8, human readable). Pure Java.
 *
 * <pre>
 * #backup.format=1
 * meta.package=org.settingsplus.kd11cn
 * meta.versionCode=3862
 * meta.created=2026-12-03T08:00:00Z
 * p.&lt;prefsFile&gt;/&lt;key&gt;=&lt;type&gt;:&lt;value&gt;     type: b boolean, i int, l long, f float, s string, S string set
 * </pre>
 * Secrets are never written: keys matching {@link #SECRET} are skipped (the MQTT password is
 * encrypted with an Android Keystore key that does not survive an uninstall anyway).
 */
public final class BackupCodec {
    public static final int FORMAT = 1;
    /** Keys never exported nor restored. */
    public static final Pattern SECRET = Pattern.compile("(?i).*(password|passwd|pw_enc|secret|token|credential|private_?key|api_?key).*");
    /** Preference files never exported nor restored (WebView, Keystore wrappers, our own update state). */
    public static final Pattern SKIP_FILE = Pattern.compile("(?i)(WebView.*|.*keystore.*|settingsplus_update)");

    private BackupCodec() {}

    public static final class Backup {
        public String pkg;
        public long versionCode;
        public String created;
        /** file -> key -> value (Boolean, Integer, Long, Float, String or Set&lt;String&gt;). */
        public final Map<String, Map<String, Object>> prefs = new TreeMap<String, Map<String, Object>>();
        public int skipped;

        public int count() { int n = 0; for (Map<String, Object> m : prefs.values()) n += m.size(); return n; }
    }

    public static boolean allowed(String file, String key) {
        return file != null && key != null && file.matches("[A-Za-z0-9_][A-Za-z0-9_.-]{0,100}")
                && !SKIP_FILE.matcher(file).matches() && !SECRET.matcher(key).matches();
    }

    public static void write(Backup b, OutputStream os) throws IOException {
        // Sorted, deterministic output (Properties.store would shuffle keys and add a timestamp).
        Writer w = new OutputStreamWriter(os, "UTF-8");
        w.write("#backup.format=" + FORMAT + "\n");
        w.write("# Settings+ settings backup. Secrets (passwords, tokens) are never included.\n");
        line(w, "meta.package", b.pkg);
        line(w, "meta.versionCode", Long.toString(b.versionCode));
        line(w, "meta.created", b.created);
        for (Map.Entry<String, Map<String, Object>> f : b.prefs.entrySet()) {
            for (Map.Entry<String, Object> e : new TreeMap<String, Object>(f.getValue()).entrySet()) {
                if (!allowed(f.getKey(), e.getKey())) continue;
                String v = encode(e.getValue());
                if (v != null) line(w, "p." + f.getKey() + "/" + e.getKey(), v);
            }
        }
        w.flush();
    }

    public static Backup read(InputStream in) throws IOException {
        Properties p = new Properties();
        p.load(new InputStreamReader(in, "UTF-8"));
        Backup b = new Backup();
        b.pkg = p.getProperty("meta.package");
        b.created = p.getProperty("meta.created", "");
        try { b.versionCode = Long.parseLong(p.getProperty("meta.versionCode", "0")); }
        catch (NumberFormatException e) { throw new IOException("bad backup: versionCode"); }
        if (b.pkg == null) throw new IOException("not a Settings+ backup (no meta.package)");
        List<String> keys = new ArrayList<String>(p.stringPropertyNames());
        Collections.sort(keys);
        for (String k : keys) {
            if (!k.startsWith("p.")) continue;
            int slash = k.indexOf('/');
            if (slash < 3) { b.skipped++; continue; }
            String file = k.substring(2, slash), key = k.substring(slash + 1);
            Object v = decode(p.getProperty(k));
            if (v == null || !allowed(file, key)) { b.skipped++; continue; }
            Map<String, Object> m = b.prefs.get(file);
            if (m == null) b.prefs.put(file, m = new TreeMap<String, Object>());
            m.put(key, v);
        }
        return b;
    }

    static String encode(Object v) {
        if (v instanceof Boolean) return "b:" + v;
        if (v instanceof Integer) return "i:" + v;
        if (v instanceof Long) return "l:" + v;
        if (v instanceof Float) return "f:" + Float.floatToIntBits((Float) v);   // exact round trip
        if (v instanceof String) return "s:" + v;
        if (v instanceof Set) {
            StringBuilder s = new StringBuilder("S:");
            boolean first = true;
            for (Object o : new java.util.TreeSet<Object>((Set<?>) v)) {
                if (!first) s.append('\n');
                first = false;
                s.append(String.valueOf(o).replace("\\", "\\\\").replace("\n", "\\n"));
            }
            return s.toString();
        }
        return null; // unknown type: skipped
    }

    static Object decode(String s) {
        if (s == null || s.length() < 2 || s.charAt(1) != ':') return null;
        String v = s.substring(2);
        try {
            switch (s.charAt(0)) {
                case 'b': if (v.equals("true")) return Boolean.TRUE; if (v.equals("false")) return Boolean.FALSE; return null;
                case 'i': return Integer.valueOf(v);
                case 'l': return Long.valueOf(v);
                case 'f': return Float.intBitsToFloat(Integer.parseInt(v));
                case 's': return v;
                case 'S': {
                    Set<String> out = new LinkedHashSet<String>();
                    if (v.isEmpty()) return out;
                    for (String e : v.split("\n", -1)) out.add(unescape(e));
                    return out;
                }
                default: return null;
            }
        } catch (NumberFormatException e) { return null; }
    }

    private static String unescape(String e) {
        StringBuilder o = new StringBuilder(e.length());
        for (int i = 0; i < e.length(); i++) {
            char c = e.charAt(i);
            if (c == '\\' && i + 1 < e.length()) { char n = e.charAt(++i); o.append(n == 'n' ? '\n' : n); }
            else o.append(c);
        }
        return o.toString();
    }

    private static void line(Writer w, String k, String v) throws IOException {
        w.write(esc(k, true));
        w.write('=');
        w.write(esc(v == null ? "" : v, false));
        w.write('\n');
    }

    /** Escaping compatible with {@link Properties#load(java.io.Reader)}. */
    private static String esc(String s, boolean key) {
        StringBuilder o = new StringBuilder(s.length() + 8);
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '\\': o.append("\\\\"); break;
                case '\n': o.append("\\n"); break;
                case '\r': o.append("\\r"); break;
                case '\t': o.append("\\t"); break;
                case '\f': o.append("\\f"); break;
                case '=': case ':': case '#': case '!': o.append('\\').append(c); break;
                case ' ': if (key || i == 0) o.append("\\ "); else o.append(' '); break;
                default:
                    if (c < 0x20 || c > 0x7e) o.append(String.format("\\u%04x", (int) c)); else o.append(c);
            }
        }
        return o.toString();
    }
}
