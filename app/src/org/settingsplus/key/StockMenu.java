package org.settingsplus.key;

import android.accessibilityservice.AccessibilityService;
import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import java.util.List;
import org.settingsplus.ui.PanelWindow;

/**
 * The original settings app's own quick menu (the one the settings key opens on a stock projector).
 * When the settings key is set to open Settings+, that menu is closed if it shows up anyway, and
 * Settings+ is shown instead. Opening the original settings on purpose (Settings+ action, long press)
 * is never undone.
 */
public final class StockMenu {
    private StockMenu() { }

    public static final String PKG = "com.jmgo.setting.x";
    static final String QUICK_MENU_ID = PKG + ":id/dash_root";
    private static volatile long allowUntil, keyHandledAt;

    /** The user asked for the original settings: leave its windows alone for a few seconds. */
    public static void allow() { allowUntil = SystemClock.uptimeMillis() + 8000; }

    /** The settings key was handled by Settings+ just now. */
    public static void keyHandled() { keyHandledAt = SystemClock.uptimeMillis(); }

    /** Closes the original quick menu, if it is open. Safe to call when it is not. */
    public static void dismiss(Context c) {
        if (SystemClock.uptimeMillis() < allowUntil) return;
        try { c.stopService(new Intent().setClassName(PKG, "com.jmgo.setting.DashboardService")); } catch (Throwable ignored) { }
        try { c.startService(new Intent("android.intent.action.SETTINGS_DISMISS").setClassName(PKG, "com.jmgo.setting.SettingService")); }
        catch (Throwable ignored) { }
    }

    /** Opens the original settings app (full menu, as its long press does), falling back to its launcher entry. */
    public static boolean openOriginal(Context c) {
        allow();
        PanelWindow.close();
        try {
            if (c.startService(new Intent("android.intent.action.LONG_PRESS_MENU_KEY").setClassName(PKG, "com.jmgo.setting.SettingService")) != null) return true;
        } catch (Throwable ignored) { }
        Intent i = c.getPackageManager().getLaunchIntentForPackage(PKG);
        if (i == null) return false;
        c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        return true;
    }

    /** Accessibility event from the original settings app. */
    static void onWindow(AccessibilityService s, AccessibilityEvent e) {
        if (e.getEventType() != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return;
        if (!PKG.contentEquals(e.getPackageName() == null ? "" : e.getPackageName())) return;
        if (SystemClock.uptimeMillis() < allowUntil) return;
        if (!org.settingsplus.extra.RemoteKeys.settingsKeyOpensPanel(s)) return;
        if (!isQuickMenu(s, e)) return;
        dismiss(s);
        // The key itself was already handled (panel opened or closed): only remove the original menu.
        if (SystemClock.uptimeMillis() - keyHandledAt < 2500) return;
        PanelWindow.show(s);
    }

    private static boolean isQuickMenu(AccessibilityService s, AccessibilityEvent e) {
        CharSequence cls = e.getClassName();
        if (cls != null && cls.toString().contains("Dashboard")) return true;
        try {
            AccessibilityNodeInfo root = s.getRootInActiveWindow();
            if (root == null) return false;
            List<AccessibilityNodeInfo> l = root.findAccessibilityNodeInfosByViewId(QUICK_MENU_ID);
            return l != null && !l.isEmpty();
        } catch (Throwable t) { return false; }
    }
}
