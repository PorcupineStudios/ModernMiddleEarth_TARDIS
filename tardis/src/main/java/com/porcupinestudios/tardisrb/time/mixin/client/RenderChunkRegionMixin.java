package com.porcupinestudios.tardisrb.time.mixin.client;

import com.porcupinestudios.tardisrb.client.time.PastOverlay;
import net.minecraft.client.renderer.chunk.RenderChunkRegion;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The Chrono-Glasses: sections are drawn from the past where it differs ({@link PastOverlay}). */
@Mixin(RenderChunkRegion.class)
public abstract class RenderChunkRegionMixin {
    @Inject(method = "getBlockState", at = @At("HEAD"), cancellable = true)
    private void tardis_rb$pastState(BlockPos pos, CallbackInfoReturnable<BlockState> cir) {
        BlockState s = PastOverlay.get(pos);
        if (s != null) {
            cir.setReturnValue(s);
        }
    }

    @Inject(method = "getFluidState", at = @At("HEAD"), cancellable = true)
    private void tardis_rb$pastFluid(BlockPos pos, CallbackInfoReturnable<FluidState> cir) {
        BlockState s = PastOverlay.get(pos);
        if (s != null) {
            cir.setReturnValue(s.getFluidState());
        }
    }

    /** A block of the past has no present block entity to draw (a chest that wasn't there yet). */
    @Inject(method = "getBlockEntity", at = @At("HEAD"), cancellable = true)
    private void tardis_rb$pastBlockEntity(BlockPos pos, CallbackInfoReturnable<BlockEntity> cir) {
        if (PastOverlay.get(pos) != null) {
            cir.setReturnValue(null);
        }
    }
}
