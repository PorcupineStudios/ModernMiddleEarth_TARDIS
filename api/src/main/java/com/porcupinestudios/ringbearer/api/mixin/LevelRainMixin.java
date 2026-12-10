package com.porcupinestudios.ringbearer.api.mixin;

import com.porcupinestudios.ringbearer.api.weather.Weathers;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.Heightmap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Rain at a block in a simulated world (server side) is the weather model's there (weather/Weathers.rainingAt), with
 * vanilla's other rules kept: open sky, nothing over it, a biome where it rains rather than snows. Crops, fire,
 * farmland, mobs in the rain and lightning all ask this. The client keeps vanilla's rule, its rain level being the
 * local one (client/ClientWeather).
 */
@Mixin(Level.class)
public abstract class LevelRainMixin {
    @Inject(method = "isRainingAt", at = @At("HEAD"), cancellable = true)
    private void ringbearer$localRain(BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
        Level level = (Level) (Object) this;
        if (!(level instanceof ServerLevel) || !Weathers.simulated(level)) {
            return;
        }
        if (!Weathers.rainingAt(level, pos.getX(), pos.getZ()) || !level.canSeeSky(pos)
                || level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, pos).getY() > pos.getY()) {
            cir.setReturnValue(false);
            return;
        }
        cir.setReturnValue(level.getBiome(pos).value().getPrecipitationAt(pos) == Biome.Precipitation.RAIN);
    }
}
