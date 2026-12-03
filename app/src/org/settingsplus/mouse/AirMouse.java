package org.settingsplus.mouse;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.os.Handler;
import android.os.Looper;
import android.util.DisplayMetrics;
import android.util.Log;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import org.settingsplus.extra.Osd;

/**
 * Air mouse: the JMGO remote's motion sensor moves a pointer, OK clicks, Back turns it off.
 * Off by default; turned on and off with a remote key bound to the "Air mouse on/off" quick action.
 *
 * Needs the Settings+ remote-keys accessibility service (it receives the OK/Back keys while the pointer is
 * shown). The pointer is a real system mouse when the native helper could be started (see
 * {@link MouseHelper}); otherwise Settings+ draws its own pointer and OK becomes a tap at that point.
 * Everything here runs on the main thread except the helper calls, which run on {@link #io}.
 */
public final class AirMouse {
    static final String TAG = RemoteLink.TAG;
    static final String PREFS = "air_mouse", KEY_CAL = "calibration", KEY_SPEED = "speed_percent", KEY_X = "x", KEY_Y = "y";
    static final int TYPE_ACCESSIBILITY_OVERLAY = 2032;
    static final Handler MAIN = new Handler(Looper.getMainLooper());

    private static AccessibilityService service;
    private static AirMouse current;
    private static boolean swallowBackUp;

    private final AccessibilityService host;
    private final Handler io;
    private final android.os.HandlerThread ioThread;
    private RemoteLink link;
    private Motion.Pointer pointer;
    private volatile MouseHelper helper;
    private Cursor cursor;
    private WindowManager wm;
    private int width, height;
    private float px, py;
    private double fracX, fracY;
    private long lastNanos;
    private boolean okDown, backDown, stopped;

