package com.godzillabloodbath;

// GENERATED from the Bedrock animation file (godzilla_bloodbath.animation.json). Rotations in degrees (Bedrock convention),
// positions in blocks. t = entity life time in seconds, a = seconds since the current animation started.
final class GodzillaAnimations {
    static final String[] BONES = {"root", "body", "neck", "head", "jaw", "arm_l", "forearm_l", "hand_l", "arm_r", "forearm_r", "hand_r", "leg_l", "shin_l", "foot_l", "leg_r", "shin_r", "foot_r", "tail1", "tail2", "tail3", "tail4", "tail5"};

    private GodzillaAnimations() {}

    private static double sin(double deg) { return Math.sin(Math.toRadians(deg)); }
    private static double cos(double deg) { return Math.cos(Math.toRadians(deg)); }
    private static void set(double[] o, double x, double y, double z) { o[0] = x; o[1] = y; o[2] = z; }

    /** Linear keyframe interpolation; before the first / after the last key the value is clamped. */
    private static void kf(double a, double[] times, double[][] vals, double[] o) {
        int n = times.length;
        if (a <= times[0]) { System.arraycopy(vals[0], 0, o, 0, 3); return; }
        if (a >= times[n - 1]) { System.arraycopy(vals[n - 1], 0, o, 0, 3); return; }
        for (int i = 0; i < n - 1; i++) {
            if (a >= times[i] && a <= times[i + 1]) {
                double k = (a - times[i]) / (times[i + 1] - times[i]);
                for (int j = 0; j < 3; j++) o[j] = vals[i][j] + (vals[i + 1][j] - vals[i][j]) * k;
                return;
            }
        }
    }

    /** state: 0 idle, 1 roar, 2 stomp, 3 walk, 4 breath. r/p must be zeroed [bone][3] arrays. */
    static void pose(int state, double t, double a, double[][] r, double[][] p) {
        switch (state) {
            case 1: roar(t, a, r, p); break;
            case 2: stomp(t, a, r, p); break;
            case 3: walk(t, a, r, p); break;
            case 4: breath(t, a, r, p); break;
            default: idle(t, a, r, p); break;
        }
    }

    static void idle(double t, double a, double[][] r, double[][] p) {
        set(r[1], (1.2*sin(t*45)), (1.5*sin(t*20)), (0));  // body
        set(p[1], (0)/16.0, (3*sin(t*45))/16.0, (0)/16.0);  // body
        set(r[2], (2*sin(t*30+40)), (5*sin(t*17)), (0));  // neck
        set(r[3], (1.5*sin(t*37)), (3*sin(t*23)), (0));  // head
        set(r[4], (3+2*sin(t*55)), (0), (0));  // jaw
        set(r[5], (2*sin(t*33)), (0), (-2-1.5*sin(t*29)));  // arm_l
        set(r[8], (2*sin(t*33+90)), (0), (2+1.5*sin(t*29+90)));  // arm_r
        set(r[6], (-3*sin(t*28)), (0), (0));  // forearm_l
        set(r[9], (-3*sin(t*28+80)), (0), (0));  // forearm_r
        set(r[17], (1.5*sin(t*25-40)), (5*sin(t*40-30)), (0));  // tail1
        set(r[18], (1.5*sin(t*25-80)), (7*sin(t*40-60)), (0));  // tail2
        set(r[19], (1.5*sin(t*25-120)), (9*sin(t*40-90)), (0));  // tail3
        set(r[20], (1.5*sin(t*25-160)), (11*sin(t*40-120)), (0));  // tail4
        set(r[21], (1.5*sin(t*25-200)), (13*sin(t*40-150)), (0));  // tail5
    }

    static void walk(double t, double a, double[][] r, double[][] p) {
        set(r[1], (4+1.2*cos((t*150)*2)), (2*sin((t*150))), (1.5*sin((t*150))));  // body
        set(p[1], (0)/16.0, (-9*cos((t*150)*2))/16.0, (0)/16.0);  // body
        set(r[2], (-3*cos((t*150)*2)), (-4*sin((t*150))), (0));  // neck
        set(r[3], (-2*cos((t*150)*2)), (2*sin((t*150)-30)), (0));  // head
        set(r[4], (5+3*sin(t*80)), (0), (0));  // jaw
        set(r[11], (-24*sin((t*150))), (0), (0));  // leg_l
        set(r[14], (24*sin((t*150))), (0), (0));  // leg_r
        set(r[12], (30*Math.max(0,cos((t*150)))), (0), (0));  // shin_l
        set(r[15], (30*Math.max(0,-cos((t*150)))), (0), (0));  // shin_r
        set(r[13], (-0.7*(-24*sin((t*150))+30*Math.max(0,cos((t*150))))), (0), (0));  // foot_l
        set(r[16], (-0.7*(24*sin((t*150))+30*Math.max(0,-cos((t*150))))), (0), (0));  // foot_r
        set(r[5], (8*sin((t*150))), (0), (-3));  // arm_l
        set(r[8], (-8*sin((t*150))), (0), (3));  // arm_r
        set(r[6], (-8-3*sin((t*150)+90)), (0), (0));  // forearm_l
        set(r[9], (-8+3*sin((t*150)+90)), (0), (0));  // forearm_r
        set(r[17], (2*sin((t*150)*2-40)), (7*sin((t*150)-35)), (0));  // tail1
        set(r[18], (2*sin((t*150)*2-80)), (9*sin((t*150)-70)), (0));  // tail2
        set(r[19], (2*sin((t*150)*2-120)), (11*sin((t*150)-105)), (0));  // tail3
        set(r[20], (2*sin((t*150)*2-160)), (13*sin((t*150)-140)), (0));  // tail4
        set(r[21], (2*sin((t*150)*2-200)), (15*sin((t*150)-175)), (0));  // tail5
    }

