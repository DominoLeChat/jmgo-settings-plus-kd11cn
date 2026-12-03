package org.settingsplus;

import android.app.Application;
import org.settingsplus.feature.BackgroundService;

/** Starts the optional background features (AutoRestore, MQTT) if the user enabled them. */
public final class App extends Application {
    @Override public void onCreate() {
        super.onCreate();
        BackgroundService.sync(this);
        org.settingsplus.key.KeyServiceControl.ensure(this);
    }
}
