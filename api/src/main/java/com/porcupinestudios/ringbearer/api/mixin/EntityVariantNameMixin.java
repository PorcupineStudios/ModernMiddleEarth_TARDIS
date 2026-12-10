package com.porcupinestudios.ringbearer.api.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.porcupinestudios.ringbearer.api.variant.MobVariants;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * A marked mob's name becomes its variant's name: "Cow" becomes "Cyber-Cow". Hooked on {@code getName}, not
 * {@code getTypeName}, because mods override the type name without calling up (LOTR's NPCs name themselves by their
 * NPC type). Name tags still win.
 */
@Mixin(Entity.class)
abstract class EntityVariantNameMixin {
    @ModifyReturnValue(method = "getName", at = @At("RETURN"))
    private Component ringbearer$variantName(Component original) {
        Entity self = (Entity) (Object) this;
        return self.hasCustomName() ? original : MobVariants.name(self, original);
    }
}
