package com.jmgo.setting.update;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.TreeMap;

/** JVM tests of the pure-Java part of the updater. Usage: UpdateTest <port of a local http server> <its root dir> */
public final class UpdateTest {
    static int fails, passes;

    static void check(String name, boolean ok) { if (ok) passes++; else fails++; System.out.println((ok ? "PASS " : "FAIL ") + name); }

    static String manifest(String extra) {
        return "format=1\nchannel=alpha\npackage=org.settingsplus.kd11cn\nversionCode=3863\nversionName=1.0.0\ntag=v1.0.0\napk=SettingsPlus-1.0.0.apk\n"
                + "size=5\nsha256=" + Hashing.sha256("hello".getBytes()) + "\nsignerSha256=" + repeat('a', 64) + "\n" + extra;
    }

    static UpdateInfo parse(String s) throws Exception { return UpdateInfo.parse(new ByteArrayInputStream(s.getBytes("UTF-8")), "https://github.com/o/r/releases/download/"); }

    static boolean rejects(String s) { try { parse(s); return false; } catch (Exception e) { return true; } }

    static String repeat(char c, int n) { char[] a = new char[n]; Arrays.fill(a, c); return new String(a); }

    public static void main(String[] a) throws Exception {
        // ---- versions
        check("newer code", Versions.isNewer(3863, 3862) && !Versions.isNewer(3862, 3862) && !Versions.isNewer(3861, 3862));
        check("dotted compare", Versions.compareDotted("1.1.52.6", "1.1.52.6") == 0 && Versions.compareDotted("1.1.52.10", "1.1.52.6") > 0
                && Versions.compareDotted("1.1.31.25", "1.1.52.6") < 0 && Versions.compareDotted("1.2", "1.2.0.0") == 0
                && Versions.compareDotted("1.x", "1.1") == null);

        // ---- manifest
        UpdateInfo i = parse(manifest("minFirmware=1.1.52.6\nmodel=KD11CN\n"));
        check("manifest parsed", i.versionCode == 3863 && i.apkUrl.equals("https://github.com/o/r/releases/download/v1.0.0/SettingsPlus-1.0.0.apk") && "alpha".equals(i.channel) && i.size == 5);
        check("compatible", i.incompatibility("org.settingsplus.kd11cn", 3862, "KD11CN", "1.1.52.6") == null);
        check("same version refused", "Already up to date".equals(i.incompatibility("org.settingsplus.kd11cn", 3863, "KD11CN", "1.1.52.6")));
        check("other package refused", i.incompatibility("com.other", 1, "KD11CN", "1.1.52.6") != null);
        check("other model refused", i.incompatibility("org.settingsplus.kd11cn", 1, "N1S", "1.1.52.6") != null);
        check("old firmware refused", i.incompatibility("org.settingsplus.kd11cn", 1, "KD11CN", "1.1.31.25") != null);
        check("unknown firmware refused", i.incompatibility("org.settingsplus.kd11cn", 1, "KD11CN", null) != null);
        check("bad format rejected", rejects(manifest("").replace("format=1", "format=2")));
        check("path traversal in apk name rejected", rejects(manifest("").replace("apk=SettingsPlus-1.0.0.apk", "apk=../../evil.apk")));
        check("url in apk name rejected", rejects(manifest("").replace("apk=SettingsPlus-1.0.0.apk", "apk=https://evil/x.apk")));
        check("short sha rejected", rejects(manifest("").replace("signerSha256=" + repeat('a', 64), "signerSha256=abc")));
        check("oversize rejected", rejects(manifest("").replace("size=5", "size=999999999999")));
        check("http notes rejected", rejects(manifest("notes=http://example.invalid/\n")));
        check("tag with path rejected", rejects(manifest("").replace("tag=v1.0.0", "tag=v1/../../x")));
        check("unknown channel rejected", rejects(manifest("").replace("channel=alpha", "channel=beta")));
        check("missing field rejected", rejects(manifest("").replace("versionName=1.0.0\n", "")));

        // ---- backup codec
        BackupCodec.Backup b = new BackupCodec.Backup();
        b.pkg = "org.settingsplus.kd11cn"; b.versionCode = 3862; b.created = "2026-12-03T08:00:00Z";
        Map<String, Object> m = new TreeMap<String, Object>();
        LinkedHashSet<String> set = new LinkedHashSet<String>(Arrays.asList("a", "b\nc", "d\\e", ""));
        m.put("enabled", true); m.put("port", 1883); m.put("t", 1234567890123L); m.put("gain", 0.1f);
        m.put("host", "name with = : # ! and spaces "); m.put("city", "Besan\u00e7on \u8272\u6e29"); m.put("tags", set);
        m.put("pw_enc", "SECRET"); m.put("mqtt_password", "x"); m.put("audio_passthrough", true);
        b.prefs.put("jmgo_mqtt", m);
        b.prefs.put("WebViewChromiumPrefs", new TreeMap<String, Object>(java.util.Collections.<String, Object>singletonMap("k", 1)));
        ByteArrayOutputStream os = new ByteArrayOutputStream();
        BackupCodec.write(b, os);
        String txt = os.toString("UTF-8");
        BackupCodec.Backup r = BackupCodec.read(new ByteArrayInputStream(os.toByteArray()));
        Map<String, Object> rm = r.prefs.get("jmgo_mqtt");
        check("backup meta", "org.settingsplus.kd11cn".equals(r.pkg) && r.versionCode == 3862);
        check("backup types round-trip", rm != null && Boolean.TRUE.equals(rm.get("enabled")) && Integer.valueOf(1883).equals(rm.get("port"))
                && Long.valueOf(1234567890123L).equals(rm.get("t")) && Float.valueOf(0.1f).equals(rm.get("gain")));
        check("backup strings round-trip", rm != null && m.get("host").equals(rm.get("host")) && m.get("city").equals(rm.get("city")));
        check("backup string set round-trip", rm != null && set.equals(rm.get("tags")));
        check("secrets never written", !txt.contains("SECRET") && !txt.contains("pw_enc") && !txt.contains("mqtt_password"));
        check("passthrough-like keys kept", rm != null && Boolean.TRUE.equals(rm.get("audio_passthrough")));
        check("webview prefs skipped", !txt.contains("WebView") && r.prefs.size() == 1);
        check("deterministic output", txt.equals(again(b)));
        boolean refused;
        try { BackupCodec.read(new ByteArrayInputStream("x=1\n".getBytes())); refused = false; } catch (Exception e) { refused = true; }
        check("foreign file refused", refused);
        BackupCodec.Backup inj = BackupCodec.read(new ByteArrayInputStream(("meta.package=org.settingsplus.kd11cn\np.f/pw_enc=s:x\np.../k=s:x\np.f/ok=q:1\np.f/k=b:maybe\n").getBytes()));
        check("hostile backup entries skipped", inj.count() == 0 && inj.skipped == 4);

        // ---- download over loopback http (https is enforced for anything else)
        if (a.length >= 2) {
            int port = Integer.parseInt(a[0]);
            File root = new File(a[1]);
            byte[] apk = new byte[300 * 1024];
            new java.util.Random(1).nextBytes(apk);
            FileOutputStream fo = new FileOutputStream(new File(root, "app.apk")); fo.write(apk); fo.close();
            String base = "http://127.0.0.1:" + port + "/";
            File dest = new File(root, "dl/app.apk"); dest.getParentFile().mkdirs();
            final long[] last = {0};
            String h = HttpFetch.download(base + "app.apk", dest, apk.length, new HttpFetch.Progress() { public void onProgress(long d, long t) { last[0] = d; } });
            check("download ok + hash", h.equals(Hashing.sha256(apk)) && dest.length() == apk.length && last[0] == apk.length);
            boolean sizeErr;
            try { HttpFetch.download(base + "app.apk", new File(root, "dl/x.apk"), apk.length - 1, null); sizeErr = false; } catch (Exception e) { sizeErr = true; }
            check("size mismatch refused, no file left", sizeErr && !new File(root, "dl/x.apk").exists() && !new File(root, "dl/x.apk.part").exists());
            boolean nf;
            try { HttpFetch.getBytes(base + "missing", 100); nf = false; } catch (Exception e) { nf = e.getMessage().contains("not found"); }
            check("404 reported", nf);
            boolean big;
            try { HttpFetch.getBytes(base + "app.apk", 1000); big = false; } catch (Exception e) { big = true; }
            check("manifest size limit", big);
            boolean plain;
            try { HttpFetch.getBytes("http://example.invalid/x", 100); plain = false; } catch (Exception e) { plain = e.getMessage().contains("https"); }
            check("plain http refused", plain);
        }
        System.out.println(fails == 0 ? "ALL PASS (" + passes + ")" : fails + " FAILED");
        System.exit(fails == 0 ? 0 : 1);
    }

    static String again(BackupCodec.Backup b) throws Exception { ByteArrayOutputStream o = new ByteArrayOutputStream(); BackupCodec.write(b, o); return o.toString("UTF-8"); }
}
