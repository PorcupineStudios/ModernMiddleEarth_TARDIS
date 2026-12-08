package com.porcupinestudios.ringbearer.api.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.porcupinestudios.ringbearer.api.world.Worlds;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Respawning without a bed (none set, or broken or blocked) and leaving the End: vanilla sends the player to the
 * Overworld's spawn. Here they go to the start world's spawn ({@link Worlds#start}), which is the Overworld only when
 * the Overworld is the start world.
 */
@Mixin(ServerPlayer.class)
public abstract class PlayerRespawnMixin {
    @ModifyReturnValue(method = "findRespawnPositionAndUseSpawnBlock", at = @At("RETURN"))
    private DimensionTransition ringbearer$startWorld(DimensionTransition original) {
        ServerPlayer self = (ServerPlayer) (Object) this;
        if (!original.missingRespawnBlock() && self.getRespawnPosition() != null) {
            return original;
        }
        ServerLevel start = Worlds.startLevel(self.server);
        if (start.dimension() == Level.OVERWORLD) {
            return original;
        }
        BlockPos at = Worlds.spawn(start);
        return new DimensionTransition(start, Vec3.atBottomCenterOf(at), Vec3.ZERO, 0.0F, 0.0F,
                original.missingRespawnBlock(), original.postDimensionTransition());
    }
}
