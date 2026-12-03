package org.settingsplus.region;

import java.nio.charset.Charset;
import java.util.Locale;

/**
 * What Region Guard answers. The projector's own software asks JMGO servers whether it may run outside
 * mainland China; Region Guard answers "yes" locally for exactly those requests and refuses every other
 * request to the JMGO cloud hosts (sorstek.com), so nothing is sent there while it runs.
 */
public final class Rules {
    private Rules() { }

    static final Charset UTF8 = Charset.forName("UTF-8");
    /** Fake addresses inside the VPN: the DNS server, this device, the local "JMGO server". */
    static final byte[] DNS = {10, 111, (byte) 222, 1}, SELF = {10, 111, (byte) 222, 2}, SERVER = {10, 111, (byte) 222, 3};
    /** Region-check server that the firmware calls by address, port 9999. */
    static final byte[] DIRECT = {120, 76, 102, 51};
    static final int DIRECT_PORT = 9999;

    static final String TMU_CHECK = "/microservice-tmu/tmu/regional/v1/check";
    static final String TMU_OK = "{\"resultCode\":0,\"description\":\"\",\"vo\":true,\"strongLock\":false}";
    static final String[] MACHINE_CHECKS = {"/machine/channel_transregional_check", "/machine/industry_transregional_check"};
    static final String MACHINE_OK = "{\"code\":100,\"data\":{\"check_result\":true,\"msg\":\"\"},\"msg\":\"\"}";
    static final String[] HOSTS = {"gateway.sorstek.com", "dev.gateway.sorstek.com", "dev.sorstek.com", "hy.sorstek.com"};

    /** DNS names answered locally (JMGO cloud). */
    public static boolean blocked(String name) {
        return name.equals("sorstek.com") || name.endsWith(".sorstek.com");
    }

    static String directHost() { return (DIRECT[0] & 0xff) + "." + (DIRECT[1] & 0xff) + "." + (DIRECT[2] & 0xff) + "." + (DIRECT[3] & 0xff) + ":" + DIRECT_PORT; }

    static boolean knownHost(String h) {
        if (h.equals(directHost())) return true;
        for (String k : HOSTS) if (h.equals(k) || h.equals(k + ":80")) return true;
        return false;
    }

    /** Kind of reply, for the counters. */
    public enum Kind { REGION_OK, FILTERED, INVALID }

    public static final class Reply {
        public final Kind kind; public final byte[] bytes;
        Reply(Kind k, int code, String reason, String json) {
            kind = k;
            byte[] body = json.getBytes(UTF8);
            bytes = ("HTTP/1.1 " + code + " " + reason + "\r\nContent-Type: application/json; charset=utf-8\r\nContent-Length: " + body.length
                + "\r\nConnection: close\r\nCache-Control: no-store\r\n\r\n" + json).getBytes(UTF8);
        }
    }

    static Reply invalid() { return new Reply(Kind.INVALID, 400, "Bad Request", "{}"); }
    static Reply filtered() { return new Reply(Kind.FILTERED, 503, "Service Unavailable", "{\"error\":\"locally filtered\"}"); }

    /**
     * Reply to the HTTP request in {@code buf[0, len)}, or null while the request is incomplete.
     * Anything that is not a plain HTTP/1.1 GET/POST (TLS, chunked bodies...) is refused.
     */
    public static Reply http(byte[] buf, int len) {
        String s = new String(buf, 0, len, Charset.forName("ISO-8859-1"));
        int end = s.indexOf("\r\n\r\n");
        if (end < 0) return len > 16384 || (len >= 3 && !s.startsWith("GET") && !s.startsWith("POS")) ? invalid() : null;
        String[] lines = s.substring(0, end).split("\r\n", -1);
        String[] first = lines[0].split(" ", -1);
        if (first.length != 3 || !(first[0].equals("GET") || first[0].equals("POST")) || !first[2].equals("HTTP/1.1")) return invalid();
        String host = null;
        int length = 0;
        boolean sawLength = false;
        for (int i = 1; i < lines.length; i++) {
            int c = lines[i].indexOf(':');
            if (c <= 0 || Character.isWhitespace(lines[i].charAt(0))) return invalid();
            String k = lines[i].substring(0, c).toLowerCase(Locale.ROOT), v = lines[i].substring(c + 1).trim();
            if (k.equals("host")) { if (host != null) return invalid(); host = v.toLowerCase(Locale.ROOT); }
            else if (k.equals("transfer-encoding") || k.equals("expect")) return invalid();
            else if (k.equals("content-length")) {
                if (sawLength || !v.matches("[0-9]{1,5}")) return invalid();
                length = Integer.parseInt(v); sawLength = true;
            }
        }
        if (host == null || length > 16384) return invalid();
        if (len < end + 4 + length) return null;                       // body not complete yet
        if (!knownHost(host)) return filtered();
        String target = first[1];
        if (!target.startsWith("/") || target.startsWith("//") || target.indexOf('#') >= 0) return invalid();
        int q = target.indexOf('?');
        String path = q < 0 ? target : target.substring(0, q);
        boolean get = first[0].equals("GET") && length == 0;
        if (get && path.equals(TMU_CHECK)) return new Reply(Kind.REGION_OK, 200, "OK", TMU_OK);
        for (String m : MACHINE_CHECKS) if (get && path.equals(m)) return new Reply(Kind.REGION_OK, 200, "OK", MACHINE_OK);
        return filtered();
    }
}
