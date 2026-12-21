package com.porcupinestudios.stormlight.world;

import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.synth.SimplexNoise;

/**
 * Fractal simplex noise that repeats exactly every {@code period} blocks in x (Shadesmar's hills; Roshar's are
 * {@link SphereNoise}): x is wrapped onto a circle and the
 * noise is read on the cylinder it makes, so the hills match at the world's seam. Values roughly -1 to 1.
 */
public final class PeriodicNoise {
    private final SimplexNoise[] octaves;
    private final double radius;
    private final double scale;

    public PeriodicNoise(long seed, int period, double scaleBlocks, int octaveCount) {
        RandomSource random = RandomSource.create(seed);
        this.octaves = new SimplexNoise[Math.max(1, octaveCount)];
        for (int i = 0; i < octaves.length; i++) {
            octaves[i] = new SimplexNoise(random);
        }
        this.scale = scaleBlocks;
        this.radius = period / (2 * Math.PI) / scaleBlocks;
    }

    /** {@code x} is blocks east of the seam (any value: it wraps). */
    public double sample(double x, double z) {
        double angle = x / (radius * scale);
        double cx = Math.cos(angle) * radius;
        double cz = Math.sin(angle) * radius;
        double zz = z / scale;
        double sum = 0;
        double amp = 1;
        double total = 0;
        for (int i = 0; i < octaves.length; i++) {
            double f = 1 << i;
            sum += octaves[i].getValue(cx * f, zz * f, cz * f) * amp;
            total += amp;
            amp *= 0.5;
        }
        return sum / total;
    }
}
