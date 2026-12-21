package com.porcupinestudios.stormlight.mixin;

import com.porcupinestudios.stormlight.weather.crem.Crem;
import com.porcupinestudios.stormlight.weather.shelter.StormShelter;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The storm shadow map's hook: after a block is set in a loaded server chunk (where vanilla updates its heightmaps),
 * {@link StormShelter#blockChanged} checks whether the column's top moved. Most changes (a furnace lighting, a crop
 * growing) change nothing that stops the wind and cost one cached lookup each. {@link Crem#blockChanged} takes the crem
 * off a block that is gone.
 */
@Mixin(LevelChunk.class)
public abstract class LevelChunkShelterMixin {
    @Shadow
    @Final
    Level level;

    @Inject(method = "setBlockState", at = @At("RETURN"))
    private void stormlight$shelter(BlockPos pos, BlockState state, boolean moving,
            CallbackInfoReturnable<BlockState> cir) {
        BlockState before = cir.getReturnValue();
        if (before != null && level instanceof ServerLevel) {
            StormShelter.blockChanged((LevelChunk) (Object) this, pos, before, state);
            Crem.blockChanged((LevelChunk) (Object) this, pos, before, state);
        }
    }
}
