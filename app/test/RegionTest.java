package org.settingsplus.region;

import java.util.ArrayList;
import java.util.List;

/** Region Guard: DNS handling, HTTP answers and the small TCP responder. */
public final class RegionTest {
    static int fails;
    static void check(String name, boolean ok) { System.out.println((ok ? "PASS " : "FAIL ") + name); if (!ok) fails++; }

    static final byte[] APP = {10, 111, (byte) 222, 2};

    static byte[] dnsQuery(String name, int type, int id) {
        java.io.ByteArrayOutputStream d = new java.io.ByteArrayOutputStream();
        d.write(id >> 8); d.write(id); d.write(1); d.write(0); d.write(0); d.write(1); for (int i = 0; i < 6; i++) d.write(0);
        for (String l : name.split("\\.")) { d.write(l.length()); d.write(l.getBytes(), 0, l.length()); }
        d.write(0); d.write(type >> 8); d.write(type); d.write(0); d.write(1);
        return Packets.udp(APP, 40000, Rules.DNS, 53, d.toByteArray());
    }

    static boolean ipChecksumOk(byte[] p) { return Packets.checksum(p, 0, 20, 0) == 0; }
    static boolean l4ChecksumOk(byte[] p) {
        int len = p.length - 20;
        long pseudo = Packets.u16(p, 12) + Packets.u16(p, 14) + Packets.u16(p, 16) + Packets.u16(p, 18) + Packets.protocol(p) + len;
        return Packets.checksum(p, 20, len, pseudo) == 0;
    }

    static byte[] tcp(int sport, int dport, long seq, long ack, int flags, String data) {
        byte[] d = data == null ? new byte[0] : data.getBytes();
        byte[] t = new byte[20 + d.length];
        Packets.p16(t, 0, sport); Packets.p16(t, 2, dport); Packets.p32(t, 4, seq); Packets.p32(t, 8, ack);
        t[12] = 0x50; t[13] = (byte) flags; Packets.p16(t, 14, 65535);
        System.arraycopy(d, 0, t, 20, d.length);
        return Packets.ip(Packets.PROTO_TCP, APP, Rules.SERVER, t);
    }

