package org.settingsplus.region;

import java.security.SecureRandom;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * Just enough TCP to answer one HTTP request per connection inside the VPN: accept the connection, collect
 * the request, send the reply from {@link Rules#http}, close. No retransmission (the VPN interface does not
 * lose packets); idle connections are dropped after 30 s. Pure Java; not thread-safe (one VPN thread).
 */
public final class Tcp {
    static final int FIN = 1, SYN = 2, RST = 4, PSH = 8, ACK = 16;
    static final int MSS = 1360, WINDOW = 65535, MAX_REQUEST = 16384;
    static final long IDLE_NS = 30_000_000_000L;

    /** Receives the packets to write back to the VPN interface, and the result of each request. */
    public interface Sink { void send(byte[] packet); void answered(Rules.Kind kind); }

    static final class Flow {
        final byte[] client, server; final int cport, sport;
        long clientNext, ourNext, lastNs;
        final byte[] request = new byte[MAX_REQUEST]; int length;
        boolean replied, clientFin;
        Flow(byte[] c, int cp, byte[] s, int sp) { client = c; cport = cp; server = s; sport = sp; }
    }

    private final Map<String, Flow> flows = new HashMap<>();
    private final Sink sink;
    private final SecureRandom random = new SecureRandom();

    public Tcp(Sink sink) { this.sink = sink; }

    int size() { return flows.size(); }

    /** Handles one TCP/IPv4 packet sent by an app to a Region Guard address. */
    public void accept(byte[] p, int n, long nowNs) {
        int ihl = Packets.ipHeader(p, n);
        if (ihl < 0 || Packets.protocol(p) != Packets.PROTO_TCP) return;
        int end = Packets.u16(p, 2);
        if (end < ihl + 20) return;
        int off = (Packets.u8(p, ihl + 12) >>> 4) * 4;
        if (off < 20 || ihl + off > end) return;
        byte[] client = Packets.slice(p, 12, 16), server = Packets.slice(p, 16, 20);
        int cport = Packets.u16(p, ihl), sport = Packets.u16(p, ihl + 2);
        long seq = Packets.u32(p, ihl + 4), ack = Packets.u32(p, ihl + 8);
        int flags = Packets.u8(p, ihl + 13);
        int dataAt = ihl + off, dataLen = end - dataAt;
        String key = (client[0] & 0xff) + "." + (client[1] & 0xff) + "." + (client[2] & 0xff) + "." + (client[3] & 0xff) + ":" + cport
            + ">" + (server[0] & 0xff) + "." + (server[1] & 0xff) + "." + (server[2] & 0xff) + "." + (server[3] & 0xff) + ":" + sport;
        Flow f = flows.get(key);

        if ((flags & RST) != 0) { flows.remove(key); return; }
        if ((flags & SYN) != 0) {
            if (f != null && f.clientNext == seq + 1) { segment(f, SYN | ACK, f.ourNext - 1, null); return; }   // repeated SYN
            f = new Flow(client, cport, server, sport);
            f.clientNext = (seq + 1) & 0xffffffffL;
            long isn = random.nextInt() & 0xffffffffL;
            f.ourNext = (isn + 1) & 0xffffffffL;
            f.lastNs = nowNs;
            flows.put(key, f);
            segment(f, SYN | ACK, isn, null);
            return;
        }
        if (f == null) {                                        // not ours (old connection): reset it
            Flow tmp = new Flow(client, cport, server, sport);
            tmp.clientNext = (seq + dataLen + ((flags & FIN) != 0 ? 1 : 0)) & 0xffffffffL;
            segment(tmp, RST | ACK, (flags & ACK) != 0 ? ack : 0, null);
            return;
        }
        f.lastNs = nowNs;
        if (dataLen > 0) {
            if (seq != f.clientNext || f.replied) { segment(f, ACK, f.ourNext, null); return; }   // out of order or extra: re-ACK
            int take = Math.min(dataLen, MAX_REQUEST - f.length);
            System.arraycopy(p, dataAt, f.request, f.length, take);
            f.length += take;
            f.clientNext = (f.clientNext + dataLen) & 0xffffffffL;
            Rules.Reply r = Rules.http(f.request, f.length);
            if (r == null && f.length >= MAX_REQUEST) r = Rules.invalid();
            if (r == null) { segment(f, ACK, f.ourNext, null); }
            else reply(f, r);
        }
        if ((flags & FIN) != 0 && ((seq + dataLen) & 0xffffffffL) == f.clientNext && !f.clientFin) {
            f.clientFin = true;
            f.clientNext = (f.clientNext + 1) & 0xffffffffL;
            if (!f.replied) { f.replied = true; segment(f, FIN | ACK, f.ourNext, null); f.ourNext = (f.ourNext + 1) & 0xffffffffL; }
            else segment(f, ACK, f.ourNext, null);
        }
        if (f.replied && f.clientFin && (flags & ACK) != 0 && ack == f.ourNext) flows.remove(key);
    }

    private void reply(Flow f, Rules.Reply r) {
        f.replied = true;
        sink.answered(r.kind);
        byte[] b = r.bytes;
        for (int i = 0; i < b.length; i += MSS) {
            byte[] part = Packets.slice(b, i, Math.min(b.length, i + MSS));
            segment(f, ACK | PSH, f.ourNext, part);
            f.ourNext = (f.ourNext + part.length) & 0xffffffffL;
        }
        segment(f, FIN | ACK, f.ourNext, null);
        f.ourNext = (f.ourNext + 1) & 0xffffffffL;
    }

    private void segment(Flow f, int flags, long seq, byte[] data) {
        int len = data == null ? 0 : data.length;
        byte[] t = new byte[20 + len];
        Packets.p16(t, 0, f.sport); Packets.p16(t, 2, f.cport);
        Packets.p32(t, 4, seq); Packets.p32(t, 8, (flags & ACK) != 0 ? f.clientNext : 0);
        t[12] = 0x50; t[13] = (byte) flags; Packets.p16(t, 14, WINDOW);
        if (len > 0) System.arraycopy(data, 0, t, 20, len);
        sink.send(Packets.ip(Packets.PROTO_TCP, f.server, f.client, t));
    }

    /** Drops connections idle for 30 s. */
    public void tick(long nowNs) {
        for (Iterator<Flow> it = flows.values().iterator(); it.hasNext(); ) if (nowNs - it.next().lastNs > IDLE_NS) it.remove();
    }

}
