package com.jmgo.setting.update;

import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.os.Build;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

/**
 * Verifies a downloaded APK and hands it to Android's package installer.
 * Android always shows its own confirmation screen: nothing is installed silently.
 * Needs {@code android.permission.REQUEST_INSTALL_PACKAGES} (Android 8+) and the user's
 * "install unknown apps" allowance for this app, which Android asks for the first time.
 */
public final class ApkInstaller {
    private ApkInstaller() {}

    /** Null if {@code apk} is the release described by {@code info} and can update this app; else a reason. */
    public static String verify(Context c, File apk, UpdateInfo info) {
        try {
            if (apk.length() != info.size) return "Size mismatch";
            if (!Hashing.sameHex(Hashing.sha256(apk), info.sha256)) return "Checksum mismatch (download corrupted?)";
        } catch (IOException e) { return "Cannot read download: " + e.getMessage(); }
        String mine = signerSha256(c);
        if (mine == null) return "Cannot read this app's signature";
        if (!Hashing.sameHex(mine, info.signerSha256))
            return "This Settings+ was built with another key (for example with settingsplus.sh --build), so Android "
                    + "would refuse the update. Install the official release once from a computer: ./settingsplus.sh <projector IP>";
        PackageManager pm = c.getPackageManager();
        PackageInfo pi = pm.getPackageArchiveInfo(apk.getPath(), PackageManager.GET_SIGNATURES);
        if (pi == null) return "Downloaded file is not a valid APK";
        if (!c.getPackageName().equals(pi.packageName)) return "APK is for another package";
        if (pi.versionCode != info.versionCode) return "APK version does not match the release";
        if (pi.signatures != null && pi.signatures.length > 0 && !Hashing.sameHex(sha(pi.signatures[0]), info.signerSha256))
            return "APK signature does not match the release manifest";
        return null;
    }

    /** SHA-256 of this app's signing certificate (same value as {@code apksigner verify --print-certs}). */
    public static String signerSha256(Context c) {
        try {
            PackageInfo pi = c.getPackageManager().getPackageInfo(c.getPackageName(), PackageManager.GET_SIGNATURES);
            return pi.signatures == null || pi.signatures.length == 0 ? null : sha(pi.signatures[0]);
        } catch (PackageManager.NameNotFoundException e) { return null; }
    }

    /** True if Android currently lets this app open the installer (always true before Android 8). */
    public static boolean canRequestInstalls(Context c) {
        return Build.VERSION.SDK_INT < 26 || c.getPackageManager().canRequestPackageInstalls();
    }

    /** Streams the APK into a PackageInstaller session; the result arrives in {@link InstallStatusReceiver}. */
    public static void install(Context c, File apk) throws IOException {
        PackageInstaller pi = c.getPackageManager().getPackageInstaller();
        PackageInstaller.SessionParams sp = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        sp.setAppPackageName(c.getPackageName());
        sp.setSize(apk.length());
        int id = pi.createSession(sp);
        PackageInstaller.Session s = pi.openSession(id);
        try {
            InputStream in = new FileInputStream(apk);
            OutputStream out = s.openWrite("base.apk", 0, apk.length());
            try {
                byte[] b = new byte[64 * 1024];
                for (int n; (n = in.read(b)) > 0; ) out.write(b, 0, n);
                s.fsync(out);
            } finally { out.close(); in.close(); }
            Intent i = new Intent(c, InstallStatusReceiver.class).setAction(InstallStatusReceiver.ACTION);
            int flags = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 31 ? 0x02000000 /* FLAG_MUTABLE */ : 0);
            PendingIntent p = PendingIntent.getBroadcast(c, id, i, flags);
            s.commit(p.getIntentSender());
        } catch (IOException | RuntimeException e) {
            s.abandon();
            throw e;
        } finally { s.close(); }
    }

    private static String sha(Signature s) { return Hashing.sha256(s.toByteArray()); }
}
