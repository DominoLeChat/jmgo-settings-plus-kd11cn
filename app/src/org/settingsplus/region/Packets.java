package org.settingsplus.region;

import java.nio.charset.Charset;
import java.util.Locale;

/**
 * IPv4, UDP and DNS helpers for Region Guard (pure Java, unit tested on the JVM).
 * Only what Region Guard needs: read a DNS query from a packet that the VPN received, and build the IPv4
 * packets it sends back (DNS answers and TCP segments).
 */
public final class Packets {
    private Packets() { }

    static final int PROTO_TCP = 6, PROTO_UDP = 17;
    static final Charset ASCII = Charset.forName("US-ASCII");

    static int u8(byte[] b, int i) { return b[i] & 0xff; }
    static int u16(byte[] b, int i) { return (u8(b, i) << 8) | u8(b, i + 1); }
    static long u32(byte[] b, int i) { return ((long) u16(b, i) << 16) | u16(b, i + 2); }
    static void p16(byte[] b, int i, int v) { b[i] = (byte) (v >>> 8); b[i + 1] = (byte) v; }
    static void p32(byte[] b, int i, long v) { p16(b, i, (int) (v >>> 16)); p16(b, i + 2, (int) v); }

    /** Internet checksum of b[off, off+len) added to {@code sum}. */
    static int checksum(byte[] b, int off, int len, long sum) {
        for (int i = 0; i + 1 < len; i += 2) sum += u16(b, off + i);
        if ((len & 1) != 0) sum += u8(b, off + len - 1) << 8;
        while ((sum >>> 16) != 0) sum = (sum & 0xffff) + (sum >>> 16);
        return (int) (~sum & 0xffff);
    }

    /** IPv4 header length, or -1 if {@code p} is not a usable IPv4 packet of {@code n} bytes. */
    static int ipHeader(byte[] p, int n) {
        if (n < 20 || (p[0] >> 4) != 4) return -1;
        int ihl = (p[0] & 0x0f) * 4, total = u16(p, 2);
        if (ihl < 20 || total > n || total < ihl) return -1;
        if ((u16(p, 6) & 0x3fff) != 0) return -1;          // fragments: not handled
        return ihl;
    }

    static int protocol(byte[] p) { return u8(p, 9); }

    /** Builds an IPv4 packet around {@code l4} (UDP or TCP), with both checksums filled. */
    static byte[] ip(int proto, byte[] src, byte[] dst, byte[] l4) {
        byte[] p = new byte[20 + l4.length];
        p[0] = 0x45; p16(p, 2, p.length); p16(p, 6, 0x4000); p[8] = 64; p[9] = (byte) proto;
        System.arraycopy(src, 0, p, 12, 4); System.arraycopy(dst, 0, p, 16, 4);
        p16(p, 10, checksum(p, 0, 20, 0));
        System.arraycopy(l4, 0, p, 20, l4.length);
        long pseudo = u16(src, 0) + u16(src, 2) + u16(dst, 0) + u16(dst, 2) + proto + l4.length;
        int at = proto == PROTO_UDP ? 26 : 36;
        int c = checksum(p, 20, l4.length, pseudo);
        p16(p, at, proto == PROTO_UDP && c == 0 ? 0xffff : c);
        return p;
    }

    static byte[] udp(byte[] src, int sport, byte[] dst, int dport, byte[] payload) {
        byte[] u = new byte[8 + payload.length];
        p16(u, 0, sport); p16(u, 2, dport); p16(u, 4, u.length);
        System.arraycopy(payload, 0, u, 8, payload.length);
        return ip(PROTO_UDP, src, dst, u);
    }

    static byte[] slice(byte[] b, int from, int to) { byte[] r = new byte[to - from]; System.arraycopy(b, from, r, 0, r.length); return r; }

    // ---- DNS ---------------------------------------------------------------------------------------

    /** A DNS query that arrived over UDP port 53. */
    public static final class Query {
        public final byte[] client, server, payload;
        public final int clientPort, id, type;
        public final String name;
        final int questionEnd;
        Query(byte[] client, int clientPort, byte[] server, byte[] payload, int id, String name, int type, int questionEnd) {
            this.client = client; this.clientPort = clientPort; this.server = server; this.payload = payload;
            this.id = id; this.name = name; this.type = type; this.questionEnd = questionEnd;
        }
    }

    public static final int TYPE_A = 1, TYPE_AAAA = 28;

    /** Parses a standard one-question DNS query in an IPv4/UDP packet; null for anything else. */
    public static Query dnsQuery(byte[] p, int n) {
        int ihl = ipHeader(p, n);
        if (ihl < 0 || protocol(p) != PROTO_UDP || n < ihl + 8 + 12) return null;
        if (u16(p, ihl + 2) != 53) return null;
        int end = u16(p, 2), udpLen = u16(p, ihl + 4);
        if (udpLen < 8 + 12 || ihl + udpLen > end) return null;
        byte[] d = slice(p, ihl + 8, ihl + udpLen);
        if ((u16(d, 2) & 0x8000) != 0 || u16(d, 4) != 1) return null;   // a response, or not exactly one question
        StringBuilder name = new StringBuilder();
        int i = 12;
        while (true) {
            if (i >= d.length) return null;
            int len = u8(d, i++);
            if (len == 0) break;
            if (len > 63 || i + len > d.length || name.length() + len > 253) return null;
            if (name.length() > 0) name.append('.');
            name.append(new String(d, i, len, ASCII));
            i += len;
        }
        if (i + 4 > d.length) return null;
        return new Query(slice(p, 12, 16), u16(p, ihl), slice(p, 16, 20), d, u16(d, 0),
            name.toString().toLowerCase(Locale.ROOT), u16(d, i), i + 4);
    }

    /** Local answer: for an A question {@code address} (TTL 60 s), for other types no record. */
    public static byte[] dnsAnswer(Query q, byte[] address) {
        boolean a = q.type == TYPE_A;
        byte[] r = new byte[q.questionEnd + (a ? 16 : 0)];
        System.arraycopy(q.payload, 0, r, 0, q.questionEnd);
        p16(r, 2, 0x8180 | (u16(q.payload, 2) & 0x0100));          // response, recursion available, keep RD
        p16(r, 6, a ? 1 : 0); p16(r, 8, 0); p16(r, 10, 0);
        if (a) {
            int i = q.questionEnd;
            p16(r, i, 0xc00c); p16(r, i + 2, TYPE_A); p16(r, i + 4, 1); p32(r, i + 6, 60); p16(r, i + 10, 4);
            System.arraycopy(address, 0, r, i + 12, 4);
        }
        return udp(q.server, 53, q.client, q.clientPort, r);
    }

    /** SERVFAIL, when no upstream DNS server answered. */
    public static byte[] dnsFailure(Query q) {
        byte[] r = slice(q.payload, 0, q.questionEnd);
        p16(r, 2, 0x8182 | (u16(q.payload, 2) & 0x0100));
        p16(r, 6, 0); p16(r, 8, 0); p16(r, 10, 0);
        return udp(q.server, 53, q.client, q.clientPort, r);
    }

    /** Wraps an upstream server's reply for the asking app (only if it answers this query). */
    public static byte[] dnsRelay(Query q, byte[] reply, int len) {
        if (len < 12 || u16(reply, 0) != q.id || (u16(reply, 2) & 0x8000) == 0) return null;
        return udp(q.server, 53, q.client, q.clientPort, slice(reply, 0, len));
    }
}
