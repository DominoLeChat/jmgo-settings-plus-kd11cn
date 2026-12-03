package org.settingsplus.key;

import android.accessibilityservice.AccessibilityService;
import android.view.KeyEvent;
import android.view.accessibility.AccessibilityEvent;

/**
 * Optional remote-key service, active only if the user enables it in Android's accessibility settings.
 * It sees key presses and the name of the app that comes to the front (for "Recent apps"), never the
 * screen content. It handles the volume keys when fine volume is on and the keys given an action in
 * "Remote keys" (the settings key opens Settings+ by default); every other key passes through untouched.
 */
public final class SettingsKeyService extends AccessibilityService {
    @Override protected boolean onKeyEvent(KeyEvent e) {
        if (org.settingsplus.extra.FineVolume.onKey(this, e)) return true;
        return org.settingsplus.extra.RemoteKeys.onKey(this, e);
    }

    @Override protected void onServiceConnected() {
        super.onServiceConnected();
        org.settingsplus.extra.Osd.attach(this);
        org.settingsplus.extra.Equalizer.apply(this);
    }

    @Override public void onDestroy() {
        org.settingsplus.extra.Osd.detach();
        super.onDestroy();
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event.getEventType() == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            org.settingsplus.extra.RecentApps.seen(this, event.getPackageName());
        }
    }

    @Override public void onInterrupt() { }
}
