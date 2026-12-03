package org.settingsplus.mouse;

import android.app.Activity;
import android.os.Bundle;
import android.os.SystemClock;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Three-step calibration of the remote's motion sensor:
 * 0. remote lying still on a table (gyroscope bias),
 * 1. remote turned slowly to the right (the "right" axis),
 * 2. remote tilted slowly upwards (the "up" axis).
 * Each step records from 0.35 s to 2.05 s after OK. The result is saved only if all three steps succeed.
 */
public final class Calibrator extends Activity {
    private static boolean running;

    static boolean isRunning() { return running; }

    private static final String[] PROMPTS = {
        "Step 1 of 3\n\nPut the remote on a table and press OK.\nThen do not touch it for 3 seconds.",
        "Step 2 of 3\n\nHold the remote as usual, pointing at the screen.\nPress OK, then slowly turn it to the right.",
        "Step 3 of 3\n\nPoint at the screen again.\nPress OK, then slowly tilt the remote upwards.",
    };

    private TextView title, text;
    private RemoteLink link;
    private Motion.Capture capture;
    private double[] bias, right;
    private int step;
    private boolean done;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        float d = getResources().getDisplayMetrics().density;
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setBackgroundColor(0xFF121212);
        int pad = (int) (48 * d);
        box.setPadding(pad, pad, pad, pad);
        title = new TextView(this);
        title.setTextColor(0xFFFFFFFF); title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 28);
        title.setText("Air mouse calibration");
        text = new TextView(this);
        text.setTextColor(0xFFDDDDDD); text.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        text.setGravity(Gravity.CENTER);
        text.setPadding(0, (int) (24 * d), 0, 0);
        box.addView(title); box.addView(text);
        setContentView(box);
    }

    @Override protected void onResume() {
        super.onResume();
        running = true;
        if (AirMouse.isOn()) AirMouse.toggle(this);
        step = 0; capture = null; done = false;
        text.setText("Connecting to the remote…");
        link = new RemoteLink(this, new RemoteLink.Listener() {
            public void onSample(int[] raw, long nanos) { sample(raw); }
            public void onClosed(String reason) {
                if (!done) text.setText((reason != null ? reason : "The remote disconnected") + "\n\nPress Back and try again.");
                done = true;
            }
        }, 110000);
        link.start();
        prompt();
    }

    @Override protected void onPause() {
        super.onPause();
        running = false;
        done = true;
        if (link != null) link.stop();
        link = null;
    }

    private void prompt() {
        text.setText((link != null && link.isStreaming() ? "" : "(waiting for the remote…)\n\n") + PROMPTS[step]);
    }

    @Override public boolean onKeyDown(int code, KeyEvent e) {
        if ((code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER) && e.getRepeatCount() == 0) {
            if (done || capture != null) return true;
            if (link == null || !link.isStreaming()) { text.setText("The remote is not sending data yet. Wait a moment, then press OK.\n\n" + PROMPTS[step]); return true; }
            capture = new Motion.Capture(step, SystemClock.uptimeMillis() + (step == 0 ? 600 : 0), bias);
            text.setText(step == 0 ? "Measuring… do not touch the remote." : step == 1 ? "Turn right…" : "Tilt up…");
            return true;
        }
        return super.onKeyDown(code, e);
    }

    private void sample(int[] raw) {
        if (done) return;
        if (capture == null) { if (step == 0 && text.getText().toString().startsWith("(waiting")) prompt(); return; }
        if (!capture.add(raw[3], raw[4], raw[5], SystemClock.uptimeMillis())) return;
        double[] mean = capture.mean();
        String error = capture.error;
        capture = null;
        if (mean == null) { text.setText(error + "\n\n" + PROMPTS[step]); return; }
        if (step == 0) { bias = mean; step = 1; prompt(); return; }
        if (step == 1) { right = mean; step = 2; prompt(); return; }
        Motion.Calibration cal = Motion.fit(bias, right, mean);
        if (cal == null) {
            step = 1;
            text.setText("The two movements looked the same. Turn exactly right, then tilt exactly up.\n\n" + PROMPTS[step]);
            return;
        }
        AirMouse.saveCalibration(this, cal);
        done = true;
        if (link != null) link.stop();
        text.setText("Done. The air mouse is ready.\n\nGive a remote key the action \"Air mouse on/off\" in Remote keys.\nPress Back to return.");
    }
}
