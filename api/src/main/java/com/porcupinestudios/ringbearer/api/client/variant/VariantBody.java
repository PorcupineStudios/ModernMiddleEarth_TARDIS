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

    /** The part of this name, or null if this body has none. The head is {@code "head"} unless a label says otherwise. */
    ModelPart variantPart(String name);

    /**
     * Runs {@code draw} once for each time the model drew that part this frame, with {@code pose} moved into the part's
     * frame. {@code pose} is as it was when the model was rendered, and must be left that way.
     */
    void atEach(String part, PoseStack pose, Runnable draw);
}
