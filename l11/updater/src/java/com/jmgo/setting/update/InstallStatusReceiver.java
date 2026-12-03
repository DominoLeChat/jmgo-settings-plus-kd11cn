package com.jmgo.setting.update;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.util.Log;
import android.widget.Toast;

/** Result of a PackageInstaller session (not exported: only our PendingIntent reaches it). */
public final class InstallStatusReceiver extends BroadcastReceiver {
    static final String ACTION = "com.jmgo.setting.update.INSTALL_STATUS";

    @Override public void onReceive(Context c, Intent i) {
        int st = i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
        if (st == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            Intent confirm = i.getParcelableExtra(Intent.EXTRA_INTENT);
            if (confirm != null) {
                confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                c.startActivity(confirm);   // Android's own "Do you want to update this app?" screen
            }
            return;
        }
        String msg = i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE);
        String text = st == PackageInstaller.STATUS_SUCCESS ? "Update installed"
                : "Update not installed" + (msg != null ? ": " + msg : "");
        Log.i(UpdateManager.TAG, "install status " + st + " " + msg);
        UpdateManager.get(c).setLastResult(text);
        Toast.makeText(c, text, Toast.LENGTH_LONG).show();
    }
}