    public static void main(String[] a) {
        // DNS
        byte[] q = dnsQuery("gateway.sorstek.com", Packets.TYPE_A, 0x1234);
        Packets.Query query = Packets.dnsQuery(q, q.length);
        check("query parsed", query != null && query.name.equals("gateway.sorstek.com") && query.type == Packets.TYPE_A && query.id == 0x1234 && query.clientPort == 40000);
        check("JMGO names blocked", Rules.blocked("gateway.sorstek.com") && Rules.blocked("sorstek.com") && !Rules.blocked("notsorstek.com") && !Rules.blocked("example.com"));
        byte[] ans = Packets.dnsAnswer(query, Rules.SERVER);
        int d = 28;
        check("A answer", Packets.u16(ans, d) == 0x1234 && (Packets.u16(ans, d + 2) & 0x8000) != 0 && Packets.u16(ans, d + 6) == 1
            && ans[ans.length - 4] == 10 && ans[ans.length - 1] == 3);
        check("answer goes back to the app", ans[16] == 10 && ans[19] == 2 && Packets.u16(ans, 20) == 53 && Packets.u16(ans, 22) == 40000);
        check("answer checksums", ipChecksumOk(ans) && l4ChecksumOk(ans));
        byte[] q6 = dnsQuery("hy.sorstek.com", Packets.TYPE_AAAA, 7);
        byte[] none = Packets.dnsAnswer(Packets.dnsQuery(q6, q6.length), Rules.SERVER);
        check("AAAA: no record", Packets.u16(none, d + 6) == 0 && none.length == q6.length);
        check("relay checks the id", Packets.dnsRelay(query, new byte[] {0, 1, (byte) 0x81, (byte) 0x80, 0, 0, 0, 0, 0, 0, 0, 0}, 12) == null
            && Packets.dnsRelay(query, new byte[] {0x12, 0x34, (byte) 0x81, (byte) 0x80, 0, 0, 0, 0, 0, 0, 0, 0}, 12) != null);
        check("failure is SERVFAIL", (Packets.u16(Packets.dnsFailure(query), d + 2) & 0xf) == 2);
        byte[] bad = q.clone(); bad[0] = 0x60;
        check("not IPv4 ignored", Packets.dnsQuery(bad, bad.length) == null && Packets.dnsQuery(q, 30) == null);

        // HTTP rules
        Rules.Reply r = http("GET /microservice-tmu/tmu/regional/v1/check?sn=x HTTP/1.1\r\nHost: gateway.sorstek.com\r\n\r\n");
        check("TMU region check allowed", r != null && r.kind == Rules.Kind.REGION_OK && new String(r.bytes).contains("\"strongLock\":false"));
        r = http("GET /machine/industry_transregional_check HTTP/1.1\r\nHost: " + Rules.directHost() + "\r\n\r\n");
        check("machine region check allowed", r != null && r.kind == Rules.Kind.REGION_OK && new String(r.bytes).contains("\"check_result\":true"));
        check("other JMGO request refused", http("GET /upload/logs HTTP/1.1\r\nHost: gateway.sorstek.com\r\n\r\n").kind == Rules.Kind.FILTERED);
        check("unknown host refused", http("GET /machine/channel_transregional_check HTTP/1.1\r\nHost: evil.example\r\n\r\n").kind == Rules.Kind.FILTERED);
        check("POST to a check refused", http("POST /machine/channel_transregional_check HTTP/1.1\r\nHost: hy.sorstek.com\r\nContent-Length: 2\r\n\r\n{}").kind == Rules.Kind.FILTERED);
        check("incomplete waits", http("GET /machine/channel_transregional_check HTTP/1.1\r\nHost: hy.sor") == null
            && http("POST / HTTP/1.1\r\nHost: hy.sorstek.com\r\nContent-Length: 5\r\n\r\n{}") == null);
        check("TLS refused", http("\u0016\u0003\u0001\u0002\u0000") .kind == Rules.Kind.INVALID);
        check("chunked refused", http("POST / HTTP/1.1\r\nHost: hy.sorstek.com\r\nTransfer-Encoding: chunked\r\n\r\n").kind == Rules.Kind.INVALID);

        // TCP
        final List<byte[]> sent = new ArrayList<>();
        final List<Rules.Kind> kinds = new ArrayList<>();
        Tcp t = new Tcp(new Tcp.Sink() { public void send(byte[] p) { sent.add(p); } public void answered(Rules.Kind k) { kinds.add(k); } });
        t.accept(tcp(50000, 80, 1000, 0, Tcp.SYN, null), 40, 0);
        byte[] synAck = sent.get(0);
        long isn = Packets.u32(synAck, 24);
        check("SYN-ACK", Packets.u8(synAck, 33) == (Tcp.SYN | Tcp.ACK) && Packets.u32(synAck, 28) == 1001 && ipChecksumOk(synAck) && l4ChecksumOk(synAck));
        sent.clear();
        String req = "GET /machine/channel_transregional_check HTTP/1.1\r\nHost: gateway.sorstek.com\r\n\r\n";
        byte[] seg = tcp(50000, 80, 1001, isn + 1, Tcp.ACK | Tcp.PSH, req);
        t.accept(seg, seg.length, 1);
        boolean data = false, fin = false;
        long finSeq = 0;
        for (byte[] p : sent) {
            int fl = Packets.u8(p, 33);
            if (p.length > 40 && new String(p, 40, p.length - 40).contains("check_result")) data = Packets.u32(p, 24) == isn + 1 && Packets.u32(p, 28) == 1001 + req.length();
            if ((fl & Tcp.FIN) != 0) { fin = true; finSeq = Packets.u32(p, 24); }
            if (!l4ChecksumOk(p)) data = false;
        }
        check("reply sent", data && kinds.size() == 1 && kinds.get(0) == Rules.Kind.REGION_OK);
        check("connection closed after the reply", fin);
        sent.clear();
        long clientSeq = 1001 + req.length();
        byte[] finAck = tcp(50000, 80, clientSeq, finSeq + 1, Tcp.FIN | Tcp.ACK, null);
        t.accept(finAck, finAck.length, 2);
        check("client FIN acknowledged and flow removed", sent.size() == 1 && Packets.u32(sent.get(0), 28) == clientSeq + 1 && t.size() == 0);
        sent.clear();
        byte[] stray = tcp(50001, 80, 5, 9, Tcp.ACK, "x");
        t.accept(stray, stray.length, 3);
        check("unknown connection reset", sent.size() == 1 && (Packets.u8(sent.get(0), 33) & Tcp.RST) != 0);
        t.accept(tcp(50002, 80, 1, 0, Tcp.SYN, null), 40, 0);
        t.tick(31_000_000_000L);
        check("idle connection dropped", t.size() == 0);

        System.out.println(fails == 0 ? "ALL PASS" : fails + " FAILED");
        System.exit(fails == 0 ? 0 : 1);
    }

    static Rules.Reply http(String s) { byte[] b = s.getBytes(java.nio.charset.Charset.forName("ISO-8859-1")); return Rules.http(b, b.length); }
}
