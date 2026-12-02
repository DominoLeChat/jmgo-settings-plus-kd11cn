package com.jmgo.setting.mqtt;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import java.security.KeyStore;
import java.util.Random;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/** All MQTT options. Everything is OFF by default. Password is AES-GCM encrypted with an Android Keystore key. */
final class MqttSettings {
    static final String PREFS = "k7_mqtt_v1";
    static final String[] GROUPS = {"thermal", "state", "picture", "network", "versions", "automation", "diag"};
    static final String[] GROUP_LABELS = {
        "Temperatures, lasers, fan, memory, storage", "Power, input and gaming states", "Picture levels and volume",
        "Network (signal strength)", "Versions", "Automations (AutoRestore, Region Guard)", "Module counters"};
    private static final String KS_ALIAS = "jmgo_mqtt_pw";

    final SharedPreferences p;

    MqttSettings(Context c) { p = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE); ensureId(); }

    private void ensureId() {
        if (p.getString("dev_id", null) == null) {
            String id = String.format("%06x", new Random(System.nanoTime() ^ System.currentTimeMillis()).nextInt(0xffffff));
            p.edit().putString("dev_id", id).apply();
        }
    }

    String devId() { return p.getString("dev_id", "000000"); }
    boolean enabled() { return p.getBoolean("enabled", false); }
    String host() { return p.getString("host", ""); }
    int port() { return p.getInt("port", 1883); }
    String user() { return p.getString("user", ""); }
    String clientId() { String s = p.getString("client_id", ""); return s.length() > 0 ? s : "jmgo-" + devId(); }
    String prefix() { String s = p.getString("prefix", ""); return s.length() > 0 ? s : "jmgo/" + devId(); }
    String discovery() { String s = p.getString("discovery", ""); return s.length() > 0 ? s : "homeassistant"; }
    int intervalSec() { return Math.max(30, Math.min(600, p.getInt("interval", 60))); }
    boolean group(String g) { return p.getBoolean("grp_" + g, true); }
    boolean control() { return p.getBoolean("control", true); }
    boolean hardware() { return p.getBoolean("hardware", false); }
    boolean sensitive() { return p.getBoolean("sensitive", false); }
    boolean standbyConnected() { return p.getBoolean("standby_connected", true); }

    void putString(String k, String v) { p.edit().putString(k, v == null ? "" : v.trim()).apply(); }
    void putBool(String k, boolean v) { p.edit().putBoolean(k, v).apply(); }
    void putInt(String k, int v) { p.edit().putInt(k, v).apply(); }

    // ---- password (Keystore) ----
    String password() {
        String s = p.getString("pw_enc", "");
        if (s.length() == 0) return "";
        try {
            byte[] raw = Base64.decode(s, Base64.NO_WRAP);
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.DECRYPT_MODE, key(false), new GCMParameterSpec(128, raw, 0, 12));
            return new String(c.doFinal(raw, 12, raw.length - 12), "UTF-8");
        } catch (Throwable t) { return ""; }
    }

    /** @return null if stored, else an error text. */
    String setPassword(String pw) {
        try {
            if (pw == null || pw.length() == 0) { p.edit().remove("pw_enc").apply(); return null; }
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.ENCRYPT_MODE, key(true));
            byte[] ct = c.doFinal(pw.getBytes("UTF-8"));
            byte[] iv = c.getIV();
            byte[] all = new byte[iv.length + ct.length];
            System.arraycopy(iv, 0, all, 0, iv.length);
            System.arraycopy(ct, 0, all, iv.length, ct.length);
            p.edit().putString("pw_enc", Base64.encodeToString(all, Base64.NO_WRAP)).apply();
            return null;
        } catch (Throwable t) { return "Keystore unavailable: " + t.getClass().getSimpleName(); }
    }

    boolean hasPassword() { return p.getString("pw_enc", "").length() > 0; }

    private static SecretKey key(boolean create) throws Exception {
        KeyStore ks = KeyStore.getInstance("AndroidKeyStore");
        ks.load(null);
        if (!ks.containsAlias(KS_ALIAS)) {
            if (!create) throw new IllegalStateException("no key");
            KeyGenerator g = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
            g.init(new KeyGenParameterSpec.Builder(KS_ALIAS, KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256).build());
            return g.generateKey();
        }
        return (SecretKey) ks.getKey(KS_ALIAS, null);
    }
}
