package org.settingsplus.extra;

import android.content.Context;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.media.audiofx.DynamicsProcessing;
import android.os.Build;
import android.util.Log;

/**
 * One Android DynamicsProcessing effect on the global output mix (session 0), shared by fine volume
 * (input gain), the equalizer (5-band pre-EQ) and night mode (3-band compressor, dialogue post-EQ and a
 * limiter; these stages are only created while night mode is on). Android 9+ only. It is released as soon as neither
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
    private static boolean fineActive, eqActive, nightActive, dialogue, withDynamics;

    /** Night mode: 3 bands split at 250 Hz and 4 kHz. Per band: ratio, threshold (dB), make-up gain (dB). */
    static final float[] NIGHT_CUTOFFS = {250f, 4000f, 20000f};
    static final float[] NIGHT_RATIO = {3.0f, 2.5f, 2.0f}, NIGHT_THRESHOLD = {-26f, -22f, -20f}, NIGHT_MAKEUP = {2f, 4f, 2f};
    /** "Clearer dialogue": post-EQ gains for the same three bands. */
    static final float[] DIALOGUE_DB = {-2f, 3f, 0f};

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

    /** Night mode part. Returns false if the effect is unavailable. */
    public static synchronized boolean setNight(Context c, boolean active, boolean clearDialogue) {
        nightActive = active; dialogue = active && clearDialogue;
        return apply();
    }

    public static synchronized boolean ready() { return dsp != null; }

    private static boolean apply() {
        if (!supported()) return false;
        if (!fineActive && !eqActive && !nightActive) { release(); return true; }
        try {
            if (dsp != null && withDynamics != nightActive) release();   // stages are fixed when the effect is created
            if (dsp == null) { dsp = create(nightActive); withDynamics = nightActive; }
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
            if (withDynamics) {
                for (int ch = 0; ch < dsp.getChannelCount(); ch++) {
                    DynamicsProcessing.Mbc mbc = dsp.getMbcByChannelIndex(ch);
                    mbc.setEnabled(nightActive);
                    dsp.setMbcByChannelIndex(ch, mbc);
                    DynamicsProcessing.Eq post = dsp.getPostEqByChannelIndex(ch);
                    for (int b = 0; b < post.getBandCount() && b < DIALOGUE_DB.length; b++) {
                        DynamicsProcessing.EqBand band = post.getBand(b);
                        band.setGain(dialogue ? DIALOGUE_DB[b] : 0f);
                        post.setBand(b, band);
                    }
                    post.setEnabled(dialogue);
                    dsp.setPostEqByChannelIndex(ch, post);
                    DynamicsProcessing.Limiter lim = dsp.getLimiterByChannelIndex(ch);
                    lim.setEnabled(nightActive);
                    dsp.setLimiterByChannelIndex(ch, lim);
                }
            }
            dsp.setEnabled(true);
            return true;
        } catch (Throwable t) {
            Log.w(TAG, "DSP unavailable: " + t);
            release();
            return false;
        }
    }

    private static DynamicsProcessing create(boolean dynamics) {
        int n = NIGHT_CUTOFFS.length;
        DynamicsProcessing.Config cfg = new DynamicsProcessing.Config.Builder(
            DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION, 2,
            true, CENTRES.length, dynamics, dynamics ? n : 0, dynamics, dynamics ? n : 0, dynamics).build();
        for (int ch = 0; ch < 2; ch++) {
            DynamicsProcessing.Eq eq = cfg.getPreEqByChannelIndex(ch);
            for (int b = 0; b < CENTRES.length; b++) eq.setBand(b, new DynamicsProcessing.EqBand(true, CUTOFFS[b], 0f));
            cfg.setPreEqByChannelIndex(ch, eq);
            if (!dynamics) continue;
            DynamicsProcessing.Mbc mbc = cfg.getMbcByChannelIndex(ch);
            for (int b = 0; b < n; b++) {
                // enabled, cutoff, attack ms, release ms, ratio, threshold, knee, noise gate, expander ratio, pre-gain, post-gain
                mbc.setBand(b, new DynamicsProcessing.MbcBand(true, NIGHT_CUTOFFS[b], 15f, 250f, NIGHT_RATIO[b], NIGHT_THRESHOLD[b],
                    6f, -90f, 1f, 0f, NIGHT_MAKEUP[b]));
            }
            cfg.setMbcByChannelIndex(ch, mbc);
            DynamicsProcessing.Eq post = cfg.getPostEqByChannelIndex(ch);
            for (int b = 0; b < n; b++) post.setBand(b, new DynamicsProcessing.EqBand(true, NIGHT_CUTOFFS[b], 0f));
            cfg.setPostEqByChannelIndex(ch, post);
            // in use, enabled, link group, attack ms, release ms, ratio, threshold dB, post-gain dB
            cfg.setLimiterByChannelIndex(ch, new DynamicsProcessing.Limiter(true, true, 0, 1f, 60f, 10f, -3f, 0f));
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
