package org.settingsplus.mouse;

/**
 * Pure maths of the air mouse (no Android classes, unit tested on the JVM).
 *
 * The JMGO remote streams 16-byte notifications: byte 2 = 0xAA marks a motion packet, then six
 * little-endian int16 from byte 4: accelerometer x, y, z (16384 per g) and gyroscope x, y, z
 * (16.4 per degree/second). The remote's axes are unknown in advance, so the user calibrates once:
 * remote still (gyro bias), turned right (the "right" rotation axis), tilted up (the "up" axis).
 */
public final class Motion {
    private Motion() { }

    public static final double GYRO_PER_DPS = 16.4, ACCEL_PER_G = 16384;

    /** @return {ax, ay, az, gx, gy, gz} raw, or null if {@code v} is not a motion packet. */
    public static int[] parse(byte[] v) {
        if (v == null || v.length < 16 || v[2] != (byte) 0xAA) return null;
        int[] r = new int[6];
        for (int i = 0; i < 6; i++) r[i] = (short) ((v[4 + 2 * i] & 0xff) | ((v[5 + 2 * i] & 0xff) << 8));
        return r;
    }

    static double dot(double[] a, double[] b) { return a[0] * b[0] + a[1] * b[1] + a[2] * b[2]; }
    static double norm(double[] a) { return Math.sqrt(dot(a, a)); }
    static double[] unit(double[] a) { double n = norm(a); return n == 0 ? new double[3] : new double[] {a[0] / n, a[1] / n, a[2] / n}; }
    static double clamp(double v, double lo, double hi) { return Math.max(lo, Math.min(hi, v)); }

    // ---- calibration ------------------------------------------------------------------------------

    /** Saved result of a calibration: gyro bias (raw) and the unit rotation axes for "right" and "up". */
    public static final class Calibration {
        public final double[] bias, right, up;
        Calibration(double[] bias, double[] right, double[] up) { this.bias = bias; this.right = right; this.up = up; }

        public String encode() {
            StringBuilder b = new StringBuilder("v1");
            for (double[] v : new double[][] {bias, right, up}) for (double x : v) b.append(';').append((float) x);
            return b.toString();
        }

        public static Calibration decode(String s) {
            if (s == null || !s.startsWith("v1;")) return null;
            String[] p = s.split(";");
            if (p.length != 10) return null;
            double[] v = new double[9];
            try { for (int i = 0; i < 9; i++) v[i] = Double.parseDouble(p[i + 1]); } catch (NumberFormatException e) { return null; }
            for (double x : v) if (Double.isNaN(x) || Double.isInfinite(x)) return null;
            Calibration c = new Calibration(new double[] {v[0], v[1], v[2]}, new double[] {v[3], v[4], v[5]}, new double[] {v[6], v[7], v[8]});
            return Math.abs(norm(c.right) - 1) < 0.01 && Math.abs(norm(c.up) - 1) < 0.01 ? c : null;
        }
    }

    /**
     * Collects gyro samples for one calibration step, between 350 ms and 2050 ms after it starts.
     * Step 0 (still) keeps every sample; steps 1 and 2 (turn right, tilt up) only samples that move.
     */
    public static final class Capture {
        static final long FROM_MS = 350, TO_MS = 2050;
        static final double STILL_MAX = 180, MOVE_MIN = 120;
        static final int MIN_STILL = 35, MIN_MOVE = 25;
        final int step;
        final long startMs;
        final double[] bias;
        final double[] sum = new double[3];
        int count;
        boolean shaken;

        /** @param bias the bias from step 0 (null for step 0 itself). */
        public Capture(int step, long startMs, double[] bias) { this.step = step; this.startMs = startMs; this.bias = bias; }

        /** Adds a sample; returns true once the capture window is over. */
        public boolean add(int gx, int gy, int gz, long nowMs) {
            long t = nowMs - startMs;
            if (t > TO_MS) return true;
            if (t < FROM_MS) return false;
            double[] g = {gx, gy, gz};
            if (step == 0) {
                if (norm(g) > STILL_MAX) shaken = true;
            } else {
                g = new double[] {gx - bias[0], gy - bias[1], gz - bias[2]};
                if (norm(g) < MOVE_MIN) return false;
            }
            sum[0] += g[0]; sum[1] += g[1]; sum[2] += g[2]; count++;
            return false;
        }

        /** Mean of the samples, or null with a reason in {@link #error}. */
        public double[] mean() {
            if (step == 0 && shaken) { error = "The remote moved. Leave it on a table and do not touch it."; return null; }
            if (count < (step == 0 ? MIN_STILL : MIN_MOVE)) {
                error = step == 0 ? "Not enough data from the remote. Try again." : "No movement seen. Turn the remote a bit faster.";
                return null;
            }
            return new double[] {sum[0] / count, sum[1] / count, sum[2] / count};
        }

        public String error;
    }

