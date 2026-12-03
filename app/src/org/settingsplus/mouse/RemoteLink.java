package org.settingsplus.mouse;

import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothGatt;
import android.bluetooth.BluetoothGattCallback;
import android.bluetooth.BluetoothGattCharacteristic;
import android.bluetooth.BluetoothGattDescriptor;
import android.bluetooth.BluetoothGattService;
import android.bluetooth.BluetoothManager;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import java.util.UUID;

/**
 * Motion stream of the JMGO Bluetooth remote ("JMGO Controller", already paired with the projector).
 * A second GATT client next to the system's own: subscribe to the motion characteristic, then write
 * 0x6A 0x01 to start the stream and 0x6A 0x00 to stop it. The remote keeps working as a remote.
 * All callbacks are delivered on the main thread.
 */
final class RemoteLink {
    static final String TAG = "SettingsPlus.mouse";
    static final String REMOTE_NAME = "JMGO Controller";
    static final UUID SERVICE = UUID.fromString("00003661-0000-1000-8000-00805f9b34fb");
    static final UUID NOTIFY = UUID.fromString("00007264-0000-1000-8000-00805f9b34fb");
    static final UUID COMMAND = UUID.fromString("0000656e-0000-1000-8000-00805f9b34fb");
    static final UUID CCCD = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb");
    static final byte[] START = {0x6a, 0x01}, STOP = {0x6a, 0x00};

    interface Listener {
        /** A motion sample: {ax, ay, az, gx, gy, gz} and its arrival time. */
        void onSample(int[] raw, long nanos);
        /** The stream ended; {@code reason} is a message for the user, or null after a normal stop. */
        void onClosed(String reason);
    }

    private final Handler main = new Handler(Looper.getMainLooper());
    private final Context context;
    private final Listener listener;
    private final long startTimeoutMs;
    private BluetoothGatt gatt;
    private BluetoothGattCharacteristic command;
    private boolean open, streaming, stopping;

    RemoteLink(Context c, Listener l, long startTimeoutMs) {
        context = c.getApplicationContext(); listener = l; this.startTimeoutMs = startTimeoutMs;
    }

    /** The paired JMGO remote, or null (Bluetooth off, not paired). */
    static BluetoothDevice findRemote(Context c) {
        try {
            BluetoothManager m = (BluetoothManager) c.getSystemService(Context.BLUETOOTH_SERVICE);
            BluetoothAdapter a = m == null ? null : m.getAdapter();
            if (a == null || !a.isEnabled()) return null;
            for (BluetoothDevice d : a.getBondedDevices()) if (REMOTE_NAME.equals(d.getName())) return d;
        } catch (SecurityException e) { Log.w(TAG, "bluetooth: " + e); }
        return null;
    }

    private final Runnable timeout = new Runnable() { public void run() { if (!streaming) close("The remote did not answer"); } };

    /** Main thread. */
    void start() {
        BluetoothDevice d = findRemote(context);
        if (d == null) { close("JMGO remote not found (Bluetooth on and remote paired?)"); return; }
        open = true;
        gatt = d.connectGatt(context, false, cb, BluetoothDevice.TRANSPORT_LE);
        if (gatt == null) { close("Cannot connect to the remote"); return; }
        main.postDelayed(timeout, startTimeoutMs);
    }

    /** Asks the remote to stop streaming, then disconnects. Main thread. */
    void stop() {
        if (!open || stopping) return;
        stopping = true;
        main.removeCallbacks(timeout);
        boolean sent = false;
        if (streaming && command != null && gatt != null) {
            try { command.setValue(STOP); sent = gatt.writeCharacteristic(command); } catch (RuntimeException e) { Log.w(TAG, "stop: " + e); }
        }
        if (!sent) { close(null); return; }
        main.postDelayed(new Runnable() { public void run() { close(null); } }, 1800);
    }

    boolean isStreaming() { return streaming; }

    private void close(String reason) {
        boolean wasOpen = open;
        open = false; streaming = false;
        main.removeCallbacks(timeout);
        if (gatt != null) { try { gatt.disconnect(); gatt.close(); } catch (RuntimeException ignored) { } gatt = null; }
        if (wasOpen || reason != null) listener.onClosed(reason);
    }

    private void post(Runnable r) { main.post(r); }
    private void fail(final String reason) { post(new Runnable() { public void run() { if (open) close(reason); } }); }

    private final BluetoothGattCallback cb = new BluetoothGattCallback() {
        @Override public void onConnectionStateChange(BluetoothGatt g, int status, int state) {
            if (status == BluetoothGatt.GATT_SUCCESS && state == BluetoothGatt.STATE_CONNECTED) { g.discoverServices(); return; }
            if (state == BluetoothGatt.STATE_DISCONNECTED || status != BluetoothGatt.GATT_SUCCESS) fail(stopping ? null : "Remote disconnected");
        }

        @Override public void onServicesDiscovered(BluetoothGatt g, int status) {
            BluetoothGattService s = status == BluetoothGatt.GATT_SUCCESS ? g.getService(SERVICE) : null;
            BluetoothGattCharacteristic n = s == null ? null : s.getCharacteristic(NOTIFY);
            command = s == null ? null : s.getCharacteristic(COMMAND);
            BluetoothGattDescriptor d = n == null ? null : n.getDescriptor(CCCD);
            if (d == null || command == null) { fail("This remote has no motion sensor"); return; }
            if (!g.setCharacteristicNotification(n, true)) { fail("Cannot subscribe to the remote"); return; }
            d.setValue(BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE);
            if (!g.writeDescriptor(d)) fail("Cannot subscribe to the remote");
        }

        @Override public void onDescriptorWrite(BluetoothGatt g, BluetoothGattDescriptor d, int status) {
            if (status != BluetoothGatt.GATT_SUCCESS || stopping) { fail(stopping ? null : "Cannot subscribe to the remote"); return; }
            command.setValue(START);
            if (!g.writeCharacteristic(command)) fail("Cannot start the remote's motion sensor");
        }

        @Override public void onCharacteristicWrite(BluetoothGatt g, BluetoothGattCharacteristic c, int status) {
            if (stopping) { post(new Runnable() { public void run() { close(null); } }); return; }
            if (status != BluetoothGatt.GATT_SUCCESS) { fail("The remote refused to start its motion sensor"); return; }
            post(new Runnable() { public void run() { streaming = true; main.removeCallbacks(timeout); } });
        }

        @Override public void onCharacteristicChanged(BluetoothGatt g, BluetoothGattCharacteristic c) {
            final int[] raw = Motion.parse(c.getValue());
            if (raw == null) return;
            final long t = SystemClock.elapsedRealtimeNanos();
            post(new Runnable() { public void run() { if (open && !stopping) listener.onSample(raw, t); } });
        }
    };
}
