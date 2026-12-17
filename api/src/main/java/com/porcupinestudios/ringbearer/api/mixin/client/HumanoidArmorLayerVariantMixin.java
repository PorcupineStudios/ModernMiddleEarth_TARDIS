package com.porcupinestudios.ringbearer.api.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import com.porcupinestudios.ringbearer.api.client.variant.VariantSkins;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A marked mob's armour is plated too (a Cyber-Orc's mail turns to steel): the armour texture is painted over the
 * armour model like the body. The draw call doesn't get the entity, so the layer's render keeps it for the call.
 */
@Mixin(HumanoidArmorLayer.class)
abstract class HumanoidArmorLayerVariantMixin {
    @Unique
    private static LivingEntity ringbearer$wearer;

    @Inject(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/LivingEntity;FFFFFF)V",
            at = @At("HEAD"))
    private void ringbearer$keepWearer(PoseStack pose, MultiBufferSource buffers, int light, LivingEntity entity,
                                       float a, float b, float c, float d, float e, float f, CallbackInfo ci) {
        ringbearer$wearer = entity;
    }

    @Inject(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/LivingEntity;FFFFFF)V",
            at = @At("RETURN"))
    private void ringbearer$dropWearer(PoseStack pose, MultiBufferSource buffers, int light, LivingEntity entity,
                                       float a, float b, float c, float d, float e, float f, CallbackInfo ci) {
        ringbearer$wearer = null;
    }

    @WrapOperation(method = "renderModel(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/client/model/Model;ILnet/minecraft/resources/ResourceLocation;)V",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/RenderType;armorCutoutNoCull(Lnet/minecraft/resources/ResourceLocation;)Lnet/minecraft/client/renderer/RenderType;"))
    private RenderType ringbearer$variantArmour(ResourceLocation texture, Operation<RenderType> original,
                                                @Local(argsOnly = true) Model model) {
        LivingEntity wearer = ringbearer$wearer;
        return original.call(wearer == null ? texture : VariantSkins.skinFor(model, wearer, texture));
    }
}
