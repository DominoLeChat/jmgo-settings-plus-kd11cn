package org.settingsplus.extra;

import android.content.Context;
import org.settingsplus.hw.Device;
import org.settingsplus.hw.Keys;
import org.settingsplus.hw.Middleware;

/**
 * Brightness and iris steps used by the quick actions. Brightness uses the projector's own manual
 * brightness setting (10 levels, as in the original settings app); below level 1 the video dimmer takes
 * over ("smart brightness"). The iris steps move the fixed aperture.
 */
public final class Light {
    private Light() { }

    /** Level 1..10 from the raw 0..100 value (the original app stores (level-1)*11, and 100 for level 10). */
    public static int level(int raw) {
        if (raw == 100) return 10;
        if (raw >= 0 && raw <= 88 && raw % 11 == 0) return raw / 11 + 1;
        if (raw < 0) return -1;
        return Math.max(1, Math.min(10, raw / 11 + 1));
    }

    public static int raw(int level) { level = Math.max(1, Math.min(10, level)); return level == 10 ? 100 : (level - 1) * 11; }

    public static int brightnessLevel() {
        int raw = Middleware.get().dlpGet(Keys.DLP_LIGHT_LEVEL);
        return raw == Middleware.UNAVAILABLE ? -1 : level(raw);
    }

    /** Sets brightness level 1..10 (switches the preset to manual first). */
    public static boolean setBrightnessLevel(int level) {
        if (!Device.writesAllowed()) return false;
        Middleware mw = Middleware.get();
        if (mw.dlpGet(Keys.DLP_LIGHT_MODE) != -1 && mw.dlpSet(Keys.DLP_LIGHT_MODE, -1) == Middleware.UNAVAILABLE) return false;
        return mw.dlpSet(Keys.DLP_LIGHT_LEVEL, raw(level)) != Middleware.UNAVAILABLE;
    }

    public static void stepBrightness(Context c, int dir) {
        int cur = brightnessLevel();
        if (cur < 0) { Osd.message(c, "Brightness is unavailable"); return; }
        int next = Math.max(1, Math.min(10, cur + dir));
        if (next != cur && !setBrightnessLevel(next)) { Osd.message(c, "Could not apply the change"); return; }
        Osd.show(c, "Brightness  " + next + "/10", next, 10);
    }

    /** Fixed aperture one step more open (+1) or closed (-1). Refused while the dynamic iris is on. */
    public static void stepIris(Context c, int dir) {
        if (!Device.writesAllowed()) { Osd.message(c, "Not available on this projector"); return; }
        Middleware mw = Middleware.get();
        if (mw.dlpGet(Keys.DLP_DYNAMIC_IRIS) == 1) { Osd.message(c, "Turn the dynamic iris off first"); return; }
        int gears = mw.dlpGet(Keys.DLP_APERTURE_GEARS);
        int max = gears > 0 && gears <= 32 ? gears - 1 : 5;
        int cur = mw.dlpGet(Keys.DLP_APERTURE_GEAR);
        if (cur == Middleware.UNAVAILABLE) { Osd.message(c, "Iris is unavailable"); return; }
        int next = Math.max(0, Math.min(max, cur + dir));
        if (next != cur) mw.dlpSet(Keys.DLP_APERTURE_GEAR, next);
        Osd.show(c, "Iris  " + (next + 1) + "/" + (max + 1), next + 1, max + 1);
    }

    /**
     * Smart brightness: one ladder from the darkest dimmer step (-7) through brightness 1..10.
     * Going down from brightness 1 enables the video dimmer; going up from it removes the dimmer first.
     */
    public static void stepSmart(Context c, int dir) {
        int dim = VideoDimmer.step(c);
        int pos = dim > 0 ? -dim : brightnessLevel();
        if (pos == -1 && dim == 0) { Osd.message(c, "Brightness is unavailable"); return; }
        int next = Math.max(-VideoDimmer.STEPS, Math.min(10, pos + dir));
        if (next == 0) next = dir > 0 ? 1 : -1;
        if (next < 0) {
            if (dim == 0 && brightnessLevel() != 1) setBrightnessLevel(1);
            VideoDimmer.setStep(c, -next);
            Osd.show(c, "Brightness  dimmed " + (-next) + "/" + VideoDimmer.STEPS, VideoDimmer.STEPS + next, 10 + VideoDimmer.STEPS);
        } else {
            if (dim > 0) VideoDimmer.setStep(c, 0);
            if (next != brightnessLevel()) setBrightnessLevel(next);
            Osd.show(c, "Brightness  " + next + "/10", VideoDimmer.STEPS + next, 10 + VideoDimmer.STEPS);
        }
    }
}
