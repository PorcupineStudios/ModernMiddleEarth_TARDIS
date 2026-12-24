package com.porcupinestudios.ringbearer.api.client.variant;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;

/**
 * What a model class that isn't built the vanilla way tells the variants about its body: one class that draws many
 * bodies (built from files), or a head placed with transforms of its own (or drawn twice), where a plain walk down the
 * parts would hang a variant's 3D pieces in the wrong place. Implemented by the {@code EntityModel}.
 */
public interface VariantBody {
    /** Names this body's shape: two bodies that lay their boxes out differently on a texture need different names. */
    Object variantShape();

    /** The head's part, or null if this body has none (a fish, a butterfly). */
    ModelPart variantHead();

    /**
     * Runs {@code draw} once for each head the model drew this frame, with {@code pose} moved into that head's frame.
     * {@code pose} is as it was when the model was rendered, and must be left that way.
     */
    void atEachHead(PoseStack pose, Runnable draw);
}
