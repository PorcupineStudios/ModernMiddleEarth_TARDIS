package com.porcupinestudios.ringbearer.api.variant.skin;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;

/**
 * How a variant's skin is made from a mob's own texture: passes run in order over the canvas, then the 3D parts the
 * client adds to the model. Lives in resource packs ({@code assets/<ns>/ringbearer/variant_skins/<variant>.json}),
 * one per variant id, so a resource pack can restyle a variant without touching its behaviour.
 */
public record SkinRecipe(List<SkinPass> passes, List<PartSpec> parts) {
    public static final Codec<SkinRecipe> CODEC = RecordCodecBuilder.create(i -> i.group(
            SkinPass.CODEC.listOf().fieldOf("passes").forGetter(SkinRecipe::passes),
            PartSpec.CODEC.listOf().optionalFieldOf("parts", List.of()).forGetter(SkinRecipe::parts))
            .apply(i, SkinRecipe::new));

    /** Whether it paints a face of its own on the head, so the mob's old eyes are gone. */
    public boolean givesFace() {
        return passes.stream().anyMatch(FacePass.class::isInstance);
    }

    /** Paints {@code source} (ARGB, {@code width x height}) for the given model faces. */
    public int[] paint(int width, int height, int[] source, List<UvFace> faces, long seed) {
        return paint(width, height, source, faces, seed, Masks.AUTO);
    }

    /** {@link #paint} with the mob's own regions, labelled by hand. */
    public int[] paint(int width, int height, int[] source, List<UvFace> faces, long seed, Masks masks) {
        SkinCanvas canvas = new SkinCanvas(width, height, source, faces, seed, masks);
        for (SkinPass pass : passes) {
            pass.paint(canvas);
        }
        return canvas.result();
    }
}
