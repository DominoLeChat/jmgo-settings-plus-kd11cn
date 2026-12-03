package org.settingsplus.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.os.SystemClock;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.settingsplus.core.Catalog;
import org.settingsplus.core.Item;
import org.settingsplus.core.Page;
import org.settingsplus.feature.BackgroundService;
import org.settingsplus.hw.Device;
import org.settingsplus.hw.Middleware;

/**
 * Remote-control friendly two-pane settings screen.
 * Left: categories. Right: the rows of the selected page; sub-pages stack on the right.
 * Left/Right change a value, OK opens choices or runs actions, Back goes up.
 * All hardware calls run on one worker thread; the UI thread only draws.
 */
public final class MainActivity extends Activity {
    static final int BG = 0xFF0F1419, PANEL = 0xFF161D24, FOCUS = 0xFF2A6F97, TEXT = 0xFFECEFF1, DIM = 0xFF90A4AE, ACCENT = 0xFF4FC3F7;

    private HandlerThread workerThread;
    private Handler worker, ui;
    private LinearLayout categories, rows;
    private TextView pageTitle, pageIntro, banner;
    private ScrollView scroll;
    private final List<Page> stack = new ArrayList<>();
    private final Map<Item, RowViews> views = new HashMap<>();
    private final Map<Item, Integer> values = new HashMap<>();
    private final Map<Item, Integer> pendingWrite = new HashMap<>();
    private int selectedCategory;

    static final class RowViews { View root; TextView value, summary; ProgressBar bar; }

