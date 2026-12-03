package org.settingsplus.core;

import android.content.Context;

/**
 * One row of the settings UI. Rows are plain data: what to show, how to read and write the value,
 * and which rules apply before a write. The UI never talks to the hardware directly.
 */
public final class Item {
    public enum Type { TOGGLE, CHOICE, SLIDER, ACTION, INFO, LINK, TEXT }

    /** Reads/writes an integer value (a projector setting or an app option). */
    public interface Backend {
        /** @return the value, or {@link org.settingsplus.hw.Middleware#UNAVAILABLE}. */
        int read(Context c);
        boolean write(Context c, int value);
    }

    /** Checked before a write; returns a message to show instead of writing, or null to proceed. */
    public interface Guard { String check(Context c, int newValue); }

    /** Runs after a successful write (on the worker thread). */
    public interface After { void run(Context c, int value); }

    /** Background action; returns a short result message (or null). */
    public interface Action { String run(Context c); }

    /** Text shown on an INFO row; may block (runs on the worker thread). */
    public interface Info { String text(Context c); }

    /** String option edited in a dialog. {@link #set} returns an error text or null. */
    public interface Text { String get(Context c); String set(Context c, String v); }

    /** Choice list computed on the device (e.g. installed screensavers); may block. Returns {values, labels}. */
    public interface Choices { Object[] load(Context c); }

    /** Upper bound computed from the device (e.g. number of iris positions); may block. */
    public interface Range { int max(Context c); }

    public final String id;
    public final Type type;
    public final String title;
    public String summary;
    public Backend backend;
    public Guard guard;
    public After after;
    public Action action;
    public Info info;
    /** Optional dynamic summary, refreshed with the value (worker thread). */
    public Info status;
    public Range range;
    public Choices choices;
    /** Read the value back after a write and report a refusal (off for asynchronous writes). */
    public boolean verify = true;
    public Text text;
    public Page link;
    public int[] values;
    public String[] labels;
    public int min, max, step = 1;
    public String unit = "";
    /** Display only: the value shown is v / scale with this many decimals (e.g. gain 15 shown as 1.5). */
    public int scale = 1, decimals = 0;
    /** Value is saved by "Save projector settings" and can be restored. */
    public boolean profile;
    /** Writes touch the projector: only allowed when {@link org.settingsplus.hw.Device#writesAllowed()}. */
    public boolean hardware;
    /** Hide the text typed (passwords). */
    public boolean secret;
    /** Ask for confirmation before running an action. */
    public String confirm;
    /** Message shown when the value read back after a write differs from the one sent. */
    public String refusedMessage;

    public Item(String id, Type type, String title) { this.id = id; this.type = type; this.title = title; }

    public Item summary(String s) { summary = s; return this; }
    public Item guard(Guard g) { guard = g; return this; }
    public Item after(After a) { after = a; return this; }
    public Item profile() { profile = true; return this; }
    public Item unit(String u) { unit = u; return this; }
    public Item scale(int s, int d) { scale = s; decimals = d; return this; }
    public Item confirm(String question) { confirm = question; return this; }
    public Item refused(String msg) { refusedMessage = msg; return this; }
    public Item status(Info i) { status = i; return this; }
    public Item noVerify() { verify = false; return this; }

    /** Label for a value (choice label, "On/Off", or number). */
    public String label(int v) {
        if (v == org.settingsplus.hw.Middleware.UNAVAILABLE) return "—";
        switch (type) {
            case TOGGLE: return v != 0 ? "On" : "Off";
            case CHOICE:
                for (int i = 0; i < values.length; i++) if (values[i] == v) return labels[i];
                return "Other (" + v + ")";
            case SLIDER:
                if (scale == 1) return v + unit;
                return String.format(java.util.Locale.ROOT, "%." + decimals + "f", v / (double) scale) + unit;
            default: return "";
        }
    }

    /** Next value when the user presses right (+1) or left (-1). */
    public int next(int current, int dir) {
        switch (type) {
            case TOGGLE: return current != 0 ? 0 : 1;
            case CHOICE: {
                int i = indexOf(current);
                if (i < 0) return values[0];
                return values[Math.max(0, Math.min(values.length - 1, i + dir))];
            }
            case SLIDER: {
                int base = current == org.settingsplus.hw.Middleware.UNAVAILABLE ? min : current;
                return Math.max(min, Math.min(max, base + dir * step));
            }
            default: return current;
        }
    }

    public int indexOf(int v) {
        if (values != null) for (int i = 0; i < values.length; i++) if (values[i] == v) return i;
        return -1;
    }
}
