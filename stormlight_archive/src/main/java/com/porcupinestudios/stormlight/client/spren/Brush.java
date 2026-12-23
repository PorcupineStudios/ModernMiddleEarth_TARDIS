package com.porcupinestudios.stormlight.client.spren;

import net.minecraft.world.phys.Vec3;

/**
 * What the spren's soft figures are drawn with ({@link SoftShapes}, {@link SprenWisps}): quads with a colour (ARGB) at
 * each corner. Behind an interface so the figures can also be drawn, and looked at, outside the game
 * ({@code SprenWispsTest} writes pictures to {@code build/spren-preview/}).
 */
public interface Brush {
    /** Where it is seen from, in the figure's own space. */
    Vec3 eye();

    /** Shows its own colour whatever the light; see-through by its alpha. */
    void soft(Vec3 a, Vec3 b, Vec3 c, Vec3 d, int ca, int cb, int cc, int cd);

    /** A hard surface that takes the light around it; {@code out} is the way it faces. */
    void lit(Vec3 a, Vec3 b, Vec3 c, Vec3 d, Vec3 out, int color);

    /** A round patch of light turned to the eye, added to what is behind it. */
    void halo(Vec3 at, double size, int rgb, double bright);

    default void soft(Vec3 a, Vec3 b, Vec3 c, Vec3 d, int color) {
        soft(a, b, c, d, color, color, color, color);
    }
}
