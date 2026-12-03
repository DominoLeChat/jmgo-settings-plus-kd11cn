package com.jmgo.setting.update;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;

/**
 * Minimal HTTPS GET with size limit, redirects and progress. Pure Java (no Android API).
 * Only https is accepted, except loopback hosts used by the JVM tests.
 */
public final class HttpFetch {
    public interface Progress { void onProgress(long done, long total); }

    private HttpFetch() {}

    public static byte[] getBytes(String url, long maxBytes) throws IOException {
        HttpURLConnection c = open(url);
        try {
            long len = length(c);
            if (len > maxBytes) throw new IOException("response too large");
            InputStream in = c.getInputStream();
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            copy(in, out, maxBytes, -1, null, null);
            return out.toByteArray();
        } finally { c.disconnect(); }
    }

    /**
     * Downloads to {@code dest} through a ".part" file and returns the SHA-256 of what was written.
     * The final file only exists if the size matches {@code expectedSize}.
     */
    public static String download(String url, File dest, long expectedSize, Progress p) throws IOException {
        File part = new File(dest.getPath() + ".part");
        HttpURLConnection c = open(url);
        try {
            long len = length(c);
            if (len >= 0 && len != expectedSize) throw new IOException("unexpected size " + len + " (manifest says " + expectedSize + ")");
            MessageDigest md;
            try { md = MessageDigest.getInstance("SHA-256"); } catch (Exception e) { throw new IOException(e); }
            OutputStream out = new FileOutputStream(part);
            long n;
            try { n = copy(c.getInputStream(), out, expectedSize, expectedSize, md, p); } finally { out.close(); }
            if (n != expectedSize) throw new IOException("truncated download (" + n + " of " + expectedSize + " bytes)");
            if (dest.exists() && !dest.delete()) throw new IOException("cannot replace " + dest);
            if (!part.renameTo(dest)) throw new IOException("cannot rename " + part);
            return Hashing.hex(md.digest());
        } finally {
            c.disconnect();
            if (part.exists()) part.delete();
        }
    }

    /** Content-Length as a long, -1 if absent (getContentLengthLong() needs API 24; the app supports API 21). */
    static long length(HttpURLConnection c) {
        String v = c.getHeaderField("Content-Length");
        try { return v == null ? -1 : Long.parseLong(v.trim()); } catch (NumberFormatException e) { return -1; }
    }

    static HttpURLConnection open(String url) throws IOException {
        URL u = new URL(url);
        boolean loop = "http".equals(u.getProtocol()) && ("127.0.0.1".equals(u.getHost()) || "localhost".equals(u.getHost()));
        if (!"https".equals(u.getProtocol()) && !loop) throw new IOException("only https URLs are allowed");
        HttpURLConnection c = (HttpURLConnection) u.openConnection();
        c.setConnectTimeout(UpdateConfig.CONNECT_TIMEOUT_MS);
        c.setReadTimeout(UpdateConfig.READ_TIMEOUT_MS);
        c.setInstanceFollowRedirects(true); // same-protocol only (https -> https), which is what GitHub does
        c.setRequestProperty("User-Agent", "SettingsPlus-Updater");
        c.setRequestProperty("Accept", "application/octet-stream");
        int code = c.getResponseCode();
        if (code == 404) { c.disconnect(); throw new IOException("not found (no release published yet?)"); }
        if (code != 200) { c.disconnect(); throw new IOException("HTTP " + code); }
        return c;
    }

    private static long copy(InputStream in, OutputStream out, long max, long total, MessageDigest md, Progress p) throws IOException {
        byte[] b = new byte[64 * 1024];
        long done = 0, lastReport = 0;
        try {
            for (int n; (n = in.read(b)) > 0; ) {
                done += n;
                if (done > max) throw new IOException("response larger than expected");
                out.write(b, 0, n);
                if (md != null) md.update(b, 0, n);
                if (p != null && done - lastReport >= 256 * 1024) { lastReport = done; p.onProgress(done, total); }
            }
        } finally { in.close(); }
        if (p != null) p.onProgress(done, total);
        return done;
    }
}
