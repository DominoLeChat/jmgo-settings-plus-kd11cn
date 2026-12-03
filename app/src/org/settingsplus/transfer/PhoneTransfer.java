package org.settingsplus.transfer;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.io.IOException;
import java.io.OutputStream;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.util.Collections;

/**
 * "Send from phone" screen: QR code + address, and what was received. The server runs only while this
 * screen is open (and at most 10 minutes). Files go to Download/SettingsPlus, text to the clipboard.
 */
public final class PhoneTransfer extends Activity implements TransferServer.Sink {
    static final String TAG = "SettingsPlus.transfer";
    static final String FOLDER = "SettingsPlus";

    public static void open(Context c) {
        c.startActivity(new Intent(c, PhoneTransfer.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    }

    private TransferServer server;
    private TextView address, log;
    private ImageView qr;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        float d = getResources().getDisplayMetrics().density;
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.HORIZONTAL);
        root.setGravity(Gravity.CENTER);
        root.setBackgroundColor(0xFF121212);
        int pad = (int) (40 * d);
        root.setPadding(pad, pad, pad, pad);
        qr = new ImageView(this);
        qr.setBackgroundColor(0xFFFFFFFF);
        int side = (int) (300 * d);
        root.addView(qr, new LinearLayout.LayoutParams(side, side));
        LinearLayout text = new LinearLayout(this);
        text.setOrientation(LinearLayout.VERTICAL);
        text.setPadding(pad, 0, 0, 0);
        TextView title = label(28, 0xFFFFFFFF);
        title.setText("Send from your phone");
        TextView help = label(18, 0xFFCCCCCC);
        help.setText("1. Connect the phone to the same Wi-Fi as the projector.\n2. Scan the QR code with the camera.\n"
            + "3. Pick files or paste text in the page that opens.\n\nFiles are saved in Download/" + FOLDER
            + ", text is copied to the clipboard. Press Back to stop.");
        address = label(16, 0xFF8AB4F8);
        log = label(17, 0xFFFFFFFF);
        log.setMaxLines(8);
        text.addView(title); text.addView(help); text.addView(address); text.addView(log);
        root.addView(text, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        setContentView(root);
    }

    private TextView label(int sp, int color) {
        TextView t = new TextView(this);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp); t.setTextColor(color);
        t.setPadding(0, (int) (12 * getResources().getDisplayMetrics().density), 0, 0);
        return t;
    }

    @Override protected void onStart() {
        super.onStart();
        InetAddress a = localAddress();
        if (a == null) { address.setText("No Wi-Fi or Ethernet connection."); return; }
        try {
            server = new TransferServer(a, this, false);
        } catch (IOException e) {
            address.setText("Cannot start: " + e.getMessage());
            return;
        }
        String url = server.url();
        qr.setImageBitmap(bitmap(QrCode.encode(url)));
        address.setText(url.substring(0, url.indexOf("/?")) + "  (the code expires after 10 minutes)");
        final TransferServer s = server;
        new Thread(new Runnable() { public void run() { s.run(); } }, "phone-transfer").start();
        Log.i(TAG, "started");
    }

    @Override protected void onStop() {
        super.onStop();
        if (server != null) server.close();
        server = null;
    }

    /** The projector's IPv4 address on the local network (Wi-Fi first, then Ethernet, then any). */
    static InetAddress localAddress() {
        try {
            for (String name : new String[] {"wlan0", "eth0", null}) {
                for (NetworkInterface n : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                    if (!n.isUp() || n.isLoopback() || (name != null && !name.equals(n.getName()))) continue;
                    for (InetAddress a : Collections.list(n.getInetAddresses()))
                        if (a instanceof Inet4Address && a.isSiteLocalAddress()) return a;
                }
            }
        } catch (IOException e) { Log.w(TAG, "address: " + e); }
        return null;
    }

    static Bitmap bitmap(boolean[][] m) {
        if (m == null) return null;
        int quiet = 4, scale = 8, n = m.length, size = (n + 2 * quiet) * scale;
        int[] px = new int[size * size];
        for (int y = 0; y < size; y++) for (int x = 0; x < size; x++) {
            int my = y / scale - quiet, mx = x / scale - quiet;
            boolean dark = my >= 0 && mx >= 0 && my < n && mx < n && m[my][mx];
            px[y * size + x] = dark ? 0xFF000000 : 0xFFFFFFFF;
        }
        return Bitmap.createBitmap(px, size, size, Bitmap.Config.ARGB_8888);
    }

    // ---- Sink (called on the server thread) --------------------------------------------------------

    @Override public void status(final String line) {
        Log.i(TAG, line);
        runOnUiThread(new Runnable() { public void run() {
            CharSequence old = log.getText();
            log.setText(old.length() == 0 ? line : line + "\n" + old);
        } });
    }

    @Override public void text(final String text) {
        runOnUiThread(new Runnable() { public void run() {
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("From phone", text));
            CharSequence shown = text.length() > 300 ? text.subSequence(0, 300) + "…" : text;
            log.setText("“" + shown + "”\n" + log.getText());
        } });
    }

    @Override public TransferServer.Upload file(String name, String mime, long length) throws IOException {
        if (Build.VERSION.SDK_INT < 29) throw new IOException("Android 10 or later is needed to save in Downloads");
        final ContentResolver r = getContentResolver();
        ContentValues v = new ContentValues();
        v.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
        v.put(MediaStore.MediaColumns.MIME_TYPE, mime);
        v.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/" + FOLDER);
        v.put(MediaStore.MediaColumns.IS_PENDING, 1);
        final Uri uri = r.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v);
        if (uri == null) throw new IOException("Cannot create the file in Downloads");
        final OutputStream out;
        try { out = r.openOutputStream(uri, "w"); } catch (IOException | RuntimeException e) { r.delete(uri, null, null); throw new IOException("Cannot write Downloads"); }
        if (out == null) { r.delete(uri, null, null); throw new IOException("Cannot write Downloads"); }
        return new TransferServer.Upload() {
            public OutputStream stream() { return out; }
            public String commit() throws IOException {
                out.close();
                ContentValues done = new ContentValues();
                done.put(MediaStore.MediaColumns.IS_PENDING, 0);
                r.update(uri, done, null, null);
                return "Download/" + FOLDER;
            }
            public void abort() {
                try { out.close(); } catch (IOException ignored) { }
                try { r.delete(uri, null, null); } catch (RuntimeException ignored) { }
            }
        };
    }
}
