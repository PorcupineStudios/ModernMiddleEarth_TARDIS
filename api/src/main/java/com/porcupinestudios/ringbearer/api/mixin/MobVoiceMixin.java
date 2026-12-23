package com.porcupinestudios.ringbearer.api.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.porcupinestudios.ringbearer.api.disguise.DisguiseVoice;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;
import org.spongepowered.asm.mixin.injection.At;

/** A disguised mob makes the idle sounds of what it shows. */
@Mixin(Mob.class)
public abstract class MobVoiceMixin implements DisguiseVoice.Ambient {
    @Override
    @Invoker("getAmbientSound")
    public abstract SoundEvent ringbearer$ambientSound();

    @WrapOperation(method = "playAmbientSound", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Mob;getAmbientSound()Lnet/minecraft/sounds/SoundEvent;"))
    private SoundEvent ringbearer$disguisedAmbient(Mob self, Operation<SoundEvent> original) {
        return DisguiseVoice.ambient(self, () -> original.call(self));
    }
}
