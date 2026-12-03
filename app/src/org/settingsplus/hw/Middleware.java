package org.settingsplus.hw;

import android.os.IBinder;
import android.os.Parcel;
import android.os.RemoteException;
import android.util.Log;
import java.lang.reflect.Method;

/**
 * Minimal client for the projector's own system service ("jmgomiddle-01").
 *
 * <p>The firmware exposes its picture, DLP and HDMI settings through one Binder service with a few
 * sub-services. Each sub-service is a key/value store: {@code set(key, value)} / {@code get(key)}.
 * This class talks to it with plain {@link Parcel} transactions, so the app ships no vendor code: the
 * only things it needs are the service name, the interface names and the transaction numbers, which
 * are interoperability facts documented in {@code docs/DEVICE_INTERFACE.md}.
 *
 * <p>Access: the firmware's SELinux policy lets ordinary apps look up this service only from the
 * {@code untrusted_app_27} (targetSdk 26-28) and {@code untrusted_app} (targetSdk 34+) domains. The
 * app therefore targets SDK 28. All calls are synchronous and must not run on the UI thread for long
 * operations (each call is a few milliseconds).
 */
public final class Middleware {
    private static final String TAG = "SettingsPlusHw";
    static final String SERVICE = "jmgomiddle-01";
    static final String D_SYSTEM = "com.jmgo.middleware.service.IJmGOSystemService";
    static final String D_TV = "com.jmgo.middleware.tv.IJmGOTvSettingService";
    static final String D_DLP = "com.jmgo.middleware.dlp.IJmGODlpManagerService";
    static final String D_INPUT = "com.jmgo.middleware.tv.IJmGOTvInputSrcService";

    // IJmGOSystemService: returns the sub-service binders
    private static final int SYS_TV = 1, SYS_INPUT = 3, SYS_DLP = 5;
    // IJmGOTvSettingService
    private static final int TV_SET = 1, TV_GET = 2, TV_SET_STRING = 3, TV_GET_STRING = 4;
    // IJmGODlpManagerService
    private static final int DLP_SET = 1, DLP_GET = 2, DLP_GET_STRING = 4, DLP_GET_ARRAY = 6;
    // IJmGOTvInputSrcService
    private static final int IN_GET_RESOLUTION = 1, IN_GET_FRAME_RATE = 7, IN_SET_ALLM = 0xb, IN_GET_ALLM = 0xc,
        IN_SET_VRR = 0xd, IN_GET_VRR = 0xe, IN_SIGNAL_LOCKED = 0xf;

    /** Returned by the int getters when the value could not be read. */
    public static final int UNAVAILABLE = Integer.MIN_VALUE;

    private static Middleware instance;
    private IBinder system, tv, dlp, input;

    public static synchronized Middleware get() {
        if (instance == null) instance = new Middleware();
        return instance;
    }

    private Middleware() { }

    // ------------------------------------------------------------------ connection

    private static IBinder lookup(String name) {
        try {
            Class<?> sm = Class.forName("android.os.ServiceManager");
            Method m = sm.getMethod("getService", String.class);
            return (IBinder) m.invoke(null, name);
        } catch (Throwable t) {
            Log.w(TAG, "ServiceManager lookup failed: " + t);
            return null;
        }
    }

    private synchronized IBinder systemBinder() {
        if (system == null || !system.isBinderAlive()) {
            system = lookup(SERVICE);
            tv = dlp = input = null;
        }
        return system;
    }

    private synchronized IBinder sub(int which) throws RemoteException {
        IBinder cached = which == SYS_TV ? tv : which == SYS_DLP ? dlp : input;
        if (cached != null && cached.isBinderAlive()) return cached;
        IBinder sys = systemBinder();
        if (sys == null) throw new RemoteException("service " + SERVICE + " not found");
        Parcel d = Parcel.obtain(), r = Parcel.obtain();
        try {
            d.writeInterfaceToken(D_SYSTEM);
            sys.transact(which, d, r, 0);
            r.readException();
            IBinder b = r.readStrongBinder();
            if (b == null) throw new RemoteException("sub-service " + which + " is null");
            if (which == SYS_TV) tv = b; else if (which == SYS_DLP) dlp = b; else input = b;
            return b;
        } finally { d.recycle(); r.recycle(); }
    }

