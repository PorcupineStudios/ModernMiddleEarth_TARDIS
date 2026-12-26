package com.porcupinestudios.tardisrb.flight.blind;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.synth.SimplexNoise;
import net.minecraft.world.phys.Vec2;

/**
 * The vortex's currents over a world, in blocks per second (Kayla 2026-12-26: large overarching currents, mostly the
 * same every time, not weather and not tied to the time of day). Each layer of the tuning is the curl of smooth noise,
 * so neighbouring spots push the same way, in streams that close into loops: a way out and a way back. In the tuning's
 * broken patches they don't close, so not every place has a loop. They come from the world's seed: nothing is stored
 * and nothing is loaded.
 *
 * <p>What shapes the currents beyond that isn't decided yet: a {@link Source} adds its own push (old ruins, seams
 * between regions, storms) without changing anything here.
 */
public final class Currents {
    /** Something else that pushes the ship at a spot. Must be quick and must not load chunks. */
    @FunctionalInterface
    public interface Source {
        Vec2 at(ServerLevel level, double x, double z);
    }

    /** The noise's slope is about this steep (root mean square, measured), so a layer's strength is in blocks/s. */
    private static final double SLOPE = 2.98;
    private static final double STEP = 1e-3;
    private static final List<Source> SOURCES = new CopyOnWriteArrayList<>();
    private static final Map<Long, SimplexNoise> NOISE = new ConcurrentHashMap<>();

    private Currents() {}

    public static void addSource(Source source) {
        SOURCES.add(source);
    }

    /** The push at a spot. {@code known} false leaves out what an uncharted part of the chart doesn't show. */
    public static Vec2 at(ServerLevel level, double x, double z, boolean known) {
        Vec2 sum = field(seed(level), CurrentTuning.get(), x, z, known);
        if (known) {
            for (Source s : SOURCES) {
                sum = sum.add(s.at(level, x, z));
            }
        }
        return sum;
    }

    static long seed(ServerLevel level) {
        return level.getSeed() * 31 + level.dimension().location().toString().hashCode();
    }

    public static Vec2 field(long seed, CurrentTuning t, double x, double z, boolean known) {
        List<CurrentTuning.Layer> layers = t.layers();
        double vx = 0;
        double vz = 0;
        for (int i = 0; i < layers.size(); i++) {
            CurrentTuning.Layer l = layers.get(i);
            if (l.chartedOnly() && !known) {
                continue;
            }
            SimplexNoise n = noise(seed + i * 7919L);
            // simplex noise is the same at 0, 0 whatever its seed, which would make every world's middle alike
            double u = x / l.scale() + n.xo;
            double v = z / l.scale() + n.yo;
            double du = (n.getValue(u + STEP, v) - n.getValue(u - STEP, v)) / (2 * STEP);
            double dv = (n.getValue(u, v + STEP) - n.getValue(u, v - STEP)) / (2 * STEP);
            vx += dv / SLOPE * l.strength();
            vz -= du / SLOPE * l.strength();
        }
        // a quarter turn makes a loop's flow run straight in to or out from its middle
        double turn = broken(seed, t.broken(), x, z) * Math.PI / 2;
        double cos = Math.cos(turn);
        double sin = Math.sin(turn);
        return new Vec2((float) (vx * cos - vz * sin), (float) (vx * sin + vz * cos));
    }

    /** How broken the flow is at a spot: 0 closes into loops, 1 runs one way. */
    static double broken(long seed, CurrentTuning.Broken b, double x, double z) {
        if (b.strength() <= 0) {
            return 0;
        }
        SimplexNoise n = noise(seed - 104729L);
        double here = n.getValue(x / b.scale() + n.xo, z / b.scale() + n.yo);
        return b.strength() * Mth.smoothstep(Mth.clamp((here - b.above()) / b.edge(), 0, 1));
    }

    /** The small push that differs each flight, {@code seconds} into the flight numbered {@code flight}. */
    static Vec2 wander(long flight, double seconds) {
        CurrentTuning t = CurrentTuning.get();
        SimplexNoise n = new SimplexNoise(RandomSource.create(flight));
        double at = seconds / t.wanderSeconds();
        return new Vec2((float) (n.getValue(at, 0) * t.wander()), (float) (n.getValue(at, 100) * t.wander()));
    }

    private static SimplexNoise noise(long seed) {
        if (NOISE.size() > 64) {
            NOISE.clear(); // other worlds opened in the same session
        }
        return NOISE.computeIfAbsent(seed, s -> new SimplexNoise(RandomSource.create(s)));
    }
}