    static void roar(double t, double a, double[][] r, double[][] p) {
        kf(a, new double[]{0.0, 0.7, 3.2, 4.0}, new double[][]{new double[]{(0), (0), (0)}, new double[]{(-8), (0), (0)}, new double[]{(-8), (0), (0)}, new double[]{(0), (0), (0)}}, r[1]);  // body
        kf(a, new double[]{0.0, 0.7, 3.2, 4.0}, new double[][]{new double[]{(0), (0), (0)}, new double[]{(-22), (0), (0)}, new double[]{(-22), (0), (0)}, new double[]{(0), (0), (0)}}, r[2]);  // neck
        kf(a, new double[]{0.0, 0.7, 3.2, 4.0}, new double[][]{new double[]{(0), (0), (0)}, new double[]{(-14+2*sin(t*1500)), (3*sin(t*700)), (0)}, new double[]{(-14+2*sin(t*1500)), (3*sin(t*700)), (0)}, new double[]{(0), (0), (0)}}, r[3]);  // head
        kf(a, new double[]{0.0, 0.6, 3.3, 4.0}, new double[][]{new double[]{(6), (0), (0)}, new double[]{(42), (0), (0)}, new double[]{(42), (0), (0)}, new double[]{(6), (0), (0)}}, r[4]);  // jaw
        kf(a, new double[]{0.0, 0.8, 3.2, 4.0}, new double[][]{new double[]{(0), (0), (0)}, new double[]{(-10), (0), (-32)}, new double[]{(-10), (0), (-32)}, new double[]{(0), (0), (0)}}, r[5]);  // arm_l
        kf(a, new double[]{0.0, 0.8, 3.2, 4.0}, new double[][]{new double[]{(0), (0), (0)}, new double[]{(-10), (0), (32)}, new double[]{(-10), (0), (32)}, new double[]{(0), (0), (0)}}, r[8]);  // arm_r
        kf(a, new double[]{0.0, 0.8, 3.2, 4.0}, new double[][]{new double[]{(0), (0), (0)}, new double[]{(-25), (0), (0)}, new double[]{(-25), (0), (0)}, new double[]{(0), (0), (0)}}, r[6]);  // forearm_l
        kf(a, new double[]{0.0, 0.8, 3.2, 4.0}, new double[][]{new double[]{(0), (0), (0)}, new double[]{(-25), (0), (0)}, new double[]{(-25), (0), (0)}, new double[]{(0), (0), (0)}}, r[9]);  // forearm_r
        kf(a, new double[]{0.0, 0.8, 3.2, 4.0}, new double[][]{new double[]{(0), (0), (0)}, new double[]{(6), (0), (0)}, new double[]{(6), (0), (0)}, new double[]{(0), (0), (0)}}, r[17]);  // tail1
        kf(a, new double[]{0.0, 0.8, 3.2, 4.0}, new double[][]{new double[]{(0), (0), (0)}, new double[]{(8), (0), (0)}, new double[]{(8), (0), (0)}, new double[]{(0), (0), (0)}}, r[19]);  // tail3
    }

