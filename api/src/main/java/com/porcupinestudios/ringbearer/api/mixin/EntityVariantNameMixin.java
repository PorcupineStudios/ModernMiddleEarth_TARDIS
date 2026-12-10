package com.porcupinestudios.ringbearer.api.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.porcupinestudios.ringbearer.api.variant.MobVariants;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A marked mob's type name becomes its variant's name: "Cow" becomes "Cyber-Cow" (name tags still win). */
@Mixin(Entity.class)
abstract class EntityVariantNameMixin {
    @ModifyReturnValue(method = "getTypeName", at = @At("RETURN"))
    private Component ringbearer$variantName(Component original) {
        return MobVariants.name((Entity) (Object) this, original);
    }
}