    /** True when the projector service answers. */
    public boolean available() {
        try { sub(SYS_TV); return true; } catch (Throwable t) { return false; }
    }

    private synchronized void reset() { system = tv = dlp = input = null; }

    private interface Call<T> { T run(Parcel data, Parcel reply, IBinder b) throws RemoteException; }

    private <T> T call(int which, String descriptor, int code, Call<T> c, T fallback, String what) {
        for (int attempt = 0; attempt < 2; attempt++) {
            Parcel d = Parcel.obtain(), r = Parcel.obtain();
            try {
                IBinder b = sub(which);
                d.writeInterfaceToken(descriptor);
                return c.run(d, r, b);
            } catch (android.os.DeadObjectException e) {
                reset();
            } catch (Throwable t) {
                Log.w(TAG, what + " failed: " + t);
                return fallback;
            } finally { d.recycle(); r.recycle(); }
        }
        return fallback;
    }

    // ------------------------------------------------------------------ TV settings (picture, sound, HDMI)

    /** Reads TV setting {@code getKey} with the service's default argument (-1). */
    public int tvGet(int getKey) { return tvGet(getKey, -1); }

    /**
     * Reads TV setting {@code getKey}. {@code arg} is the second argument of the service call: the stock
     * app passes 0 for the basic picture levels, 1 for a few variants (e.g. MPEG noise reduction), -1 otherwise.
     */
    public int tvGet(final int getKey, final int arg) {
        return call(SYS_TV, D_TV, TV_GET, new Call<Integer>() {
            public Integer run(Parcel d, Parcel r, IBinder b) throws RemoteException {
                d.writeInt(getKey); d.writeInt(arg);
                b.transact(TV_GET, d, r, 0); r.readException();
                return r.readInt();
            }
        }, UNAVAILABLE, "tvGet 0x" + Integer.toHexString(getKey));
    }

    /** Writes TV setting {@code setKey}. {@code extra} is the third argument of the service call (usually 0 or -1). */
    public boolean tvSet(final int setKey, final int value, final int extra) {
        Boolean ok = call(SYS_TV, D_TV, TV_SET, new Call<Boolean>() {
            public Boolean run(Parcel d, Parcel r, IBinder b) throws RemoteException {
                d.writeInt(setKey); d.writeInt(value); d.writeInt(extra);
                b.transact(TV_SET, d, r, 0); r.readException();
                return r.readInt() != 0;
            }
        }, Boolean.FALSE, "tvSet 0x" + Integer.toHexString(setKey));
        Log.i(TAG, "tvSet 0x" + Integer.toHexString(setKey) + "=" + value + " -> " + ok);
        return ok;
    }

    public String tvGetString(final int key) {
        return call(SYS_TV, D_TV, TV_GET_STRING, new Call<String>() {
            public String run(Parcel d, Parcel r, IBinder b) throws RemoteException {
                d.writeInt(key);
                b.transact(TV_GET_STRING, d, r, 0); r.readException();
                return r.readString();
            }
        }, null, "tvGetString 0x" + Integer.toHexString(key));
    }

    public int tvSetString(final int key, final String value) {
        int res = call(SYS_TV, D_TV, TV_SET_STRING, new Call<Integer>() {
            public Integer run(Parcel d, Parcel r, IBinder b) throws RemoteException {
                d.writeInt(key); d.writeString(value);
                b.transact(TV_SET_STRING, d, r, 0); r.readException();
                return r.readInt();
            }
        }, UNAVAILABLE, "tvSetString 0x" + Integer.toHexString(key));
        Log.i(TAG, "tvSetString 0x" + Integer.toHexString(key) + "=" + value + " -> " + res);
        return res;
    }

