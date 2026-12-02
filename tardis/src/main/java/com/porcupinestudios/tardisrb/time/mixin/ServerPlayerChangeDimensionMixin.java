package com.porcupinestudios.tardisrb.time.mixin;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.portal.DimensionTransition;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** {@link EntityChangeDimensionMixin} for players, whose {@code changeDimension} is their own. */
@Mixin(ServerPlayer.class)
public abstract class ServerPlayerChangeDimensionMixin {
    @ModifyVariable(method = "changeDimension", at = @At("HEAD"), argsOnly = true)
    private DimensionTransition tardisrb$intoThePast(DimensionTransition transition) {
        return com.porcupinestudios.tardisrb.time.PastWorlds.remap((ServerPlayer) (Object) this, transition);
    }
}
