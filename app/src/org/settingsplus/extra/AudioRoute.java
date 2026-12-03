package org.settingsplus.extra;

import android.content.Context;
import android.media.AudioDeviceCallback;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;

/** Re-applies the equalizer when an output appears or disappears (Bluetooth speaker, ARC...). */
public final class AudioRoute {
    private AudioRoute() { }

    private static Object callback;

    public static synchronized void watch(final Context c) {
        final Context app = c.getApplicationContext();
        Equalizer.apply(app);
        NightSound.apply(app);
        VoiceSound.reapply(app);
        if (callback != null || Build.VERSION.SDK_INT < 23) return;
        AudioDeviceCallback cb = new AudioDeviceCallback() {
            @Override public void onAudioDevicesAdded(AudioDeviceInfo[] d) { Equalizer.apply(app); NightSound.apply(app); VoiceSound.reapply(app); }
            @Override public void onAudioDevicesRemoved(AudioDeviceInfo[] d) { Equalizer.apply(app); NightSound.apply(app); VoiceSound.reapply(app); }
        };
        ((AudioManager) app.getSystemService(Context.AUDIO_SERVICE)).registerAudioDeviceCallback(cb, new Handler(Looper.getMainLooper()));
        callback = cb;
    }

    public static synchronized void unwatch(Context c) {
        if (callback == null || Build.VERSION.SDK_INT < 23) return;
        ((AudioManager) c.getApplicationContext().getSystemService(Context.AUDIO_SERVICE))
            .unregisterAudioDeviceCallback((AudioDeviceCallback) callback);
        callback = null;
    }
}
