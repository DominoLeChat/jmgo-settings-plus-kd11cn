package org.settingsplus.extra;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Recently used apps, learned from the app windows opened (package names only, kept on the projector).
 * Only when the remote-keys service is enabled. Shown by {@link RecentAppsActivity}.
 */
public final class RecentApps {
    private RecentApps() { }

    public static final int MAX = 12;
    private static final String PREFS = "recent_apps", KEY = "packages";
    private static final List<String> IGNORED = Arrays.asList("android", "com.android.systemui", "com.android.settings",
        "com.jmgo.setting.x", "com.jmgo.recentstask");

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE); }

    public static List<String> list(Context c) {
        String s = prefs(c).getString(KEY, "");
        List<String> out = new ArrayList<>();
        for (String p : s.split("\n")) if (p.length() > 0) out.add(p);
        return out;
    }

    /** Pure: moves {@code pkg} to the front, keeps at most {@link #MAX}. */
    public static List<String> push(List<String> l, String pkg) {
        List<String> out = new ArrayList<>(l);
        out.remove(pkg);
        out.add(0, pkg);
        while (out.size() > MAX) out.remove(out.size() - 1);
        return out;
    }

    /** Called for each app window that comes to the front. */
    public static void seen(Context c, CharSequence pkgName) {
        if (pkgName == null) return;
        String pkg = pkgName.toString();
        if (pkg.equals(c.getPackageName()) || IGNORED.contains(pkg) || launchIntent(c, pkg) == null || isHome(c, pkg)) return;
        List<String> l = list(c);
        if (!l.isEmpty() && l.get(0).equals(pkg)) return;
        StringBuilder sb = new StringBuilder();
        for (String p : push(l, pkg)) sb.append(p).append('\n');
        prefs(c).edit().putString(KEY, sb.toString()).apply();
    }

    public static void clear(Context c) { prefs(c).edit().remove(KEY).apply(); }

    static Intent launchIntent(Context c, String pkg) {
        PackageManager pm = c.getPackageManager();
        Intent i = pm.getLeanbackLaunchIntentForPackage(pkg);
        return i != null ? i : pm.getLaunchIntentForPackage(pkg);
    }

    private static String home;
    static boolean isHome(Context c, String pkg) {
        if (home == null) {
            android.content.pm.ResolveInfo ri = c.getPackageManager().resolveActivity(
                new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0);
            home = ri != null && ri.activityInfo != null ? ri.activityInfo.packageName : "";
        }
        return pkg.equals(home);
    }

    public static void open(Context c) {
        c.startActivity(new Intent(c, RecentAppsActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    }
}
