package org.settingsplus.transfer;

import java.nio.charset.Charset;

/**
 * Minimal QR code encoder (ISO/IEC 18004): byte mode, error correction level M, versions 1 to 6
 * (up to 106 bytes, plenty for a local URL). Pure Java, no Android classes.
 */
public final class QrCode {
    private QrCode() { }

    // Per version 1..6, level M: error-correction codewords per block, blocks, data codewords per block.
    private static final int[] EC_PER_BLOCK = {0, 10, 16, 26, 18, 24, 16};
    private static final int[] BLOCKS = {0, 1, 1, 1, 2, 2, 4};
    private static final int[] DATA_PER_BLOCK = {0, 16, 28, 44, 32, 43, 27};
    private static final int[] ALIGN = {0, 0, 18, 22, 26, 30, 34};

    /** @return modules, [y][x], true = dark; null if the text is too long. Forced mask: 0..7, or -1 for the best. */
    public static boolean[][] encode(String text, int forcedMask) {
        byte[] data = text.getBytes(Charset.forName("UTF-8"));
        int version = 0;
        for (int v = 1; v <= 6; v++) if (4 + 8 + 8 * data.length <= 8 * BLOCKS[v] * DATA_PER_BLOCK[v]) { version = v; break; }
        if (version == 0) return null;
        byte[] codewords = interleave(version, dataCodewords(version, data));
        int size = 17 + 4 * version;
        boolean[][] best = null;
        int bestPenalty = Integer.MAX_VALUE;
        for (int mask = 0; mask < 8; mask++) {
            if (forcedMask >= 0 && mask != forcedMask) continue;
            boolean[][] m = new boolean[size][size];
            boolean[][] fixed = new boolean[size][size];
            drawPatterns(m, fixed, version);
            drawCodewords(m, fixed, codewords);
            applyMask(m, fixed, mask);
            drawFormat(m, mask);
            int p = forcedMask >= 0 ? 0 : penalty(m);
            if (p < bestPenalty) { bestPenalty = p; best = m; }
        }
        return best;
    }

    public static boolean[][] encode(String text) { return encode(text, -1); }

    // ---- data ---------------------------------------------------------------------------------------

    private static byte[] dataCodewords(int version, byte[] data) {
        int capacity = BLOCKS[version] * DATA_PER_BLOCK[version];
        Bits b = new Bits();
        b.put(0x4, 4);                    // byte mode
        b.put(data.length, 8);            // count (8 bits up to version 9)
        for (byte x : data) b.put(x & 0xff, 8);
        b.put(0, Math.min(4, capacity * 8 - b.n));   // terminator
        while (b.n % 8 != 0) b.put(0, 1);
        for (int pad = 0xEC; b.n < capacity * 8; pad ^= 0xEC ^ 0x11) b.put(pad, 8);
        return b.bytes(capacity);
    }

    private static byte[] interleave(int version, byte[] data) {
        int blocks = BLOCKS[version], dLen = DATA_PER_BLOCK[version], eLen = EC_PER_BLOCK[version];
        byte[][] d = new byte[blocks][], e = new byte[blocks][];
        for (int i = 0; i < blocks; i++) {
            d[i] = new byte[dLen];
            System.arraycopy(data, i * dLen, d[i], 0, dLen);
            e[i] = reedSolomon(d[i], eLen);
        }
        byte[] out = new byte[blocks * (dLen + eLen)];
        int k = 0;
        for (int j = 0; j < dLen; j++) for (int i = 0; i < blocks; i++) out[k++] = d[i][j];
        for (int j = 0; j < eLen; j++) for (int i = 0; i < blocks; i++) out[k++] = e[i][j];
        return out;
    }

    private static final int[] EXP = new int[512], LOG = new int[256];
    static {
        int x = 1;
        for (int i = 0; i < 255; i++) { EXP[i] = x; LOG[x] = i; x <<= 1; if (x >= 256) x ^= 0x11D; }
        for (int i = 255; i < 512; i++) EXP[i] = EXP[i - 255];
    }
    private static int mul(int a, int b) { return a == 0 || b == 0 ? 0 : EXP[LOG[a] + LOG[b]]; }

    static byte[] reedSolomon(byte[] data, int n) {
        int[] gen = {1};                                  // product of (x - a^i), i = 0..n-1
        for (int i = 0; i < n; i++) {
            int[] g = new int[gen.length + 1];
            for (int j = 0; j < gen.length; j++) { g[j] ^= gen[j]; g[j + 1] ^= mul(gen[j], EXP[i]); }
            gen = g;
        }
        int[] rem = new int[n];
        for (byte bt : data) {
            int f = (bt & 0xff) ^ rem[0];
            System.arraycopy(rem, 1, rem, 0, n - 1);
            rem[n - 1] = 0;
            for (int j = 0; j < n; j++) rem[j] ^= mul(gen[j + 1], f);
        }
        byte[] out = new byte[n];
        for (int i = 0; i < n; i++) out[i] = (byte) rem[i];
        return out;
    }

    private static final class Bits {
        final byte[] buf = new byte[256]; int n;
        void put(int v, int len) { for (int i = len - 1; i >= 0; i--) { if (((v >>> i) & 1) != 0) buf[n >> 3] |= (byte) (0x80 >>> (n & 7)); n++; } }
        byte[] bytes(int len) { byte[] o = new byte[len]; System.arraycopy(buf, 0, o, 0, len); return o; }
    }

    // ---- matrix -------------------------------------------------------------------------------------

