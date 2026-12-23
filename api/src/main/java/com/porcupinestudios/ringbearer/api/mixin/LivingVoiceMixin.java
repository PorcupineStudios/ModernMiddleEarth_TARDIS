package com.porcupinestudios.ringbearer.api.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.porcupinestudios.ringbearer.api.disguise.DisguiseVoice;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A disguised creature cries out as what it shows when it is hurt or killed. */
@Mixin(LivingEntity.class)
abstract class LivingVoiceMixin {
    @WrapOperation(method = "playHurtSound", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;getHurtSound(Lnet/minecraft/world/damagesource/DamageSource;)Lnet/minecraft/sounds/SoundEvent;"))
    private SoundEvent ringbearer$disguisedHurt(LivingEntity self, DamageSource source,
            Operation<SoundEvent> original) {
        return DisguiseVoice.hurt(self, source, () -> original.call(self, source));
    }

    @WrapOperation(method = "hurt", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;getDeathSound()Lnet/minecraft/sounds/SoundEvent;"))
    private SoundEvent ringbearer$disguisedDeath(LivingEntity self, Operation<SoundEvent> original) {
        return DisguiseVoice.death(self, () -> original.call(self));
    }
}
