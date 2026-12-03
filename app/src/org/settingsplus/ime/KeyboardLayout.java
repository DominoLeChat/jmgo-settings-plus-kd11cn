package org.settingsplus.ime;

/**
 * Key grid of the Settings+ on-screen keyboard (pure logic, tested on the JVM). A key is either a text
 * to type or one of the special names below. Rows have different lengths; moving up or down keeps the
 * horizontal position as close as possible.
 */
public final class KeyboardLayout {
    private KeyboardLayout() { }

    public static final String SHIFT = "shift", DELETE = "delete", SYMBOLS = "symbols", LETTERS = "letters", LANG = "lang",
        SPACE = "space", ENTER = "enter", LEFT = "left", RIGHT = "right", PASTE = "paste", VOICE = "voice", PHONE = "phone";

    public static final String[] LANGS = {"EN", "FR", "RU"};
    public static final String[] SPEECH_LOCALES = {"en-US", "fr-FR", "ru-RU"};

    static final String DIGITS = "1 2 3 4 5 6 7 8 9 0";
    static final String[][] LETTER_ROWS = {
        {"q w e r t y u i o p", "a s d f g h j k l", "z x c v b n m"},
        {"a z e r t y u i o p", "q s d f g h j k l m", "w x c v b n ' -", "\u00e9 \u00e8 \u00e0 \u00e7 \u00f9 \u00ea \u00e2 \u00ee \u00f4 \u00eb"},
        {"\u0439 \u0446 \u0443 \u043a \u0435 \u043d \u0433 \u0448 \u0449 \u0437 \u0445 \u044a",
         "\u0444 \u044b \u0432 \u0430 \u043f \u0440 \u043e \u043b \u0434 \u0436 \u044d",
         "\u044f \u0447 \u0441 \u043c \u0438 \u0442 \u044c \u0431 \u044e \u0451"},
    };
    static final String[] SYMBOL_ROWS = {"! @ # $ % ^ & * ( )", "- _ = + [ ] { } / \\", ": ; \" ' , ? < > ~ |", "\u20ac \u00a3 \u00b0 \u00b2 \u00ab \u00bb \u2026 \u00a7 \u00b5 `"};

    /** The rows for a language (index into {@link #LANGS}), letters or symbols, shifted or not. */
    public static String[][] rows(int lang, boolean symbols, boolean shift) {
        lang = mod(lang, LANGS.length);
        String[] middle = symbols ? SYMBOL_ROWS : LETTER_ROWS[lang];
        String[][] r = new String[middle.length + 3][];
        r[0] = DIGITS.split(" ");
        for (int i = 0; i < middle.length; i++) {
            String[] keys = middle[i].split(" ");
            if (shift && !symbols) for (int k = 0; k < keys.length; k++) keys[k] = upper(keys[k], lang);
            r[i + 1] = keys;
        }
        // shift + delete around the last letter row
        String[] last = r[middle.length];
        String[] withEdges = new String[last.length + 2];
        withEdges[0] = SHIFT;
        System.arraycopy(last, 0, withEdges, 1, last.length);
        withEdges[withEdges.length - 1] = DELETE;
        r[middle.length] = withEdges;
        r[middle.length + 1] = new String[] {symbols ? LETTERS : SYMBOLS, LANG, ",", SPACE, ".", LEFT, RIGHT, ENTER};
        r[middle.length + 2] = new String[] {PASTE, VOICE, PHONE};
        return r;
    }

    static String upper(String key, int lang) {
        java.util.Locale l = lang == 2 ? new java.util.Locale("ru") : lang == 1 ? java.util.Locale.FRENCH : java.util.Locale.ENGLISH;
        return key.toUpperCase(l);
    }

    /** Text shown on a key. */
    public static String label(String key, int lang) {
        switch (key) {
            case SHIFT: return "\u21e7";
            case DELETE: return "\u232b";
            case SYMBOLS: return "?123";
            case LETTERS: return "ABC";
            case LANG: return LANGS[mod(lang, LANGS.length)];
            case SPACE: return "Space";
            case ENTER: return "\u21b5";
            case LEFT: return "\u2190";
            case RIGHT: return "\u2192";
            case PASTE: return "Paste";
            case VOICE: return "Voice";
            case PHONE: return "From phone";
            default: return key;
        }
    }

    /** Relative width of a key (1 = a letter). */
    public static float weight(String key) {
        switch (key) {
            case SPACE: return 4f;
            case SHIFT: case DELETE: case SYMBOLS: case ENTER: return 1.5f;
            case PASTE: case VOICE: case PHONE: return 3f;
            default: return 1f;
        }
    }

    /** True for keys that type their own text. */
    public static boolean isText(String key) { return key.length() == 1 || (key.length() == 2 && Character.isSurrogate(key.charAt(0))); }

    /**
     * New {row, col} after moving by (dRow, dCol) from {row, col}. Left/right wrap around inside a row;
     * up/down keep the horizontal position (centre of the key) and stop at the edges.
     */
    public static int[] move(String[][] rows, int row, int col, int dRow, int dCol) {
        row = Math.max(0, Math.min(rows.length - 1, row));
        col = Math.max(0, Math.min(rows[row].length - 1, col));
        if (dCol != 0) return new int[] {row, mod(col + dCol, rows[row].length)};
        int target = Math.max(0, Math.min(rows.length - 1, row + dRow));
        if (target == row) return new int[] {row, col};
        float x = centre(rows[row], col);
        String[] t = rows[target];
        int best = 0;
        float bestDist = Float.MAX_VALUE;
        for (int i = 0; i < t.length; i++) {
            float d = Math.abs(centre(t, i) - x);
            if (d < bestDist) { bestDist = d; best = i; }
        }
        return new int[] {target, best};
    }

    static int mod(int a, int n) { int m = a % n; return m < 0 ? m + n : m; }

    /** Horizontal centre of a key, as a fraction of the row width. */
    static float centre(String[] row, int col) {
        float total = 0, before = 0;
        for (int i = 0; i < row.length; i++) { if (i < col) before += weight(row[i]); total += weight(row[i]); }
        return (before + weight(row[col]) / 2f) / total;
    }
}