    // ------------------------------------------------------------------ lifecycle

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        workerThread = new HandlerThread("ui-worker");
        workerThread.start();
        worker = new Handler(workerThread.getLooper());
        ui = new Handler(Looper.getMainLooper());
        setContentView(buildLayout());
        selectCategory(0, false);
        categories.getChildAt(0).requestFocus();
        BackgroundService.sync(this);
        worker.post(new Runnable() {
            public void run() {
                final String why = Device.refusalReason();
                ui.post(new Runnable() { public void run() {
                    banner.setVisibility(why == null ? View.GONE : View.VISIBLE);
                    banner.setText("Read-only mode. " + (why == null ? "" : why));
                } });
            }
        });
    }

    @Override protected void onResume() { super.onResume(); if (!stack.isEmpty()) refreshValues(); }

    @Override protected void onDestroy() { workerThread.quitSafely(); super.onDestroy(); }

    // ------------------------------------------------------------------ layout

    private int dp(float v) { return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics()); }

    private View buildLayout() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.HORIZONTAL);
        root.setBackgroundColor(BG);

        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);
        left.setBackgroundColor(PANEL);
        left.setPadding(dp(24), dp(32), dp(16), dp(24));
        TextView title = text("Settings+", 30, TEXT, true);
        title.setPadding(dp(12), 0, 0, dp(24));
        left.addView(title);
        categories = new LinearLayout(this);
        categories.setOrientation(LinearLayout.VERTICAL);
        left.addView(categories);
        List<Page> pages = Catalog.root();
        for (int i = 0; i < pages.size(); i++) categories.addView(categoryRow(pages.get(i), i));
        root.addView(left, new LinearLayout.LayoutParams(dp(260), ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout right = new LinearLayout(this);
        right.setOrientation(LinearLayout.VERTICAL);
        right.setPadding(dp(32), dp(32), dp(48), dp(16));
        banner = text("", 14, 0xFFFFCC80, false);
        banner.setVisibility(View.GONE);
        banner.setPadding(0, 0, 0, dp(8));
        right.addView(banner);
        pageTitle = text("", 26, TEXT, true);
        right.addView(pageTitle);
        pageIntro = text("", 15, DIM, false);
        pageIntro.setPadding(0, dp(4), 0, dp(12));
        right.addView(pageIntro);
        scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        rows = new LinearLayout(this);
        rows.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(rows);
        right.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        TextView hint = text("◀ ▶ change   OK select   BACK return", 13, DIM, false);
        hint.setPadding(0, dp(8), 0, 0);
        right.addView(hint);
        root.addView(right, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1));
        return root;
    }

    private TextView text(String s, int sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    private StateListDrawable focusBackground() {
        GradientDrawable on = new GradientDrawable();
        on.setColor(FOCUS);
        on.setCornerRadius(dp(10));
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[]{android.R.attr.state_focused}, on);
        s.addState(new int[]{}, new ColorDrawable(Color.TRANSPARENT));
        return s;
    }

    private View categoryRow(final Page p, final int index) {
        TextView t = text(p.title, 19, TEXT, false);
        t.setPadding(dp(12), dp(12), dp(12), dp(12));
        t.setFocusable(true);
        t.setBackground(focusBackground());
        t.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            public void onFocusChange(View v, boolean has) { if (has && (index != selectedCategory || stack.size() != 1)) selectCategory(index, false); }
        });
        t.setOnKeyListener(new View.OnKeyListener() {
            public boolean onKey(View v, int code, KeyEvent e) {
                if (e.getAction() != KeyEvent.ACTION_DOWN) return false;
                if (code == KeyEvent.KEYCODE_DPAD_RIGHT || code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER) {
                    focusFirstRow();
                    return true;
                }
                return false;
            }
        });
        return t;
    }

    private void selectCategory(int index, boolean focusRows) {
        selectedCategory = index;
        stack.clear();
        stack.add(Catalog.root().get(index));
        showPage(focusRows);
    }

    private void focusFirstRow() { if (rows.getChildCount() > 0) rows.getChildAt(0).requestFocus(); }

    // ------------------------------------------------------------------ pages

    private void showPage(boolean focusRows) {
        Page p = stack.get(stack.size() - 1);
        StringBuilder crumb = new StringBuilder();
        for (int i = 0; i < stack.size(); i++) crumb.append(i == 0 ? "" : "  ›  ").append(stack.get(i).title);
        pageTitle.setText(crumb);
        pageIntro.setText(p.intro == null ? "" : p.intro);
        pageIntro.setVisibility(p.intro == null ? View.GONE : View.VISIBLE);
        rows.removeAllViews();
        views.clear();
        for (Item i : p.items) rows.addView(row(i));
        scroll.scrollTo(0, 0);
        if (focusRows) focusFirstRow();
        refreshValues();
    }

    private View row(final Item item) {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(dp(16), dp(12), dp(16), dp(12));
        r.setFocusable(true);
        r.setBackground(focusBackground());
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.addView(text(item.title + (item.type == Item.Type.LINK ? "  ›" : ""), 18, TEXT, false));
        RowViews rv = new RowViews();
        rv.root = r;
        rv.summary = text(item.summary == null ? "" : item.summary, 13, DIM, false);
        rv.summary.setVisibility(item.summary == null && item.status == null ? View.GONE : View.VISIBLE);
        texts.addView(rv.summary);
        r.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        LinearLayout right = new LinearLayout(this);
        right.setOrientation(LinearLayout.VERTICAL);
        right.setGravity(Gravity.END);
        rv.value = text("", 17, ACCENT, false);
        rv.value.setGravity(Gravity.END);
        right.addView(rv.value);
        if (item.type == Item.Type.SLIDER) {
            rv.bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
            rv.bar.setMax(1000);
            right.addView(rv.bar, new LinearLayout.LayoutParams(dp(180), dp(8)));
        }
        r.addView(right, new LinearLayout.LayoutParams(item.type == Item.Type.INFO ? dp(420) : ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT));
        views.put(item, rv);
        r.setOnKeyListener(new View.OnKeyListener() {
            public boolean onKey(View v, int code, KeyEvent e) {
                if (e.getAction() != KeyEvent.ACTION_DOWN) return false;
                switch (code) {
                    case KeyEvent.KEYCODE_DPAD_LEFT:
                        if (adjustable(item)) { adjust(item, -1); return true; }
                        categories.getChildAt(selectedCategory).requestFocus();
                        return true;
                    case KeyEvent.KEYCODE_DPAD_RIGHT:
                        if (adjustable(item)) { adjust(item, +1); return true; }
                        if (item.type == Item.Type.LINK) { open(item); return true; }
                        return true;
                    case KeyEvent.KEYCODE_DPAD_CENTER: case KeyEvent.KEYCODE_ENTER: case KeyEvent.KEYCODE_NUMPAD_ENTER:
                        open(item);
                        return true;
                    default: return false;
                }
            }
        });
        r.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { open(item); } });
        return r;
    }

    private static boolean adjustable(Item i) {
        return i.type == Item.Type.TOGGLE || i.type == Item.Type.CHOICE || i.type == Item.Type.SLIDER;
    }

    @Override public void onBackPressed() {
        if (stack.size() > 1) {
            Page leaving = stack.remove(stack.size() - 1);
            showPage(false);
            Page now = stack.get(stack.size() - 1);
            for (int i = 0; i < now.items.size(); i++) if (now.items.get(i).link == leaving) { rows.getChildAt(i).requestFocus(); return; }
            focusFirstRow();
            return;
        }
        if (getCurrentFocus() != null && getCurrentFocus().getParent() == rows) { categories.getChildAt(selectedCategory).requestFocus(); return; }
        super.onBackPressed();
    }

    // ------------------------------------------------------------------ values

    private Object[] loadChoices(Item i) {
        try {
            Object[] r = i.choices.load(this);
            if (r != null && ((int[]) r[0]).length == ((String[]) r[1]).length) return r;
        } catch (Throwable t) { android.util.Log.w("SettingsPlus", "choices " + i.id, t); }
        return null;
    }

    private void refreshValues() {
        final Page p = stack.get(stack.size() - 1);
        final List<Item> items = new ArrayList<>(p.items);
        worker.post(new Runnable() {
            public void run() {
                for (final Item i : items) {
                    final Object[] ch = i.choices != null ? loadChoices(i) : null;
                    final int v = i.backend != null ? i.backend.read(MainActivity.this) : Middleware.UNAVAILABLE;
                    final int max = i.range != null ? i.range.max(MainActivity.this) : i.max;
                    final String info = i.info != null ? safe(i.info, MainActivity.this) : null;
                    final String status = i.status != null ? safe(i.status, MainActivity.this) : null;
                    final String text = i.text != null ? display(i, i.text.get(MainActivity.this)) : null;
                    ui.post(new Runnable() { public void run() {
                        if (stack.isEmpty() || stack.get(stack.size() - 1) != p) return;
                        if (i.range != null) i.max = max;
                        if (ch != null) { i.labels = (String[]) ch[1]; i.values = (int[]) ch[0]; }
                        if (i.backend != null && !pendingWrite.containsKey(i)) values.put(i, v);
                        RowViews rv = views.get(i);
                        if (rv == null) return;
                        if (info != null) rv.value.setText(info);
                        if (text != null) rv.value.setText(text);
                        if (status != null) { rv.summary.setText(status); rv.summary.setVisibility(View.VISIBLE); }
                        if (i.backend != null) draw(i);
                    } });
                }
            }
        });
    }

    private static String display(Item i, String s) {
        if (s == null || s.length() == 0) return "Not set";
        return i.secret ? "••••••" : s;
    }

    private static String safe(Item.Info f, Context c) {
        try { return f.text(c); } catch (Throwable t) { return "Unavailable"; }
    }

    private void draw(Item i) {
        RowViews rv = views.get(i);
        if (rv == null) return;
        Integer v = values.get(i);
        int val = v == null ? Middleware.UNAVAILABLE : v;
        rv.value.setText(i.label(val));
        if (rv.bar != null) {
            int span = Math.max(1, i.max - i.min);
            rv.bar.setProgress(val == Middleware.UNAVAILABLE ? 0 : (int) (1000L * (val - i.min) / span));
        }
    }

    private void adjust(Item i, int dir) {
        Integer cur = values.get(i);
        int c = cur == null ? Middleware.UNAVAILABLE : cur;
        if (c == Middleware.UNAVAILABLE && i.type != Item.Type.TOGGLE) { toast("Value not available."); return; }
        int n = i.next(c, dir);
        if (n == c) return;
        values.put(i, n);
        draw(i);
        scheduleWrite(i, n, i.type == Item.Type.SLIDER ? 250 : 0);
    }

    /** Sliders coalesce key repeats: only the last value is written after a short pause. */
    private void scheduleWrite(final Item i, final int v, long delayMs) {
        pendingWrite.put(i, v);
        ui.postDelayed(new Runnable() {
            public void run() {
                Integer latest = pendingWrite.get(i);
                if (latest == null || latest != v) return;
                pendingWrite.remove(i);
                worker.post(new Runnable() { public void run() { write(i, v); } });
            }
        }, delayMs);
    }

    /** Worker thread: rules, write, read back. */
    private void write(final Item i, final int v) {
        String msg = null;
        int actual;
        if (i.hardware && !Device.writesAllowed()) msg = Device.refusalReason();
        else if (i.guard != null) msg = i.guard.check(this, v);
        if (msg == null) {
            boolean ok = i.backend.write(this, v);
            if (ok && i.after != null) i.after.run(this, v);
            if (i.verify) {
                SystemClock.sleep(250);
                actual = i.backend.read(this);
                if (actual != v) msg = i.refusedMessage != null ? i.refusedMessage : "The projector did not accept this change.";
            } else if (!ok) msg = "Busy, try again in a moment.";
        }
        actual = i.verify || msg != null ? i.backend.read(this) : v;
        final int shown = actual;
        final String toast = msg;
        ui.post(new Runnable() { public void run() {
            if (!pendingWrite.containsKey(i)) values.put(i, shown);
            draw(i);
            if (toast != null) toast(toast);
        } });
        if (i.status != null) refreshValues();
    }

    // ------------------------------------------------------------------ OK button

    private void open(final Item i) {
        switch (i.type) {
            case LINK: stack.add(i.link); showPage(true); break;
            case TOGGLE: adjust(i, +1); break;
            case SLIDER: toast("Use ◀ ▶ to change " + i.title.toLowerCase()); break;
            case CHOICE: choose(i); break;
            case ACTION:
                if (i.confirm != null) {
                    new AlertDialog.Builder(this).setTitle(i.title).setMessage(i.confirm)
                        .setPositiveButton("Continue", new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) { run(i); } })
                        .setNegativeButton("Cancel", null).show();
                } else run(i);
                break;
            case TEXT: editText(i); break;
            default: break;
        }
    }

    private void choose(final Item i) {
        Integer cur = values.get(i);
        int sel = cur == null ? -1 : i.indexOf(cur);
        new AlertDialog.Builder(this).setTitle(i.title)
            .setSingleChoiceItems(i.labels, sel, new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int which) {
                    d.dismiss();
                    int v = i.values[which];
                    values.put(i, v);
                    draw(i);
                    scheduleWrite(i, v, 0);
                }
            }).show();
    }

    private void run(final Item i) {
        worker.post(new Runnable() {
            public void run() {
                String r;
                try { r = i.action.run(MainActivity.this); } catch (Throwable t) { r = "Failed: " + t.getMessage(); }
                final String msg = r;
                ui.post(new Runnable() { public void run() { if (msg != null) toast(msg); } });
                refreshValues();
            }
        });
    }

    private void editText(final Item i) {
        final EditText e = new EditText(this);
        e.setSingleLine(true);
        e.setInputType(i.secret ? InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD : InputType.TYPE_CLASS_TEXT);
        if (!i.secret) e.setText(i.text.get(this));
        new AlertDialog.Builder(this).setTitle(i.title).setView(e)
            .setPositiveButton("Save", new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int w) {
                    final String v = e.getText().toString();
                    worker.post(new Runnable() { public void run() {
                        final String err = i.text.set(MainActivity.this, v);
                        ui.post(new Runnable() { public void run() { if (err != null) toast(err); } });
                        refreshValues();
                    } });
                }
            })
            .setNegativeButton("Cancel", null).show();
    }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); }
}
