package com.porcupinestudios.stormlight.client.spren;

import net.minecraft.world.phys.Vec3;

/** Colours and directions the spren's figures are drawn with. No game classes but {@link Vec3}. */
final class SoftShapes {
    static final Vec3 UP = new Vec3(0, 1, 0);

    private SoftShapes() {
    }

    static double clamp(double v) {
        return v < 0 ? 0 : v > 1 ? 1 : v;
    }

    static int argb(double alpha, int rgb) {
        return (int) (clamp(alpha) * 255) << 24 | rgb & 0xFFFFFF;
    }

    static int mix(int a, int b, double k) {
        double f = clamp(k);
        int out = 0;
        for (int s = 0; s <= 16; s += 8) {
            out |= (int) ((a >> s & 255) * (1 - f) + (b >> s & 255) * f) << s;
        }
        return out;
    }

    /** Any direction square to one. */
    static Vec3 square(Vec3 to) {
        Vec3 s = to.cross(Math.abs(to.y) > 0.9 * to.length() ? new Vec3(1, 0, 0) : UP);
        return s.normalize();
    }
}
