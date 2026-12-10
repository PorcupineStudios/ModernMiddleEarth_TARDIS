package com.porcupinestudios.ringbearer.api.mixin;

import com.porcupinestudios.ringbearer.api.client.SkyLayers;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Lets mods draw in vanilla's normal sky ({@code client/SkyLayers}): just before the sky pass gives its depth writes
 * back (the second {@code depthMask} call, after the stars and the dark lower half), so still inside the pass as shader
 * packs see it.
 */
@Mixin(LevelRenderer.class)
abstract class SkyLayersMixin {
    @Inject(method = "renderSky", require = 1, at = @At(value = "INVOKE",
            target = "Lcom/mojang/blaze3d/systems/RenderSystem;depthMask(Z)V", ordinal = 1))
    private void ringbearer$skyLayers(Matrix4f frustum, Matrix4f projection, float partialTick, Camera camera,
            boolean foggy, Runnable fogSetup, CallbackInfo ci) {
        var level = Minecraft.getInstance().level;
        if (level != null) {
            SkyLayers.draw(level, frustum, projection, partialTick);
            fogSetup.run();
        }
    }
}
