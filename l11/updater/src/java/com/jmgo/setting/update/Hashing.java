package com.jmgo.setting.update;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/** SHA-256 helpers. Pure Java. */
public final class Hashing {
    private Hashing() {}

    public static String sha256(File f) throws IOException {
        InputStream in = new FileInputStream(f);
        try { return sha256(in); } finally { in.close(); }
    }

    public static String sha256(InputStream in) throws IOException {
        MessageDigest md = md();
        byte[] b = new byte[64 * 1024];
        for (int n; (n = in.read(b)) > 0; ) md.update(b, 0, n);
        return hex(md.digest());
    }

    public static String sha256(byte[] data) { return hex(md().digest(data)); }

    public static String hex(byte[] d) {
        StringBuilder s = new StringBuilder(d.length * 2);
        for (byte x : d) s.append(Character.forDigit((x >> 4) & 15, 16)).append(Character.forDigit(x & 15, 16));
        return s.toString();
    }

    /** Case-insensitive, constant-time comparison of two hex digests. */
    public static boolean sameHex(String a, String b) {
        if (a == null || b == null || a.length() != b.length()) return false;
        int r = 0;
        for (int i = 0; i < a.length(); i++) r |= Character.toLowerCase(a.charAt(i)) ^ Character.toLowerCase(b.charAt(i));
        return r == 0;
    }

    private static MessageDigest md() {
        try { return MessageDigest.getInstance("SHA-256"); } catch (NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }
}
