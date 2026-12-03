package com.jmgo.setting.update;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.lang.reflect.Method;

/**
 * In-app updates from GitHub Releases, two channels (stable, alpha):
 * check → (user) download → verify → back up settings → (user) install, Android shows its own confirmation.
 *
 * Nothing happens without the user: the daily check is OFF by default and, when ON, only says that an
 * update exists. One background thread at a time; callbacks arrive on the main thread.
 */
public final class UpdateManager {
    public static final String TAG = "SettingsPlusUpdate";
    static final String PREFS = "settingsplus_update";   // excluded from backups (BackupCodec.SKIP_FILE)

    public interface Listener {
        void onStatus(String text);
        void onUpdateAvailable(UpdateInfo info);   // null = up to date / not applicable
        void onReadyToInstall(UpdateInfo info, File apk, PrefsBackup.Result backup);
        void onError(String text);
    }

    private static UpdateManager inst;
    private final Context app;
    private final SharedPreferences p;
    private final Handler main = new Handler(Looper.getMainLooper());
    private volatile boolean busy;

    private UpdateManager(Context c) { app = c.getApplicationContext(); p = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE); }

    public static synchronized UpdateManager get(Context c) { if (inst == null) inst = new UpdateManager(c); return inst; }

    public String channel() { return UpdateConfig.ALPHA.equals(p.getString("channel", "")) ? UpdateConfig.ALPHA : UpdateConfig.STABLE; }
    public void setChannel(String c) { p.edit().putString("channel", UpdateConfig.ALPHA.equals(c) ? UpdateConfig.ALPHA : UpdateConfig.STABLE).apply(); }
    public boolean autoCheck() { return p.getBoolean("auto_check", false); }
    public void setAutoCheck(boolean on) { p.edit().putBoolean("auto_check", on).apply(); }
    public String lastResult() { return p.getString("last_result", ""); }
    void setLastResult(String s) { p.edit().putString("last_result", s).apply(); }

    /** Call from Application/Activity start. Does nothing unless the user enabled the automatic check. */
    public void maybeAutoCheck(Listener l) {
        if (!autoCheck() || !UpdateConfig.configured()) return;
        if (System.currentTimeMillis() - p.getLong("last_check", 0) < UpdateConfig.AUTO_CHECK_INTERVAL_MS) return;
        check(l);
    }

    public void check(final Listener l) {
        if (!start(l)) return;
        new Thread(new Runnable() { @Override public void run() {
            try {
                if (!UpdateConfig.configured()) throw new IllegalStateException("online updates are not configured in this build");
                String ch = channel();
                byte[] raw = HttpFetch.getBytes(UpdateConfig.channelUrl(ch), UpdateConfig.MAX_MANIFEST_BYTES);
                UpdateInfo info = UpdateInfo.parse(new ByteArrayInputStream(raw), UpdateConfig.downloadBase());
                if (!ch.equals(info.channel)) throw new IllegalStateException("channel file mismatch");
                p.edit().putLong("last_check", System.currentTimeMillis()).apply();
                String why = info.incompatibility(app.getPackageName(), PrefsBackup.installedVersionCode(app), Build.MODEL, firmware());
                if (why != null) done(l, why + " (" + ch + ")", null);
                else done(l, "Version " + info.versionName + " is available (" + ch + ")", info);
            } catch (Exception e) { fail(l, "Update check failed: " + msg(e)); }
        }}, "SettingsPlusUpdate").start();
    }

    /** Downloads and verifies {@code info}, then backs up the settings. Installing is a separate step. */
    public void download(final UpdateInfo info, final Listener l) {
        if (!start(l)) return;
        new Thread(new Runnable() { @Override public void run() {
            try {
                File dir = new File(app.getFilesDir(), "updates");
                if (!dir.isDirectory() && !dir.mkdirs()) throw new java.io.IOException("cannot create " + dir);
                File[] old = dir.listFiles();
                if (old != null) for (File f : old) f.delete();   // keep at most one downloaded APK
                File apk = new File(dir, info.apkName);
                post(l, "Downloading " + info.versionName + "…");
                HttpFetch.download(info.apkUrl, apk, info.size, new HttpFetch.Progress() {
                    @Override public void onProgress(long d, long t) { post(l, "Downloading… " + (t > 0 ? d * 100 / t : 0) + " %"); }
                });
                post(l, "Verifying…");
                String bad = ApkInstaller.verify(app, apk, info);
                if (bad != null) { apk.delete(); fail(l, bad); return; }
                post(l, "Backing up your settings…");
                final PrefsBackup.Result b = PrefsBackup.backupNow(app, "pre-update");
                final File ready = apk;
                busy = false;
                main.post(new Runnable() { @Override public void run() { l.onReadyToInstall(info, ready, b); } });
            } catch (Exception e) { fail(l, "Download failed: " + msg(e)); }
        }}, "SettingsPlusUpdate").start();
    }

    /** Opens Android's installer for a verified APK (call after {@link #download}). */
    public void install(File apk, Listener l) {
        try {
            if (!ApkInstaller.canRequestInstalls(app)) {
                l.onError("Allow \"Install unknown apps\" for Settings+ in Android settings, then press Install again");
                return;
            }
            setLastResult("Installing…");
            ApkInstaller.install(app, apk);
        } catch (Exception e) { l.onError("Install failed: " + msg(e)); }
    }

    /** Firmware string, as checked by settingsplus.sh (ro.system_ext.build.version.incremental). */
    static String firmware() {
        try {
            Class<?> sp = Class.forName("android.os.SystemProperties");
            Method g = sp.getMethod("get", String.class);
            String v = (String) g.invoke(null, "ro.system_ext.build.version.incremental");
            return v == null || v.isEmpty() ? null : v;
        } catch (Throwable t) { return null; }
    }

    private boolean start(Listener l) {
        synchronized (this) { if (busy) { l.onStatus("Already working…"); return false; } busy = true; }
        return true;
    }

    private void post(final Listener l, final String s) { main.post(new Runnable() { @Override public void run() { l.onStatus(s); } }); }

    private void done(final Listener l, final String s, final UpdateInfo info) {
        busy = false; setLastResult(s); Log.i(TAG, s);
        main.post(new Runnable() { @Override public void run() { l.onStatus(s); l.onUpdateAvailable(info); } });
    }

    private void fail(final Listener l, final String s) {
        busy = false; setLastResult(s); Log.w(TAG, s);
        main.post(new Runnable() { @Override public void run() { l.onError(s); } });
    }

    private static String msg(Throwable e) { return e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName(); }
}
