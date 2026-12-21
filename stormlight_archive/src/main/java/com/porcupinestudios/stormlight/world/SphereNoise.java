package com.porcupinestudios.stormlight.world;

import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.synth.SimplexNoise;

/**
 * Fractal simplex noise on a planet's surface: read in 3D at the point on the sphere (radius in blocks), so it has no
 * seams anywhere, the cube-sphere's edges included ({@link RosharGlobe}). Values roughly -1 to 1.
 */
public final class SphereNoise {
    private final SimplexNoise[] octaves;
    private final double radius;

    /** @param radius the planet's radius in blocks; {@code scaleBlocks} the first octave's feature size */
    public SphereNoise(long seed, double radius, double scaleBlocks, int octaveCount) {
        RandomSource random = RandomSource.create(seed);
        this.octaves = new SimplexNoise[Math.max(1, octaveCount)];
        for (int i = 0; i < octaves.length; i++) {
            octaves[i] = new SimplexNoise(random);
        }
        this.radius = radius / scaleBlocks;
    }

    /** {@code p} is a unit vector ({@link CubeSphere}). */
    public double sample(double[] p) {
        double x = p[0] * radius, y = p[1] * radius, z = p[2] * radius;
        double sum = 0;
        double amp = 1;
        double total = 0;
        for (int i = 0; i < octaves.length; i++) {
            double f = 1 << i;
            sum += octaves[i].getValue(x * f, y * f, z * f) * amp;
            total += amp;
            amp *= 0.5;
        }
        return sum / total;
    }
}
