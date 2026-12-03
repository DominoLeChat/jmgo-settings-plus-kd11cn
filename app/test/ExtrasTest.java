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
        temperature();
        dashboard();
        System.out.println(fails == 0 ? "ALL PASS" : fails + " FAILED");
        if (fails > 0) System.exit(1);
    }

    static void temperature() {
        org.settingsplus.extra.Temperature.Reading r = new org.settingsplus.extra.Temperature.Reading();
        org.settingsplus.extra.Temperature.parseTemperatures("{\"dmd_temperatures\":\"51.5\",\"laser1_temperatures\":\"44\",\"laser2_temperatures\":47.25,\"fan\":\"3\"}", r);
        check(r.dmd == 51.5 && r.lasers.size() == 2 && r.laserMax == 47.25, "temperature: DLP string parsed");
        org.settingsplus.extra.Temperature.Reading none = new org.settingsplus.extra.Temperature.Reading();
        org.settingsplus.extra.Temperature.parseTemperatures("{\"dmd_temperatures\":\"999\"}", none);
        org.settingsplus.extra.Temperature.parseTemperatures(null, none);
        check(Double.isNaN(none.dmd) && Double.isNaN(none.laserMax), "temperature: nonsense ignored");
        check(org.settingsplus.extra.Temperature.parseCpu("61234\n") > 61.2 && org.settingsplus.extra.Temperature.parseCpu("58") == 58
            && Double.isNaN(org.settingsplus.extra.Temperature.parseCpu("x")), "temperature: processor");
        check(org.settingsplus.extra.Temperature.parseRpm("1830 1790\n") == 1830 && org.settingsplus.extra.Temperature.parseRpm("") == -1, "temperature: fan rpm");
        java.util.List<long[]> h = new java.util.ArrayList<>();
        h.add(new long[] {1000, 500, 450, Short.MIN_VALUE, 1500});
        h.add(new long[] {4000, 520, 440, 610, 1600});
        check(org.settingsplus.extra.Temperature.summary(h, 4100, 3600).equals("max DMD 52 °C · max laser 45 °C · max processor 61 °C")
            && org.settingsplus.extra.Temperature.summary(h, 9000, 60).equals("No data yet"), "temperature: summary");
    }

    static void dashboard() {
        String[] d = org.settingsplus.extra.DashboardLayout.defaults();
        boolean ok = d.length == org.settingsplus.extra.DashboardLayout.TILES;
        for (int i = 0; i < 18; i++) ok &= org.settingsplus.extra.DashboardLayout.clean(d[i]).equals(d[i]) && !d[i].isEmpty();
        check(ok, "dashboard: default tiles are valid");
        String[] p = org.settingsplus.extra.DashboardLayout.parse("app:com.example.tv\naction:NOPE\nmetric:cpu\nmetric:x\napp:bad pkg");
        check(p[0].equals("app:com.example.tv") && p[1].isEmpty() && p[2].equals("metric:cpu") && p[3].isEmpty() && p[4].isEmpty() && p[23].isEmpty(), "dashboard: parse cleans unknown tiles");
        check(java.util.Arrays.equals(org.settingsplus.extra.DashboardLayout.parse(org.settingsplus.extra.DashboardLayout.join(d)), d), "dashboard: join/parse round trip");
    }
}
