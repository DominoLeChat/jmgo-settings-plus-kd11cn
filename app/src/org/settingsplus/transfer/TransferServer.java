package org.settingsplus.transfer;

import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.net.URLDecoder;
import java.nio.charset.Charset;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * "Send from phone": a small web server on the projector's local network address. The phone scans a QR
 * code with the address and a random 128-bit key, opens the page in its browser and sends files or text.
 *
 * Rules: local network clients only; every request carries the key (?k=); the Host header must be the
 * projector's address and an Origin header, when present, the same address (no other site can post);
 * one request at a time; files up to 256 MB, text up to 64 KB; the session ends after 10 minutes or
 * when the screen closes. Pure Java: storage is behind {@link Sink}, so it is tested on the JVM.
 */
public final class TransferServer {
    public static final long MAX_FILE = 256L << 20;
    static final int MAX_TEXT = 64 << 10, MAX_HEADERS = 16 << 10;
    static final long SESSION_MS = 10 * 60 * 1000;
    static final Charset UTF8 = Charset.forName("UTF-8"), LATIN1 = Charset.forName("ISO-8859-1");

    /** Where received things go (Android: Downloads and the clipboard). */
    public interface Sink {
        /** Opens the destination of a file; {@code name} is already cleaned. */
        Upload file(String name, String mime, long length) throws IOException;
        void text(String text);
        /** Progress and results for the screen. */
        void status(String line);
    }

    public interface Upload {
        OutputStream stream();
        /** Makes the file visible; returns where it is, for the user. */
        String commit() throws IOException;
        void abort();
    }

    private final Sink sink;
    private final ServerSocket server;
    private final String key, origin;
    private final boolean allowLoopback;
    private final long deadline;
    private volatile boolean closed;

    /**
     * @param address the projector's address on the local network (also used as Host/Origin)
     * @param allowLoopback tests only: accept 127.0.0.1 clients
     */
    public TransferServer(InetAddress address, Sink sink, boolean allowLoopback) throws IOException {
        this.sink = sink;
        this.allowLoopback = allowLoopback;
        server = new ServerSocket(0, 4, address);
        server.setSoTimeout(1000);
        byte[] k = new byte[16];
        new SecureRandom().nextBytes(k);
        StringBuilder b = new StringBuilder();
        for (byte x : k) b.append(String.format(Locale.ROOT, "%02x", x & 0xff));
        key = b.toString();
        origin = "http://" + address.getHostAddress() + ":" + server.getLocalPort();
        deadline = System.currentTimeMillis() + SESSION_MS;
    }

    /** The address to put in the QR code. */
    public String url() { return origin + "/?k=" + key; }

    public void close() {
        closed = true;
        try { server.close(); } catch (IOException ignored) { }
    }

    /** Serves until {@link #close} or the end of the session. Blocks: run on a worker thread. */
    public void run() {
        while (!closed && System.currentTimeMillis() < deadline) {
            Socket s;
            try { s = server.accept(); } catch (SocketTimeoutException e) { continue; } catch (IOException e) { break; }
            try {
                s.setSoTimeout(30000);
                InetAddress peer = s.getInetAddress();
                if (!(peer.isSiteLocalAddress() || peer.isLinkLocalAddress() || (allowLoopback && peer.isLoopbackAddress()))) {
                    respond(s.getOutputStream(), 403, "text/plain", "Local Wi-Fi only");
                } else {
                    handle(s);
                }
            } catch (IOException | RuntimeException e) {
                sink.status("Transfer failed: " + e.getMessage());
            } finally {
                try { s.close(); } catch (IOException ignored) { }
            }
        }
        close();
        sink.status(System.currentTimeMillis() >= deadline ? "Session ended (10 minutes). Open it again to send more." : "Closed");
    }

    private void handle(Socket s) throws IOException {
        InputStream in = new BufferedInputStream(s.getInputStream());
        OutputStream out = s.getOutputStream();
        String[] request = readHead(in);
        if (request == null) { respond(out, 400, "text/plain", "Bad request"); return; }
        String method = request[0], target = request[1];
        Map<String, String> h = headers(request[2]);
        if (!(origin.substring("http://".length())).equals(h.get("host"))) { respond(out, 403, "text/plain", "Wrong address"); return; }
        String o = h.get("origin");
        if (o != null && !o.equals(origin)) { respond(out, 403, "text/plain", "Wrong origin"); return; }
        int q = target.indexOf('?');
        String path = q < 0 ? target : target.substring(0, q);
        Map<String, String> query = query(q < 0 ? "" : target.substring(q + 1));
        if (!sameKey(query.get("k"))) { respond(out, 403, "text/plain", "Session expired or wrong code: scan the QR code again"); return; }
        if (h.containsKey("transfer-encoding")) { respond(out, 411, "text/plain", "Content-Length required"); return; }

        if ("GET".equals(method) && "/".equals(path)) { respond(out, 200, "text/html", Page.html()); return; }
        if (!"POST".equals(method)) { respond(out, 405, "text/plain", "Method not allowed"); return; }
        long length;
        try { length = Long.parseLong(h.get("content-length")); } catch (RuntimeException e) { respond(out, 411, "text/plain", "Content-Length required"); return; }
        if (length < 0) { respond(out, 400, "text/plain", "Bad length"); return; }

        if ("/api/text".equals(path)) {
            if (length == 0 || length > MAX_TEXT) { respond(out, 413, "text/plain", length == 0 ? "Empty text" : "Text too long"); return; }
            byte[] b = new byte[(int) length];
            if (!readFully(in, b)) { respond(out, 400, "text/plain", "Incomplete text"); return; }
            String text = new String(b, UTF8);
            sink.text(text);
            sink.status("Text received (" + text.length() + " characters), copied to the clipboard");
            respond(out, 200, "text/plain", "OK");
            return;
        }
        if ("/api/file".equals(path)) {
            String name = cleanName(query.get("name"));
            if (name == null) { respond(out, 400, "text/plain", "Invalid file name"); return; }
            if (length == 0 || length > MAX_FILE) { respond(out, 413, "text/plain", length == 0 ? "Empty file" : "File limit 256 MB"); return; }
            String mime = h.get("content-type");
            if (mime == null || !mime.matches("[a-zA-Z0-9.+-]+/[a-zA-Z0-9.+-]+")) mime = "application/octet-stream";
            sink.status("Receiving " + name + "…");
            Upload u = sink.file(name, mime, length);
            boolean ok = false;
            try {
                byte[] buf = new byte[64 << 10];
                long left = length;
                OutputStream dst = u.stream();
                while (left > 0) {
                    int n = in.read(buf, 0, (int) Math.min(buf.length, left));
                    if (n < 0) break;
                    dst.write(buf, 0, n);
                    left -= n;
                }
                if (left == 0) {
                    String where = u.commit();
                    ok = true;
                    sink.status("Received " + name + " (" + human(length) + ") → " + where);
                    respond(out, 200, "text/plain", "OK");
                } else {
                    respond(out, 400, "text/plain", "Incomplete file");
                }
            } finally {
                if (!ok) { u.abort(); sink.status("Transfer of " + name + " failed"); }
            }
            return;
        }
        respond(out, 404, "text/plain", "Not found");
    }