    private static void set(boolean[][] m, boolean[][] fixed, int x, int y, boolean dark) { m[y][x] = dark; fixed[y][x] = true; }

    private static void drawPatterns(boolean[][] m, boolean[][] f, int version) {
        int size = m.length;
        for (int i = 0; i < size; i++) { set(m, f, 6, i, i % 2 == 0); set(m, f, i, 6, i % 2 == 0); }   // timing
        finder(m, f, 3, 3); finder(m, f, size - 4, 3); finder(m, f, 3, size - 4);
        if (version >= 2) {
            int c = ALIGN[version];
            for (int dy = -2; dy <= 2; dy++) for (int dx = -2; dx <= 2; dx++)
                set(m, f, c + dx, c + dy, Math.max(Math.abs(dx), Math.abs(dy)) != 1);
        }
        drawFormat(m, 0);                                 // reserve the format areas (overwritten later)
        for (int i = 0; i < 9; i++) { f[8][i] = true; f[i][8] = true; }
        for (int i = 0; i < 8; i++) { f[8][size - 1 - i] = true; f[size - 1 - i][8] = true; }
        set(m, f, 8, size - 8, true);                     // dark module
    }

    private static void finder(boolean[][] m, boolean[][] f, int cx, int cy) {
        int size = m.length;
        for (int dy = -4; dy <= 4; dy++) for (int dx = -4; dx <= 4; dx++) {
            int x = cx + dx, y = cy + dy;
            if (x < 0 || y < 0 || x >= size || y >= size) continue;
            int d = Math.max(Math.abs(dx), Math.abs(dy));
            set(m, f, x, y, d != 2 && d != 4);
        }
    }

    private static void drawCodewords(boolean[][] m, boolean[][] f, byte[] cw) {
        int size = m.length, i = 0, total = cw.length * 8;
        for (int right = size - 1; right >= 1; right -= 2) {
            if (right == 6) right = 5;
            for (int vert = 0; vert < size; vert++) {
                for (int j = 0; j < 2; j++) {
                    int x = right - j;
                    boolean upward = ((right + 1) & 2) == 0;
                    int y = upward ? size - 1 - vert : vert;
                    if (f[y][x]) continue;
                    if (i < total) m[y][x] = ((cw[i >>> 3] >>> (7 - (i & 7))) & 1) != 0;
                    i++;
                }
            }
        }
    }

    private static void applyMask(boolean[][] m, boolean[][] f, int mask) {
        int size = m.length;
        for (int y = 0; y < size; y++) for (int x = 0; x < size; x++) {
            if (f[y][x]) continue;
            boolean inv;
            switch (mask) {
                case 0: inv = (x + y) % 2 == 0; break;
                case 1: inv = y % 2 == 0; break;
                case 2: inv = x % 3 == 0; break;
                case 3: inv = (x + y) % 3 == 0; break;
                case 4: inv = (x / 3 + y / 2) % 2 == 0; break;
                case 5: inv = x * y % 2 + x * y % 3 == 0; break;
                case 6: inv = (x * y % 2 + x * y % 3) % 2 == 0; break;
                default: inv = ((x + y) % 2 + x * y % 3) % 2 == 0; break;
            }
            if (inv) m[y][x] = !m[y][x];
        }
    }

    private static void drawFormat(boolean[][] m, int mask) {
        int size = m.length;
        int data = (0 << 3) | mask;                       // level M = 00
        int rem = data;
        for (int i = 0; i < 10; i++) rem = (rem << 1) ^ ((rem >>> 9) * 0x537);
        int bits = ((data << 10) | rem) ^ 0x5412;
        for (int i = 0; i <= 5; i++) m[i][8] = bit(bits, i);
        m[7][8] = bit(bits, 6); m[8][8] = bit(bits, 7); m[8][7] = bit(bits, 8);
        for (int i = 9; i < 15; i++) m[8][14 - i] = bit(bits, i);
        for (int i = 0; i < 8; i++) m[8][size - 1 - i] = bit(bits, i);
        for (int i = 8; i < 15; i++) m[size - 15 + i][8] = bit(bits, i);
        m[size - 8][8] = true;
    }

    private static boolean bit(int v, int i) { return ((v >>> i) & 1) != 0; }

    /** Standard penalty score (lower is easier to scan). */
    static int penalty(boolean[][] m) {
        int size = m.length, p = 0, dark = 0;
        for (int pass = 0; pass < 2; pass++) {
            for (int a = 0; a < size; a++) {
                int run = 1; boolean prev = get(m, pass, a, 0);
                int window = 0;
                for (int b = 0; b < size; b++) {
                    boolean c = get(m, pass, a, b);
                    if (b > 0) { if (c == prev) { run++; if (run == 5) p += 3; else if (run > 5) p++; } else { run = 1; prev = c; } }
                    window = ((window << 1) | (c ? 1 : 0)) & 0x7FF;
                    if (b >= 10 && (window == 0x05D || window == 0x5D0)) p += 40;   // 1:1:3:1:1 with 4 light modules
                }
            }
        }
        for (int y = 0; y < size - 1; y++) for (int x = 0; x < size - 1; x++) {
            boolean c = m[y][x];
            if (c == m[y][x + 1] && c == m[y + 1][x] && c == m[y + 1][x + 1]) p += 3;
        }
        for (boolean[] row : m) for (boolean c : row) if (c) dark++;
        int total = size * size;
        p += Math.abs(dark * 20 - total * 10) / total * 10;
        return p;
    }

    private static boolean get(boolean[][] m, int pass, int a, int b) { return pass == 0 ? m[a][b] : m[b][a]; }
}
