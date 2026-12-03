package org.settingsplus.extra;

import android.app.Service;
import android.content.Intent;
import android.os.IBinder;
import android.util.Log;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import org.settingsplus.feature.Notifications;

/** Forwards TCP {@link WirelessAdb#PORT} to the local adbd TLS port, byte for byte (TLS stays end to end). */
public final class WirelessAdbService extends Service {
    private volatile ServerSocket server;
    private volatile Thread worker;

    @Override public void onCreate() {
        super.onCreate();
        startForeground(3, Notifications.ongoing(this, "wireless_adb", "Wireless ADB", "ADB on port " + WirelessAdb.PORT));
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (!WirelessAdb.isEnabled(this)) { stopSelf(); return START_NOT_STICKY; }
        if (worker == null || !worker.isAlive()) {
            worker = new Thread(new Runnable() { public void run() { acceptLoop(); } }, "adb-forward");
            worker.setDaemon(true);
            worker.start();
        }
        return START_STICKY;
    }

    @Override public void onDestroy() {
        closeQuietly(server);
        if (worker != null) worker.interrupt();
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent intent) { return null; }

    private void acceptLoop() {
        while (!Thread.currentThread().isInterrupted()) {
            try {
                ServerSocket s = new ServerSocket(WirelessAdb.PORT, 16);
                server = s;
                Log.i(WirelessAdb.TAG, "listening on " + WirelessAdb.PORT);
                while (!Thread.currentThread().isInterrupted()) {
                    final Socket client = s.accept();
                    Thread t = new Thread(new Runnable() { public void run() { serve(client); } }, "adb-client");
                    t.setDaemon(true);
                    t.start();
                }
            } catch (Exception e) {
                if (Thread.currentThread().isInterrupted() || !WirelessAdb.isEnabled(this)) return;
                Log.w(WirelessAdb.TAG, "listener: " + e);
                try { Thread.sleep(5000); } catch (InterruptedException ie) { return; }
            } finally { closeQuietly(server); server = null; }
        }
    }

    private static void serve(final Socket client) {
        Socket adbd = null;
        try {
            int port = tlsPort();
            if (port <= 0) { Log.w(WirelessAdb.TAG, "ADB TLS port unavailable"); return; }
            adbd = new Socket(InetAddress.getByName("127.0.0.1"), port);
            final Socket up = adbd;
            Thread a = new Thread(new Runnable() { public void run() { pump(client, up); } }, "adb-c2s");
            Thread b = new Thread(new Runnable() { public void run() { pump(up, client); } }, "adb-s2c");
            a.setDaemon(true); b.setDaemon(true);
            a.start(); b.start();
            a.join(); b.join();
        } catch (Exception e) {
            Log.i(WirelessAdb.TAG, "client end: " + e);
        } finally { closeQuietly(client); closeQuietly(adbd); }
    }

    private static void pump(Socket from, Socket to) {
        byte[] buf = new byte[16384];
        try {
            InputStream in = from.getInputStream();
            OutputStream out = to.getOutputStream();
            for (int n; (n = in.read(buf)) >= 0; ) { out.write(buf, 0, n); out.flush(); }
        } catch (Exception ignored) {
        } finally {
            try { to.shutdownOutput(); } catch (Exception ignored) { }
        }
    }

    /** The port adbd listens on for wireless debugging (system property service.adb.tls.port), or -1. */
    static int tlsPort() {
        Process p = null;
        try {
            p = new ProcessBuilder("/system/bin/getprop", "service.adb.tls.port").redirectErrorStream(true).start();
            BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream()));
            String line = r.readLine();
            int port = line == null ? -1 : Integer.parseInt(line.trim());
            return port > 1024 && port < 65536 && port != WirelessAdb.PORT ? port : -1;
        } catch (Exception e) {
            return -1;
        } finally { if (p != null) p.destroy(); }
    }

    private static void closeQuietly(ServerSocket c) {
        if (c != null) try { c.close(); } catch (Exception ignored) { }
    }
    private static void closeQuietly(Socket s) {
        if (s != null) try { s.close(); } catch (Exception ignored) { }
    }
}
