package com.porcupinestudios.ringbearer.api.exposure;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Quick exposure checks that work the same on the server and the client (api/docs/exposure.md). For the room a player
 * is in, and how far underground, see {@link Rooms}.
 */
public final class Exposure {
    private Exposure() {}

    /**
     * How exposed an entity is to the wind (0 sheltered, 1 in the open): a few short rays cast upwind from its body
     * and head (cheap: a handful of block steps), the share that reach open air. A wall, a hill or a house upwind
     * shelters you; open ground, a ridge or a pass doesn't. A roof overhead is not checked here: see
     * {@link #wind(Level, Entity, double, double, int, double, int)}.
     *
     * @param u wind toward east (m/s)
     * @param v wind toward south (m/s)
     * @param rays how many rays (body, head, and between)
     * @param length how far upwind they reach, blocks
     */
    public static float wind(Level level, Entity e, double u, double v, int rays, double length) {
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

    /**
     * The wind's reach as above, but 0 under a roof or underground ({@link #roofed}): however big a cave, its galleries
     * would otherwise let the upwind rays run free (LOTR issue #167, a blizzard inside Goblin Town).
     *
     * @param roofScan how far above the eyes a roof is looked for, blocks
     */
    public static float wind(Level level, Entity e, double u, double v, int rays, double length, int roofScan) {
        return roofed(level, e.getEyePosition(), roofScan) ? 0 : wind(level, e, u, v, rays, length);
    }

    /**
     * Whether a place has a roof over it: no sky above, and a block within {@code scan} blocks above it that isn't
     * leaves (a forest doesn't keep a storm off), solid enough to stop movement: a house's roof or the rock over a
     * cave; or anything solid higher up still ({@link #covered}: a great hall like Goblin Town).
     */
    public static boolean roofed(Level level, Vec3 eye, int scan) {
        BlockPos at = BlockPos.containing(eye);
        if (level.canSeeSky(at)) {
            return false;
        }
        if (covered(level, at)) {
            return true;
        }
        BlockPos.MutableBlockPos p = at.mutable();
        for (int i = 0; i < scan && p.getY() < level.getMaxBuildHeight(); i++) {
            p.move(0, 1, 0);
            BlockState s = level.getBlockState(p);
            if (s.blocksMotion() && !s.is(BlockTags.LEAVES)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Whether something solid (leaves aside) lies over {@code at}, however high: the column's heightmap, which follows
     * each block placed, unlike sky light.
     */
    public static boolean covered(Level level, BlockPos at) {
        return level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at.getX(), at.getZ()) > at.getY() + 1;
    }

    /** Whether a block of air has no roof at all over it (the heightmap, leaves counting as a roof). */
    public static boolean open(Level level, BlockPos pos) {
        return pos.getY() >= level.getHeight(Heightmap.Types.MOTION_BLOCKING, pos.getX(), pos.getZ());
    }
}
