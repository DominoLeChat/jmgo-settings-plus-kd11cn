package org.settingsplus.ui;

import android.app.Activity;
import android.os.Bundle;

/**
 * Entry from the app list (and from the remote's settings key when the overlay cannot be used).
 * Normally it only opens the overlay panel ({@link PanelWindow}) and closes itself, so the panel floats over
 * what was on screen. Without the overlay permission it shows the same panel itself, in a see-through window.
 */
public final class MainActivity extends Activity {
    static final String EXTRA_NO_OVERLAY = "no_overlay";
    private Panel panel;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (!getIntent().getBooleanExtra(EXTRA_NO_OVERLAY, false) && PanelWindow.show(this)) {
            finish();
            overridePendingTransition(0, 0);
            return;
        }
        panel = new Panel(this, new Panel.Host() {
            public void close() { finish(); }
            public boolean overlay() { return false; }
        });
        setContentView(panel.view());
        panel.onShown();
    }

    @Override protected void onResume() { super.onResume(); if (panel != null) panel.onResume(); }

    @Override public void onBackPressed() { if (panel != null) panel.back(); else super.onBackPressed(); }

    @Override protected void onDestroy() { if (panel != null) panel.destroy(); super.onDestroy(); }
}
