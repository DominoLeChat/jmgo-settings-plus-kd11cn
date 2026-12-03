package org.settingsplus.mqtt;

import android.content.Context;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.settingsplus.core.Catalog;
import org.settingsplus.core.Item;
import org.settingsplus.core.Page;
import org.settingsplus.feature.BackgroundService;

/** Settings pages of the MQTT / Home Assistant module. Everything is OFF by default. */
public final class MqttPages {
    private MqttPages() { }

    private static MqttSettings st(Context c) { return new MqttSettings(c); }

    private static void apply(Context c) { BackgroundService.sync(c); MqttService.applySettings(c); }

    private static Item bool(String id, String title, final String key, final boolean def) {
        Item i = new Item(id, Item.Type.TOGGLE, title);
        i.backend = new Item.Backend() {
            public int read(Context c) { return st(c).p.getBoolean(key, def) ? 1 : 0; }
            public boolean write(Context c, int v) { st(c).putBool(key, v == 1); apply(c); return true; }
        };
        return i;
    }

    private static Item text(String id, String title, final String key, final String hint) {
        Item i = new Item(id, Item.Type.TEXT, title);
        i.text = new Item.Text() {
            public String get(Context c) { return st(c).p.getString(key, ""); }
            public String set(Context c, String v) { st(c).putString(key, v); apply(c); return null; }
        };
        if (hint != null) i.summary(hint);
        return i;
    }

    private static Item number(String id, String title, final String key, final int def, final int lo, final int hi) {
        Item i = new Item(id, Item.Type.TEXT, title);
        i.text = new Item.Text() {
            public String get(Context c) { return Integer.toString(st(c).p.getInt(key, def)); }
            public String set(Context c, String v) {
                int n;
                try { n = Integer.parseInt(v.trim()); } catch (NumberFormatException e) { return "Enter a number."; }
                if (n < lo || n > hi) return "Allowed range: " + lo + "–" + hi + ".";
                st(c).putInt(key, n); apply(c); return null;
            }
        };
        return i;
    }

    public static Page main() {
        Page p = new Page("mqtt", "MQTT / Home Assistant")
            .intro("Publishes the projector state to an MQTT broker, with Home Assistant discovery. Plain TCP (no TLS): use it on a trusted network.");
        p.add(bool("mqtt_enabled", "Enable MQTT", "enabled", false));
        p.add(text("mqtt_host", "Broker host", "host", "Name or address of your broker"));
        p.add(number("mqtt_port", "Port", "port", 1883, 1, 65535));
        p.add(text("mqtt_user", "Username", "user", null));
        Item pw = new Item("mqtt_password", Item.Type.TEXT, "Password");
        pw.secret = true;
        pw.text = new Item.Text() {
            public String get(Context c) { return st(c).hasPassword() ? "set" : ""; }
            public String set(Context c, String v) { String err = st(c).setPassword(v); apply(c); return err; }
        };
        pw.summary("Stored encrypted with a key kept in the Android Keystore");
        p.add(pw);
        p.add(Catalog.action("mqtt_test", "Test connection", new Item.Action() {
            public String run(Context c) {
                final CountDownLatch done = new CountDownLatch(1);
                final String[] result = new String[1];
                MqttService.get(c).testConnection(new Runnable() { public void run() { done.countDown(); } }, result);
                try { done.await(10, TimeUnit.SECONDS); } catch (InterruptedException ignored) { }
                return result[0] == null ? "No answer from the broker." : result[0];
            }
        }));
        p.add(Catalog.info("mqtt_status", "Status", new Item.Info() {
            public String text(Context c) {
                MqttService s = MqttService.get(c);
                return s.statusText() + " · last error: " + s.lastErrorText();
            }
        }));
        p.add(Catalog.link("mqtt_advanced", advanced()));
        return p;
    }

    private static Page advanced() {
        Page p = new Page("mqtt_advanced", "Advanced");
        p.add(text("mqtt_client_id", "Client ID", "client_id", "Empty = automatic"));
        p.add(text("mqtt_prefix", "Topic prefix", "prefix", "Empty = automatic"));
        p.add(text("mqtt_discovery", "Home Assistant discovery prefix", "discovery", "Empty = homeassistant"));
        p.add(number("mqtt_interval", "Publish interval (seconds)", "interval", 60, 30, 600));
        for (int g = 0; g < MqttSettings.GROUPS.length; g++)
            p.add(bool("mqtt_grp_" + MqttSettings.GROUPS[g], "Publish: " + MqttSettings.GROUP_LABELS[g], "grp_" + MqttSettings.GROUPS[g], true));
        p.add(bool("mqtt_control", "Allow control from MQTT", "control", true)
            .summary("Has no effect until MQTT is enabled"));
        p.add(bool("mqtt_hardware", "Allow hardware controls", "hardware", false)
            .summary("Iris, Contrast Auto, AI Dynamic Black from Home Assistant"));
        p.add(bool("mqtt_sensitive", "Publish sensitive data", "sensitive", false)
            .summary("Wi-Fi name, access point, IP address, foreground app"));
        p.add(bool("mqtt_standby", "Stay connected in standby", "standby_connected", true));
        p.add(Catalog.info("mqtt_counters", "Module counters", new Item.Info() {
            public String text(Context c) { return MqttService.get(c).countersText(); }
        }));
        return p;
    }
}
