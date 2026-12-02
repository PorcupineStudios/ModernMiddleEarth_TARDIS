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
        Precipitation.lastSnow = p == Biome.Precipitation.SNOW;
        if (p == Biome.Precipitation.NONE || Precipitation.draws(pos, p == Biome.Precipitation.SNOW)) {
            return p;
        }
        return Biome.Precipitation.NONE;
    }

    /** Rain and snow lean with the wind: each column sheared by its height (client/vfx/RainFx). */
    @WrapOperation(method = "renderSnowAndRain", at = @At(value = "INVOKE",
            target = "Lcom/mojang/blaze3d/vertex/BufferBuilder;addVertex(FFF)Lcom/mojang/blaze3d/vertex/VertexConsumer;"))
    private com.mojang.blaze3d.vertex.VertexConsumer lotrPort$lean(com.mojang.blaze3d.vertex.BufferBuilder buf, float x,
            float y, float z, Operation<com.mojang.blaze3d.vertex.VertexConsumer> original) {
        float[] lean = com.porcupinestudios.lotrport.client.vfx.RainFx.slant(Precipitation.lastSnow);
        return original.call(buf, x - y * lean[0], y, z - y * lean[1]);
    }

    /** Drizzle drawn faint, heavier rain full (client/vfx/RainFx). */
    @WrapOperation(method = "renderSnowAndRain", at = @At(value = "INVOKE",
            target = "Lcom/mojang/blaze3d/vertex/VertexConsumer;setColor(FFFF)Lcom/mojang/blaze3d/vertex/VertexConsumer;"))
    private com.mojang.blaze3d.vertex.VertexConsumer lotrPort$faint(com.mojang.blaze3d.vertex.VertexConsumer v, float r,
            float g, float b, float a, Operation<com.mojang.blaze3d.vertex.VertexConsumer> original) {
        return original.call(v, r, g, b, a * com.porcupinestudios.lotrport.client.vfx.RainFx.alpha(Precipitation.lastSnow));
    }
}
