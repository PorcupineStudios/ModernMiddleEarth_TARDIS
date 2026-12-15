package com.porcupinestudios.tardisrb.compat.cyberman.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.porcupinestudios.tardisrb.compat.cyberman.client.DoorSurround;
import com.sapphic.zetaverse.cybus.mod.tardis.TardisDoorBlockEntity;
import com.sapphic.zetaverse.cybus.mod.tardis.client.TardisDoorRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * After The Cyberman Mod draws an interior door, {@link DoorSurround} closes the doorway round its leaves. Optional
 * (config {@code required: false}, {@code defaultRequire: 0}): if their alpha changes this method, the door is drawn as
 * they draw it and nothing breaks.
 */
@Mixin(value = TardisDoorRenderer.class, remap = false)
public abstract class DoorRendererMixin {
    @Inject(method = "render(Lcom/sapphic/zetaverse/cybus/mod/tardis/TardisDoorBlockEntity;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;II)V",
            at = @At("RETURN"))
    private void tardis_rb$surround(TardisDoorBlockEntity door, float partial, PoseStack pose,
            MultiBufferSource buffers, int light, int overlay, CallbackInfo ci) {
        DoorSurround.render(door, pose, buffers, light);
    }
}