    private boolean sameKey(String k) {
        return k != null && MessageDigest.isEqual(k.getBytes(UTF8), key.getBytes(UTF8));
    }

    /** Base name only, printable, no leading dot, at most 120 characters; null if nothing usable is left. */
    static String cleanName(String n) {
        if (n == null) return null;
        int slash = Math.max(n.lastIndexOf('/'), n.lastIndexOf('\\'));
        n = n.substring(slash + 1).replaceAll("[\\x00-\\x1f\\x7f:*?\"<>|]", "_").trim();
        while (n.startsWith(".")) n = n.substring(1);
        if (n.length() > 120) {
            int dot = n.lastIndexOf('.');
            String ext = dot > 0 && n.length() - dot <= 10 ? n.substring(dot) : "";
            n = n.substring(0, 120 - ext.length()) + ext;
        }
        return n.isEmpty() ? null : n;
    }

    static String human(long b) {
        if (b < 1024) return b + " B";
        if (b < 1 << 20) return (b >> 10) + " KB";
        return String.format(Locale.ROOT, "%.1f MB", b / 1048576.0);
    }

    /** Request line and header block: {method, target, headers}, or null. */
    private static String[] readHead(InputStream in) throws IOException {
        StringBuilder b = new StringBuilder();
        int c, total = 0;
        while ((c = in.read()) >= 0) {
            if (++total > MAX_HEADERS) return null;
            b.append((char) c);
            int n = b.length();
            if (n >= 4 && b.charAt(n - 1) == '\n' && b.charAt(n - 2) == '\r' && b.charAt(n - 3) == '\n' && b.charAt(n - 4) == '\r') break;
        }
        if (c < 0) return null;
        String head = b.toString();
        int eol = head.indexOf("\r\n");
        String[] line = head.substring(0, eol).split(" ");
        if (line.length != 3 || !line[2].startsWith("HTTP/1.")) return null;
        return new String[] {line[0], line[1], head.substring(eol + 2)};
    }

    private static Map<String, String> headers(String block) {
        Map<String, String> h = new HashMap<>();
        for (String l : block.split("\r\n")) {
            int c = l.indexOf(':');
            if (c > 0) h.put(l.substring(0, c).trim().toLowerCase(Locale.ROOT), l.substring(c + 1).trim());
        }
        return h;
    }

    static Map<String, String> query(String q) {
        Map<String, String> m = new HashMap<>();
        for (String p : q.split("&")) {
            int e = p.indexOf('=');
            if (e <= 0) continue;
            try { m.put(URLDecoder.decode(p.substring(0, e), "UTF-8"), URLDecoder.decode(p.substring(e + 1), "UTF-8")); }
            catch (IllegalArgumentException | java.io.UnsupportedEncodingException ignored) { }
        }
        return m;
    }

    private static boolean readFully(InputStream in, byte[] b) throws IOException {
        int got = 0;
        while (got < b.length) { int n = in.read(b, got, b.length - got); if (n < 0) return false; got += n; }
        return true;
    }

    private static void respond(OutputStream out, int code, String type, String body) throws IOException {
        byte[] b = body.getBytes(UTF8);
        String reason = code == 200 ? "OK" : code == 403 ? "Forbidden" : code == 404 ? "Not Found" : code == 405 ? "Method Not Allowed"
            : code == 411 ? "Length Required" : code == 413 ? "Payload Too Large" : "Bad Request";
        String head = "HTTP/1.1 " + code + " " + reason + "\r\nContent-Type: " + type + "; charset=UTF-8\r\nContent-Length: " + b.length
            + "\r\nCache-Control: no-store\r\nX-Content-Type-Options: nosniff\r\nReferrer-Policy: no-referrer\r\nConnection: close\r\n\r\n";
        out.write(head.getBytes(LATIN1));
        out.write(b);
        out.flush();
    }
}
