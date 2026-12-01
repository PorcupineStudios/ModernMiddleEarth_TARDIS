package com.porcupinestudios.lotrport.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.porcupinestudios.lotrport.season.Seasons;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.biome.Biome;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Snow and ice by the season (season/Seasons, docs/plans/seasons.md): in Middle-earth's biomes, whether it snows
 * rather than rains, whether snow settles and whether water freezes follow the weather model's temperature where it
 * happens, not the biome's fixed one. World generation (no live level, any other thread) keeps the biome's own.
 */
@Mixin(Biome.class)
public abstract class BiomeSeasonMixin {
    private static final String WARM = "Lnet/minecraft/world/level/biome/Biome;warmEnoughToRain(Lnet/minecraft/core/BlockPos;)Z";

    @WrapOperation(method = "shouldSnow", at = @At(value = "INVOKE", target = WARM))
    private boolean lotrPort$settlesBySeason(Biome biome, BlockPos pos, Operation<Boolean> original,
            @Local(argsOnly = true) LevelReader level) {
        double t = live(biome, level, pos);
        return Double.isNaN(t) ? original.call(biome, pos) : t >= Seasons.num("snow_below", 0.5);
    }

    @WrapOperation(method = "shouldFreeze(Lnet/minecraft/world/level/LevelReader;Lnet/minecraft/core/BlockPos;Z)Z",
            at = @At(value = "INVOKE", target = WARM))
    private boolean lotrPort$freezesBySeason(Biome biome, BlockPos pos, Operation<Boolean> original,
            @Local(argsOnly = true) LevelReader level) {
        double t = live(biome, level, pos);
        return Double.isNaN(t) ? original.call(biome, pos) : t >= Seasons.num("freeze_below", -2);
    }

    @WrapOperation(method = "getPrecipitationAt", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/biome/Biome;coldEnoughToSnow(Lnet/minecraft/core/BlockPos;)Z"))
    private boolean lotrPort$snowsBySeason(Biome biome, BlockPos pos, Operation<Boolean> original) {
        double t = Seasons.middleEarth(biome) ? Seasons.temperature(pos) : Double.NaN;
        return Double.isNaN(t) ? original.call(biome, pos) : Seasons.snows(t, Seasons.rate(pos));
    }

    private static double live(Biome biome, LevelReader level, BlockPos pos) {
        return level instanceof Level l && Seasons.middleEarth(biome) ? Seasons.temperature(l, pos) : Double.NaN;
    }
}
