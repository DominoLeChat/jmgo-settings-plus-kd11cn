package com.jmgo.setting.mqtt;

import java.util.*;

public class ClientTest {
    static int fails = 0;
    static void check(String name, boolean ok) { System.out.println((ok ? "PASS " : "FAIL ") + name); if (!ok) fails++; }
    public static void main(String[] a) throws Exception {
        int port = Integer.parseInt(a[0]);
        final List<String> got = new ArrayList<>();
        MqttClient.Listener l = (t, p, r) -> got.add(t + "=" + new String(p) + (r ? "(retained)" : ""));
        MqttClient c = new MqttClient();
        // 1. connect with will
        c.connect("127.0.0.1", port, "jmgo-test", "ha", "secret", 2, "t/avail", "offline".getBytes(), true, 3000, l);
        check("connect+CONNACK", c.isOpen());
        c.publish("t/avail", "online".getBytes(), true);
        c.subscribe("t/cmd/#");
        long end = MqttClient.now() + 2500;
        while (MqttClient.now() < end && got.size() < 2) c.poll(200);
        check("receive live message", got.contains("t/cmd/x=ON"));
        check("receive retained flag", got.contains("t/cmd/r=OLD(retained)"));
        // 2. keepalive pings with no traffic (keepalive 2s -> ping at 1.6s)
        end = MqttClient.now() + 5200;
        int wakes = 0;
        while (MqttClient.now() < end) { long w = Math.min(c.msToPing(), 5000); c.poll(w); c.pingIfDue(); wakes++; }
        check("stays connected through ping cycle (wakes=" + wakes + ", expect <= 8)", c.isOpen() && wakes <= 8);
        // 3. wakeup() interrupts poll
        Thread t = new Thread(() -> { try { Thread.sleep(300); } catch (Exception e) { } c.wakeup(); });
        t.start();
        long t0 = MqttClient.now(); c.poll(4000); long dt = MqttClient.now() - t0;
        check("wakeup interrupts poll (" + dt + " ms)", dt < 1500);
        // 4. broker kills connection abruptly
        c.publish("t/ctl/kill", new byte[0], false);
        boolean died = false;
        try { end = MqttClient.now() + 3000; while (MqttClient.now() < end) c.poll(200); } catch (java.io.IOException e) { died = true; System.out.println("  detected: " + e.getMessage()); }
        check("connection loss detected", died);
        c.close(false);
        // 5. reconnect
        Thread.sleep(300);
        got.clear();
        c.connect("127.0.0.1", port, "jmgo-test", "ha", "secret", 2, "t/avail", "offline".getBytes(), true, 3000, l);
        check("reconnect", c.isOpen());
        c.publish("t/avail", "online".getBytes(), true);
        c.close(true);
        // 6. broker down: connection refused fast
        boolean refused = false;
        t0 = MqttClient.now();
        try { c.connect("127.0.0.1", port + 1, "x", "", "", 60, null, null, false, 3000, l); } catch (java.io.IOException e) { refused = true; System.out.println("  refused: " + e.getMessage()); }
        check("unreachable broker -> IOException quickly (" + (MqttClient.now() - t0) + " ms)", refused && MqttClient.now() - t0 < 3500);
        // 7. bad credentials
        boolean bad = false;
        try { c.connect("127.0.0.1", port, "x", "ha", "WRONG", 60, null, null, false, 3000, l); } catch (java.io.IOException e) { bad = e.getMessage().contains("password") || e.getMessage().contains("closed"); System.out.println("  bad auth: " + e.getMessage()); }
        check("bad credentials rejected", bad);
        System.out.println(fails == 0 ? "ALL PASS" : ("FAILURES: " + fails));
        System.exit(fails == 0 ? 0 : 1);
    }
}
