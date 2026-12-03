package org.settingsplus.mqtt;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.ByteBuffer;
import java.nio.channels.SelectionKey;
import java.nio.channels.Selector;
import java.nio.channels.SocketChannel;
import java.nio.charset.Charset;

/**
 * Minimal MQTT 3.1.1 client: CONNECT (+will), PUBLISH QoS0, SUBSCRIBE (QoS0), PINGREQ, DISCONNECT.
 * Single-threaded by design: every method except {@link #wakeup()} must be called from the owner thread.
 * No android.* dependency (unit-testable on a plain JVM).
 */
final class MqttClient {
    interface Listener { void onMessage(String topic, byte[] payload, boolean retained); }

    private static final Charset UTF8 = Charset.forName("UTF-8");
    private static final int MAX_PACKET = 64 * 1024;

    private SocketChannel ch;
    private Selector sel;
    private Listener listener;
    private ByteBuffer in = ByteBuffer.allocate(4096);
    private int keepAliveSec;
    private long lastSend;
    private long lastRecv;
    private long pingSentAt;          // 0 when no PINGREQ outstanding
    private int nextPacketId = 1;
    long bytesOut, bytesIn;

    boolean isOpen() { return ch != null && ch.isOpen(); }

    static long now() { return System.nanoTime() / 1000000L; }

    void connect(String host, int port, String clientId, String user, String pass, int keepAliveSec,
                 String willTopic, byte[] willPayload, boolean willRetain, int timeoutMs, Listener l) throws IOException {
        close(false);
        this.listener = l;
        this.keepAliveSec = keepAliveSec;
        sel = Selector.open();
        ch = SocketChannel.open();
        ch.configureBlocking(false);
        long deadline = now() + timeoutMs;
        InetSocketAddress addr = new InetSocketAddress(host, port);
        if (addr.isUnresolved()) throw new IOException("cannot resolve " + host);
        ch.socket().setTcpNoDelay(true);
        ch.socket().setKeepAlive(true);
        if (!ch.connect(addr)) {
            SelectionKey k = ch.register(sel, SelectionKey.OP_CONNECT);
            while (!ch.finishConnect()) {
                long left = deadline - now();
                if (left <= 0) throw new IOException("connect timeout");
                sel.select(left);
                sel.selectedKeys().clear();
            }
            k.cancel();
            sel.selectNow();
        }
        ch.register(sel, SelectionKey.OP_READ);
        in.clear();
        pingSentAt = 0;

        // CONNECT
        byte[] cid = clientId.getBytes(UTF8);
        boolean hasUser = user != null && user.length() > 0;
        boolean hasPass = hasUser && pass != null && pass.length() > 0;
        boolean hasWill = willTopic != null;
        int flags = 0x02; // clean session
        if (hasWill) { flags |= 0x04; if (willRetain) flags |= 0x20; }
        if (hasUser) flags |= 0x80;
        if (hasPass) flags |= 0x40;
        ByteBuffer b = ByteBuffer.allocate(2048 + (willPayload == null ? 0 : willPayload.length));
        putStr(b, "MQTT");
        b.put((byte) 4);
        b.put((byte) flags);
        b.putShort((short) keepAliveSec);
        putBytes(b, cid);
        if (hasWill) { putBytes(b, willTopic.getBytes(UTF8)); putBytes(b, willPayload == null ? new byte[0] : willPayload); }
        if (hasUser) putBytes(b, user.getBytes(UTF8));
        if (hasPass) putBytes(b, pass.getBytes(UTF8));
        b.flip();
        writePacket(0x10, b, deadline);

        // CONNACK
        while (true) {
            long left = deadline - now();
            if (left <= 0) throw new IOException("no CONNACK from broker");
            sel.select(left);
            sel.selectedKeys().clear();
            fill();
            ByteBuffer p = nextPacket();
            if (p == null) continue;
            int type = lastType;
            if (type != 0x20 || p.remaining() < 2) throw new IOException("unexpected reply to CONNECT");
            p.get();
            int rc = p.get() & 0xff;
            if (rc != 0) throw new IOException("broker refused connection: " + connackText(rc));
            break;
        }
        lastRecv = lastSend = now();
    }

    static String connackText(int rc) {
        switch (rc) {
            case 1: return "unacceptable protocol version";
            case 2: return "client ID rejected";
            case 3: return "server unavailable";
            case 4: return "bad user name or password";
            case 5: return "not authorized";
            default: return "code " + rc;
        }
    }

    void publish(String topic, byte[] payload, boolean retain) throws IOException {
        byte[] t = topic.getBytes(UTF8);
        ByteBuffer b = ByteBuffer.allocate(2 + t.length + payload.length);
        putBytes(b, t);
        b.put(payload);
        b.flip();
        writePacket(0x30 | (retain ? 1 : 0), b, now() + 5000);
    }

    void subscribe(String filter) throws IOException {
        byte[] t = filter.getBytes(UTF8);
        ByteBuffer b = ByteBuffer.allocate(5 + t.length);
        int id = nextPacketId++;
        if (nextPacketId > 65000) nextPacketId = 1;
        b.putShort((short) id);
        putBytes(b, t);
        b.put((byte) 0);
        b.flip();
        writePacket(0x82, b, now() + 5000);
    }

