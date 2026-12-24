package com.porcupinestudios.ringbearer.api.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import com.porcupinestudios.ringbearer.api.client.variant.VariantBuffers;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Everything a marked mob's renderer draws goes through {@link VariantBuffers}, whatever model system it uses. */
@Mixin(EntityRenderDispatcher.class)
abstract class EntityRenderDispatcherVariantMixin {
    @WrapOperation(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/entity/EntityRenderer;render(Lnet/minecraft/world/entity/Entity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V"))
    private void ringbearer$variantBuffers(EntityRenderer<?> renderer, Entity entity, float yaw, float partialTick,
                                           PoseStack pose, MultiBufferSource buffers, int light,
                                           Operation<Void> original) {
        VariantBuffers.draw(entity, renderer, pose, buffers,
                b -> original.call(renderer, entity, yaw, partialTick, pose, b, light));
    }
}
