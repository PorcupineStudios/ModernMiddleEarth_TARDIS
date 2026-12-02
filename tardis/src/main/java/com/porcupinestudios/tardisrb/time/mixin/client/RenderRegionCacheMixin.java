package com.porcupinestudios.tardisrb.time.mixin.client;

import com.porcupinestudios.tardisrb.client.time.PastOverlay;
import net.minecraft.client.renderer.chunk.RenderChunkRegion;
import net.minecraft.client.renderer.chunk.RenderRegionCache;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A section that is empty now but held blocks in the past the glasses show is still compiled. */
@Mixin(RenderRegionCache.class)
public abstract class RenderRegionCacheMixin {
    @Inject(method = "createRegion(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/SectionPos;Z)"
            + "Lnet/minecraft/client/renderer/chunk/RenderChunkRegion;", at = @At("HEAD"), cancellable = true)
    private void tardis_rb$pastSection(Level level, SectionPos section, boolean nullForEmpty,
            CallbackInfoReturnable<RenderChunkRegion> cir) {
        if (nullForEmpty && PastOverlay.has(section.asLong())) {
            cir.setReturnValue(((RenderRegionCache) (Object) this).createRegion(level, section, false));
        }
    }
}
