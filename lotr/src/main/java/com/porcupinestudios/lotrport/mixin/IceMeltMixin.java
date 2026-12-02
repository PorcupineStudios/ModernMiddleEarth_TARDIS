package com.porcupinestudios.lotrport.mixin;

import com.porcupinestudios.lotrport.season.Seasons;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.IceBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The thaw for ice (season/Seasons): ice under the open sky in Middle-earth melts above
 * {@code ice_melt_above} once the frost index has fallen under {@code ice_thaw} of what it took to freeze (a
 * frozen river holds through a mild afternoon). */
@Mixin(IceBlock.class)
public abstract class IceMeltMixin {
    @Shadow
    protected abstract void melt(BlockState state, Level level, BlockPos pos);

    @Inject(method = "randomTick", at = @At("HEAD"), cancellable = true)
    private void lotrPort$thaw(BlockState state, ServerLevel level, BlockPos pos, RandomSource random, CallbackInfo ci) {
        if (!Seasons.middleEarth(level.getBiome(pos).value()) || !level.canSeeSky(pos.above())) {
            return;
        }
        double t = Seasons.temperature(level, pos);
        if (!Double.isNaN(t) && t > Seasons.num("ice_melt_above", 1.5) && Seasons.thaws(level, pos)
                && random.nextFloat() < Seasons.num("ice_melt_chance", 0.2)) {
            melt(state, level, pos);
            ci.cancel();
        }
    }
}
