package com.porcupinestudios.ringbearer.api.variant.skin;

import java.util.List;

/**
 * The faces of a box laid out the way Minecraft's {@code ModelPart} lays out a cube of {@code w x h x d} pixels at
 * texture offset {@code (u, v)}. Used to paint generated parts and in tests; real mobs are read from their model.
 */
public final class BoxUv {
    private BoxUv() {}

    public static List<UvFace> faces(int u, int v, int w, int h, int d, boolean head) {
        return List.of(
                new UvFace(u + d, v, u + d + w, v + d, Facing.TOP, head),
                new UvFace(u + d + w, v, u + d + w + w, v + d, Facing.BOTTOM, head),
                new UvFace(u, v + d, u + d, v + d + h, Facing.SIDE, head),
                new UvFace(u + d, v + d, u + d + w, v + d + h, head ? Facing.FRONT : Facing.SIDE, head),
                new UvFace(u + d + w, v + d, u + d + w + d, v + d + h, Facing.SIDE, head),
                new UvFace(u + d + w + d, v + d, u + d + w + d + w, v + d + h, Facing.SIDE, head));
    }
}
