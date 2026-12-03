package org.settingsplus.hw;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.IBinder;
import android.os.Parcel;
import android.util.Log;
import java.lang.reflect.Method;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * The projector's own system service (com.jmgo.systemapi, interface ISettings), which runs as the system
 * user. Settings+ uses a handful of its calls: run a command, copy/delete/measure a file, choose the
 * keyboard. See docs/DEVICE_INTERFACE.md. Every call blocks (up to a few seconds): use a worker thread.
 */
public final class SystemApi {
    private SystemApi() { }

    static final String TAG = "SettingsPlus";
    public static final String PACKAGE = "com.jmgo.systemapi", SERVICE = "com.jmgo.systemapi.SettingService";
    static final String DESCRIPTOR = "com.jmgo.systemapi.ISettings";
    static final int TX_SET_INPUT_METHOD = 9, TX_EXEC_COMMAND = 10, TX_DEL_FILE = 0x10, TX_COPY_FILE = 0x11, TX_GET_FILE_SIZE = 0x1a;

    /** One transaction on the service; {@code result} reads the reply. Returns false if unreachable or refused. */
    private interface Call { void write(Parcel data); Object read(Parcel reply); }

    private static Object call(Context c, final int code, final Call call) {
        final CountDownLatch done = new CountDownLatch(1);
        final Object[] out = {null};
        ServiceConnection conn = new ServiceConnection() {
            public void onServiceConnected(ComponentName n, final IBinder b) {
                new Thread(new Runnable() { public void run() {
                    Parcel data = Parcel.obtain(), reply = Parcel.obtain();
                    try {
                        data.writeInterfaceToken(DESCRIPTOR);
                        call.write(data);
                        if (b.transact(code, data, reply, 0)) {
                            reply.readException();
                            Object r = call.read(reply);
                            out[0] = r == null ? Boolean.TRUE : r;
                        }
                    } catch (Exception e) {
                        Log.w(TAG, "system service call " + code + " refused: " + e);
                    } finally { data.recycle(); reply.recycle(); done.countDown(); }
                } }, "systemapi").start();
            }
            public void onServiceDisconnected(ComponentName n) { done.countDown(); }
        };
        Intent i = new Intent().setClassName(PACKAGE, SERVICE);
        try {
            if (!c.bindService(i, conn, Context.BIND_AUTO_CREATE)) { Log.w(TAG, "system service not found"); c.unbindService(conn); return null; }
        } catch (RuntimeException e) { Log.w(TAG, "system service bind: " + e); return null; }
        try { done.await(5, TimeUnit.SECONDS); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        try { c.unbindService(conn); } catch (RuntimeException ignored) { }
        return out[0];
    }

    /** Runs a command line as the system user (no shell: no pipes or redirections). */
    public static boolean exec(Context c, final String command) {
        return call(c, TX_EXEC_COMMAND, new Call() {
            public void write(Parcel d) { d.writeString(command); }
            public Object read(Parcel r) { return null; }
        }) != null;
    }

    public static boolean copyFile(Context c, final String from, final String to) {
        Object r = call(c, TX_COPY_FILE, new Call() {
            public void write(Parcel d) { d.writeString(from); d.writeString(to); }
            public Object read(Parcel r) { return r.readInt(); }
        });
        return r instanceof Integer && (Integer) r != 0;
    }

    public static boolean deleteFile(Context c, final String path) {
        Object r = call(c, TX_DEL_FILE, new Call() {
            public void write(Parcel d) { d.writeString(path); }
            public Object read(Parcel r) { return r.readInt(); }
        });
        return r instanceof Integer && (Integer) r != 0;
    }

    /** Size of a file only the system can see; -1 if unknown. */
    public static long fileSize(Context c, final String path) {
        Object r = call(c, TX_GET_FILE_SIZE, new Call() {
            public void write(Parcel d) { d.writeString(path); }
            public Object read(Parcel r) { return r.readLong(); }
        });
        return r instanceof Long ? (Long) r : -1;
    }

    /** Makes {@code id} (package/.Service) the current keyboard. */
    public static boolean setInputMethod(Context c, final String id) {
        return call(c, TX_SET_INPUT_METHOD, new Call() {
            public void write(Parcel d) { d.writeString(id); }
            public Object read(Parcel r) { return null; }
        }) != null;
    }

    // ------------------------------------------------------------------ system properties

    /** Reads a system property ("" if unset or unreadable). */
    public static String prop(String name) {
        try {
            Method m = Class.forName("android.os.SystemProperties").getMethod("get", String.class, String.class);
            Object v = m.invoke(null, name, "");
            return v == null ? "" : v.toString();
        } catch (Throwable t) { return ""; }
    }

    /** True if {@code value} is a safe property value for a command line. */
    static boolean safe(String s) { return s != null && s.matches("[A-Za-z0-9._-]{1,92}"); }

    /**
     * Sets a system property and reads it back. Tries the app itself first (allowed for some vendor
     * properties), then the system service. Returns true only if the value reads back.
     */
    public static boolean setProp(Context c, String name, String value) {
        if (!safe(name) || !safe(value)) return false;
        if (value.equals(prop(name))) return true;
        try {
            Method m = Class.forName("android.os.SystemProperties").getMethod("set", String.class, String.class);
            m.invoke(null, name, value);
        } catch (Throwable t) { Log.i(TAG, "setprop " + name + " by the app refused, using the system service"); }
        if (value.equals(prop(name))) return true;
        exec(c, "/system/bin/setprop " + name + " " + value);
        boolean ok = value.equals(prop(name));
        if (!ok) Log.w(TAG, "setprop " + name + "=" + value + " not confirmed");
        return ok;
    }
}
