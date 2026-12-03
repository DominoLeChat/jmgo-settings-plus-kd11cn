package org.settingsplus.extra;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.SharedPreferences;
import android.os.IBinder;
import android.os.Parcel;
import android.util.Log;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * Two options of the projector's Dolby MS12 audio service that the original app does not show:
 * dynamic range control at full strength ("Dolby night mode") and dialogue enhancement. The values the
 * service had before are saved first and written back when the option is turned off or the sound leaves
 * the projector's speakers. Every call blocks: use a worker thread.
 */
public final class DolbyAudio {
    private DolbyAudio() { }

    static final String TAG = "SettingsPlus";
    static final String PACKAGE = "com.dolby.android.audio.service";
    static final String DESCRIPTOR = "com.dolby.android.audio.service.IDolbyAudioService";

    static final int TX_SET_DIALOGUE_ALL = 0xb, TX_IS_SUPPORTED = 0x4d;
    static final int FEATURE_DIALOGUE_ALL = 0x19;
    /** Dynamic range control, stereo then multichannel: mode, boost, cut. */
    static final int[] DRC_READ = {0x12, 0x24, 0x27, 0x16, 0x18, 0x1b};
    static final int[] DRC_WRITE = {0x11, 0x23, 0x26, 0x15, 0x17, 0x1a};
    /** Strength ranges of boost/cut (stereo boost, stereo cut, multi boost, multi cut); each must include 0-100. */
    static final int[] DRC_RANGES = {0x25, 0x28, 0x19, 0x1c};
    /** Night: mode 1 (RF), boost and cut at 100 on both. */
    static final int[] DRC_NIGHT = {1, 100, 100, 1, 100, 100};
    /** Strengths first, then modes. */
    static final int[] WRITE_ORDER = {1, 2, 4, 5, 0, 3};
    static final int DIALOGUE_ON = 8, DIALOGUE_OFF = 0;

