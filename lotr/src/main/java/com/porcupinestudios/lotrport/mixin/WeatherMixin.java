package com.porcupinestudios.lotrport.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.porcupinestudios.lotrport.weather.Weathers;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Middle-earth's weather is the model's, local to each place (docs/plans/weather.md): vanilla's world-wide weather
 * cycle doesn't run there (so it never rains everywhere at once and no rain packets go out; weather/Weathers sends
 * each player their own), and snow, ice and cauldrons fill where the model says it is raining. Rain at a block is
 * {@code LevelRainMixin}.
 */
@Mixin(ServerLevel.class)
public abstract class WeatherMixin {
    @Inject(method = "advanceWeatherCycle", at = @At("HEAD"), cancellable = true)
    private void lotrPort$noWorldWeather(CallbackInfo ci) {
        ServerLevel level = (ServerLevel) (Object) this;
        if (Weathers.simulated(level)) {
            level.setRainLevel(0); // a save from before could have it raining everywhere
            level.setThunderLevel(0);
            ci.cancel();
        }
    }

    @WrapOperation(method = "tickPrecipitation",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerLevel;isRaining()Z"))
    private boolean lotrPort$localPrecipitation(ServerLevel level, Operation<Boolean> original,
            @Local(argsOnly = true) BlockPos pos) {
        if (Weathers.simulated(level)) {
            return Weathers.rainingAt(level, pos.getX(), pos.getZ());
        }
        return original.call(level);
    }
}
