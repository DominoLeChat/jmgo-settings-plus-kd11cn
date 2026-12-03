import java.util.ArrayList;
import java.util.List;
import org.settingsplus.extra.InputCycle;
import org.settingsplus.extra.Light;
import org.settingsplus.extra.RecentApps;
import org.settingsplus.extra.RemoteKeys;
import org.settingsplus.extra.Weather;

/** Pure-logic checks of the extras, run against the classes of the last build (app/build.sh). */
public class ExtrasTest {
    static int fails;
    static void check(boolean ok, String what) { System.out.println((ok ? "PASS " : "FAIL ") + what); if (!ok) fails++; }

    public static void main(String[] a) {
        check(Light.level(0) == 1 && Light.level(11) == 2 && Light.level(88) == 9 && Light.level(100) == 10, "brightness raw to level");
        boolean round = true;
        for (int l = 1; l <= 10; l++) if (Light.level(Light.raw(l)) != l) round = false;
        check(round && Light.raw(10) == 100 && Light.raw(0) == 0, "brightness level round trip");
        check(InputCycle.next(1, true, true) == 4 && InputCycle.next(4, true, true) == 0 && InputCycle.next(0, true, true) == 1, "input cycle order");
        check(InputCycle.next(0, false, true) == 4 && InputCycle.next(4, false, false) == 0 && InputCycle.next(0, false, false) == 0, "input cycle skips idle ports");
        List<String> l = new ArrayList<>();
        for (int i = 0; i < 20; i++) l = RecentApps.push(l, "p" + i);
        l = RecentApps.push(l, "p15");
        check(l.size() == RecentApps.MAX && l.get(0).equals("p15") && l.get(1).equals("p19") && l.indexOf("p15") == l.lastIndexOf("p15"), "recent apps list");
        check(RemoteKeys.normalise(185) == RemoteKeys.normalise(714) && RemoteKeys.normalise(176) == RemoteKeys.normalise(605) && RemoteKeys.normalise(19) == 0, "remote key codes");
        check(Weather.sky(0).equals("clear") && Weather.sky(63).equals("rain") && Weather.sky(75).equals("snow") && Weather.sky(96).equals("thunderstorm"), "weather codes");
        System.out.println(fails == 0 ? "ALL PASS" : fails + " FAILED");
        if (fails > 0) System.exit(1);
    }
}
