package com.porcupinestudios.ringbearer.api.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.porcupinestudios.ringbearer.api.client.disguise.DisguiseRendering;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A disguised creature is drawn as what it shows, wherever an entity is drawn (the world, a screen, a portal). */
@Mixin(EntityRenderDispatcher.class)
abstract class EntityRenderDispatcherDisguiseMixin {
    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void ringbearer$disguise(Entity entity, double x, double y, double z, float yaw, float partial,
            PoseStack pose, MultiBufferSource buffers, int light, CallbackInfo ci) {
        if (entity instanceof LivingEntity living && DisguiseRendering.draw((EntityRenderDispatcher) (Object) this,
                living, x, y, z, yaw, partial, pose, buffers, light)) {
            ci.cancel();
        }
    }
}
