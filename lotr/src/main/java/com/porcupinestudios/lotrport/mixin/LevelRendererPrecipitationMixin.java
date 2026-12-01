package com.porcupinestudios.lotrport.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.porcupinestudios.lotrport.client.Precipitation;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.biome.Biome;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Rain and snow drawn by intensity (client/Precipitation): a column that doesn't draw is treated as dry. Client only. */
@Mixin(LevelRenderer.class)
public abstract class LevelRendererPrecipitationMixin {
    @WrapOperation(method = "renderSnowAndRain", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/biome/Biome;getPrecipitationAt(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/biome/Biome$Precipitation;"))
    private Biome.Precipitation lotrPort$byIntensity(Biome biome, BlockPos pos, Operation<Biome.Precipitation> original) {
        Biome.Precipitation p = original.call(biome, pos);
        if (p == Biome.Precipitation.NONE || Precipitation.draws(pos, p == Biome.Precipitation.SNOW)) {
            return p;
        }
        return Biome.Precipitation.NONE;
    }
}
