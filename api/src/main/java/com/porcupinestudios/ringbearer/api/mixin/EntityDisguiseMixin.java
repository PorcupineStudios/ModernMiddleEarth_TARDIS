package com.porcupinestudios.ringbearer.api.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.porcupinestudios.ringbearer.api.disguise.DisguiseVoice;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * On a client a disguised creature's name is the one its disguise answers to (looked-at overlays, name tags); the
 * server keeps the real one, so logs and death messages tell the truth. Its steps sound like the creature it shows.
 */
@Mixin(Entity.class)
abstract class EntityDisguiseMixin {
    @ModifyReturnValue(method = "getName", at = @At("RETURN"))
    private Component ringbearer$disguisedName(Component original) {
        return DisguiseVoice.name((Entity) (Object) this, original);
    }

    @WrapOperation(method = "walkingStepSound", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Entity;playStepSound(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)V"))
    private void ringbearer$disguisedStep(Entity self, BlockPos pos, BlockState state, Operation<Void> original) {
        original.call(DisguiseVoice.stepper(self), pos, state);
    }
}
