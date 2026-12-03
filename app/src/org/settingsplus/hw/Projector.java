package org.settingsplus.hw;

/** Named reads and writes shared by the UI, Gaming mode, AutoRestore and MQTT. */
public final class Projector {
    private Projector() { }

    private static Middleware mw() { return Middleware.get(); }

    public static int vrr() { return mw().getVrr(); }
    public static int allm() { return mw().getAllm(); }
    public static int highRefresh() { return mw().tvGet(Keys.GET_HIGH_REFRESH); }
    public static int lowLatencyMode() { return mw().tvGet(Keys.AUTO_LOW_LATENCY_MODE); }
    public static int lowLatencyLevel() { return mw().tvGet(Keys.AUTO_LOW_LATENCY_LEVEL); }
    public static int lowLatencyActive() { return mw().tvGet(Keys.GET_LOW_LATENCY_ACTIVE); }
    public static int gameLowLatency() { return mw().tvGet(Keys.GAME_LOW_LATENCY); }
    public static int pictureMode() { return mw().tvGet(Keys.GET_PICTURE_MODE); }
    public static int aiDbl() { return mw().dlpGet(Keys.DLP_AI_DBL); }
    public static int iris() { return mw().dlpGet(Keys.DLP_DYNAMIC_IRIS); }
    public static int contrastAuto() { return mw().dlpGet(Keys.DLP_CONTRAST_AUTO); }
    public static int brightness() { return mw().tvGet(Keys.GET_BRIGHTNESS, 0); }

    public static void setVrr(boolean on) { mw().setVrr(on ? 1 : 0); }
    public static void setAllm(boolean on) { mw().setAllm(on ? 1 : 0); }
    public static void setHighRefresh(boolean on) { mw().tvSet(Keys.SET_HIGH_REFRESH, on ? 1 : 0, -1); }
    public static void setLowLatencyMode(int v) { mw().tvSet(Keys.AUTO_LOW_LATENCY_MODE, v, -1); }
    public static void setLowLatencyLevel(int v) { mw().tvSet(Keys.AUTO_LOW_LATENCY_LEVEL, v, -1); }
    public static void setAiDbl(boolean on) { mw().dlpSet(Keys.DLP_AI_DBL, on ? 1 : 0); }
    public static void setPictureMode(int mode) { mw().tvSet(Keys.SET_PICTURE_MODE, mode, 0); }

    /** Why AI Dynamic Black Level 2.0 cannot be switched on now, or null. Same rules as the stock Video page. */
    public static String aiDblBlocker() {
        if (vrr() == 1) return "AI Dynamic Black is unavailable while VRR is on.";
        if (highRefresh() == 1) return "AI Dynamic Black is unavailable while high refresh rate is on.";
        if (pictureMode() == Keys.PM_OFFICE_OVERLAP) return "AI Dynamic Black is unavailable in this picture mode.";
        return null;
    }
}
