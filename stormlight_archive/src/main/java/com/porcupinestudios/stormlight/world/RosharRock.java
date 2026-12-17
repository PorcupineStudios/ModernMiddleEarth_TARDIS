package com.porcupinestudios.stormlight.world;

/**
 * Roshar's rock in 3D, scaled by {@code 1/8} (positive is solid): what {@link RosharDensity} gives at a block, before
 * Minecraft interpolates between cell corners. Away from the Shattered Plains it is the map's surface (with the rivers
 * cut in, {@link RosharRivers}) minus y, so every column crosses zero once; on the plains it is {@link ShatteredPlains#density}, with overhangs, ledges and bridges.
 * Each thread keeps the 2D part (the map's height and the plains' sample) of the last 64 columns, so a column's many
 * heights cost one lookup. Kept apart from the density function so tests can use it without a game.
 */
public final class RosharRock {
    private RosharRock() {
    }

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

    /** The density at a block. */
    public static double at(int x, int y0, int z) {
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
            double ux = map.unwrapX(x);
            c.ux[slot] = ux;
            boolean onPlains = plains.near(ux, z);
            c.samples[slot] = onPlains ? plains.sample(ux, z) : null;
            c.base[slot] = onPlains ? map.baseSurfaceAt(x, z) : map.landSurfaceAt(x, z);
        }
        double y = y0;
        ShatteredPlains.Sample s = c.samples[slot];
        double d = s == null ? c.base[slot] - y : plains.density(s, c.ux[slot], y, z, c.base[slot]);
        return d * 0.125;
    }
}
