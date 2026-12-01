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
 * The thaw (season/Seasons): in Middle-earth, snow layers under the open sky melt a layer at a time when the weather
 * model is above {@code snow_melt_above} where they lie, so winter's snow goes in spring and the tundra's in high
 * summer, while the mountains keep theirs.
 */
@Mixin(SnowLayerBlock.class)
public abstract class SnowMeltMixin {
    @Inject(method = "randomTick", at = @At("HEAD"), cancellable = true)
    private void lotrPort$thaw(BlockState state, ServerLevel level, BlockPos pos, RandomSource random, CallbackInfo ci) {
        if (!Seasons.middleEarth(level.getBiome(pos).value()) || !level.canSeeSky(pos.above())) {
            return;
        }
        double t = Seasons.temperature(level, pos);
        if (Double.isNaN(t) || t <= Seasons.num("snow_melt_above", 2)
                || random.nextFloat() >= Seasons.num("snow_melt_chance", 0.35)) {
            return;
        }
        int layers = state.getValue(SnowLayerBlock.LAYERS);
        if (layers > 1) {
            level.setBlock(pos, state.setValue(SnowLayerBlock.LAYERS, layers - 1), Block.UPDATE_CLIENTS);
        } else {
            level.removeBlock(pos, false);
        }
        ci.cancel();
    }
}
