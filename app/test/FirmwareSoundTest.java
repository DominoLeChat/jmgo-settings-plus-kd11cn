package org.settingsplus.extra;

/** JVM tests of the pure parts of the firmware sound options (Dolby, AIVS). */
public final class FirmwareSoundTest {
    static int fails;
    static void check(boolean ok, String what) { System.out.println((ok ? "PASS " : "FAIL ") + what); if (!ok) fails++; }

    public static void main(String[] a) {
        int[] v = {2, 30, 40, 1, 50, 60};
        check(java.util.Arrays.equals(DolbyAudio.decode(DolbyAudio.encode(v)), v), "dolby: baseline round trip");
        check(DolbyAudio.decode("1,2,x,4,5,6") == null && DolbyAudio.decode("1,2") == null && DolbyAudio.decode(null) == null, "dolby: bad baseline ignored");
        check(DolbyAudio.rangesOk(new int[][] {{0, 100}, {0, 100}, {0, 255}, {10, 100}}), "dolby: ranges accepted");
        check(!DolbyAudio.rangesOk(new int[][] {{0, 100}, {0, 50}, {0, 100}, {0, 100}}) && !DolbyAudio.rangesOk(new int[][] {{0, 100}, null, {0, 100}, {0, 100}}), "dolby: ranges refused");
        boolean order = true; java.util.Set<Integer> seen = new java.util.HashSet<>();
        for (int i : DolbyAudio.WRITE_ORDER) order &= seen.add(i);
        check(order && seen.size() == 6 && DolbyAudio.WRITE_ORDER[4] == 0 && DolbyAudio.WRITE_ORDER[5] == 3, "dolby: strengths written before modes");
        check(java.util.Arrays.equals(AiSound.wanted(true, true, 10, 20), new int[] {100, 35}), "ai sound: night has priority");
        check(java.util.Arrays.equals(AiSound.wanted(false, true, 150, -5), new int[] {100, 0}), "ai sound: levels clamped");
        check(AiSound.wanted(false, false, 50, 50) == null, "ai sound: off gives the firmware values back");
        System.out.println(fails == 0 ? "ALL PASS" : fails + " FAILED");
        if (fails > 0) System.exit(1);
    }
}
