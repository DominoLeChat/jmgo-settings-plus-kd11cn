package org.settingsplus.mouse;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.net.LocalSocket;
import android.net.LocalSocketAddress;
import android.os.IBinder;
import android.os.Parcel;
import android.os.SystemClock;
import android.util.Log;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * Client of the native helper (app/native/mouse_helper.c) that gives the air mouse a real system mouse
 * pointer. The helper ships in the APK as lib/arm64-v8a/libsettingsplus_mouse.so; the projector's own
 * system service (com.jmgo.systemapi, ISettings.execCommand) starts it, and it only accepts this app.
 * Every call here blocks: use it from a worker thread.
 */
final class MouseHelper {
    static final String TAG = RemoteLink.TAG;
    static final String LIB = "libsettingsplus_mouse.so", SOCKET = "settingsplus_mouse_v1";
    static final String OEM_PACKAGE = "com.jmgo.systemapi", OEM_SERVICE = "com.jmgo.systemapi.SettingService";
    static final String OEM_DESCRIPTOR = "com.jmgo.systemapi.ISettings";
    static final int TX_EXEC_COMMAND = 10;
    static final int SYSTEM_UID = 1000, SHELL_UID = 2000;

    private final LocalSocket socket;
    private final OutputStream out;
    private final byte[] buf = new byte[5];

    private MouseHelper(LocalSocket s, OutputStream o) { socket = s; out = o; }

    /** Starts the helper and connects to it; null if this projector cannot (the overlay pointer is used then). */
    static MouseHelper open(Context c) {
        MouseHelper h = connect();
        if (h != null) return h;
        String exe = executable(c);
        if (exe == null) { Log.i(TAG, "helper: not in this build"); return null; }
        if (!launch(c, exe + " --allow-uid " + android.os.Process.myUid())) return null;
        long end = SystemClock.uptimeMillis() + 3000;
        while (SystemClock.uptimeMillis() < end) {
            h = connect();
            if (h != null) return h;
            SystemClock.sleep(100);
        }
        Log.w(TAG, "helper: started but not reachable");
        return null;
    }

    static String executable(Context c) {
        File f = new File(c.getApplicationInfo().nativeLibraryDir, LIB);
        String p = f.getAbsolutePath();
        return f.isFile() && p.matches("/[A-Za-z0-9._/=~+-]+") ? p : null;
    }

    /** Asks the projector's system service to run {@code command}. */
    static boolean launch(Context c, final String command) {
        final CountDownLatch done = new CountDownLatch(1);
        final boolean[] ok = {false};
        ServiceConnection conn = new ServiceConnection() {
            public void onServiceConnected(ComponentName n, final IBinder b) {
                new Thread(new Runnable() { public void run() {
                    Parcel data = Parcel.obtain(), reply = Parcel.obtain();
                    try {
                        data.writeInterfaceToken(OEM_DESCRIPTOR);
                        data.writeString(command);
                        b.transact(TX_EXEC_COMMAND, data, reply, 0);
                        reply.readException();
                        ok[0] = true;
                    } catch (Exception e) {
                        Log.w(TAG, "helper: system service refused: " + e);
                    } finally { data.recycle(); reply.recycle(); done.countDown(); }
                } }, "mouse-helper-start").start();
            }
            public void onServiceDisconnected(ComponentName n) { done.countDown(); }
        };
        Intent i = new Intent().setClassName(OEM_PACKAGE, OEM_SERVICE);
        try {
            if (!c.bindService(i, conn, Context.BIND_AUTO_CREATE)) { Log.w(TAG, "helper: system service not found"); c.unbindService(conn); return false; }
        } catch (RuntimeException e) { Log.w(TAG, "helper: bind: " + e); return false; }
        try { done.await(5, TimeUnit.SECONDS); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        try { c.unbindService(conn); } catch (RuntimeException ignored) { }
        return ok[0];
    }

    private static MouseHelper connect() {
        LocalSocket s = new LocalSocket();
        try {
            s.connect(new LocalSocketAddress(SOCKET, LocalSocketAddress.Namespace.ABSTRACT));
            int uid = s.getPeerCredentials().getUid();
            if (uid != SYSTEM_UID && uid != SHELL_UID) throw new IOException("unexpected helper uid " + uid);
            s.setSoTimeout(2000);
            InputStream in = s.getInputStream();
            int ack = in.read();
            if (ack != 'K') throw new IOException(ack == 'E' ? "helper cannot create the mouse" : "no answer from helper");
            s.setSoTimeout(0);
            Log.i(TAG, "helper: connected");
            return new MouseHelper(s, s.getOutputStream());
        } catch (IOException e) {
            if (!(e.getMessage() != null && e.getMessage().contains("refused"))) Log.i(TAG, "helper: " + e.getMessage());
            try { s.close(); } catch (IOException ignored) { }
            return null;
        }
    }

    private synchronized boolean send(char type, int a, int b) {
        a = Math.max(-32768, Math.min(32767, a)); b = Math.max(-32768, Math.min(32767, b));
        buf[0] = (byte) type; buf[1] = (byte) a; buf[2] = (byte) (a >> 8); buf[3] = (byte) b; buf[4] = (byte) (b >> 8);
        try { out.write(buf); out.flush(); return true; } catch (IOException e) { Log.w(TAG, "helper lost: " + e.getMessage()); return false; }
    }

    boolean move(int dx, int dy) { return (dx == 0 && dy == 0) || send('M', dx, dy); }
    boolean button(boolean down) { return send('B', 1, down ? 1 : 0); }
    boolean wheel(int notches) { return send('W', notches, 0); }

    void close() {
        send('Q', 0, 0);
        try { socket.close(); } catch (IOException ignored) { }
    }
}
