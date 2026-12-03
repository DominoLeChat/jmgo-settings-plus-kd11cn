package com.jmgo.setting.update;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Date;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;

/**
 * Backs up and restores every SharedPreferences file of the app (secrets excluded, see {@link BackupCodec}).
 *
 * Where backups go:
 * <ul>
 * <li>{@code files/backups/} (private): survives app updates, kept {@link UpdateConfig#KEEP_BACKUPS} deep;</li>
 * <li>{@code /sdcard/Android/data/<pkg>/files/backups/latest.properties}: a copy that {@code update.sh}
 * pulls to the computer with adb (Android deletes this folder on uninstall, hence the pull).</li>
 * </ul>
 * No storage permission is needed for either location.
 */
public final class PrefsBackup {
    private PrefsBackup() {}

    public static final String LATEST = "latest.properties";

    public static final class Result {
        public final File file; public final int count, skipped;
        Result(File f, int c, int s) { file = f; count = c; skipped = s; }
    }

    /** Writes a backup now. {@code reason} ends up in the file name ("manual", "pre-update", "adb"). */
    public static synchronized Result backupNow(Context c, String reason) throws IOException {
        BackupCodec.Backup b = new BackupCodec.Backup();
        b.pkg = c.getPackageName();
        b.versionCode = installedVersionCode(c);
        SimpleDateFormat iso = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US);
        iso.setTimeZone(TimeZone.getTimeZone("UTC"));
        b.created = iso.format(new Date());
        for (String name : prefsFiles(c)) {
            Map<String, ?> all = c.getSharedPreferences(name, Context.MODE_PRIVATE).getAll();
            for (Map.Entry<String, ?> e : all.entrySet()) {
                if (!BackupCodec.allowed(name, e.getKey()) || BackupCodec.encode(e.getValue()) == null) { b.skipped++; continue; }
                Map<String, Object> m = b.prefs.get(name);
                if (m == null) b.prefs.put(name, m = new java.util.TreeMap<String, Object>());
                m.put(e.getKey(), e.getValue());
            }
        }
        File dir = privateDir(c);
        String stamp = new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(new Date());
        File out = new File(dir, "settings-" + b.versionCode + "-" + stamp + "-" + safe(reason) + ".properties");
        writeAtomic(b, out);
        File ext = exportDir(c);
        if (ext != null) {
            try { writeAtomic(b, new File(ext, LATEST)); } catch (IOException ignored) { /* external copy is best effort */ }
        }
        prune(dir);
        return new Result(out, b.count(), b.skipped);
    }

    /**
     * Merges a backup into the current settings (keys absent from the backup are left alone).
     * Refuses backups of another package. Returns the number of values written.
     */
    public static synchronized int restore(Context c, File f) throws IOException {
        BackupCodec.Backup b;
        InputStream in = new FileInputStream(f);
        try { b = BackupCodec.read(in); } finally { in.close(); }
        if (!c.getPackageName().equals(b.pkg)) throw new IOException("backup belongs to " + b.pkg);
        int n = 0;
        for (Map.Entry<String, Map<String, Object>> fe : b.prefs.entrySet()) {
            SharedPreferences.Editor ed = c.getSharedPreferences(fe.getKey(), Context.MODE_PRIVATE).edit();
            for (Map.Entry<String, Object> e : fe.getValue().entrySet()) {
                Object v = e.getValue(); String k = e.getKey();
                if (v instanceof Boolean) ed.putBoolean(k, (Boolean) v);
                else if (v instanceof Integer) ed.putInt(k, (Integer) v);
                else if (v instanceof Long) ed.putLong(k, (Long) v);
                else if (v instanceof Float) ed.putFloat(k, (Float) v);
                else if (v instanceof String) ed.putString(k, (String) v);
                else if (v instanceof Set) {
                    @SuppressWarnings("unchecked") Set<String> s = (Set<String>) v;
                    ed.putStringSet(k, s);
                } else continue;
                n++;
            }
            if (!ed.commit()) throw new IOException("could not write " + fe.getKey());
        }
        return n;
    }

    /** Newest private backup, or null. */
    public static File latest(Context c) {
        File[] fs = privateDir(c).listFiles();
        if (fs == null || fs.length == 0) return null;
        Arrays.sort(fs, NEWEST_FIRST);
        return fs[0];
    }

    /** {@code /sdcard/Android/data/<pkg>/files/backups}, or null if external storage is unavailable. */
    public static File exportDir(Context c) {
        File d = c.getExternalFilesDir("backups");
        if (d == null) return null;
        if (!d.isDirectory() && !d.mkdirs()) return null;
        return d;
    }

    public static long installedVersionCode(Context c) {
        try {
            PackageInfo pi = c.getPackageManager().getPackageInfo(c.getPackageName(), 0);
            return pi.versionCode;
        } catch (PackageManager.NameNotFoundException e) { return 0; }
    }

    static File privateDir(Context c) {
        File d = new File(c.getFilesDir(), "backups");
        if (!d.isDirectory()) d.mkdirs();
        return d;
    }

    private static String[] prefsFiles(Context c) {
        File dir = new File(c.getApplicationInfo().dataDir, "shared_prefs");
        String[] names = dir.list();
        if (names == null) return new String[0];
        java.util.List<String> out = new java.util.ArrayList<String>();
        for (String n : names) if (n.endsWith(".xml")) out.add(n.substring(0, n.length() - 4));
        java.util.Collections.sort(out);
        return out.toArray(new String[0]);
    }

    private static void writeAtomic(BackupCodec.Backup b, File out) throws IOException {
        File tmp = new File(out.getPath() + ".tmp");
        OutputStream os = new FileOutputStream(tmp);
        try { BackupCodec.write(b, os); ((FileOutputStream) os).getFD().sync(); } finally { os.close(); }
        if (!tmp.renameTo(out)) { tmp.delete(); throw new IOException("cannot write " + out); }
    }

    private static void prune(File dir) {
        File[] fs = dir.listFiles();
        if (fs == null) return;
        Arrays.sort(fs, NEWEST_FIRST);
        for (int i = UpdateConfig.KEEP_BACKUPS; i < fs.length; i++) fs[i].delete();
    }

    private static String safe(String s) { return s == null ? "manual" : s.replaceAll("[^a-z0-9-]", ""); }

    private static final Comparator<File> NEWEST_FIRST = new Comparator<File>() {
        @Override public int compare(File a, File b) {
            int c = Long.compare(b.lastModified(), a.lastModified());
            return c != 0 ? c : b.getName().compareTo(a.getName());
        }
    };
}
