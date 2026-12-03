package org.settingsplus.extra;

import android.content.Context;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.media.audiofx.DynamicsProcessing;
import android.os.Build;
import android.util.Log;

/**
 * One Android DynamicsProcessing effect on the global output mix (session 0), shared by fine volume
 * (input gain) and the equalizer (5-band pre-EQ). Android 9+ only. It is released as soon as neither
 * feature needs it, and never used while the sound goes to an external device (HDMI ARC, Bluetooth,
 * USB, headphones): those have their own volume and processing.
 */
public final class SharedDsp {
    private SharedDsp() { }

    static final String TAG = "SettingsPlus.dsp";
    /** Band centres of the equalizer, in Hz. */
    public static final float[] CENTRES = {60f, 230f, 910f, 3600f, 14000f};
    /** Upper edge of each band (geometric middle between centres; last = 20 kHz). */
    static final float[] CUTOFFS = {117f, 457f, 1810f, 7100f, 20000f};

    private static DynamicsProcessing dsp;
    private static float inputGainDb;
    private static final float[] eqDb = new float[CENTRES.length];
    private static boolean fineActive, eqActive;

    public static boolean supported() { return Build.VERSION.SDK_INT >= 28; }

    /** True when the sound plays on the projector's own speakers only. */
    public static boolean internalRoute(Context c) {
        if (Build.VERSION.SDK_INT < 23) return false;
        AudioManager am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
        for (AudioDeviceInfo d : am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)) {
            if (isExternal(d.getType())) return false;
        }
        return true;
    }

    /** Output types with their own volume/processing (values from AudioDeviceInfo). */
    static boolean isExternal(int type) {
        switch (type) {
            case 3: case 4:          // wired headset / headphones
            case 5: case 6: case 19: // line analog / digital, aux line
            case 7: case 8: case 26: case 27: case 30: // Bluetooth SCO / A2DP / LE audio
            case 10: case 29:        // HDMI ARC / eARC
            case 11: case 12: case 22: // USB device / accessory / headset
                return true;
            default:
                return false;
        }
    }

    /** Fine volume part: attenuation in dB (0 or negative). Returns false if the effect is unavailable. */
    public static synchronized boolean setInputGain(Context c, boolean active, float db) {
        fineActive = active; inputGainDb = active ? db : 0f;
        return apply();
    }

    /** Equalizer part: gains in dB for the 5 bands. Returns false if the effect is unavailable. */
    public static synchronized boolean setEq(Context c, boolean active, int[] db) {
        eqActive = active;
        for (int i = 0; i < eqDb.length; i++) eqDb[i] = active && db != null && i < db.length ? db[i] : 0f;
        return apply();
    }

    public static synchronized boolean ready() { return dsp != null; }

    private static boolean apply() {
        if (!supported()) return false;
        if (!fineActive && !eqActive) { release(); return true; }
        try {
            if (dsp == null) dsp = create();
            dsp.setInputGainAllChannelsTo(inputGainDb);
            for (int ch = 0; ch < dsp.getChannelCount(); ch++) {
                DynamicsProcessing.Eq eq = dsp.getPreEqByChannelIndex(ch);
                for (int b = 0; b < eq.getBandCount() && b < eqDb.length; b++) {
                    DynamicsProcessing.EqBand band = eq.getBand(b);
                    band.setGain(eqDb[b]);
                    eq.setBand(b, band);
                }
                eq.setEnabled(eqActive);
                dsp.setPreEqByChannelIndex(ch, eq);
            }
            dsp.setEnabled(true);
            return true;
        } catch (Throwable t) {
            Log.w(TAG, "DSP unavailable: " + t);
            release();
            return false;
        }
    }

    private static DynamicsProcessing create() {
        DynamicsProcessing.Config cfg = new DynamicsProcessing.Config.Builder(
            DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION, 2,
            true, CENTRES.length, false, 0, false, 0, false).build();
        for (int ch = 0; ch < 2; ch++) {
            DynamicsProcessing.Eq eq = cfg.getPreEqByChannelIndex(ch);
            for (int b = 0; b < CENTRES.length; b++) eq.setBand(b, new DynamicsProcessing.EqBand(true, CUTOFFS[b], 0f));
            cfg.setPreEqByChannelIndex(ch, eq);
        }
        DynamicsProcessing d = new DynamicsProcessing(0, 0, cfg);
        Log.i(TAG, "created on session 0, control=" + d.hasControl());
        return d;
    }

    private static void release() {
        if (dsp != null) {
            try { dsp.setEnabled(false); dsp.release(); } catch (Throwable ignored) { }
            dsp = null;
        }
    }
}