    /** Milliseconds until the next keep-alive action is due (never negative). */
    long msToPing() {
        long due = (pingSentAt != 0) ? pingSentAt + 10000 : lastSend + (keepAliveSec * 800L);
        return Math.max(0, due - now());
    }

    void pingIfDue() throws IOException {
        long n = now();
        if (pingSentAt != 0) {
            if (n - pingSentAt >= 10000) throw new IOException("ping timeout");
            return;
        }
        if (n - lastSend >= keepAliveSec * 800L) {
            writePacket(0xC0, ByteBuffer.allocate(0), n + 5000);
            pingSentAt = n;
        }
    }

    /** Blocks up to timeoutMs for incoming data (or wakeup()), dispatches complete packets. */
    void poll(long timeoutMs) throws IOException {
        if (timeoutMs < 0) timeoutMs = 0;
        if (timeoutMs == 0) sel.selectNow(); else sel.select(timeoutMs);
        sel.selectedKeys().clear();
        fill();
        ByteBuffer p;
        while ((p = nextPacket()) != null) handle(lastType, lastFlags, p);
    }

    void wakeup() { Selector s = sel; if (s != null) s.wakeup(); }

    void close(boolean graceful) {
        SocketChannel c = ch;
        if (c != null && graceful && c.isOpen()) {
            try { writePacket(0xE0, ByteBuffer.allocate(0), now() + 1000); } catch (Throwable ignored) { }
        }
        try { if (c != null) c.close(); } catch (Throwable ignored) { }
        try { if (sel != null) sel.close(); } catch (Throwable ignored) { }
        ch = null; sel = null;
    }

    // ---- internals ----
    private int lastType, lastFlags;

    private void handle(int type, int flags, ByteBuffer p) {
        lastRecv = now();
        if (type == 0xD0) { pingSentAt = 0; return; }
        if (type == 0x30) {
            if (p.remaining() < 2) return;
            int tl = p.getShort() & 0xffff;
            if (tl > p.remaining()) return;
            byte[] tb = new byte[tl];
            p.get(tb);
            int qos = (flags >> 1) & 3;
            if (qos > 0 && p.remaining() >= 2) p.getShort();
            byte[] pl = new byte[p.remaining()];
            p.get(pl);
            Listener l = listener;
            if (l != null) {
                try { l.onMessage(new String(tb, UTF8), pl, (flags & 1) != 0); } catch (Throwable ignored) { }
            }
        }
        // SUBACK (0x90) and anything else: ignored
    }

    private void fill() throws IOException {
        if (ch == null) throw new IOException("closed");
        int n;
        while (true) {
            if (!in.hasRemaining()) {
                if (in.capacity() >= MAX_PACKET * 2) throw new IOException("packet too large");
                ByteBuffer nb = ByteBuffer.allocate(in.capacity() * 2);
                in.flip(); nb.put(in); in = nb;
            }
            n = ch.read(in);
            if (n < 0) throw new IOException("connection closed by broker");
            if (n == 0) break;
            bytesIn += n;
        }
    }

    /** Returns the body of the next complete packet (position at body start) or null. Sets lastType/lastFlags. */
    private ByteBuffer nextPacket() throws IOException {
        in.flip();
        try {
            if (in.remaining() < 2) return null;
            int pos = in.position();
            int b0 = in.get(pos) & 0xff;
            int mult = 1, len = 0, i = 1;
            while (true) {
                if (pos + i >= in.limit()) return null;
                int d = in.get(pos + i) & 0xff;
                len += (d & 0x7f) * mult;
                i++;
                if ((d & 0x80) == 0) break;
                mult *= 128;
                if (i > 4) throw new IOException("bad remaining length");
            }
            if (len > MAX_PACKET) throw new IOException("packet too large");
            if (in.remaining() < i + len) return null;
            byte[] body = new byte[len];
            in.position(pos + i);
            in.get(body);
            lastType = b0 & 0xf0;
            lastFlags = b0 & 0x0f;
            return ByteBuffer.wrap(body);
        } finally {
            in.compact();
        }
    }

    private void writePacket(int header, ByteBuffer body, long deadline) throws IOException {
        int len = body.remaining();
        ByteBuffer out = ByteBuffer.allocate(5 + len);
        out.put((byte) header);
        int x = len;
        do { int d = x % 128; x /= 128; if (x > 0) d |= 0x80; out.put((byte) d); } while (x > 0);
        out.put(body);
        out.flip();
        int total = out.remaining();
        while (out.hasRemaining()) {
            int n = ch.write(out);
            if (n == 0) {
                long left = deadline - now();
                if (left <= 0) throw new IOException("write timeout");
                SelectionKey k = ch.keyFor(sel);
                if (k != null) k.interestOps(SelectionKey.OP_READ | SelectionKey.OP_WRITE);
                sel.select(left);
                sel.selectedKeys().clear();
                if (k != null && k.isValid()) k.interestOps(SelectionKey.OP_READ);
            }
        }
        bytesOut += total;
        lastSend = now();
    }

    private static void putStr(ByteBuffer b, String s) { putBytes(b, s.getBytes(UTF8)); }
    private static void putBytes(ByteBuffer b, byte[] d) { b.putShort((short) d.length); b.put(d); }
}
