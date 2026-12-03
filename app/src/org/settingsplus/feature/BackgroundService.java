package org.settingsplus.feature;

import android.app.Notification;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.os.IBinder;
import android.util.Log;
import org.settingsplus.mqtt.MqttService;

/**
 * Keeps AutoRestore, MQTT, the sound effects (own and firmware) and the temperature history alive while the projector is on. Runs only when at least one of them is
 * enabled; stops itself otherwise. A foreground service is required by Android for long-running work.
 */
public final class BackgroundService extends Service {
    private static final String TAG = "SettingsPlus";
    private static final String CHANNEL = "background";
    private static final int NOTIFICATION_ID = 1;

    /** Starts or stops the service to match the current options. Safe to call often. */
    public static void sync(Context c) {
        Context app = c.getApplicationContext();
        boolean needed = AutoRestore.enabled(app) || MqttService.isEnabled(app) || org.settingsplus.extra.Equalizer.isEnabled(app)
            || org.settingsplus.extra.NightSound.isEnabled(app) || org.settingsplus.extra.Temperature.isRecording(app)
            || org.settingsplus.extra.VoiceSound.anyEnabled(app);
        Intent i = new Intent(app, BackgroundService.class);
        if (!needed) { try { app.stopService(i); } catch (Throwable t) { Log.w(TAG, "background service: " + t); } return; }
        Notifications.startForeground(app, i);
    }

    @Override public void onCreate() {
        super.onCreate();
        startForeground(NOTIFICATION_ID, buildNotification());
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        Context c = getApplicationContext();
        if (AutoRestore.enabled(c)) AutoRestore.get(c).start(); else AutoRestore.get(c).stop();
        MqttService.applySettings(c);
        org.settingsplus.extra.AudioRoute.watch(c);
        if (!AutoRestore.enabled(c) && !MqttService.isEnabled(c) && !org.settingsplus.extra.Equalizer.isEnabled(c)
            && !org.settingsplus.extra.NightSound.isEnabled(c) && !org.settingsplus.extra.Temperature.isRecording(c)
            && !org.settingsplus.extra.VoiceSound.anyEnabled(c)) stopSelf();
        else org.settingsplus.extra.Temperature.startSampling(c);
        return START_STICKY;
    }

    @Override public void onDestroy() {
        AutoRestore.get(this).stop();
        org.settingsplus.extra.AudioRoute.unwatch(this);
        org.settingsplus.extra.Temperature.stopSampling();
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent intent) { return null; }

    private Notification buildNotification() {
        return Notifications.ongoing(this, CHANNEL, "Background features", "Background features running");
    }
}
