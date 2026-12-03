package org.settingsplus.key;

/** Checks the edit of Android's enabled accessibility services list: other services must be kept. */
public class KeyServiceTest {
    static int fails;
    static void check(boolean ok, String what) { System.out.println((ok ? "PASS " : "FAIL ") + what); if (!ok) fails++; }

    public static void main(String[] a) {
        String me = "org.settingsplus.kd11cn/org.settingsplus.key.SettingsKeyService", alias = "org.settingsplus.kd11cn/.key.SettingsKeyService";
        String oem = "com.jmgo.hippo/com.jmgo.middleware.service.JmgoKeyAccessibilityService";
        check(KeyServiceControl.edit(null, me, alias, true).equals(me), "add to an empty list");
        check(KeyServiceControl.edit("", me, alias, true).equals(me), "add to a blank list");
        check(KeyServiceControl.edit(oem, me, alias, true).equals(oem + ":" + me), "add keeps the projector's own service first");
        check(KeyServiceControl.edit(oem + ":" + me, me, alias, true).equals(oem + ":" + me), "no duplicate when already there");
        check(KeyServiceControl.edit(alias + ":" + oem, me, alias, true).equals(alias + ":" + oem), "short name counts as present");
        check(KeyServiceControl.edit(oem + ":" + me + ":" + me, me, alias, true).equals(oem + ":" + me), "duplicates collapsed");
        check(KeyServiceControl.edit(oem + ":" + me, me, alias, false).equals(oem), "remove keeps the others");
        check(KeyServiceControl.edit(me + ":" + oem + "::", me, alias, false).equals(oem), "remove, empty parts dropped");
        check(KeyServiceControl.edit(oem, me, alias, false).equals(oem), "remove when absent changes nothing");
        check(KeyServiceControl.contains(oem + ":" + me, me) && !KeyServiceControl.contains(oem, me), "contains");
        if (fails > 0) { System.out.println(fails + " FAILED"); System.exit(1); }
        System.out.println("KeyServiceTest: ALL PASS");
    }
}
