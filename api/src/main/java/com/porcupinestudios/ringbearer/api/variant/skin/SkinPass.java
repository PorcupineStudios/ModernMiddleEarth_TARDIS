package com.porcupinestudios.ringbearer.api.variant.skin;

import com.mojang.serialization.Codec;

/**
 * One step of a {@link SkinRecipe}: tint, bevel, plates, rivets... Each type has its own codec, registered in
 * {@link SkinPasses}, so a new kind of detail is one class plus one registration and any recipe can use it.
 */
public interface SkinPass {
    Codec<SkinPass> CODEC = Codec.STRING.validate(SkinPasses::known).dispatch("type", SkinPass::type, SkinPasses::codec);

    /** The registered type name, as written in {@code "type"}. */
    String type();

    void paint(SkinCanvas canvas);
}
