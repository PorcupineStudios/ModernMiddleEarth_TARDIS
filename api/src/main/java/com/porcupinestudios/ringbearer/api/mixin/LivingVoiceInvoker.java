package com.porcupinestudios.ringbearer.api.mixin;

import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** A creature's own voice, asked of a disguise's puppet. */
@Mixin(LivingEntity.class)
public interface LivingVoiceInvoker {
    @Invoker("getHurtSound")
    SoundEvent ringbearer$hurtSound(DamageSource source);

    @Invoker("getDeathSound")
    SoundEvent ringbearer$deathSound();
}
