package org.settingsplus.feature;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Starts the background features after boot or after an update of the app (only if enabled). */
public final class BootReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent intent) {
        BackgroundService.sync(c);
        org.settingsplus.key.KeyServiceControl.ensure(c);
        org.settingsplus.extra.WirelessAdb.start(c);
        org.settingsplus.extra.VideoDimmer.restore(c);
        org.settingsplus.region.RegionGuard.restore(c);
        org.settingsplus.extra.SystemTweaks.restore(c);
        org.settingsplus.extra.VoiceSound.reapply(c);
    }
}
