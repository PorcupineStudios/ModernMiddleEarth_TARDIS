package com.porcupinestudios.ringbearer.api.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.porcupinestudios.ringbearer.api.client.variant.VariantFreeze;
import com.porcupinestudios.ringbearer.api.client.variant.VariantSkins;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * A marked mob is drawn with its variant skin, painted from the texture its renderer would have used; a frozen one
 * (a crystal shell) in the pose it froze in.
 */
@Mixin(LivingEntityRenderer.class)
abstract class LivingEntityRendererVariantMixin {
    @WrapOperation(method = "getRenderType", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/entity/LivingEntityRenderer;getTextureLocation(Lnet/minecraft/world/entity/Entity;)Lnet/minecraft/resources/ResourceLocation;"))
    private ResourceLocation ringbearer$variantSkin(LivingEntityRenderer<?, ?> self, Entity entity,
                                                   Operation<ResourceLocation> original) {
        ResourceLocation texture = original.call(self, entity);
        return entity instanceof LivingEntity living ? VariantSkins.skinFor(self.getModel(), living, texture) : texture;
    }

    @WrapOperation(method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/model/EntityModel;setupAnim(Lnet/minecraft/world/entity/Entity;FFFFF)V"))
    private void ringbearer$frozenPose(EntityModel<Entity> model, Entity entity, float swing, float amount, float age,
                                       float headYaw, float headPitch, Operation<Void> original) {
        float[] in = VariantFreeze.inputs(entity, new float[] {swing, amount, age, headYaw, headPitch});
        original.call(model, entity, in[0], in[1], in[2], in[3], in[4]);
    }
}
