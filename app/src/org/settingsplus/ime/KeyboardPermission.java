package org.settingsplus.ime;

import android.app.Activity;
import android.os.Build;
import android.os.Bundle;
import android.widget.Toast;

/** Asks once for the microphone permission needed by voice typing, then closes. */
public final class KeyboardPermission extends Activity {
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (Build.VERSION.SDK_INT >= 23) requestPermissions(new String[] {android.Manifest.permission.RECORD_AUDIO}, 1);
        else finish();
    }

    @Override public void onRequestPermissionsResult(int code, String[] perms, int[] results) {
        boolean ok = results.length > 0 && results[0] == android.content.pm.PackageManager.PERMISSION_GRANTED;
        Toast.makeText(this, ok ? "Microphone allowed: choose Voice again." : "Voice typing needs the microphone.", Toast.LENGTH_LONG).show();
        finish();
    }
}
