package org.settingsplus.ime;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.inputmethodservice.InputMethodService;
import android.os.Build;
import android.os.Bundle;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.text.InputType;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.ArrayList;

/**
 * Settings+ on-screen keyboard for the remote: the D-pad moves a highlight over the keys, OK types.
 * English, French and Russian letters, symbols, cursor keys, paste, voice typing (Android speech
 * recogniser, if the projector has one) and "From phone" (opens Send from phone; the text arrives on the
 * clipboard, then Paste). Used only after the user picks it (Settings+ > System > On-screen keyboard).
 */
public final class Keyboard extends InputMethodService {
    static final String TAG = "SettingsPlus";
    static final String PREFS = "keyboard", KEY_LANG = "lang";

    private LinearLayout root;
    private TextView status;
    private String[][] rows;
    private TextView[][] views;
    private int row = 1, col = 0, lang;
    private boolean shift, symbols, capsLock;
    private SpeechRecognizer recognizer;

    @Override public void onCreate() {
        super.onCreate();
        lang = getSharedPreferences(PREFS, MODE_PRIVATE).getInt(KEY_LANG, 0);
    }

    @Override public boolean onEvaluateInputViewShown() { return true; }
    @Override public boolean onEvaluateFullscreenMode() { return false; }

    @Override public View onCreateInputView() {
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xF0202428);
        int pad = dp(8);
        root.setPadding(dp(48), pad, dp(48), pad);
        status = new TextView(this);
        status.setTextColor(0xFFB0BEC5);
        status.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        status.setVisibility(View.GONE);
        build();
        return root;
    }

    @Override public void onStartInputView(EditorInfo info, boolean restarting) {
        super.onStartInputView(info, restarting);
        symbols = info != null && (info.inputType & InputType.TYPE_MASK_CLASS) == InputType.TYPE_CLASS_NUMBER;
        shift = false; capsLock = false;
        if (root != null) build();
    }

    @Override public void onFinishInputView(boolean finishing) {
        stopVoice();
        super.onFinishInputView(finishing);
    }

    @Override public void onDestroy() { stopVoice(); super.onDestroy(); }

    private void build() {
        rows = KeyboardLayout.rows(lang, symbols, shift || capsLock);
        root.removeAllViews();
        root.addView(status);
        views = new TextView[rows.length][];
        for (int r = 0; r < rows.length; r++) {
            LinearLayout line = new LinearLayout(this);
            line.setOrientation(LinearLayout.HORIZONTAL);
            views[r] = new TextView[rows[r].length];
            for (int k = 0; k < rows[r].length; k++) {
                TextView t = new TextView(this);
                t.setText(KeyboardLayout.label(rows[r][k], lang));
                t.setGravity(Gravity.CENTER);
                t.setTextColor(Color.WHITE);
                t.setTextSize(TypedValue.COMPLEX_UNIT_SP, KeyboardLayout.isText(rows[r][k]) ? 20 : 15);
                t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(44), KeyboardLayout.weight(rows[r][k]));
                lp.setMargins(dp(3), dp(3), dp(3), dp(3));
                line.addView(t, lp);
                views[r][k] = t;
                final int rr = r, kk = k;
                t.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { row = rr; col = kk; press(); } });
            }
            root.addView(line, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        }
        int[] rc = KeyboardLayout.move(rows, row, col, 0, 0);
        row = rc[0]; col = rc[1];
        paint();
    }

    private void paint() {
        for (int r = 0; r < views.length; r++) for (int k = 0; k < views[r].length; k++) {
            boolean sel = r == row && k == col;
            String key = rows[r][k];
            boolean on = (KeyboardLayout.SHIFT.equals(key) && (shift || capsLock));
            GradientDrawable g = new GradientDrawable();
            g.setCornerRadius(dp(6));
            g.setColor(sel ? 0xFF4FC3F7 : on ? 0xFF546E7A : KeyboardLayout.isText(key) ? 0xFF37474F : 0xFF2E3B42);
            views[r][k].setBackground(g);
            views[r][k].setTextColor(sel ? Color.BLACK : Color.WHITE);
        }
    }

    @Override public boolean onKeyDown(int code, KeyEvent e) {
        if (!isInputViewShown() || rows == null) return super.onKeyDown(code, e);
        int[] next = null;
        switch (code) {
            case KeyEvent.KEYCODE_DPAD_UP: next = KeyboardLayout.move(rows, row, col, -1, 0); break;
            case KeyEvent.KEYCODE_DPAD_DOWN: next = KeyboardLayout.move(rows, row, col, 1, 0); break;
            case KeyEvent.KEYCODE_DPAD_LEFT: next = KeyboardLayout.move(rows, row, col, 0, -1); break;
            case KeyEvent.KEYCODE_DPAD_RIGHT: next = KeyboardLayout.move(rows, row, col, 0, 1); break;
            case KeyEvent.KEYCODE_DPAD_CENTER: case KeyEvent.KEYCODE_ENTER: case KeyEvent.KEYCODE_NUMPAD_ENTER:
                if (e.getRepeatCount() == 0) press();
                return true;
            case KeyEvent.KEYCODE_DEL: deleteBefore(); return true;
            default:
                if (code >= KeyEvent.KEYCODE_0 && code <= KeyEvent.KEYCODE_9) { commit(String.valueOf((char) ('0' + code - KeyEvent.KEYCODE_0))); return true; }
                return super.onKeyDown(code, e);
        }
        row = next[0]; col = next[1];
        paint();
        return true;
    }

    @Override public boolean onKeyUp(int code, KeyEvent e) {
        if (!isInputViewShown()) return super.onKeyUp(code, e);
        switch (code) {
            case KeyEvent.KEYCODE_DPAD_UP: case KeyEvent.KEYCODE_DPAD_DOWN: case KeyEvent.KEYCODE_DPAD_LEFT: case KeyEvent.KEYCODE_DPAD_RIGHT:
            case KeyEvent.KEYCODE_DPAD_CENTER: case KeyEvent.KEYCODE_ENTER: case KeyEvent.KEYCODE_NUMPAD_ENTER: case KeyEvent.KEYCODE_DEL:
                return true;
            default: return super.onKeyUp(code, e);
        }
    }

    private void press() {
        String key = rows[row][col];
        switch (key) {
            case KeyboardLayout.SHIFT:
                if (capsLock) { capsLock = false; shift = false; } else if (shift) { capsLock = true; } else shift = true;
                build(); return;
            case KeyboardLayout.DELETE: deleteBefore(); return;
            case KeyboardLayout.SYMBOLS: symbols = true; build(); return;
            case KeyboardLayout.LETTERS: symbols = false; build(); return;
            case KeyboardLayout.LANG:
                lang = (lang + 1) % KeyboardLayout.LANGS.length;
                getSharedPreferences(PREFS, MODE_PRIVATE).edit().putInt(KEY_LANG, lang).apply();
                build(); return;
            case KeyboardLayout.SPACE: commit(" "); return;
            case KeyboardLayout.ENTER: enter(); return;
            case KeyboardLayout.LEFT: caret(KeyEvent.KEYCODE_DPAD_LEFT); return;
            case KeyboardLayout.RIGHT: caret(KeyEvent.KEYCODE_DPAD_RIGHT); return;
            case KeyboardLayout.PASTE: paste(); return;
            case KeyboardLayout.VOICE: voice(); return;
            case KeyboardLayout.PHONE: phone(); return;
            default:
                commit(key);
                if (shift && !capsLock) { shift = false; build(); }
        }
    }

    private void commit(String text) {
        InputConnection ic = getCurrentInputConnection();
        if (ic != null) ic.commitText(text, 1);
    }

    private void deleteBefore() {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        CharSequence sel = ic.getSelectedText(0);
        if (sel != null && sel.length() > 0) ic.commitText("", 1);
        else ic.deleteSurroundingText(1, 0);
    }

    private void caret(int code) {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        ic.sendKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, code));
        ic.sendKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, code));
    }

    private void enter() {
        EditorInfo info = getCurrentInputEditorInfo();
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        int action = info == null ? EditorInfo.IME_ACTION_NONE : info.imeOptions & EditorInfo.IME_MASK_ACTION;
        boolean multiLine = info != null && (info.inputType & InputType.TYPE_TEXT_FLAG_MULTI_LINE) != 0;
        if (!multiLine && action != EditorInfo.IME_ACTION_NONE && action != EditorInfo.IME_ACTION_UNSPECIFIED
            && (info.imeOptions & EditorInfo.IME_FLAG_NO_ENTER_ACTION) == 0) {
            ic.performEditorAction(action);
        } else if (multiLine) {
            ic.commitText("\n", 1);
        } else {
            ic.sendKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER));
            ic.sendKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER));
        }
    }

    private void paste() {
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        ClipData clip = cm == null ? null : cm.getPrimaryClip();
        if (clip == null || clip.getItemCount() == 0) { say("The clipboard is empty."); return; }
        CharSequence t = clip.getItemAt(0).coerceToText(this);
        if (t != null && t.length() > 0) commit(t.toString());
    }

    private void phone() {
        say("Send the text from your phone, then choose Paste.");
        org.settingsplus.transfer.PhoneTransfer.open(this);
    }

    private void voice() {
        if (recognizer != null) { stopVoice(); say(null); return; }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) { say("No speech recogniser is installed on this projector."); return; }
        if (Build.VERSION.SDK_INT >= 23 && checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            startActivity(new Intent(this, KeyboardPermission.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            return;
        }
        recognizer = SpeechRecognizer.createSpeechRecognizer(this);
        recognizer.setRecognitionListener(new RecognitionListener() {
            public void onReadyForSpeech(Bundle b) { say("Speak now\u2026"); }
            public void onBeginningOfSpeech() { }
            public void onRmsChanged(float v) { }
            public void onBufferReceived(byte[] b) { }
            public void onEndOfSpeech() { say("\u2026"); }
            public void onError(int error) { say("Voice typing stopped (error " + error + ")."); release(); }
            public void onResults(Bundle b) {
                ArrayList<String> r = b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                if (r != null && !r.isEmpty()) commit(r.get(0));
                say(null);
                release();
            }
            public void onPartialResults(Bundle b) { }
            public void onEvent(int t, Bundle b) { }
        });
        Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, KeyboardLayout.SPEECH_LOCALES[lang])
            .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1);
        try { recognizer.startListening(i); } catch (RuntimeException e) { Log.w(TAG, "voice: " + e); say("Voice typing is not available."); release(); }
    }

    private void release() { if (recognizer != null) { recognizer.destroy(); recognizer = null; } }

    private void stopVoice() {
        if (recognizer != null) { try { recognizer.cancel(); } catch (RuntimeException ignored) { } release(); }
    }

    private void say(String text) {
        if (status == null) return;
        status.setText(text == null ? "" : text);
        status.setVisibility(text == null ? View.GONE : View.VISIBLE);
    }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }
}
