package org.settingsplus.transfer;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.Socket;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;

/** QR encoder and the "send from phone" server (on 127.0.0.1). */
public final class TransferTest {
    static int fails;
    static void check(String name, boolean ok) { System.out.println((ok ? "PASS " : "FAIL ") + name); if (!ok) fails++; }

    static String sha(boolean[][] m) throws Exception {
        StringBuilder b = new StringBuilder();
        for (boolean[] r : m) { for (boolean c : r) b.append(c ? '1' : '0'); b.append('\n'); }
        StringBuilder h = new StringBuilder();
        for (byte x : MessageDigest.getInstance("SHA-256").digest(b.toString().getBytes("UTF-8"))) h.append(String.format("%02x", x & 0xff));
        return h.toString();
    }

    static final List<String> texts = new ArrayList<>(), status = new ArrayList<>();
    static final ByteArrayOutputStream file = new ByteArrayOutputStream();
    static String fileName, fileMime;
    static boolean committed, aborted;

    public static void main(String[] a) throws Exception {
        // ---- QR: Reed-Solomon vector and full symbols checked against an independent encoder (segno 1.6.6)
        byte[] data = {0x40, 0x14, 0x10, (byte) 0xec, 0x11, (byte) 0xec, 0x11, (byte) 0xec, 0x11, (byte) 0xec, 0x11, (byte) 0xec, 0x11, (byte) 0xec, 0x11, (byte) 0xec};
        byte[] ec = QrCode.reedSolomon(data, 10);
        check("reed-solomon", (ec[0] & 0xff) == 0x6b && (ec[1] & 0xff) == 0x70 && (ec[9] & 0xff) == 0xfc);
        StringBuilder w = new StringBuilder(), v = new StringBuilder();
        for (int i = 0; i < 84; i++) w.append('w');
        for (int i = 0; i < 106; i++) v.append('v');
        check("version 5 symbol", sha(QrCode.encode(w.toString(), 0)).equals("0475db520d5ac4c582bda67b97c16ad5735933d96e9b052f6ab7e05d9d6486df"));
        check("version 6 symbol, 4 blocks", sha(QrCode.encode(v.toString(), 3)).equals("ad2b61db89ba0e37d1c9652cf3612a9f1cfec46cd2046d1395ca5c301834933c"));
        boolean[][] url = QrCode.encode("http://" + String.join(".", "192", "168", "100", "200") + ":65535/?k=0123456789abcdef0123456789abcdef");
        check("longest url fits (version 5)", url != null && url.length == 37);
        check("too long refused", QrCode.encode(v.toString() + "x") == null);

        // ---- names
        check("clean name", "photo.jpg".equals(TransferServer.cleanName("../../photo.jpg")) && "a_b.txt".equals(TransferServer.cleanName("C:\\x\\a:b.txt"))
            && "hidden".equals(TransferServer.cleanName(".hidden")) && TransferServer.cleanName("...") == null && TransferServer.cleanName(null) == null);

        // ---- server
        TransferServer s = new TransferServer(InetAddress.getByName("127.0.0.1"), new TransferServer.Sink() {
            public TransferServer.Upload file(String name, String mime, long length) {
                fileName = name; fileMime = mime; file.reset();
                return new TransferServer.Upload() {
                    public OutputStream stream() { return file; }
                    public String commit() { committed = true; return "Download/SettingsPlus"; }
                    public void abort() { aborted = true; }
                };
            }
            public void text(String t) { texts.add(t); }
            public void status(String line) { status.add(line); }
        }, true);
        Thread t = new Thread(s::run); t.start();
        String u = s.url();
        String hostPort = u.substring(7, u.indexOf('/', 7));
        String key = u.substring(u.indexOf("k=") + 2);
        int port = Integer.parseInt(hostPort.substring(hostPort.indexOf(':') + 1));

        String page = http(port, "GET /?k=" + key + " HTTP/1.1\r\nHost: " + hostPort + "\r\n\r\n", null);
        check("page with the key", page.startsWith("HTTP/1.1 200") && page.contains("Send to the projector"));
        check("no key, no page", http(port, "GET / HTTP/1.1\r\nHost: " + hostPort + "\r\n\r\n", null).startsWith("HTTP/1.1 403"));
        check("wrong key", http(port, "GET /?k=" + key.replace(key.charAt(0), key.charAt(0) == 'a' ? 'b' : 'a') + " HTTP/1.1\r\nHost: " + hostPort + "\r\n\r\n", null).startsWith("HTTP/1.1 403"));
        check("wrong Host (DNS rebinding)", http(port, "GET /?k=" + key + " HTTP/1.1\r\nHost: evil.example:" + port + "\r\n\r\n", null).startsWith("HTTP/1.1 403"));
        byte[] hello = "Wi-Fi: caf\u00e9 \u2713".getBytes("UTF-8");
        check("other site cannot post", http(port, "POST /api/text?k=" + key + " HTTP/1.1\r\nHost: " + hostPort + "\r\nOrigin: http://evil.example\r\nContent-Length: "
            + hello.length + "\r\n\r\n", hello).startsWith("HTTP/1.1 403") && texts.isEmpty());
        String r = http(port, "POST /api/text?k=" + key + " HTTP/1.1\r\nHost: " + hostPort + "\r\nOrigin: http://" + hostPort + "\r\nContent-Type: text/plain\r\nContent-Length: "
            + hello.length + "\r\n\r\n", hello);
        check("text received", r.startsWith("HTTP/1.1 200") && texts.size() == 1 && texts.get(0).equals("Wi-Fi: caf\u00e9 \u2713"));
        byte[] body = new byte[200000];
        for (int i = 0; i < body.length; i++) body[i] = (byte) (i * 31);
        r = http(port, "POST /api/file?k=" + key + "&name=..%2Fholiday%20photo.jpg HTTP/1.1\r\nHost: " + hostPort + "\r\nContent-Type: image/jpeg\r\nContent-Length: "
            + body.length + "\r\n\r\n", body);
        check("file received", r.startsWith("HTTP/1.1 200") && committed && "holiday photo.jpg".equals(fileName) && "image/jpeg".equals(fileMime)
            && java.util.Arrays.equals(file.toByteArray(), body));
        committed = false;
        r = http(port, "POST /api/file?k=" + key + "&name=cut.bin HTTP/1.1\r\nHost: " + hostPort + "\r\nContent-Length: 1000\r\n\r\n", new byte[10]);
        check("incomplete file discarded", aborted && !committed);
        check("too big refused", http(port, "POST /api/file?k=" + key + "&name=big.mkv HTTP/1.1\r\nHost: " + hostPort + "\r\nContent-Length: "
            + (TransferServer.MAX_FILE + 1) + "\r\n\r\n", null).startsWith("HTTP/1.1 413"));
        check("chunked refused", http(port, "POST /api/text?k=" + key + " HTTP/1.1\r\nHost: " + hostPort + "\r\nTransfer-Encoding: chunked\r\n\r\n", null).startsWith("HTTP/1.1 411"));
        check("unknown path", http(port, "POST /api/x?k=" + key + " HTTP/1.1\r\nHost: " + hostPort + "\r\nContent-Length: 0\r\n\r\n", null).startsWith("HTTP/1.1 404"));
        check("garbage request", http(port, "HELLO\r\n\r\n", null).startsWith("HTTP/1.1 400"));
        s.close(); t.join(3000);
        check("server stops", !t.isAlive());

        System.out.println(fails == 0 ? "ALL PASS" : fails + " FAILED");
        System.exit(fails == 0 ? 0 : 1);
    }

    static String http(int port, String head, byte[] body) throws Exception {
        try (Socket c = new Socket("127.0.0.1", port)) {
            c.setSoTimeout(5000);
            OutputStream o = c.getOutputStream();
            o.write(head.getBytes("ISO-8859-1"));
            if (body != null) o.write(body);
            o.flush();
            if (body != null && body.length < 100) c.shutdownOutput();
            InputStream in = c.getInputStream();
            ByteArrayOutputStream r = new ByteArrayOutputStream();
            byte[] b = new byte[8192];
            try { for (int n; (n = in.read(b)) > 0; ) r.write(b, 0, n); } catch (java.io.IOException ignored) { }
            return r.toString("UTF-8");
        }
    }
}