    // ---- settings ---------------------------------------------------------------------------------

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE); }

    public static Motion.Calibration calibration(Context c) { return Motion.Calibration.decode(prefs(c).getString(KEY_CAL, null)); }
    static void saveCalibration(Context c, Motion.Calibration cal) { prefs(c).edit().putString(KEY_CAL, cal == null ? null : cal.encode()).apply(); }
    public static int speedPercent(Context c) { return Math.max(50, Math.min(180, prefs(c).getInt(KEY_SPEED, 100))); }
    static void setSpeedPercent(Context c, int v) { prefs(c).edit().putInt(KEY_SPEED, v).apply(); }

    // ---- service hooks ----------------------------------------------------------------------------

    public static void attach(AccessibilityService s) { service = s; }

    public static void detach() {
        MAIN.post(new Runnable() { public void run() { if (current != null) current.stop(); } });
        service = null;
    }

    public static boolean isOn() { return current != null; }

    /** Quick action (any thread). */
    public static void toggle(final Context c) {
        MAIN.post(new Runnable() { public void run() {
            if (current != null) { current.stop(); return; }
            AccessibilityService s = service;
            if (s == null) { Osd.message(c, "Turn on \"Settings+ remote keys\" in Accessibility settings"); return; }
            Motion.Calibration cal = calibration(c);
            if (cal == null) { Osd.message(c, "Calibrate the air mouse first: Settings+ › System › Air mouse"); return; }
            if (Calibrator.isRunning()) return;
            current = new AirMouse(s, cal);
            current.start();
        } });
    }

    /** Called first for every key by the accessibility service. True = key consumed. */
    public static boolean onKey(KeyEvent e) {
        int code = e.getKeyCode();
        if (code == KeyEvent.KEYCODE_BACK && e.getAction() == KeyEvent.ACTION_UP && swallowBackUp) { swallowBackUp = false; return true; }
        final AirMouse m = current;
        if (m == null) return false;
        if (code == KeyEvent.KEYCODE_BACK) {
            if (e.getAction() == KeyEvent.ACTION_DOWN && !m.backDown) {
                m.backDown = true; swallowBackUp = true;
                MAIN.post(new Runnable() { public void run() { m.stop(); } });
            }
            return true;
        }
        if (code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER) {
            final boolean down = e.getAction() == KeyEvent.ACTION_DOWN;
            if (down && e.getRepeatCount() > 0) return true;
            MAIN.post(new Runnable() { public void run() { m.ok(down); } });
            return true;
        }
        return false;
    }

    // ---- one session ------------------------------------------------------------------------------

    private AirMouse(AccessibilityService s, Motion.Calibration cal) {
        host = s;
        pointer = new Motion.Pointer(cal);
        pointer.setSensitivity(speedPercent(s) / 100.0);
        ioThread = new android.os.HandlerThread("air-mouse");
        ioThread.start();
        io = new Handler(ioThread.getLooper());
    }

    private void start() {
        wm = (WindowManager) host.getSystemService(Context.WINDOW_SERVICE);
        DisplayMetrics dm = new DisplayMetrics();
        wm.getDefaultDisplay().getRealMetrics(dm);
        width = dm.widthPixels; height = dm.heightPixels;
        SharedPreferences p = prefs(host);
        px = p.getFloat(KEY_X, 0.5f) * width; py = p.getFloat(KEY_Y, 0.5f) * height;
        Osd.message(host, "Air mouse on · OK clicks · Back turns it off");
        io.post(new Runnable() { public void run() {
            final MouseHelper h = MouseHelper.open(host);
            MAIN.post(new Runnable() { public void run() {
                if (stopped) { if (h != null) io.post(new Runnable() { public void run() { h.close(); } }); return; }
                helper = h;
                if (h == null) showCursor();
            } });
        } });
        link = new RemoteLink(host, new RemoteLink.Listener() {
            public void onSample(int[] raw, long nanos) { sample(raw, nanos); }
            public void onClosed(String reason) {
                if (reason != null) Osd.message(host, "Air mouse: " + reason);
                stop();
            }
        }, 45000);
        link.start();
    }

    private void sample(int[] raw, long nanos) {
        if (stopped) return;
        double dt = lastNanos == 0 ? 0 : (nanos - lastNanos) / 1e9;
        lastNanos = nanos;
        double[] d = pointer.step(raw, dt);
        if (d[0] == 0 && d[1] == 0) return;
        px = Math.max(0, Math.min(width - 1, px + (float) (d[0] * width)));
        py = Math.max(0, Math.min(height - 1, py + (float) (d[1] * height)));
        final MouseHelper h = helper;
        if (h != null) {
            fracX += d[0] * width; fracY += d[1] * height;
            final int dx = (int) Math.round(fracX), dy = (int) Math.round(fracY);
            fracX -= dx; fracY -= dy;
            io.post(new Runnable() { public void run() { if (!h.move(dx, dy)) helperLost(h); } });
        } else if (cursor != null) {
            cursor.invalidate();
        }
    }

    private void helperLost(final MouseHelper h) {
        h.close();
        MAIN.post(new Runnable() { public void run() {
            if (helper == h && !stopped) { helper = null; showCursor(); Log.w(TAG, "helper lost, using the overlay pointer"); }
        } });
    }

    private void ok(boolean down) {
        if (stopped || down == okDown) return;
        okDown = down;
        final MouseHelper h = helper;
        if (h != null) {
            final boolean d = down;
            io.post(new Runnable() { public void run() { if (!h.button(d)) helperLost(h); } });
        } else if (!down) {
            tap(px, py);
        }
    }

    /** Overlay mode: a short tap at the pointer. */
    private void tap(float x, float y) {
        try {
            Path path = new Path(); path.moveTo(x, y);
            GestureDescription g = new GestureDescription.Builder().addStroke(new GestureDescription.StrokeDescription(path, 0, 50)).build();
            if (!host.dispatchGesture(g, null, null)) Osd.message(host, "This screen does not accept clicks");
        } catch (RuntimeException e) {
            Log.w(TAG, "tap: " + e);
        }
    }

    private void stop() {
        if (stopped) return;
        stopped = true;
        if (current == this) current = null;
        if (width > 0) prefs(host).edit().putFloat(KEY_X, px / width).putFloat(KEY_Y, py / height).apply();
        if (link != null) link.stop();
        hideCursor();
        final MouseHelper h = helper;
        helper = null;
        io.post(new Runnable() { public void run() { if (h != null) { if (okDown) h.button(false); h.close(); } ioThread.quitSafely(); } });
        Osd.message(host, "Air mouse off");
    }

    // ---- overlay pointer --------------------------------------------------------------------------

    private void showCursor() {
        if (cursor != null) return;
        try {
            cursor = new Cursor(host);
            WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT, TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                    | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT);
            wm.addView(cursor, lp);
        } catch (RuntimeException e) {
            Log.w(TAG, "cursor: " + e); cursor = null;
        }
    }

    private void hideCursor() {
        if (cursor == null) return;
        try { wm.removeView(cursor); } catch (RuntimeException ignored) { }
        cursor = null;
    }

    private final class Cursor extends View {
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), edge = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path arrow = new Path();
        private final float scale;

        Cursor(Context c) {
            super(c);
            scale = c.getResources().getDisplayMetrics().density;
            fill.setColor(0xFFFFFFFF);
            edge.setColor(0xFF000000); edge.setStyle(Paint.Style.STROKE); edge.setStrokeWidth(1.5f * scale);
            float s = scale;
            arrow.moveTo(0, 0); arrow.lineTo(0, 22 * s); arrow.lineTo(6 * s, 17 * s); arrow.lineTo(10 * s, 26 * s);
            arrow.lineTo(14 * s, 24 * s); arrow.lineTo(10 * s, 15 * s); arrow.lineTo(17 * s, 15 * s); arrow.close();
        }

        @Override protected void onDraw(Canvas c) {
            c.save();
            c.translate(px, py);
            c.drawPath(arrow, fill);
            c.drawPath(arrow, edge);
            c.restore();
        }
    }
}
