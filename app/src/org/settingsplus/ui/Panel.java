package org.settingsplus.ui;

import android.app.AlertDialog;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.res.ColorStateList;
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
import android.view.ContextThemeWrapper;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.settingsplus.core.Backends;
import org.settingsplus.core.Catalog;
import org.settingsplus.core.Item;
import org.settingsplus.core.Page;
import org.settingsplus.feature.BackgroundService;
import org.settingsplus.hw.Device;
import org.settingsplus.hw.Middleware;

/**
 * The Settings+ menu: a panel on the left of the screen, drawn over whatever is playing (like the
 * projector's own quick settings). Left column: categories. Right column: the rows of the selected page;
 * sub-pages stack in the right column. Left/Right change a value, OK opens choices or runs actions,
 * Back goes up and finally closes the panel.
 *
 * The panel is a plain view tree: {@link PanelWindow} shows it in an overlay window (the normal case),
 * {@link MainActivity} shows it in a see-through activity when the overlay permission is missing.
 * All hardware calls run on one worker thread; the UI thread only draws.
 */
public final class Panel {
    /** What the panel needs from the window that holds it. */
    public interface Host {
        /** Removes the panel (UI thread). */
        void close();
        /** True when the panel is in an overlay window: its dialogs must be overlay windows too. */
        boolean overlay();
    }

    static final int TEXT = 0xFFFFFFFF, DIM = 0xB3FFFFFF, ACCENT = 0xFF4FC3F7, FOCUS_TEXT = 0xFF000000, FOCUS_DIM = 0x99000000;
    /** Dims the picture behind the panel, except on the picture and light pages (so the picture can be judged). */
    static final int SCRIM = 0x80000000;
    static final String OPACITY_KEY = "panel_opacity";

    private final Context ctx;
    private final Context theme;
    private final Host host;
    private final HandlerThread workerThread;
    private final Handler worker, ui;
    private final View root;
    private LinearLayout categories, rows;
    private TextView pageTitle, pageIntro, banner;
    private ScrollView scroll;
    private final List<Page> stack = new ArrayList<>();
    private final Map<Item, RowViews> views = new HashMap<>();
    private final Map<Item, Integer> values = new HashMap<>();
    private final Map<Item, Integer> pendingWrite = new HashMap<>();
    private final List<AlertDialog> dialogs = new ArrayList<>();
    private int selectedCategory;
    private boolean destroyed;

    static final class RowViews { View root; TextView value, summary; ProgressBar bar; }

    /** Context given to the settings code: starting an activity first closes the panel, so it does not cover it. */
    private final class PanelContext extends ContextWrapper {
        PanelContext(Context base) { super(base); }
        @Override public void startActivity(Intent intent) { closeSoon(); super.startActivity(intent); }
        @Override public void startActivity(Intent intent, Bundle options) { closeSoon(); super.startActivity(intent, options); }
    }

    // ------------------------------------------------------------------ lifecycle

    public Panel(Context base, Host host) {
        this.ctx = new PanelContext(base);
        this.theme = new ContextThemeWrapper(base, android.R.style.Theme_Material_NoActionBar);
        this.host = host;
        workerThread = new HandlerThread("ui-worker");
        workerThread.start();
        worker = new Handler(workerThread.getLooper());
        ui = new Handler(Looper.getMainLooper());
        root = buildLayout();
        selectCategory(0, false);
        BackgroundService.sync(ctx);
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

    public View view() { return root; }

    /** Called once the view is attached: gives focus to the first category and reads the values. */
    public void onShown() {
        if (categories.getChildCount() > 0) categories.getChildAt(selectedCategory).requestFocus();
        refreshValues();
    }

    /** Called when the panel comes back after another screen (activity mode). */
    public void onResume() { if (!stack.isEmpty()) refreshValues(); }

    public void destroy() {
        if (destroyed) return;
        destroyed = true;
        for (AlertDialog d : dialogs) { try { d.dismiss(); } catch (RuntimeException ignored) { } }
        dialogs.clear();
        workerThread.quitSafely();
    }

    private void closeSoon() { ui.post(new Runnable() { public void run() { host.close(); } }); }

    // ------------------------------------------------------------------ layout

    private int dp(float v) { return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, ctx.getResources().getDisplayMetrics()); }

