package com.jmgo.setting.update;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.graphics.Color;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;

/**
 * "Updates & backup" screen. Plain views, remote-control friendly (every control is focusable,
 * the first button takes focus). Not exported: open it from the app's own menu.
 */
public final class UpdateActivity extends Activity implements UpdateManager.Listener {
    private UpdateManager um;
    private TextView status;
    private Button checkBtn, getBtn, installBtn;
    private UpdateInfo pending;
    private File readyApk;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        um = UpdateManager.get(this);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(32);
        col.setPadding(pad, pad, pad, pad);

        TextView title = text("Updates & backup", 26);
        col.addView(title);
        TextView ver = text("Installed version: " + versionName() + " (" + PrefsBackup.installedVersionCode(this) + ")", 16);
        col.addView(ver);
        status = text(um.lastResult().isEmpty() ? "Ready" : um.lastResult(), 18);
        status.setPadding(0, dp(12), 0, dp(12));
        col.addView(status);

        checkBtn = button("Check for updates", new View.OnClickListener() { @Override public void onClick(View v) { um.check(UpdateActivity.this); } });
        getBtn = button("Download and back up", new View.OnClickListener() { @Override public void onClick(View v) { if (pending != null) um.download(pending, UpdateActivity.this); } });
        installBtn = button("Install update", new View.OnClickListener() { @Override public void onClick(View v) { if (readyApk != null) um.install(readyApk, UpdateActivity.this); } });
        getBtn.setEnabled(false);
        installBtn.setEnabled(false);
        col.addView(checkBtn); col.addView(getBtn); col.addView(installBtn);

        CheckBox auto = new CheckBox(this);
        auto.setText("Check automatically once a day (only notifies, never installs)");
        auto.setChecked(um.autoCheck());
        auto.setFocusable(true);
        auto.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(CompoundButton b, boolean on) { um.setAutoCheck(on); }
        });
        col.addView(auto);

        col.addView(text("Settings backup", 22));
        col.addView(button("Back up settings now", new View.OnClickListener() { @Override public void onClick(View v) { backupNow(); } }));
        col.addView(button("Restore last backup", new View.OnClickListener() { @Override public void onClick(View v) { confirmRestore(); } }));
        col.addView(text("A backup is made automatically before every update. Passwords are never included: "
                + "re-enter the MQTT password after restoring on a fresh install.", 14));
        if (!UpdateConfig.configured()) { checkBtn.setEnabled(false); status.setText("Online updates are not configured in this build"); }

        ScrollView sv = new ScrollView(this);
        sv.addView(col);
        setContentView(sv);
        (checkBtn.isEnabled() ? checkBtn : getBtn).requestFocus();
    }

    // ---- UpdateManager.Listener ----
    @Override public void onStatus(String t) { status.setText(t); }
    @Override public void onError(String t) { status.setText(t); }

    @Override public void onUpdateAvailable(UpdateInfo info) {
        pending = info;
        getBtn.setEnabled(info != null);
        if (info != null) getBtn.requestFocus();
    }

    @Override public void onReadyToInstall(UpdateInfo info, File apk, PrefsBackup.Result b) {
        readyApk = apk;
        status.setText("Version " + info.versionName + " verified. Settings backed up (" + b.count + " values). "
                + "Press Install: Android will ask you to confirm.");
        installBtn.setEnabled(true);
        installBtn.requestFocus();
    }

    // ---- backup / restore ----
    private void backupNow() {
        try {
            PrefsBackup.Result r = PrefsBackup.backupNow(this, "manual");
            status.setText("Backed up " + r.count + " values");
        } catch (Exception e) { status.setText("Backup failed: " + e.getMessage()); }
    }

    private void confirmRestore() {
        final File f = PrefsBackup.latest(this);
        if (f == null) { status.setText("No backup yet"); return; }
        new AlertDialog.Builder(this)
                .setTitle("Restore settings?")
                .setMessage("Restore " + f.getName() + "? Current values are overwritten by the backed-up ones. "
                        + "A backup of the current state is made first. Restart the app afterwards.")
                .setPositiveButton("Restore", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        try {
                            PrefsBackup.backupNow(UpdateActivity.this, "pre-restore");
                            int n = PrefsBackup.restore(UpdateActivity.this, f);
                            status.setText("Restored " + n + " values. Restart the app to apply them.");
                        } catch (Exception e) { status.setText("Restore failed: " + e.getMessage()); }
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    // ---- small view helpers ----
    private TextView text(String s, int sp) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(Color.WHITE);
        t.setPadding(0, dp(6), 0, dp(6));
        return t;
    }

    private Button button(String s, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(s);
        b.setAllCaps(false);
        b.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        b.setFocusable(true);
        b.setOnClickListener(l);
        return b;
    }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    private String versionName() {
        try { return getPackageManager().getPackageInfo(getPackageName(), 0).versionName; } catch (Exception e) { return "?"; }
    }
}
