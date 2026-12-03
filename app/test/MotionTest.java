import org.settingsplus.mouse.Motion;

/** Air-mouse maths: packet parsing, calibration capture and fit, pointer behaviour. */
public final class MotionTest {
    static int fails;
    static void check(String name, boolean ok) { System.out.println((ok ? "PASS " : "FAIL ") + name); if (!ok) fails++; }

    static byte[] packet(int ax, int ay, int az, int gx, int gy, int gz) {
        byte[] b = new byte[16]; b[2] = (byte) 0xAA;
        int[] v = {ax, ay, az, gx, gy, gz};
        for (int i = 0; i < 6; i++) { b[4 + 2 * i] = (byte) v[i]; b[5 + 2 * i] = (byte) (v[i] >> 8); }
        return b;
    }

    public static void main(String[] a) {
        // packets
        int[] r = Motion.parse(packet(16384, -2, 0, -32768, 32767, 164));
        check("parse values", r != null && r[0] == 16384 && r[1] == -2 && r[3] == -32768 && r[4] == 32767 && r[5] == 164);
        byte[] other = packet(1, 2, 3, 4, 5, 6); other[2] = 0x55;
        check("parse ignores other packets", Motion.parse(other) == null && Motion.parse(new byte[10]) == null && Motion.parse(null) == null);

        // calibration: remote axes chosen on purpose: turning right = +z gyro, tilting up = -x gyro
        double[] bias = run(0, null, 12, -7, 3);
        check("still step gives the bias", bias != null && Math.abs(bias[0] - 12) < 1e-9 && Math.abs(bias[1] + 7) < 1e-9);
        Motion.Capture shaky = new Motion.Capture(0, 0, null);
        for (long t = 0; t <= 2100; t += 20) shaky.add(t > 1000 ? 900 : 0, 0, 0, t);
        check("moving remote refused for the bias", shaky.mean() == null && shaky.error.contains("moved"));
        double[] right = run(1, bias, 12, -7, 3 + 800);
        double[] up = run(2, bias, 12 - 700, -7, 3);
        Motion.Calibration cal = Motion.fit(bias, right, up);
        check("fit ok", cal != null && Math.abs(cal.right[2] - 1) < 1e-6 && Math.abs(cal.up[0] + 1) < 1e-6);
        check("similar movements refused", Motion.fit(bias, right, new double[] {0, 100, 800}) == null);
        Motion.Capture idle = new Motion.Capture(1, 0, bias);
        for (long t = 0; t <= 2100; t += 20) idle.add(12, -7, 3, t);
        check("no movement refused", idle.mean() == null);
        Motion.Calibration back = Motion.Calibration.decode(cal.encode());
        check("encode/decode", back != null && Math.abs(back.up[0] + 1) < 1e-6 && Math.abs(back.bias[1] + 7) < 1e-3);
        check("decode rejects junk", Motion.Calibration.decode("v1;1;2") == null && Motion.Calibration.decode(null) == null
            && Motion.Calibration.decode("v1;0;0;0;0;0;5;1;0;0") == null);

        // pointer: remote held flat, gravity along +y (accel y = 1 g)
        Motion.Pointer p = new Motion.Pointer(cal);
        int[] still = {0, 16384, 0, 12, -7, 3};
        double[] d = p.step(still, 0);
        check("first sample does not move", d[0] == 0 && d[1] == 0);
        // calibration said right = +z, but gravity is along y: turning is measured around gravity, sign from right·g
        // here right·g = 0 → falls back to the local right axis
        d = p.step(new int[] {0, 16384, 0, 12, -7, 3 + 328}, 0.01);   // +20 dps around z
        check("turn right moves right", d[0] > 0 && Math.abs(d[1]) < 1e-9);
        d = p.step(new int[] {0, 16384, 0, 12 - 328, -7, 3}, 0.01);   // tilt up (-x) moves up
        check("tilt up moves up", d[1] < 0 && Math.abs(d[0]) < 1e-9);
        d = p.step(new int[] {0, 16384, 0, 12 + 5, -7, 3}, 0.01);     // 0.3 dps: tremor
        check("tremor ignored", d[0] == 0 && d[1] == 0);
        d = p.step(new int[] {0, 16384, 0, 12, -7, 3 + 30000}, 0.04);
        check("one step is bounded", d[0] <= 0.065 + 1e-12);
        check("gap in the stream ignored", p.step(new int[] {0, 16384, 0, 12, -7, 3 + 3000}, 0.5)[0] == 0);
        // faster turns move further per degree
        Motion.Pointer q = new Motion.Pointer(cal);
        double slow = q.step(new int[] {0, 16384, 0, 12, -7, 3 + 164}, 0.01)[0] / 10;   // 10 dps
        double fast = q.step(new int[] {0, 16384, 0, 12, -7, 3 + 1640}, 0.01)[0] / 100; // 100 dps
        check("acceleration", fast > slow * 2);
        // remote held with gravity along z (the turn axis): turning uses gravity
        Motion.Pointer g = new Motion.Pointer(cal);
        g.step(new int[] {0, 0, 16384, 12, -7, 3}, 0);
        d = g.step(new int[] {0, 0, 16384, 12, -7, 3 + 328}, 0.01);
        check("turn around gravity", d[0] > 0);
        // sensitivity
        Motion.Pointer s = new Motion.Pointer(cal); s.setSensitivity(1.8);
        double fastS = s.step(new int[] {0, 16384, 0, 12, -7, 3 + 328}, 0.01)[0];
        Motion.Pointer n = new Motion.Pointer(cal);
        double normal = n.step(new int[] {0, 16384, 0, 12, -7, 3 + 328}, 0.01)[0];
        check("sensitivity", fastS > normal * 1.7);
        // the bias follows a slow drift while the remote lies still
        Motion.Pointer b = new Motion.Pointer(cal);
        int[] drifting = {0, 16384, 0, 12, -7, 3 + 20};                 // 1.2 dps of bias error: the pointer creeps
        b.step(drifting, 0);
        boolean creeps = b.step(drifting, 0.01)[0] > 0;
        for (int i = 0; i < 600; i++) b.step(drifting, 0.01);
        check("bias adapts while still (creep stops)", creeps && b.step(drifting, 0.01)[0] == 0);

        System.out.println(fails == 0 ? "ALL PASS" : fails + " FAILED");
        System.exit(fails == 0 ? 0 : 1);
    }

    /** Feeds a capture with a constant gyro reading for 2.1 s at 50 Hz. */
    static double[] run(int step, double[] bias, int gx, int gy, int gz) {
        Motion.Capture c = new Motion.Capture(step, 0, bias);
        for (long t = 0; t <= 2100; t += 20) c.add(gx, gy, gz, t);
        return c.mean();
    }
}
