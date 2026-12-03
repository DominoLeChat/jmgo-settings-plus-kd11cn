package org.settingsplus.key;

import android.accessibilityservice.AccessibilityService;
import android.view.KeyEvent;
import android.view.accessibility.AccessibilityEvent;

/**
 * Optional remote-key service, active only if the user enables it in Android's accessibility settings.
 * It sees key presses and the name of the app that comes to the front (for "Recent apps"). The only
 * window content it looks at is one view id of the original settings app, to recognise its quick menu
 * and replace it with Settings+ (see {@link StockMenu}). It handles the volume keys when fine volume is on, the keys given an action in
 * "Remote keys" (the settings key opens Settings+ by default), and OK/Back while the air-mouse pointer is
 * shown; every other key passes through untouched. Air-mouse clicks without the system pointer are
 * delivered as taps (gestures).
 */
public final class SettingsKeyService extends AccessibilityService {
    @Override protected boolean onKeyEvent(KeyEvent e) {
        if (org.settingsplus.mouse.AirMouse.onKey(e)) return true;
        if (org.settingsplus.extra.FineVolume.onKey(this, e)) return true;
        return org.settingsplus.extra.RemoteKeys.onKey(this, e);
    }

    @Override protected void onServiceConnected() {
        super.onServiceConnected();
        org.settingsplus.extra.Osd.attach(this);
        org.settingsplus.mouse.AirMouse.attach(this);
        org.settingsplus.extra.Equalizer.apply(this);
        org.settingsplus.extra.NightSound.apply(this);
    }

    @Override public void onDestroy() {
        org.settingsplus.mouse.AirMouse.detach();
        org.settingsplus.extra.Osd.detach();
        super.onDestroy();
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event.getEventType() == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            org.settingsplus.extra.RecentApps.seen(this, event.getPackageName());
            StockMenu.onWindow(this, event);
        }
    }

    @Override public void onInterrupt() { }
}
