package org.settingsplus.ime;

/** JVM tests of the keyboard grid and of the keyboard list edit. */
public final class KeyboardTest {
    static int fails;
    static void check(boolean ok, String what) { System.out.println((ok ? "PASS " : "FAIL ") + what); if (!ok) fails++; }

    public static void main(String[] a) {
        String[][] en = KeyboardLayout.rows(0, false, false);
        check(en.length == 6 && en[0][0].equals("1") && en[1][0].equals("q") && en[3][0].equals(KeyboardLayout.SHIFT)
            && en[3][en[3].length - 1].equals(KeyboardLayout.DELETE), "keyboard: English grid");
        check(KeyboardLayout.rows(0, false, true)[1][0].equals("Q"), "keyboard: shift");
        String[][] fr = KeyboardLayout.rows(1, false, false);
        check(fr[1][0].equals("a") && fr.length == 7 && fr[4][1].equals("\u00e9"), "keyboard: French grid with accents");
        check(KeyboardLayout.rows(2, false, true)[1][0].equals("\u0419"), "keyboard: Russian upper case");
        check(KeyboardLayout.rows(0, true, false)[1][0].equals("!") && KeyboardLayout.rows(0, true, false)[5][0].equals(KeyboardLayout.LETTERS), "keyboard: symbols");
        int[] m = KeyboardLayout.move(en, 1, 0, 0, -1);
        check(m[0] == 1 && m[1] == en[1].length - 1, "keyboard: left wraps");
        m = KeyboardLayout.move(en, 0, 9, 1, 0);
        check(m[0] == 1 && m[1] == 9, "keyboard: down keeps column");
        m = KeyboardLayout.move(en, 4, 3, 1, 0);
        check(m[0] == 5 && m[1] == 1, "keyboard: space down to the middle tool key");
        m = KeyboardLayout.move(en, 0, 0, -1, 0);
        check(m[0] == 0 && m[1] == 0, "keyboard: stops at the top");
        check(KeyboardLayout.isText("a") && KeyboardLayout.isText(",") && !KeyboardLayout.isText(KeyboardLayout.SPACE), "keyboard: text keys");
        check(KeyboardSettings.withEnabled("a/.A:b/.B;123", "x/.K").equals("a/.A:b/.B;123:x/.K")
            && KeyboardSettings.withEnabled("x/.K;1:b/.B", "x/.K").equals("x/.K;1:b/.B")
            && KeyboardSettings.withEnabled(null, "x/.K").equals("x/.K"), "keyboard: enabled list");
        System.out.println(fails == 0 ? "ALL PASS" : fails + " FAILED");
        if (fails > 0) System.exit(1);
    }
}
