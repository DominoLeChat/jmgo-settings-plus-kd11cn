package com.jmgo.setting.update;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import java.io.ByteArrayInputStream;
import java.lang.reflect.Method;

/**
 * Update check. Settings+ is built and signed on each user's own computer ({@code settingsplus.sh}),
 * so a release carries no APK: the app only checks whether a newer version exists and tells the user
 * to run {@code ./settingsplus.sh <projector IP> --update}, which backs up the settings, rebuilds and reinstalls.
 *
 * "Automatic check" is OFF by default; when ON it checks at most once a day and never installs anything.
 * One background thread at a time; callbacks arrive on the main thread.
 */
public final class UpdateManager {
    public static final String TAG = "SettingsPlusUpdate";
    static final String PREFS = "settingsplus_update";   // excluded from backups (BackupCodec.SKIP_FILE)
    public static final String HOW_TO = "On your computer, in the Settings+ folder, run: ./settingsplus.sh <projector IP> --update";

    public interface Listener {
        void onStatus(String text);
        void onUpdateAvailable(UpdateInfo info);   // null = up to date / not applicable
        void onError(String text);
    }

    private static UpdateManager inst;
    private final Context app;
    private final SharedPreferences p;
    private final Handler main = new Handler(Looper.getMainLooper());
    private volatile boolean busy;

    private UpdateManager(Context c) { app = c.getApplicationContext(); p = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE); }

    public static synchronized UpdateManager get(Context c) { if (inst == null) inst = new UpdateManager(c); return inst; }

    public boolean autoCheck() { return p.getBoolean("auto_check", false); }
    public void setAutoCheck(boolean on) { p.edit().putBoolean("auto_check", on).apply(); }
    public String lastResult() { return p.getString("last_result", ""); }

    /** Call from Application/Activity start. Does nothing unless the user enabled the automatic check. */
    public void maybeAutoCheck(Listener l) {
        if (!autoCheck() || !UpdateConfig.configured()) return;
        if (System.currentTimeMillis() - p.getLong("last_check", 0) < UpdateConfig.AUTO_CHECK_INTERVAL_MS) return;
        check(l);
    }

    public void check(final Listener l) {
        synchronized (this) { if (busy) { l.onStatus("Already checking…"); return; } busy = true; }
        new Thread(new Runnable() { @Override public void run() {
            try {
                if (!UpdateConfig.configured()) throw new IllegalStateException("updates are not configured in this build");
                byte[] raw = HttpFetch.getBytes(UpdateConfig.releasesBase() + UpdateConfig.MANIFEST, UpdateConfig.MAX_MANIFEST_BYTES);
                UpdateInfo info = UpdateInfo.parse(new ByteArrayInputStream(raw));
                p.edit().putLong("last_check", System.currentTimeMillis()).apply();
                String why = info.incompatibility(app.getPackageName(), PrefsBackup.installedVersionCode(app), Build.MODEL, firmware());
                if (why != null) done(l, why, null);
                else done(l, "Version " + info.versionName + " is available. " + HOW_TO, info);
            } catch (Exception e) {
                String s = "Update check failed: " + (e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName());
                busy = false; p.edit().putString("last_result", s).apply(); Log.w(TAG, s);
                main.post(new Runnable() { @Override public void run() { l.onError(s); } });
            }
        }}, "SettingsPlusUpdate").start();
    }

    /** Firmware string as checked by settingsplus.sh (ro.system_ext.build.version.incremental). */
    static String firmware() {
        try {
            Class<?> sp = Class.forName("android.os.SystemProperties");
            Method g = sp.getMethod("get", String.class);
            String v = (String) g.invoke(null, "ro.system_ext.build.version.incremental");
            return v == null || v.isEmpty() ? null : v;
        } catch (Throwable t) { return null; }
    }

    private void done(final Listener l, final String s, final UpdateInfo info) {
        busy = false; p.edit().putString("last_result", s).apply(); Log.i(TAG, s);
        main.post(new Runnable() { @Override public void run() { l.onStatus(s); l.onUpdateAvailable(info); } });
    }
}
