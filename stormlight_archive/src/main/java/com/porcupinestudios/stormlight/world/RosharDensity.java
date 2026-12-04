package com.porcupinestudios.stormlight.world;

import com.mojang.serialization.MapCodec;
import net.minecraft.util.KeyDispatchDataCodec;
import net.minecraft.world.level.levelgen.DensityFunction;

/**
 * Density function {@code stormlight_archive:roshar_density}: Roshar's rock in 3D, scaled by {@code 1/8} (positive is
 * solid). Away from the Shattered Plains it is the map's surface minus y, so every column crosses zero once; on the
 * plains it is {@link ShatteredPlains#density}, with overhangs, ledges and bridges. Each thread keeps the 2D part
 * (the map's height and the plains' sample) of the last 64 columns, so a column's many heights cost one lookup.
 */
public record RosharDensity() implements DensityFunction.SimpleFunction {
    public static final MapCodec<RosharDensity> MAP_CODEC = MapCodec.unit(RosharDensity::new);
    public static final KeyDispatchDataCodec<RosharDensity> CODEC = KeyDispatchDataCodec.of(MAP_CODEC);

    private static final int SLOTS = 64;

    private static final class Columns {
        final long[] keys = new long[SLOTS];
        final double[] base = new double[SLOTS];
        final ShatteredPlains.Sample[] samples = new ShatteredPlains.Sample[SLOTS];
        final double[] ux = new double[SLOTS];
        ShatteredPlains plains;

        Columns() {
            java.util.Arrays.fill(keys, Long.MIN_VALUE);
        }
    }

    private static final ThreadLocal<Columns> COLUMNS = ThreadLocal.withInitial(Columns::new);

    @Override
    public double compute(FunctionContext context) {
        int x = context.blockX();
        int z = context.blockZ();
        Columns c = COLUMNS.get();
        ShatteredPlains plains = ShatteredPlains.current();
        if (c.plains != plains) { // a new world seed
            java.util.Arrays.fill(c.keys, Long.MIN_VALUE);
            c.plains = plains;
        }
        long key = (long) x << 32 | (z & 0xFFFFFFFFL);
        int slot = (x * 31 + z * 17) & (SLOTS - 1);
        if (c.keys[slot] != key) {
            RosharMap map = RosharMap.get();
            c.keys[slot] = key;
            c.base[slot] = map.baseSurfaceAt(x, z);
            double ux = map.unwrapX(x);
            c.ux[slot] = ux;
            c.samples[slot] = plains.near(ux, z) ? plains.sample(ux, z) : null;
        }
        double y = context.blockY();
        ShatteredPlains.Sample s = c.samples[slot];
        double d = s == null ? c.base[slot] - y : plains.density(s, c.ux[slot], y, z, c.base[slot]);
        return d * 0.125;
    }

    @Override
    public double minValue() {
        return -64;
    }

    @Override
    public double maxValue() {
        return 64;
    }

    @Override
    public KeyDispatchDataCodec<? extends DensityFunction> codec() {
        return CODEC;
    }
}
