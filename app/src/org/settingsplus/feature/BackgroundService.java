package org.settingsplus.feature;

import android.app.Notification;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.IBinder;
import android.util.Log;
import org.settingsplus.mqtt.MqttService;

/**
 * Keeps AutoRestore and MQTT alive while the projector is on. Runs only when at least one of them is
 * enabled; stops itself otherwise. A foreground service is required by Android for long-running work.
 */
public final class BackgroundService extends Service {
    private static final String TAG = "SettingsPlus";
    private static final String CHANNEL = "background";
    private static final int NOTIFICATION_ID = 1;

    /** Starts or stops the service to match the current options. Safe to call often. */
    public static void sync(Context c) {
        Context app = c.getApplicationContext();
        boolean needed = AutoRestore.enabled(app) || MqttService.isEnabled(app);
        Intent i = new Intent(app, BackgroundService.class);
        try {
            if (!needed) { app.stopService(i); return; }
            if (Build.VERSION.SDK_INT >= 26) Context.class.getMethod("startForegroundService", Intent.class).invoke(app, i);
            else app.startService(i);
        } catch (Throwable t) { Log.w(TAG, "background service: " + t); }
    }

    @Override public void onCreate() {
        super.onCreate();
        startForeground(NOTIFICATION_ID, buildNotification());
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        Context c = getApplicationContext();
        if (AutoRestore.enabled(c)) AutoRestore.get(c).start(); else AutoRestore.get(c).stop();
        MqttService.applySettings(c);
        if (!AutoRestore.enabled(c) && !MqttService.isEnabled(c)) stopSelf();
        return START_STICKY;
    }

    @Override public void onDestroy() {
        AutoRestore.get(this).stop();
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent intent) { return null; }

    @SuppressWarnings("deprecation")
    private Notification buildNotification() {
        Notification.Builder b;
        if (Build.VERSION.SDK_INT >= 26) {
            try {
                NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
                Class<?> ch = Class.forName("android.app.NotificationChannel");
                Object channel = ch.getConstructor(String.class, CharSequence.class, int.class)
                    .newInstance(CHANNEL, "Background features", 1 /* IMPORTANCE_MIN */);
                NotificationManager.class.getMethod("createNotificationChannel", ch).invoke(nm, channel);
                b = (Notification.Builder) Notification.Builder.class.getConstructor(Context.class, String.class).newInstance(this, CHANNEL);
            } catch (Throwable t) { b = new Notification.Builder(this); }
        } else {
            b = new Notification.Builder(this).setPriority(Notification.PRIORITY_MIN);
        }
        return b.setSmallIcon(org.settingsplus.R.drawable.ic_notification)
            .setContentTitle("Settings+")
            .setContentText("AutoRestore / MQTT running")
            .setOngoing(true)
            .build();
    }
}
