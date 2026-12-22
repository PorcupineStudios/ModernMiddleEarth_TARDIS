package com.porcupinestudios.ringbearer.api.client.disguise;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.LivingEntity;

/**
 * How a change of disguise is drawn: tiles turning over, flesh running. Register one with
 * {@link DisguiseRendering#style} and name it in the disguise's {@code style}.
 */
public interface DisguiseStyle {
    /** Draws one of the two bodies into the given buffers. */
    @FunctionalInterface
    interface Body {
        void draw(MultiBufferSource buffers);
    }

    /** How long the change takes. */
    int ticks();

    /**
     * Draws the wearer part-way through a change.
     *
     * @param progress 0 (just begun) to 1 (done)
     * @param pose the wearer's feet
     */
    void draw(LivingEntity wearer, float progress, PoseStack pose, MultiBufferSource buffers, Body before, Body after);

    /**
     * Draws the wearer when nothing is changing; for looks that never settle (a damaged machine). The default draws
     * the disguise as it is.
     */
    default void settled(LivingEntity wearer, float partial, PoseStack pose, MultiBufferSource buffers, Body body) {
        body.draw(buffers);
    }
}