    // ------------------------------------------------------------------ DLP (light engine, iris, motion)

    public int dlpGet(final int key) {
        return call(SYS_DLP, D_DLP, DLP_GET, new Call<Integer>() {
            public Integer run(Parcel d, Parcel r, IBinder b) throws RemoteException {
                d.writeInt(key);
                b.transact(DLP_GET, d, r, 0); r.readException();
                return r.readInt();
            }
        }, UNAVAILABLE, "dlpGet 0x" + Integer.toHexString(key));
    }

    public int dlpSet(final int key, final int value) {
        int res = call(SYS_DLP, D_DLP, DLP_SET, new Call<Integer>() {
            public Integer run(Parcel d, Parcel r, IBinder b) throws RemoteException {
                d.writeInt(key); d.writeInt(value);
                b.transact(DLP_SET, d, r, 0); r.readException();
                return r.readInt();
            }
        }, UNAVAILABLE, "dlpSet 0x" + Integer.toHexString(key));
        Log.i(TAG, "dlpSet 0x" + Integer.toHexString(key) + "=" + value + " -> " + res);
        return res;
    }

    public String dlpGetString(final int key) {
        return call(SYS_DLP, D_DLP, DLP_GET_STRING, new Call<String>() {
            public String run(Parcel d, Parcel r, IBinder b) throws RemoteException {
                d.writeInt(key);
                b.transact(DLP_GET_STRING, d, r, 0); r.readException();
                return r.readString();
            }
        }, null, "dlpGetString 0x" + Integer.toHexString(key));
    }

    public int[] dlpGetArray(final int key) {
        return call(SYS_DLP, D_DLP, DLP_GET_ARRAY, new Call<int[]>() {
            public int[] run(Parcel d, Parcel r, IBinder b) throws RemoteException {
                d.writeInt(key);
                b.transact(DLP_GET_ARRAY, d, r, 0); r.readException();
                return r.createIntArray();
            }
        }, null, "dlpGetArray 0x" + Integer.toHexString(key));
    }

    // ------------------------------------------------------------------ HDMI input (VRR, ALLM, signal)

    private int inputInt(final int code, final boolean hasArg, final int arg, String what) {
        return call(SYS_INPUT, D_INPUT, code, new Call<Integer>() {
            public Integer run(Parcel d, Parcel r, IBinder b) throws RemoteException {
                if (hasArg) d.writeInt(arg);
                b.transact(code, d, r, 0); r.readException();
                return r.readInt();
            }
        }, UNAVAILABLE, what);
    }

    public int getVrr() { return inputInt(IN_GET_VRR, false, 0, "getVrr"); }
    public int setVrr(int on) { Log.i(TAG, "setVrr " + on); return inputInt(IN_SET_VRR, true, on, "setVrr"); }
    public int getAllm() { return inputInt(IN_GET_ALLM, false, 0, "getAllm"); }
    public int setAllm(int on) { Log.i(TAG, "setAllm " + on); return inputInt(IN_SET_ALLM, true, on, "setAllm"); }
    public int getInputFrameRate() { return inputInt(IN_GET_FRAME_RATE, false, 0, "getInputFrameRate"); }
    public boolean isSignalLocked() { return inputInt(IN_SIGNAL_LOCKED, false, 0, "isSignalLocked") == 1; }

    public String getInputResolution() {
        return call(SYS_INPUT, D_INPUT, IN_GET_RESOLUTION, new Call<String>() {
            public String run(Parcel d, Parcel r, IBinder b) throws RemoteException {
                b.transact(IN_GET_RESOLUTION, d, r, 0); r.readException();
                return r.readString();
            }
        }, null, "getInputResolution");
    }
}
