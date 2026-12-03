package com.jmgo.setting.update;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.Properties;

/**
 * A channel file ({@code stable.properties} or {@code alpha.properties}, format 1). Pure Java.
 *
 * <pre>
 * format=1
 * channel=alpha
 * package=org.settingsplus.kd11cn
 * versionCode=4001
 * versionName=1.0.1-alpha.2
 * tag=v1.0.1-alpha.2
 * apk=SettingsPlus-1.0.1-alpha.2.apk
 * size=12345678
 * sha256=&lt;64 hex&gt;
 * signerSha256=&lt;64 hex, SHA-256 of the signing certificate&gt;
 * minFirmware=1.1.52.6        (optional)
 * model=KD11CN                (optional, comma separated)
 * notes=https://github.com/... (optional)
 * </pre>
 * The APK is always {@code <downloadBase><tag>/<apk>} on the same repository: the file cannot point anywhere else.
 * Every field is validated; anything unexpected rejects the whole file.
 */
public final class UpdateInfo {
    public static final int FORMAT = 1;

    public final String channel, packageName, versionName, tag, apkName, apkUrl, sha256, signerSha256, minFirmware, models, notesUrl;
    public final long versionCode, size;

    private UpdateInfo(Properties p, String downloadBase) {
        if (!"1".equals(p.getProperty("format"))) throw new IllegalArgumentException("unsupported manifest format");
        channel = req(p, "channel", "stable|alpha");
        packageName = req(p, "package", "[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z][a-zA-Z0-9_]*)+");
        versionCode = num(req(p, "versionCode", "[0-9]{1,10}"), 1, Integer.MAX_VALUE, "versionCode");
        versionName = req(p, "versionName", "[A-Za-z0-9._+-]{1,40}");
        tag = req(p, "tag", "v[0-9][A-Za-z0-9._+-]{0,40}");
        apkName = req(p, "apk", "[A-Za-z0-9][A-Za-z0-9._+-]{0,120}\\.apk");
        size = num(req(p, "size", "[0-9]{1,12}"), 1, UpdateConfig.MAX_APK_BYTES, "size");
        sha256 = req(p, "sha256", "[0-9a-fA-F]{64}").toLowerCase();
        signerSha256 = req(p, "signerSha256", "[0-9a-fA-F]{64}").toLowerCase();
        minFirmware = opt(p, "minFirmware", "[0-9]{1,9}(\\.[0-9]{1,9}){0,5}");
        models = opt(p, "model", "[A-Za-z0-9_-]{1,32}(,[A-Za-z0-9_-]{1,32}){0,15}");
        notesUrl = opt(p, "notes", "https://[A-Za-z0-9._~:/?#@!$&'()*+,;=%-]{1,300}");
        if (downloadBase == null || !downloadBase.endsWith("/")) throw new IllegalArgumentException("download base must end with /");
        apkUrl = downloadBase + tag + "/" + apkName;
    }

    public static UpdateInfo parse(InputStream in, String downloadBase) throws IOException {
        Properties p = new Properties();
        p.load(new InputStreamReader(in, "UTF-8"));
        return new UpdateInfo(p, downloadBase);
    }

    /** Null if the device may install this release, otherwise a short English reason. */
    public String incompatibility(String ourPackage, long installedVersionCode, String deviceModel, String firmware) {
        if (!packageName.equals(ourPackage)) return "Release is for another package (" + packageName + ")";
        if (!Versions.isNewer(versionCode, installedVersionCode)) return "Already up to date";
        if (models != null && deviceModel != null) {
            boolean ok = false;
            for (String m : models.split(",")) ok |= m.equalsIgnoreCase(deviceModel.trim());
            if (!ok) return "Release does not support model " + deviceModel;
        }
        if (minFirmware != null) {
            Integer c = Versions.compareDotted(firmware, minFirmware);
            if (c == null) return "Unknown firmware version; this release needs " + minFirmware + " or newer";
            if (c < 0) return "Firmware " + firmware + " is too old; this release needs " + minFirmware + " or newer";
        }
        return null;
    }

    private static String req(Properties p, String k, String re) {
        String v = p.getProperty(k);
        if (v == null) throw new IllegalArgumentException("missing " + k);
        v = v.trim();
        if (!v.matches(re)) throw new IllegalArgumentException("invalid " + k);
        return v;
    }

    private static String opt(Properties p, String k, String re) {
        String v = p.getProperty(k);
        if (v == null || v.trim().isEmpty()) return null;
        v = v.trim();
        if (!v.matches(re)) throw new IllegalArgumentException("invalid " + k);
        return v;
    }

    private static long num(String s, long min, long max, String k) {
        long v = Long.parseLong(s);
        if (v < min || v > max) throw new IllegalArgumentException(k + " out of range");
        return v;
    }
}
