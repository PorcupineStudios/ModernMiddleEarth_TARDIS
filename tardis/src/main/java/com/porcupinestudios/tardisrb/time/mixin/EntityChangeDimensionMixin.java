package com.porcupinestudios.tardisrb.time.mixin;

import com.porcupinestudios.tardisrb.time.PastWorlds;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.portal.DimensionTransition;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Inside a past, changing dimension goes to the past of the other dimension ({@link PastWorlds#mapTarget}): every
 * transition (portals, mods' teleporters, {@code /execute in}) passes through here. Players have their own override
 * ({@link ServerPlayerChangeDimensionMixin}).
 */
@Mixin(Entity.class)
public abstract class EntityChangeDimensionMixin {
    @ModifyVariable(method = "changeDimension", at = @At("HEAD"), argsOnly = true)
    private DimensionTransition tardisrb$intoThePast(DimensionTransition transition) {
        return PastWorlds.remap((Entity) (Object) this, transition);
    }
}
