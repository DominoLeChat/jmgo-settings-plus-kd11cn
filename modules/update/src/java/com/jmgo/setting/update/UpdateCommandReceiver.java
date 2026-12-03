package com.jmgo.setting.update;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

import java.io.File;

/**
 * adb entry point used by {@code update.sh} (back up before an update, restore after a reinstall).
 *
 * Declared in the manifest with {@code android:permission="android.permission.DUMP"}: the adb shell
 * holds that permission, ordinary apps cannot get it, so no other app can trigger these actions.
 * <pre>
 * adb shell am broadcast -n com.jmgo.setting.clone/com.jmgo.setting.update.UpdateCommandReceiver -a com.jmgo.setting.update.BACKUP
 * adb shell am broadcast -n ...UpdateCommandReceiver -a com.jmgo.setting.update.RESTORE   (reads files/backups/restore.properties on external storage)
 * </pre>
 * The result is returned as the broadcast's result data ("OK ..." or "ERROR ...").
 */
public final class UpdateCommandReceiver extends BroadcastReceiver {
    public static final String BACKUP = "com.jmgo.setting.update.BACKUP";
    public static final String RESTORE = "com.jmgo.setting.update.RESTORE";
    public static final String RESTORE_FILE = "restore.properties";

    @Override public void onReceive(Context c, Intent i) {
        String r;
        try {
            if (BACKUP.equals(i.getAction())) {
                PrefsBackup.Result b = PrefsBackup.backupNow(c, "adb");
                File ext = PrefsBackup.exportDir(c);
                r = "OK " + b.count + " values; " + (ext != null ? new File(ext, PrefsBackup.LATEST).getPath() : b.file.getPath());
            } else if (RESTORE.equals(i.getAction())) {
                // Only a fixed file name in our own external folder: no path comes from the caller.
                File dir = PrefsBackup.exportDir(c);
                File f = dir == null ? null : new File(dir, RESTORE_FILE);
                if (f == null || !f.isFile()) { r = "ERROR no " + RESTORE_FILE + " in the app's backups folder"; }
                else {
                    PrefsBackup.backupNow(c, "pre-restore");   // so a wrong restore can be undone
                    int n = PrefsBackup.restore(c, f);
                    f.delete();
                    r = "OK restored " + n + " values; restart the app to apply";
                }
            } else r = "ERROR unknown action";
        } catch (Exception e) { r = "ERROR " + e.getMessage(); }
        Log.i(UpdateManager.TAG, r);
        if (isOrderedBroadcast()) setResult(r.startsWith("OK") ? 0 : 1, r, null);
    }
}
