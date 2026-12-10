package com.porcupinestudios.ringbearer.api.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.porcupinestudios.ringbearer.api.client.variant.VariantSkins;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Layers drawn with the shared cut-out helper (a villager's clothes, a sheep's wool, a slime's outer jelly...) get the
 * variant skin too, painted from the layer's own texture over the layer's model.
 */
@Mixin(RenderLayer.class)
abstract class RenderLayerVariantMixin {
    @WrapOperation(method = "renderColoredCutoutModel", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/RenderType;entityCutoutNoCull(Lnet/minecraft/resources/ResourceLocation;)Lnet/minecraft/client/renderer/RenderType;"))
    private static RenderType ringbearer$variantLayerSkin(ResourceLocation texture, Operation<RenderType> original,
                                                          @Local(argsOnly = true) EntityModel<?> model,
                                                          @Local(argsOnly = true) LivingEntity entity) {
        return original.call(VariantSkins.skinFor(model, entity, texture));
    }
}