    /** Builds the calibration from the three means, or returns null if the two movements were too similar. */
    public static Calibration fit(double[] bias, double[] right, double[] up) {
        if (bias == null || right == null || up == null) return null;
        if (norm(right) < Capture.MOVE_MIN || norm(up) < Capture.MOVE_MIN) return null;
        double[] r = unit(right), u = unit(up);
        if (Math.abs(dot(r, u)) > 0.72) return null;
        return new Calibration(bias.clone(), r, u);
    }

    // ---- pointer -----------------------------------------------------------------------------------

    /**
     * Turns motion samples into cursor moves, as fractions of the screen width and height.
     * Turning is measured around the real vertical (from the accelerometer) when the remote is held
     * normally, so tilting the remote sideways does not bend the cursor path. Slow movements are
     * damped and fast ones amplified; a very small rate is treated as hand tremor and ignored.
     * The gyro bias keeps adapting while the remote lies still.
     */
    public static final class Pointer {
        /** Degrees of turn that cross the whole screen at gain 1. */
        static final double SPAN_X = 76, SPAN_Y = 54;
        static final double DEADZONE_DPS = 0.7, MAX_STEP = 0.065;
        final double[] bias, right, up;
        double[] gravity;
        double sensitivity = 1;
        long stillSinceMs = -1, clockMs;

        public Pointer(Calibration c) { bias = c.bias.clone(); right = c.right; up = c.up; }

        /** 0.5 (half speed) to 1.8. */
        public void setSensitivity(double s) { sensitivity = clamp(s, 0.5, 1.8); }

        static double gain(double rateDps) { return 0.43 + 1.52 * clamp((rateDps - 12) / 70, 0, 1); }

        /**
         * @param raw {ax, ay, az, gx, gy, gz} as parsed
         * @param dtSec time since the previous sample
         * @return {dx, dy} as fractions of the screen (right and down are positive)
         */
        public double[] step(int[] raw, double dtSec) {
            double[] out = new double[2];
            if (!(dtSec > 0) || dtSec > 0.14) return out;              // first sample or a gap in the stream
            double dt = clamp(dtSec, 0.008, 0.045);
            clockMs += (long) (dtSec * 1000);
            double[] gRaw = {raw[3], raw[4], raw[5]};
            double[] g = {(gRaw[0] - bias[0]) / GYRO_PER_DPS, (gRaw[1] - bias[1]) / GYRO_PER_DPS, (gRaw[2] - bias[2]) / GYRO_PER_DPS};
            double[] a = {raw[0] / ACCEL_PER_G, raw[1] / ACCEL_PER_G, raw[2] / ACCEL_PER_G};
            updateGravity(a, g, dt);
            adaptBias(gRaw, g, a);

            double yaw;
            double s = gravity == null ? 0 : dot(right, gravity);
            if (Math.abs(s) > 0.5) yaw = dot(g, gravity) * Math.signum(s);   // turn around the true vertical
            else yaw = dot(g, right);                                       // remote held on its side: local axis
            double pitch = dot(g, up);
            double rate = Math.hypot(yaw, pitch);
            if (rate < DEADZONE_DPS) return out;
            double k = gain(rate) * sensitivity;
            out[0] = clamp(yaw * dt / SPAN_X * k, -MAX_STEP, MAX_STEP);
            out[1] = clamp(-pitch * dt / SPAN_Y * k, -MAX_STEP, MAX_STEP);
            return out;
        }

        /** Gravity direction in the remote's frame: gyro-propagated, pulled towards the accelerometer. */
        void updateGravity(double[] a, double[] gDps, double dt) {
            double an = norm(a);
            if (gravity == null) { if (an > 0.5) gravity = unit(a); return; }
            // rotate the previous estimate by the gyro (small-angle): v' = v - w x v
            double wx = Math.toRadians(gDps[0]) * dt, wy = Math.toRadians(gDps[1]) * dt, wz = Math.toRadians(gDps[2]) * dt;
            double[] v = gravity;
            double[] r = {v[0] - (wy * v[2] - wz * v[1]), v[1] - (wz * v[0] - wx * v[2]), v[2] - (wx * v[1] - wy * v[0])};
            double trust = an > 0.8 && an < 1.2 ? 0.02 : 0;              // ignore the accelerometer while shaking
            if (trust > 0) { double[] au = unit(a); for (int i = 0; i < 3; i++) r[i] += (au[i] - r[i]) * trust; }
            gravity = unit(r);
        }

        /** While the remote lies still for over a second, move the bias slowly towards the reading. */
        void adaptBias(double[] gRaw, double[] gDps, double[] a) {
            boolean still = norm(gDps) < 3 && Math.abs(norm(a) - 1) < 0.05;
            if (!still) { stillSinceMs = -1; return; }
            if (stillSinceMs < 0) { stillSinceMs = clockMs; return; }
            if (clockMs - stillSinceMs < 1000) return;
            for (int i = 0; i < 3; i++) bias[i] += (gRaw[i] - bias[i]) * 0.01;
        }
    }
}
