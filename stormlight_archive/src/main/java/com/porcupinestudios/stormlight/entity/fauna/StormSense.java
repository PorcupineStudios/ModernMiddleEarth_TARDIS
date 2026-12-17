package com.porcupinestudios.stormlight.entity.fauna;

import com.porcupinestudios.ringbearer.api.weather.StormWalls;
import com.porcupinestudios.ringbearer.api.weather.WeatherSim;
import com.porcupinestudios.ringbearer.api.weather.Weathers;
import com.porcupinestudios.stormlight.weather.Highstorms;
import com.porcupinestudios.stormlight.world.Realms;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * What Roshar's animals know of highstorms, from the shared weather model's storm walls: how long until the next one
 * reaches a place (they feel it long before people see it), whether one is on them, and where near them the wind can't
 * reach (the lee, by the same exposure rays that batter players).
 */
public final class StormSense {
    /** No storm within any reckoning. */
    public static final double NEVER = Double.MAX_VALUE;

    private StormSense() {
    }

    /**
     * Game ticks until the next highstorm's front reaches a place (0 while one is on there), or {@link #NEVER}. Takes
     * the land's shelter into account: where the storm is too weak to matter ({@code min_intensity}), never.
     */
    public static double untilStorm(Level level, double x, double z) {
        if (!Realms.isRoshar(level)) {
            return NEVER;
        }
        double t = level.getGameTime();
        double best = NEVER;
        for (StormWalls.Passage p : Weathers.stormWalls(level, x, z, t)) {
            if (p.since() >= 0 && p.intensity() > 0.05) {
                return 0;
            }
            if (p.since() < 0) {
                best = Math.min(best, -p.since());
            }
        }
        WeatherSim sim = Weathers.sim(level);
        if (sim != null && sim.t.settings().stormWalls != null) {
            double[] next = StormWalls.next(sim.t.settings(), sim.t.map, sim.seed(), x, z, t);
            if (next != null) {
                best = Math.min(best, next[1] - t);
            }
        }
        return best;
    }

    /** Whether a storm's wall or the storm behind it is on a place now (strong enough to drive a beast to cover). */
    public static boolean storming(Level level, double x, double z) {
        StormWalls.Passage p = Highstorms.at(level, x, z);
        return p != null && p.intensity() > 0.15;
    }

    /** Whether a storm is on or due within {@code lead} ticks. */
    public static boolean coming(Level level, double x, double z, double lead) {
        return untilStorm(level, x, z) <= lead;
    }

    /** How much of a storm would reach a body of the mob's size standing at a block (0 lee, 1 open ground). */
    public static double exposure(Mob mob, BlockPos feet) {
        return Highstorms.exposureAt(mob.level(), feet.getX() + 0.5, feet.getY(), feet.getZ() + 0.5,
                mob.getBbHeight(), mob.getEyeHeight());
    }

    /**
     * The most sheltered spot it can stand on within {@code radius} blocks (sampled on rings, the ground found by the
     * heightmap and a little under overhangs), preferring nearer spots when the shelter is alike; null if it is as
     * sheltered where it is.
     */
    @Nullable
    public static BlockPos shelter(Mob mob, int radius, int samples) {
        Level level = mob.level();
        BlockPos here = mob.blockPosition();
        double bestScore = exposure(mob, here);
        if (bestScore < 0.05) {
            return null;
        }
        BlockPos best = null;
        var rnd = mob.getRandom();
        for (int i = 0; i < samples; i++) {
            double a = rnd.nextDouble() * Math.PI * 2;
            double r = 2 + rnd.nextDouble() * (radius - 2);
            int x = Mth.floor(here.getX() + Math.cos(a) * r);
            int z = Mth.floor(here.getZ() + Math.sin(a) * r);
            BlockPos feet = standing(mob, x, z, here.getY());
            if (feet == null) {
                continue;
            }
            double score = exposure(mob, feet) + 0.004 * Math.sqrt(feet.distSqr(here));
            if (score < bestScore - 0.1) {
                bestScore = score;
                best = feet;
            }
        }
        return best;
    }

    /** A place a mob can stand in a column near height {@code nearY} (under an overhang if there is one), or null. */
    @Nullable
    static BlockPos standing(Mob mob, int x, int z, int nearY) {
        Level level = mob.level();
        int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        int need = Mth.ceil(mob.getBbHeight());
        for (int y = Math.min(top, nearY + 6); y >= nearY - 8; y--) {
            BlockPos p = new BlockPos(x, y, z);
            if (!level.getBlockState(p.below()).isFaceSturdy(level, p.below(), net.minecraft.core.Direction.UP)) {
                continue;
            }
            boolean clear = true;
            for (int k = 0; k < need && clear; k++) {
                clear = level.getBlockState(p.above(k)).getCollisionShape(level, p.above(k)).isEmpty()
                        && level.getFluidState(p.above(k)).isEmpty();
            }
            if (clear) {
                return p;
            }
        }
        return null;
    }
}