    static void stomp(double t, double a, double[][] r, double[][] p) {
        kf(a, new double[]{0.0, 0.55, 0.85, 1.7}, new double[][]{new double[]{(0), (0), (0)}, new double[]{(-5), (0), (0)}, new double[]{(8), (0), (0)}, new double[]{(0), (0), (0)}}, r[1]);  // body
        kf(a, new double[]{0.0, 0.55, 0.85, 1.7}, new double[][]{new double[]{(0)/16.0, (0)/16.0, (0)/16.0}, new double[]{(0)/16.0, (10)/16.0, (0)/16.0}, new double[]{(0)/16.0, (-8)/16.0, (0)/16.0}, new double[]{(0)/16.0, (0)/16.0, (0)/16.0}}, p[1]);  // body
        kf(a, new double[]{0.0, 0.55, 0.85, 1.2, 1.7}, new double[][]{new double[]{(0), (0), (0)}, new double[]{(-40), (0), (0)}, new double[]{(6), (0), (0)}, new double[]{(0), (0), (0)}, new double[]{(0), (0), (0)}}, r[11]);  // leg_l
        kf(a, new double[]{0.0, 0.55, 0.85, 1.7}, new double[][]{new double[]{(0), (0), (0)}, new double[]{(62), (0), (0)}, new double[]{(0), (0), (0)}, new double[]{(0), (0), (0)}}, r[12]);  // shin_l
        kf(a, new double[]{0.0, 0.55, 0.85, 1.7}, new double[][]{new double[]{(0), (0), (0)}, new double[]{(-12), (0), (0)}, new double[]{(0), (0), (0)}, new double[]{(0), (0), (0)}}, r[13]);  // foot_l
        kf(a, new double[]{0.0, 0.55, 0.85, 1.7}, new double[][]{new double[]{(0), (0), (0)}, new double[]{(-6), (0), (0)}, new double[]{(10), (0), (0)}, new double[]{(0), (0), (0)}}, r[3]);  // head
        kf(a, new double[]{0.0, 0.85, 1.7}, new double[][]{new double[]{(6), (0), (0)}, new double[]{(26), (0), (0)}, new double[]{(6), (0), (0)}}, r[4]);  // jaw
        kf(a, new double[]{0.0, 0.55, 0.85, 1.7}, new double[][]{new double[]{(0), (0), (0)}, new double[]{(10), (0), (-10)}, new double[]{(-18), (0), (0)}, new double[]{(0), (0), (0)}}, r[5]);  // arm_l
        kf(a, new double[]{0.0, 0.55, 0.85, 1.7}, new double[][]{new double[]{(0), (0), (0)}, new double[]{(-18), (0), (8)}, new double[]{(10), (0), (0)}, new double[]{(0), (0), (0)}}, r[8]);  // arm_r
        kf(a, new double[]{0.0, 0.85, 1.7}, new double[][]{new double[]{(0), (0), (0)}, new double[]{(0), (12), (0)}, new double[]{(0), (0), (0)}}, r[18]);  // tail2
    }

    static void breath(double t, double a, double[][] r, double[][] p) {
        kf(a, new double[]{0.0, 0.8, 6.6, 8.0}, new double[][]{new double[]{(0), (0), (0)}, new double[]{(-10), (0), (0)}, new double[]{(-10), (0), (0)}, new double[]{(0), (0), (0)}}, r[1]);  // body
        kf(a, new double[]{0.0, 0.8, 6.6, 8.0}, new double[][]{new double[]{(0), (0), (0)}, new double[]{(-28), (0), (0)}, new double[]{(-28), (0), (0)}, new double[]{(0), (0), (0)}}, r[2]);  // neck
        kf(a, new double[]{0.0, 0.8, 6.6, 8.0}, new double[][]{new double[]{(0), (0), (0)}, new double[]{(-18+2*sin(t*1500)), (2.5*sin(t*700)), (0)}, new double[]{(-18+2*sin(t*1500)), (2.5*sin(t*700)), (0)}, new double[]{(0), (0), (0)}}, r[3]);  // head
        kf(a, new double[]{0.0, 0.8, 6.6, 8.0}, new double[][]{new double[]{(3), (0), (0)}, new double[]{(44), (0), (0)}, new double[]{(44), (0), (0)}, new double[]{(3), (0), (0)}}, r[4]);  // jaw
        kf(a, new double[]{0.0, 0.9, 6.6, 8.0}, new double[][]{new double[]{(0), (0), (0)}, new double[]{(-6), (0), (-18)}, new double[]{(-6), (0), (-18)}, new double[]{(0), (0), (0)}}, r[5]);  // arm_l
        kf(a, new double[]{0.0, 0.9, 6.6, 8.0}, new double[][]{new double[]{(0), (0), (0)}, new double[]{(-6), (0), (18)}, new double[]{(-6), (0), (18)}, new double[]{(0), (0), (0)}}, r[8]);  // arm_r
        kf(a, new double[]{0.0, 0.9, 6.6, 8.0}, new double[][]{new double[]{(0), (0), (0)}, new double[]{(-20), (0), (0)}, new double[]{(-20), (0), (0)}, new double[]{(0), (0), (0)}}, r[6]);  // forearm_l
        kf(a, new double[]{0.0, 0.9, 6.6, 8.0}, new double[][]{new double[]{(0), (0), (0)}, new double[]{(-20), (0), (0)}, new double[]{(-20), (0), (0)}, new double[]{(0), (0), (0)}}, r[9]);  // forearm_r
        kf(a, new double[]{0.0, 0.9, 6.6, 8.0}, new double[][]{new double[]{(0), (0), (0)}, new double[]{(8), (0), (0)}, new double[]{(8), (0), (0)}, new double[]{(0), (0), (0)}}, r[17]);  // tail1
        kf(a, new double[]{0.0, 0.9, 6.6, 8.0}, new double[][]{new double[]{(0), (0), (0)}, new double[]{(10), (0), (0)}, new double[]{(10), (0), (0)}, new double[]{(0), (0), (0)}}, r[19]);  // tail3
    }
}
