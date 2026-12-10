package com.porcupinestudios.ringbearer.api.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.porcupinestudios.ringbearer.api.weather.Weathers;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A simulated world's weather is the model's (Middle-earth's, Roshar's), local to each place (docs/plans/weather.md): vanilla's world-wide weather
 * cycle doesn't run there (so it never rains everywhere at once and no rain packets go out; weather/Weathers sends
 * each player their own), and snow, ice and cauldrons fill where the model says it is raining. Rain at a block is
 * {@code LevelRainMixin}.
 */
@Mixin(ServerLevel.class)
public abstract class WeatherMixin {
    @Inject(method = "advanceWeatherCycle", at = @At("HEAD"), cancellable = true)
    private void ringbearer$noWorldWeather(CallbackInfo ci) {
        ServerLevel level = (ServerLevel) (Object) this;
        if (Weathers.simulated(level)) {
            level.setRainLevel(0); // a save from before could have it raining everywhere
            level.setThunderLevel(0);
            ci.cancel();
        }
    }

    @WrapOperation(method = "tickPrecipitation",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerLevel;isRaining()Z"))
    private boolean ringbearer$localPrecipitation(ServerLevel level, Operation<Boolean> original,
            @Local(argsOnly = true) BlockPos pos) {
        if (Weathers.simulated(level)) {
            return Weathers.rainingAt(level, pos.getX(), pos.getZ());
        }
        return original.call(level);
    }

    /** Vanilla's one layer of snow is off in a simulated world: snow settles by the model's snowfall instead. */
    @WrapOperation(method = "tickPrecipitation", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/GameRules;getInt(Lnet/minecraft/world/level/GameRules$Key;)I"))
    private int ringbearer$noVanillaSnow(net.minecraft.world.level.GameRules rules,
            net.minecraft.world.level.GameRules.Key<net.minecraft.world.level.GameRules.IntegerValue> key,
            Operation<Integer> original) {
        ServerLevel level = (ServerLevel) (Object) this;
        return Weathers.simulated(level) && key == net.minecraft.world.level.GameRules.RULE_SNOW_ACCUMULATION_HEIGHT ? 0
                : original.call(rules, key);
    }

    /** What mods do after each precipitation tick (the LOTR port's snow cover: season/SnowCover). */
    @Inject(method = "tickPrecipitation", at = @At("TAIL"))
    private void ringbearer$afterPrecipitation(BlockPos pos, CallbackInfo ci) {
        ServerLevel level = (ServerLevel) (Object) this;
        for (var hook : Weathers.AFTER_PRECIPITATION) {
            hook.accept(level, pos);
        }
    }
}
