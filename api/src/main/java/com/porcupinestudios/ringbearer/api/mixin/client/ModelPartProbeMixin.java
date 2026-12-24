package com.porcupinestudios.ringbearer.api.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.porcupinestudios.ringbearer.api.client.variant.HeadProbe;
import net.minecraft.client.model.geom.ModelPart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Tells {@link HeadProbe} where a model puts its head; one field comparison when nothing is being probed. */
@Mixin(value = ModelPart.class, priority = 1500) // after mods that replace this method (Sodium)
abstract class ModelPartProbeMixin {
    @Inject(method = "translateAndRotate", at = @At("RETURN"))
    private void ringbearer$probe(PoseStack pose, CallbackInfo ci) {
        if (HeadProbe.target == (Object) this) {
            HeadProbe.found(pose);
        }
    }
}