    /** Panel opacity in percent (Settings+ > System > Panel opacity), 40..100. */
    static int opacity(Context c) {
        int v = Backends.prefs(c).getInt(OPACITY_KEY, 100);
        return Math.max(40, Math.min(100, v));
    }

    private static int alpha(int argb, int percent) {
        int a = ((argb >>> 24) * percent) / 100;
        return (a << 24) | (argb & 0xFFFFFF);
    }

    private GradientDrawable panelBackground(int top, int bottom, boolean leftCorners) {
        int o = opacity(ctx);
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{alpha(top, o), alpha(bottom, o)});
        float r = dp(18);
        g.setCornerRadii(leftCorners ? new float[]{r, r, 0, 0, 0, 0, r, r} : new float[]{0, 0, r, r, r, r, 0, 0});
        return g;
    }

    /** Root view that turns Back into "up one level" (an overlay window has no activity to do it). */
    private final class RootLayout extends FrameLayout {
        RootLayout(Context c) { super(c); }
        @Override public boolean dispatchKeyEvent(KeyEvent e) {
            if (e.getKeyCode() == KeyEvent.KEYCODE_BACK || e.getKeyCode() == KeyEvent.KEYCODE_ESCAPE) {
                if (e.getAction() == KeyEvent.ACTION_UP && !e.isCanceled()) back();
                return true;
            }
            return super.dispatchKeyEvent(e);
        }
    }

    private View buildLayout() {
        FrameLayout frame = new RootLayout(theme);
        frame.setBackgroundColor(SCRIM);

        LinearLayout panel = new LinearLayout(theme);
        panel.setOrientation(LinearLayout.HORIZONTAL);
        int screenH = ctx.getResources().getDisplayMetrics().heightPixels;
        int height = Math.min(screenH - dp(32), dp(600));
        FrameLayout.LayoutParams plp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, height, Gravity.START | Gravity.CENTER_VERTICAL);
        plp.leftMargin = dp(16);
        frame.addView(panel, plp);

        LinearLayout left = new LinearLayout(theme);
        left.setOrientation(LinearLayout.VERTICAL);
        left.setBackground(panelBackground(0xED30383C, 0xEF1D2325, true));
        left.setPadding(dp(10), dp(22), dp(10), dp(16));
        TextView title = text("Settings+", 20, TEXT, true);
        title.setPadding(dp(12), 0, 0, dp(16));
        left.addView(title);
        categories = new LinearLayout(theme);
        categories.setOrientation(LinearLayout.VERTICAL);
        left.addView(categories);
        List<Page> pages = Catalog.root();
        for (int i = 0; i < pages.size(); i++) categories.addView(categoryRow(pages.get(i), i));
        panel.addView(left, new LinearLayout.LayoutParams(dp(176), ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout right = new LinearLayout(theme);
        right.setOrientation(LinearLayout.VERTICAL);
        right.setBackground(panelBackground(0xFA22282B, 0xFC151B1E, false));
        right.setPadding(dp(16), dp(22), dp(16), dp(10));
        banner = text("", 12, 0xFFFFCC80, false);
        banner.setVisibility(View.GONE);
        banner.setPadding(dp(8), 0, 0, dp(6));
        right.addView(banner);
        pageTitle = text("", 20, TEXT, true);
        pageTitle.setPadding(dp(8), 0, 0, 0);
        right.addView(pageTitle);
        pageIntro = text("", 12, DIM, false);
        pageIntro.setPadding(dp(8), dp(4), 0, dp(8));
        right.addView(pageIntro);
        scroll = new ScrollView(theme);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        rows = new LinearLayout(theme);
        rows.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(rows);
        right.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        TextView hint = text("◀ ▶ change   OK select   BACK return", 11, DIM, false);
        hint.setPadding(dp(8), dp(6), 0, 0);
        right.addView(hint);
        panel.addView(right, new LinearLayout.LayoutParams(dp(460), ViewGroup.LayoutParams.MATCH_PARENT));
        return frame;
    }

    private TextView text(String s, int sp, int color, boolean bold) {
        TextView t = new TextView(theme);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    /** Text that turns dark while its row has the focus (the focused row is white). */
    private TextView rowText(String s, int sp, int normal, int focused) {
        TextView t = text(s, sp, normal, false);
        t.setDuplicateParentStateEnabled(true);
        t.setTextColor(new ColorStateList(new int[][]{{android.R.attr.state_focused}, {android.R.attr.state_selected}, {}},
            new int[]{focused, focused, normal}));
        return t;
    }

    private StateListDrawable focusBackground(boolean category) {
        GradientDrawable on = new GradientDrawable();
        on.setColor(0xFFFFFFFF);
        on.setCornerRadius(dp(10));
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[]{android.R.attr.state_focused}, on);
        if (category) {
            GradientDrawable sel = new GradientDrawable();
            sel.setColor(0x26FFFFFF);
            sel.setCornerRadius(dp(10));
            s.addState(new int[]{android.R.attr.state_activated}, sel);
        }
        s.addState(new int[]{}, new ColorDrawable(Color.TRANSPARENT));
        return s;
    }

    private View categoryRow(final Page p, final int index) {
        TextView t = rowText(p.title, 16, TEXT, FOCUS_TEXT);
        t.setDuplicateParentStateEnabled(false);
        t.setPadding(dp(12), dp(10), dp(8), dp(10));
        t.setFocusable(true);
        t.setBackground(focusBackground(true));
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
                if (code == KeyEvent.KEYCODE_DPAD_LEFT) return true;   // stay in the panel
                return false;
            }
        });
        return t;
    }

    private void selectCategory(int index, boolean focusRows) {
        selectedCategory = index;
        for (int i = 0; i < categories.getChildCount(); i++) categories.getChildAt(i).setActivated(i == index);
        stack.clear();
        stack.add(Catalog.root().get(index));
        String id = stack.get(0).id;
        root.setBackgroundColor("picture".equals(id) || "light".equals(id) ? Color.TRANSPARENT : SCRIM);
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
        LinearLayout r = new LinearLayout(theme);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(dp(12), dp(9), dp(12), dp(9));
        r.setFocusable(true);
        r.setBackground(focusBackground(false));
        LinearLayout texts = new LinearLayout(theme);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setDuplicateParentStateEnabled(true);
        texts.addView(rowText(item.title + (item.type == Item.Type.LINK ? "  ›" : ""), 15, TEXT, FOCUS_TEXT));
        RowViews rv = new RowViews();
        rv.root = r;
        rv.summary = rowText(item.summary == null ? "" : item.summary, 11, DIM, FOCUS_DIM);
        rv.summary.setVisibility(item.summary == null && item.status == null ? View.GONE : View.VISIBLE);
        texts.addView(rv.summary);
        r.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        LinearLayout right = new LinearLayout(theme);
        right.setOrientation(LinearLayout.VERTICAL);
        right.setGravity(Gravity.END);
        right.setDuplicateParentStateEnabled(true);
        rv.value = rowText("", 14, ACCENT, FOCUS_TEXT);
        rv.value.setGravity(Gravity.END);
        right.addView(rv.value);
        if (item.type == Item.Type.SLIDER) {
            rv.bar = new ProgressBar(theme, null, android.R.attr.progressBarStyleHorizontal);
            rv.bar.setMax(1000);
            right.addView(rv.bar, new LinearLayout.LayoutParams(dp(130), dp(6)));
        }
        r.addView(right, new LinearLayout.LayoutParams(item.type == Item.Type.INFO ? dp(200) : ViewGroup.LayoutParams.WRAP_CONTENT,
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

    /** Back: up one page, then to the categories, then close the panel. */
    public void back() {
        if (stack.size() > 1) {
            Page leaving = stack.remove(stack.size() - 1);
            showPage(false);
            Page now = stack.get(stack.size() - 1);
            for (int i = 0; i < now.items.size(); i++) if (now.items.get(i).link == leaving) { rows.getChildAt(i).requestFocus(); return; }
            focusFirstRow();
            return;
        }
        View f = root.findFocus();
        if (f != null && f.getParent() == rows) { categories.getChildAt(selectedCategory).requestFocus(); return; }
        host.close();
    }

    // ------------------------------------------------------------------ values

    private Object[] loadChoices(Item i) {
        try {
            Object[] r = i.choices.load(ctx);
            if (r != null && ((int[]) r[0]).length == ((String[]) r[1]).length) return r;
        } catch (Throwable t) { android.util.Log.w("SettingsPlus", "choices " + i.id, t); }
        return null;
    }

    private void refreshValues() {
        if (destroyed) return;
        final Page p = stack.get(stack.size() - 1);
        final List<Item> items = new ArrayList<>(p.items);
        worker.post(new Runnable() {
            public void run() {
                for (final Item i : items) {
                    final Object[] ch = i.choices != null ? loadChoices(i) : null;
                    final int v = i.backend != null ? i.backend.read(ctx) : Middleware.UNAVAILABLE;
                    final int max = i.range != null ? i.range.max(ctx) : i.max;
                    final String info = i.info != null ? safe(i.info, ctx) : null;
                    final String status = i.status != null ? safe(i.status, ctx) : null;
                    final String text = i.text != null ? display(i, i.text.get(ctx)) : null;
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
                if (latest == null || latest != v || destroyed) return;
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
        else if (i.guard != null) msg = i.guard.check(ctx, v);
        if (msg == null) {
            boolean ok = i.backend.write(ctx, v);
            if (ok && i.after != null) i.after.run(ctx, v);
            if (i.verify) {
                SystemClock.sleep(250);
                actual = i.backend.read(ctx);
                if (actual != v) msg = i.refusedMessage != null ? i.refusedMessage : "The projector did not accept this change.";
            } else if (!ok) msg = "Busy, try again in a moment.";
        }
        actual = i.verify || msg != null ? i.backend.read(ctx) : v;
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
                    show(dialog().setTitle(i.title).setMessage(i.confirm)
                        .setPositiveButton("Continue", new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) { run(i); } })
                        .setNegativeButton("Cancel", null));
                } else run(i);
                break;
            case TEXT: editText(i); break;
            default: break;
        }
    }

    private AlertDialog.Builder dialog() {
        return new AlertDialog.Builder(new ContextThemeWrapper(ctx, android.R.style.Theme_Material_Dialog_Alert));
    }

    /** Shows a dialog above the panel (as an overlay window when the panel is one). */
    private AlertDialog show(AlertDialog.Builder b) {
        final AlertDialog d = b.create();
        if (host.overlay() && d.getWindow() != null) d.getWindow().setType(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY);
        d.setOnDismissListener(new DialogInterface.OnDismissListener() { public void onDismiss(DialogInterface x) { dialogs.remove(d); } });
        dialogs.add(d);
        try { d.show(); } catch (RuntimeException e) { dialogs.remove(d); toast("Cannot open this dialog."); }
        return d;
    }

    private void choose(final Item i) {
        Integer cur = values.get(i);
        int sel = cur == null ? -1 : i.indexOf(cur);
        show(dialog().setTitle(i.title)
            .setSingleChoiceItems(i.labels, sel, new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int which) {
                    d.dismiss();
                    int v = i.values[which];
                    values.put(i, v);
                    draw(i);
                    scheduleWrite(i, v, 0);
                }
            }));
    }

    private void run(final Item i) {
        worker.post(new Runnable() {
            public void run() {
                String r;
                try { r = i.action.run(ctx); } catch (Throwable t) { r = "Failed: " + t.getMessage(); }
                final String msg = r;
                ui.post(new Runnable() { public void run() { if (msg != null) toast(msg); } });
                refreshValues();
            }
        });
    }

    private void editText(final Item i) {
        final EditText e = new EditText(new ContextThemeWrapper(ctx, android.R.style.Theme_Material_Dialog_Alert));
        e.setSingleLine(true);
        e.setInputType(i.secret ? InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD : InputType.TYPE_CLASS_TEXT);
        if (!i.secret) e.setText(i.text.get(ctx));
        show(dialog().setTitle(i.title).setView(e)
            .setPositiveButton("Save", new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int w) {
                    final String v = e.getText().toString();
                    worker.post(new Runnable() { public void run() {
                        final String err = i.text.set(ctx, v);
                        ui.post(new Runnable() { public void run() { if (err != null) toast(err); } });
                        refreshValues();
                    } });
                }
            })
            .setNegativeButton("Cancel", null));
    }

    private void toast(String s) { Toast.makeText(ctx.getApplicationContext(), s, Toast.LENGTH_LONG).show(); }
}
