package net.minecraft.util;
/** Offline stand-in for Minecraft's RandomSource.create (LegacyRandomSource: java.util.Random's generator). */
public final class RandomSource {
    private final java.util.Random r;
    private RandomSource(long seed) { r = new java.util.Random(seed); }
    public static RandomSource create(long seed) { return new RandomSource(seed); }
    public int nextInt(int bound) { return r.nextInt(bound); }
    public double nextDouble() { return r.nextDouble(); }
}
