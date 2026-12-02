package com.porcupinestudios.lotrport.mixin;

import com.porcupinestudios.lotrport.season.Seasons;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The thaw (season/SnowCover): in Middle-earth, the top of the snow under the open sky melts by degree-days
 * ({@code melt_layers_per_degree_day} above {@code melt_from}, from the weather model where it lies), so deep snow
 * goes over the days of a thaw, winter's snow in spring and the tundra's in high summer, while the mountains keep
 * theirs.
 */
@Mixin(SnowLayerBlock.class)
public abstract class SnowMeltMixin {
    @Inject(method = "randomTick", at = @At("HEAD"), cancellable = true)
    private void lotrPort$thaw(BlockState state, ServerLevel level, BlockPos pos, RandomSource random, CallbackInfo ci) {
        if (!Seasons.middleEarth(level.getBiome(pos).value()) || !level.canSeeSky(pos.above())) {
            return;
        }
        double t = Seasons.temperature(level, pos);
        int melt = Double.isNaN(t) ? 0 : com.porcupinestudios.lotrport.season.SnowCover.meltLayers(level, t, random);
        if (melt <= 0) {
            return;
        }
        int layers = state.getValue(SnowLayerBlock.LAYERS);
        if (layers > melt) {
            level.setBlock(pos, state.setValue(SnowLayerBlock.LAYERS, layers - melt), Block.UPDATE_CLIENTS);
        } else {
            level.removeBlock(pos, false);
        }
        ci.cancel();
    }
}
