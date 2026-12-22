package com.porcupinestudios.stormlight.surge;

import net.minecraft.world.phys.Vec3;

/** How a frictionless slide moves: plain arithmetic, so it can be tested without a game. */
public final class SlideMath {
    private static final double G = 0.08;

    private SlideMath() {}

    /**
     * A tick's speed over the ground.
     *
     * @param v    the slide's speed so far (level, blocks a tick)
     * @param yaw  where the player looks, degrees
     * @param drop how far the ground fell since the last tick on it (below 0: it rose)
     * @param push whether they push off with the forward key
     */
    public static Vec3 step(Vec3 v, float yaw, double drop, boolean push, SurgeTier t) {
        double speed = Math.hypot(v.x, v.z);
        Vec3 look = Vec3.directionFromRotation(0, yaw);
        double angle = speed < 1e-4 ? Math.atan2(look.z, look.x) : Math.atan2(v.z, v.x);
        double most = Math.toRadians(t.num("turn", 4));
        double off = Math.atan2(look.z, look.x) - angle;
        off = Math.atan2(Math.sin(off), Math.cos(off)); // the short way round
        angle += Math.clamp(off, -most, most);
        double energy = speed * speed + 2 * G * drop * t.num("downhill", 0.8);
        speed = Math.sqrt(Math.max(0, energy)) * (1 - t.num("drag", 0.004));
        double start = t.num("start_push", 0.35);
        if (push && speed < start) {
            speed = Math.min(start, speed + 0.05);
        }
        speed = Math.min(speed, t.num("max_speed", 1.4));
        return new Vec3(Math.cos(angle) * speed, 0, Math.sin(angle) * speed);
    }
}
