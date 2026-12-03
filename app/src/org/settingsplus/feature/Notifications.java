package org.settingsplus.feature;

import android.app.Notification;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.util.Log;

/** Low-priority notifications for the foreground services (channels created by reflection, API 26+). */
public final class Notifications {
    private Notifications() { }

    @SuppressWarnings("deprecation")
    public static Notification ongoing(Context c, String channel, String channelName, String text) {
        Notification.Builder b;
        if (Build.VERSION.SDK_INT >= 26) {
            try {
                NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
                Class<?> ch = Class.forName("android.app.NotificationChannel");
                Object chan = ch.getConstructor(String.class, CharSequence.class, int.class)
                    .newInstance(channel, channelName, 1 /* IMPORTANCE_MIN */);
                NotificationManager.class.getMethod("createNotificationChannel", ch).invoke(nm, chan);
                b = (Notification.Builder) Notification.Builder.class.getConstructor(Context.class, String.class).newInstance(c, channel);
            } catch (Throwable t) { b = new Notification.Builder(c); }
        } else {
            b = new Notification.Builder(c).setPriority(Notification.PRIORITY_MIN);
        }
        return b.setSmallIcon(org.settingsplus.R.drawable.ic_notification)
            .setContentTitle("Settings+").setContentText(text).setOngoing(true).build();
    }

    /** startForegroundService on API 26+, startService before. */
    public static boolean startForeground(Context c, Intent i) {
        try {
            if (Build.VERSION.SDK_INT >= 26) Context.class.getMethod("startForegroundService", Intent.class).invoke(c, i);
            else c.startService(i);
            return true;
        } catch (Throwable t) { Log.w("SettingsPlus", "start service: " + t); return false; }
    }
}
