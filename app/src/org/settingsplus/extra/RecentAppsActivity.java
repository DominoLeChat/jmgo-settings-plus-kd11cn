package org.settingsplus.extra;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.List;

/** A row of the recently used apps; OK opens one, Back closes. */
public final class RecentAppsActivity extends Activity {
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        float d = getResources().getDisplayMetrics().density;
        int pad = (int) (24 * d);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.BOTTOM);
        root.setPadding(pad, pad, pad, pad);
        TextView title = new TextView(this);
        title.setText("Recent apps");
        title.setTextColor(0xFFFFFFFF); title.setTextSize(22);
        root.addView(title);
        HorizontalScrollView scroll = new HorizontalScrollView(this);
        LinearLayout row = new LinearLayout(this);
        scroll.addView(row);
        root.addView(scroll);
        PackageManager pm = getPackageManager();
        List<String> apps = RecentApps.list(this);
        View first = null;
        for (final String pkg : apps) {
            final Intent launch = RecentApps.launchIntent(this, pkg);
            if (launch == null) continue;
            LinearLayout tile = new LinearLayout(this);
            tile.setOrientation(LinearLayout.VERTICAL);
            tile.setGravity(Gravity.CENTER);
            tile.setPadding(pad / 2, pad / 2, pad / 2, pad / 2);
            tile.setFocusable(true);
            GradientDrawable bg = new GradientDrawable(); bg.setCornerRadius(pad / 2); bg.setColor(0x33FFFFFF);
            tile.setBackground(bg);
            ImageView icon = new ImageView(this);
            TextView label = new TextView(this);
            label.setTextColor(0xFFFFFFFF); label.setSingleLine(true);
            try {
                ApplicationInfo ai = pm.getApplicationInfo(pkg, 0);
                icon.setImageDrawable(pm.getApplicationIcon(ai));
                label.setText(pm.getApplicationLabel(ai));
            } catch (Exception e) { label.setText(pkg); }
            tile.addView(icon, new LinearLayout.LayoutParams((int) (96 * d), (int) (96 * d)));
            tile.addView(label);
            tile.setOnFocusChangeListener(new View.OnFocusChangeListener() {
                public void onFocusChange(View v, boolean has) { v.setScaleX(has ? 1.1f : 1f); v.setScaleY(has ? 1.1f : 1f); v.setAlpha(has ? 1f : 0.7f); }
            });
            tile.setAlpha(0.7f);
            tile.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); finish(); }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams((int) (160 * d), LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.setMargins(pad / 2, pad / 2, pad / 2, pad / 2);
            row.addView(tile, lp);
            if (first == null) first = tile;
        }
        if (first == null) {
            TextView none = new TextView(this);
            none.setText("No recent apps yet. Apps appear here once the Settings+ remote keys service is on.");
            none.setTextColor(0xFFDDDDDD);
            root.addView(none);
        }
        root.setBackgroundColor(0xCC000000);
        setContentView(root);
        if (first != null) first.requestFocus();
    }
}
