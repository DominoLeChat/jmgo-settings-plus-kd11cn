import org.settingsplus.core.Backends;
import org.settingsplus.extra.EqProfiles;
import org.settingsplus.extra.VolumeSteps;
import java.util.ArrayList;
import java.util.List;
import org.settingsplus.core.Item;
import org.settingsplus.hw.Device;
import org.settingsplus.hw.Middleware;

/** Plain-JVM checks of the pure logic (no device needed). Run with app/test/run_tests.sh. */
public class LogicTest {
    static int fails;
    static void check(boolean ok, String what) { System.out.println((ok ? "PASS " : "FAIL ") + what); if (!ok) fails++; }

    public static void main(String[] a) {
        check(Device.compareVersions("1.1.52.6", "1.1.52.6") == 0, "firmware equal");
        check(Device.compareVersions("1.1.53.0", "1.1.52.6") > 0, "firmware newer");
        check(Device.compareVersions("1.1.31.25", "1.1.52.6") < 0, "firmware older");
        check(Device.compareVersions("1.1.52", "1.1.52.6") < 0, "missing part counts as 0");
        check(Device.compareVersions("1.1.52.6-beta", "1.1.52.6") == 0, "suffix ignored");

        Item t = new Item("t", Item.Type.TOGGLE, "T");
        check(t.next(0, 1) == 1 && t.next(1, -1) == 0, "toggle flips both ways");
        check(t.label(1).equals("On") && t.label(Middleware.UNAVAILABLE).equals("—"), "toggle labels");

        Item c = new Item("c", Item.Type.CHOICE, "C");
        c.values = new int[]{3, 1, 2}; c.labels = new String[]{"Off", "Medium", "High"};
        check(c.next(3, 1) == 1 && c.next(1, 1) == 2 && c.next(2, 1) == 2, "choice moves right and stops at the end");
        check(c.next(3, -1) == 3, "choice stops at the start");
        check(c.next(99, 1) == 3, "unknown value jumps to the first choice");
        check(c.label(2).equals("High") && c.label(7).startsWith("Other"), "choice labels");

        Item s = new Item("s", Item.Type.SLIDER, "S");
        s.min = 4000; s.max = 19000; s.step = 100; s.unit(" K");
        check(s.next(18950, 1) == 19000 && s.next(4000, -1) == 4000, "slider clamps to its range");
        check(s.next(6500, 1) == 6600, "slider step");
        check(s.label(6500).equals("6500 K"), "slider label with unit");

        int[] pr = Backends.parsePair("120:13");
        check(pr != null && pr[0] == 120 && pr[1] == 13, "screen pair parsed");
        check(Backends.parsePair("40:13") == null && Backends.parsePair("") == null && Backends.parsePair(null) == null, "bad screen pair rejected");
        check(Backends.parseDuv("-0.012") == -12 && Backends.parseDuv("0.0") == 0 && Backends.parseDuv("x") == Middleware.UNAVAILABLE, "duv parsed");
        check(Backends.formatDuv(-12).equals("-0.012") && Backends.formatDuv(0).equals("0.0") && Backends.formatDuv(32).equals("0.032"), "duv formatted");
        Item g = new Item("g", Item.Type.SLIDER, "Gain").scale(10, 1);
        check(g.label(15).equals("1.5"), "scaled label");
        check(VolumeSteps.nativeFor(0) == 0 && VolumeSteps.nativeFor(1) == 4 && VolumeSteps.nativeFor(4) == 4 && VolumeSteps.nativeFor(99) == 100, "fine volume native step");
        check(VolumeSteps.gainDb(5) == -6f && VolumeSteps.gainDb(6) == -4f && VolumeSteps.gainDb(7) == -2f && VolumeSteps.gainDb(8) == 0f && VolumeSteps.gainDb(0) == 0f, "fine volume gain");
        check(VolumeSteps.fromNative(37) == 36 && VolumeSteps.fromNative(38) == 40 && VolumeSteps.clamp(101) == 100, "fine volume from native");
        boolean mono = true; float prev = -1;
        for (int v = 1; v <= 100; v++) { float loud = VolumeSteps.nativeFor(v) + VolumeSteps.gainDb(v) * 0.5f; if (loud <= prev) mono = false; prev = loud; }
        check(mono, "fine volume always louder going up");
        List<String[]> pl = new ArrayList<>();
        pl.add(new String[]{"Night", "-2|0|1|2|-3"}); pl.add(new String[]{"Voice", "0|0|3|3|0"});
        List<String[]> back = EqProfiles.parse(EqProfiles.serialize(pl));
        check(back.size() == 2 && back.get(1)[0].equals("Voice") && back.get(0)[1].equals("-2|0|1|2|-3"), "eq profiles round trip");
        check(EqProfiles.parseBands("7|0|0|0|0") == null && EqProfiles.parseBands("0|0|0|0") == null && EqProfiles.parseBands("1|2|3|4|5")[4] == 5, "eq bands validated");
        check(EqProfiles.validateName("a|b") != null && EqProfiles.validateName(" ") != null && EqProfiles.validateName("Cinema") == null, "eq profile names");
        check(EqProfiles.parse("garbage").isEmpty(), "eq unknown format ignored");
        System.out.println(fails == 0 ? "ALL PASS" : fails + " FAILED");
        System.exit(fails == 0 ? 0 : 1);
    }
}