    static final String PREFS = "dolby", KEY_NIGHT = "night", KEY_DIALOGUE = "dialogue", KEY_BASELINE = "drc_baseline";

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE); }
    public static boolean nightWanted(Context c) { return prefs(c).getBoolean(KEY_NIGHT, false); }
    public static boolean dialogueWanted(Context c) { return prefs(c).getBoolean(KEY_DIALOGUE, false); }

    interface Job<T> { T run(IBinder b) throws Exception; }

    /** Binds the Dolby service, runs {@code job} on a worker thread, unbinds. Null if unreachable. */
    static <T> T with(Context c, final Job<T> job) {
        final CountDownLatch done = new CountDownLatch(1);
        final Object[] out = {null};
        ServiceConnection conn = new ServiceConnection() {
            public void onServiceConnected(ComponentName n, final IBinder b) {
                new Thread(new Runnable() { public void run() {
                    try { out[0] = job.run(b); } catch (Exception e) { Log.w(TAG, "dolby: " + e); }
                    finally { done.countDown(); }
                } }, "dolby").start();
            }
            public void onServiceDisconnected(ComponentName n) { done.countDown(); }
        };
        Intent i = new Intent(DESCRIPTOR).setPackage(PACKAGE);
        try {
            if (!c.bindService(i, conn, Context.BIND_AUTO_CREATE)) { Log.i(TAG, "dolby: service not found"); c.unbindService(conn); return null; }
        } catch (RuntimeException e) { Log.w(TAG, "dolby: bind: " + e); return null; }
        try { done.await(5, TimeUnit.SECONDS); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        try { c.unbindService(conn); } catch (RuntimeException ignored) { }
        @SuppressWarnings("unchecked") T t = (T) out[0];
        return t;
    }

    static int callInt(IBinder b, int code, Integer arg) throws Exception {
        Parcel d = Parcel.obtain(), r = Parcel.obtain();
        try {
            d.writeInterfaceToken(DESCRIPTOR);
            if (arg != null) d.writeInt(arg);
            if (!b.transact(code, d, r, 0)) throw new IllegalStateException("transaction " + code + " not supported");
            r.readException();
            return r.readInt();
        } finally { d.recycle(); r.recycle(); }
    }

    static int[] callArray(IBinder b, int code) throws Exception {
        Parcel d = Parcel.obtain(), r = Parcel.obtain();
        try {
            d.writeInterfaceToken(DESCRIPTOR);
            if (!b.transact(code, d, r, 0)) throw new IllegalStateException("transaction " + code + " not supported");
            r.readException();
            return r.createIntArray();
        } finally { d.recycle(); r.recycle(); }
    }

    static int[] readDrc(IBinder b) throws Exception {
        int[] v = new int[DRC_READ.length];
        for (int i = 0; i < v.length; i++) v[i] = callInt(b, DRC_READ[i], null);
        return v;
    }

    static void writeDrc(IBinder b, int[] v) throws Exception {
        for (int i : WRITE_ORDER) {
            int rc = callInt(b, DRC_WRITE[i], v[i]);
            if (rc != 0) throw new IllegalStateException("drc write " + i + " rc=" + rc);
        }
        if (!java.util.Arrays.equals(readDrc(b), v)) throw new IllegalStateException("drc readback mismatch");
    }

    /** True if every strength range includes 0..100. */
    static boolean rangesOk(int[][] ranges) {
        for (int[] r : ranges) if (r == null || r.length != 2 || r[0] < 0 || r[0] > 100 || r[1] < 100) return false;
        return true;
    }

    static String encode(int[] v) {
        StringBuilder s = new StringBuilder();
        for (int i = 0; i < v.length; i++) { if (i > 0) s.append(','); s.append(v[i]); }
        return s.toString();
    }

    static int[] decode(String s) {
        if (s == null) return null;
        String[] p = s.split(",");
        if (p.length != DRC_READ.length) return null;
        int[] v = new int[p.length];
        try { for (int i = 0; i < p.length; i++) v[i] = Integer.parseInt(p[i].trim()); } catch (NumberFormatException e) { return null; }
        return v;
    }

    /** Applies or removes night DRC. Returns true on success. */
    static boolean setNight(final Context c, final boolean on) {
        Boolean ok = with(c, new Job<Boolean>() { public Boolean run(IBinder b) throws Exception {
            SharedPreferences p = prefs(c);
            int[] saved = decode(p.getString(KEY_BASELINE, null));
            if (on) {
                int[] now = readDrc(b);
                if (java.util.Arrays.equals(now, DRC_NIGHT) && saved != null) return true;
                int[][] ranges = new int[DRC_RANGES.length][];
                for (int i = 0; i < ranges.length; i++) ranges[i] = callArray(b, DRC_RANGES[i]);
                if (!rangesOk(ranges)) { Log.w(TAG, "dolby: unexpected DRC ranges"); return false; }
                if (saved == null) {
                    if (!p.edit().putString(KEY_BASELINE, encode(now)).commit()) return false;
                    saved = now;
                }
                try { writeDrc(b, DRC_NIGHT); return true; }
                catch (Exception e) { Log.w(TAG, "dolby: night refused, restoring: " + e); writeDrc(b, saved); return false; }
            }
            if (saved == null) return true;
            writeDrc(b, saved);
            p.edit().remove(KEY_BASELINE).commit();
            return true;
        } });
        return ok != null && ok;
    }

    static boolean setDialogue(Context c, final boolean on) {
        Boolean ok = with(c, new Job<Boolean>() { public Boolean run(IBinder b) throws Exception {
            if (callInt(b, TX_IS_SUPPORTED, FEATURE_DIALOGUE_ALL) == 0) { Log.i(TAG, "dolby: dialogue enhancement not supported"); return false; }
            return callInt(b, TX_SET_DIALOGUE_ALL, on ? DIALOGUE_ON : DIALOGUE_OFF) == 0;
        } });
        return ok != null && ok;
    }

    /** Matches the service to the saved choices and the current output. Blocking. */
    public static void apply(Context c) {
        boolean speakers = SharedDsp.internalRoute(c);
        SharedPreferences p = prefs(c);
        if (nightWanted(c) || p.contains(KEY_BASELINE)) setNight(c, nightWanted(c) && speakers);
        if (dialogueWanted(c)) setDialogue(c, speakers);
    }

    public static boolean writeNight(Context c, boolean on) {
        prefs(c).edit().putBoolean(KEY_NIGHT, on).apply();
        return setNight(c, on);
    }

    public static boolean writeDialogue(Context c, boolean on) {
        boolean was = dialogueWanted(c);
        prefs(c).edit().putBoolean(KEY_DIALOGUE, on).apply();
        return (!on && !was) || setDialogue(c, on);
    }
}
