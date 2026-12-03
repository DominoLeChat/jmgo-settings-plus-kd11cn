package org.settingsplus.key;

import android.accessibilityservice.AccessibilityService;
import android.content.Intent;
import android.view.KeyEvent;
import android.view.accessibility.AccessibilityEvent;
import org.settingsplus.ui.MainActivity;

/**
 * Optional: opens Settings+ when the remote's settings key is pressed (instead of the original settings).
 * Only active if the user enables it in Android's accessibility settings. It only looks at key events
 * (no screen content) and only consumes the settings key.
 */
public final class SettingsKeyService extends AccessibilityService {
    /** KEYCODE_SETTINGS, and the vendor settings key sent by the JMGO remote. */
    private static final int KEY_SETTINGS = 176, KEY_JMGO_SETTINGS = 605;

    @Override protected boolean onKeyEvent(KeyEvent e) {
        int k = e.getKeyCode();
        if (k != KEY_SETTINGS && k != KEY_JMGO_SETTINGS) return false;
        if (e.getAction() == KeyEvent.ACTION_UP) {
            startActivity(new Intent(this, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT));
        }
        return true;
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent event) { }

    @Override public void onInterrupt() { }
}
