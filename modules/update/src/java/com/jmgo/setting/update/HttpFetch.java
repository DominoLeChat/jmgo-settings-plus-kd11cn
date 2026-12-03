package com.jmgo.setting.update;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * Minimal HTTPS GET with size limit and redirects. Pure Java (no Android API).
 * Only https is accepted, except loopback hosts used by the JVM tests.
 */
public final class HttpFetch {
    private HttpFetch() {}

    public static byte[] getBytes(String url, long maxBytes) throws IOException {
        HttpURLConnection c = open(url);
        try {
            long len = length(c);
            if (len > maxBytes) throw new IOException("response too large");
            InputStream in = c.getInputStream();
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            copy(in, out, maxBytes);
            return out.toByteArray();
        } finally { c.disconnect(); }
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

    private static void copy(InputStream in, OutputStream out, long max) throws IOException {
        byte[] b = new byte[16 * 1024];
        long done = 0;
        try {
            for (int n; (n = in.read(b)) > 0; ) {
                done += n;
                if (done > max) throw new IOException("response larger than expected");
                out.write(b, 0, n);
            }
        } finally { in.close(); }
    }
}
