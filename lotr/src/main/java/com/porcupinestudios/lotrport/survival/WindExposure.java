package com.porcupinestudios.lotrport.survival;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * How exposed an entity is to the wind (0 sheltered, 1 in the open): a few short rays cast upwind from its body and
 * head (cheap: a handful of block steps), the share that reach open air. A wall, a hill or a house upwind shelters you;
 * open ground, a ridge or a pass doesn't. Used on the server (wind chill) and the client (the wind's push).
 */
public final class WindExposure {
    private WindExposure() {}

    /**
     * @param u wind toward east (m/s)
     * @param v wind toward south (m/s)
     * @param rays how many rays (body, head, and between)
     * @param length how far upwind they reach, blocks
     */
    public static float of(Level level, Entity e, double u, double v, int rays, double length) {
        double speed = Math.hypot(u, v);
        if (speed < 0.5 || rays <= 0) {
            return 0;
        }
        // upwind: the opposite of where it blows to
        double dx = -u / speed;
        double dz = -v / speed;
        int clear = 0;
        for (int i = 0; i < rays; i++) {
            double h = rays == 1 ? e.getEyeHeight() : 0.3 + (e.getBbHeight() - 0.4) * i / (rays - 1);
            // fan the rays a little either side of straight upwind
            double side = rays == 1 ? 0 : (i - (rays - 1) / 2.0) * 0.25;
            double rx = dx - dz * side;
            double rz = dz + dx * side;
            Vec3 from = e.position().add(0, h, 0);
            Vec3 to = from.add(rx * length, 0.15 * length, rz * length); // the wind comes a little from above
            HitResult hit = level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, e));
            if (hit.getType() == HitResult.Type.MISS) {
                clear++;
            }
        }
        return clear / (float) rays;
    }
}
