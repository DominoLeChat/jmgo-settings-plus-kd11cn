package org.settingsplus.mouse;

import android.content.Context;
import android.content.Intent;
import org.settingsplus.core.Catalog;
import org.settingsplus.core.Item;
import org.settingsplus.core.Page;

/** "Air mouse" page: calibration, speed, status. */
public final class AirMouseSettings {
    private AirMouseSettings() { }

    public static Page page() {
        Page p = new Page("air_mouse", "Air mouse");
        p.intro("Point the remote at the screen to move a pointer. Give a remote key the action \"Air mouse on/off\" in "
            + "Remote keys; while the pointer is shown, OK clicks and Back turns it off. Needs the JMGO Bluetooth remote "
            + "and the \"Settings+ remote keys\" accessibility service.");
        p.add(Catalog.info("air_mouse_state", "Status", new Item.Info() {
            public String text(Context c) {
                if (RemoteLink.findRemote(c) == null) return "JMGO remote not found (Bluetooth on and remote paired?)";
                if (AirMouse.calibration(c) == null) return "Not calibrated yet";
                return AirMouse.isOn() ? "On" : "Ready (off)";
            }
        }));
        p.add(Catalog.action("air_mouse_calibrate", "Calibrate", new Item.Action() {
            public String run(Context c) {
                c.startActivity(new Intent(c, Calibrator.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                return null;
            }
        })).summary("Once, or if the pointer drifts or moves the wrong way. About 30 seconds.");
        Item speed = new Item("air_mouse_speed", Item.Type.SLIDER, "Pointer speed");
        speed.min = 50; speed.max = 180; speed.step = 10; speed.unit = " %";
        speed.backend = new Item.Backend() {
            public int read(Context c) { return AirMouse.speedPercent(c); }
            public boolean write(Context c, int v) { AirMouse.setSpeedPercent(c, v); return true; }
        };
        speed.summary("Applies the next time the air mouse is turned on.");
        p.add(speed);
        p.add(Catalog.action("air_mouse_reset", "Forget calibration", new Item.Action() {
            public String run(Context c) { AirMouse.saveCalibration(c, null); return "Calibration removed"; }
        })).confirm("Forget the air mouse calibration?");
        return p;
    }
}
