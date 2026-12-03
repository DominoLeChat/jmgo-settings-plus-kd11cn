package org.settingsplus.extra;

import android.app.Activity;
import android.app.AlertDialog;
import android.bluetooth.BluetoothAdapter;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.os.Bundle;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Dashboard: a 6 × 4 grid of tiles for quick actions, apps and live values (temperatures, brightness,
 * Wi-Fi, Bluetooth). OK runs a tile; long OK or the Menu key changes it. Values refresh every 5 s while
 * the screen is open; nothing runs in the background.
 */
public final class Dashboard extends Activity {
    static final String PREFS = "dashboard", KEY_TILES = "tiles";

    public static void open(Context c) {
        c.startActivity(new Intent(c, Dashboard.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT));
    }

    private String[] tiles;
    private final TextView[] titles = new TextView[DashboardLayout.TILES], values = new TextView[DashboardLayout.TILES];
    private final ImageView[] icons = new ImageView[DashboardLayout.TILES];
    private final View[] cells = new View[DashboardLayout.TILES];
    private final Handler ui = new Handler(Looper.getMainLooper());
    private HandlerThread worker;
    private Handler work;
    private float dp;

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE); }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        dp = getResources().getDisplayMetrics().density;
        tiles = DashboardLayout.parse(prefs(this).getString(KEY_TILES, null));
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xFF101114);
        int pad = (int) (32 * dp);
        root.setPadding(pad, pad, pad, pad);
        TextView title = new TextView(this);
        title.setText("Dashboard");
        title.setTextColor(0xFFFFFFFF); title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 26);
        TextView hint = new TextView(this);
        hint.setText("OK: run · long OK or Menu: change the tile");
        hint.setTextColor(0xFF9AA0A6); hint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        hint.setPadding(0, 0, 0, (int) (16 * dp));
        root.addView(title); root.addView(hint);
        GridLayout grid = new GridLayout(this);
        grid.setColumnCount(DashboardLayout.COLUMNS);
        for (int i = 0; i < DashboardLayout.TILES; i++) grid.addView(cell(i));
        root.addView(grid);
        setContentView(root);
        for (int i = 0; i < DashboardLayout.TILES; i++) bind(i);
        cells[0].requestFocus();
    }

    @Override protected void onResume() {
        super.onResume();
        worker = new HandlerThread("dashboard");
        worker.start();
        work = new Handler(worker.getLooper());
        work.post(refresh);
    }

    @Override protected void onPause() {
        super.onPause();
        if (worker != null) worker.quitSafely();
        worker = null; work = null;
    }

    private View cell(final int i) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setGravity(Gravity.CENTER);
        c.setFocusable(true);
        c.setClickable(true);
        int w = (int) (140 * dp), h = (int) (104 * dp), m = (int) (6 * dp);
        GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
        lp.width = w; lp.height = h; lp.setMargins(m, m, m, m);
        c.setLayoutParams(lp);
        StateListDrawable bg = new StateListDrawable();
        bg.addState(new int[] {android.R.attr.state_focused}, round(0xFF3B82F6));
        bg.addState(new int[] {}, round(0xFF24262B));
        c.setBackground(bg);
        icons[i] = new ImageView(this);
        c.addView(icons[i], new LinearLayout.LayoutParams((int) (36 * dp), (int) (36 * dp)));
        values[i] = text(20, 0xFFFFFFFF);
        titles[i] = text(13, 0xFFDADCE0);
        c.addView(values[i]); c.addView(titles[i]);
        c.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { run(i); } });
        c.setOnLongClickListener(new View.OnLongClickListener() { public boolean onLongClick(View v) { pick(i); return true; } });
        c.setOnKeyListener(new View.OnKeyListener() {
            public boolean onKey(View v, int code, KeyEvent e) {
                if (code == KeyEvent.KEYCODE_MENU && e.getAction() == KeyEvent.ACTION_UP) { pick(i); return true; }
                return false;
            }
        });
        cells[i] = c;
        return c;
    }

    private GradientDrawable round(int color) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color); d.setCornerRadius(14 * dp);
        return d;
    }

    private TextView text(int sp, int color) {
        TextView t = new TextView(this);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp); t.setTextColor(color);
        t.setGravity(Gravity.CENTER); t.setMaxLines(2);
        return t;
    }

    /** Title and icon of a tile (values come from {@link #refresh}). */
    private void bind(int i) {
        String t = tiles[i];
        icons[i].setImageDrawable(null);
        icons[i].setVisibility(View.GONE);
        values[i].setText("");
        if (t.isEmpty()) { titles[i].setText("+"); return; }
        if (t.startsWith("action:")) { titles[i].setText(Actions.label(t.substring(7))); return; }
        if (t.startsWith("metric:")) { titles[i].setText(DashboardLayout.metricLabel(t.substring(7))); values[i].setText("…"); return; }
        String pkg = t.substring(4);
        PackageManager pm = getPackageManager();
        try {
            titles[i].setText(pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)));
            Drawable icon = pm.getApplicationIcon(pkg);
            icons[i].setImageDrawable(icon);
            icons[i].setVisibility(View.VISIBLE);
        } catch (PackageManager.NameNotFoundException e) {
            titles[i].setText(pkg + " (not installed)");
        }
    }

    private void run(int i) {
        final String t = tiles[i];
        if (t.isEmpty()) { pick(i); return; }
        if (t.startsWith("app:")) {
            Intent l = getPackageManager().getLeanbackLaunchIntentForPackage(t.substring(4));
            if (l == null) l = getPackageManager().getLaunchIntentForPackage(t.substring(4));
            if (l != null) startActivity(l.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            return;
        }
        if (t.startsWith("action:")) {
            final Context app = getApplicationContext();
            new Thread(new Runnable() { public void run() { Actions.run(app, t.substring(7)); } }, "dashboard-action").start();
            Handler w = work;
            if (w != null) w.postDelayed(refreshOnce, 800);
        }
    }

    private void pick(final int i) {
        final List<String> ids = new ArrayList<>();
        final List<String> labels = new ArrayList<>();
        ids.add(""); labels.add("Empty");
        for (String id : Actions.IDS) { ids.add("action:" + id); labels.add("Action: " + Actions.label(id)); }
        for (String m : DashboardLayout.METRICS) { ids.add("metric:" + m); labels.add("Value: " + DashboardLayout.metricLabel(m)); }
        PackageManager pm = getPackageManager();
        List<ResolveInfo> apps = new ArrayList<>(pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER), 0));
        List<String[]> named = new ArrayList<>();
        for (ResolveInfo r : apps) named.add(new String[] {String.valueOf(r.loadLabel(pm)), r.activityInfo.packageName});
        Collections.sort(named, new java.util.Comparator<String[]>() { public int compare(String[] a, String[] b) { return a[0].compareToIgnoreCase(b[0]); } });
        for (String[] n : named) { ids.add("app:" + n[1]); labels.add("App: " + n[0]); }
        new AlertDialog.Builder(this)
            .setTitle("Tile " + (i + 1))
            .setItems(labels.toArray(new String[0]), new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int which) {
                    tiles[i] = DashboardLayout.clean(ids.get(which));
                    prefs(Dashboard.this).edit().putString(KEY_TILES, DashboardLayout.join(tiles)).apply();
                    bind(i);
                    Handler w = work;
                    if (w != null) w.post(refreshOnce);
                }
            })
            .setNegativeButton("Cancel", null)
            .show();
    }

    private final Runnable refreshOnce = new Runnable() { public void run() { update(); } };
    private final Runnable refresh = new Runnable() {
        public void run() {
            update();
            Handler w = work;
            if (w != null) w.postDelayed(this, 5000);
        }
    };

    /** Reads the values shown by metric tiles (worker thread), then updates the screen. */
    private void update() {
        boolean temps = false, light = false;
        for (String t : tiles) {
            if (t.equals("metric:dmd") || t.equals("metric:laser") || t.equals("metric:cpu") || t.equals("metric:fan")) temps = true;
            if (t.equals("metric:brightness")) light = true;
        }
        Temperature.Reading r = temps ? Temperature.read() : null;
        int level = light ? Light.brightnessLevel() : -1;
        final String[] shown = new String[DashboardLayout.TILES];
        for (int i = 0; i < DashboardLayout.TILES; i++) {
            String t = tiles[i];
            if (!t.startsWith("metric:")) continue;
            switch (t.substring(7)) {
                case "dmd": shown[i] = Temperature.deg(r.dmd); break;
                case "laser": shown[i] = Temperature.deg(r.laserMax); break;
                case "cpu": shown[i] = Temperature.deg(r.cpu); break;
                case "fan": shown[i] = r.fanRpm >= 0 ? r.fanRpm + " rpm" : "—"; break;
                case "brightness": shown[i] = level > 0 ? level + " / 10" : "—"; break;
                case "wifi": shown[i] = wifi(); break;
                case "bluetooth": shown[i] = bluetooth(); break;
                default: shown[i] = "—";
            }
        }
        ui.post(new Runnable() { public void run() {
            for (int i = 0; i < DashboardLayout.TILES; i++) if (shown[i] != null) values[i].setText(shown[i]);
        } });
    }

    private String wifi() {
        try {
            ConnectivityManager cm = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
            NetworkCapabilities nc = cm.getNetworkCapabilities(cm.getActiveNetwork());
            if (nc == null) return "Offline";
            if (nc.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) return "Connected";
            if (nc.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) return "Ethernet";
            return "Other network";
        } catch (RuntimeException e) { return "—"; }
    }

    private static String bluetooth() {
        try {
            BluetoothAdapter a = BluetoothAdapter.getDefaultAdapter();
            return a == null ? "—" : a.isEnabled() ? "On" : "Off";
        } catch (RuntimeException e) { return "—"; }
    }
}
