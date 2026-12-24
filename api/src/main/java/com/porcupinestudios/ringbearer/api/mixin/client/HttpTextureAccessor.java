package com.porcupinestudios.ringbearer.api.mixin.client;

import net.minecraft.client.renderer.texture.HttpTexture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Whether a downloaded skin has arrived, so a variant isn't painted from its placeholder. */
@Mixin(HttpTexture.class)
public interface HttpTextureAccessor {
    @Accessor("uploaded")
    boolean ringbearer$uploaded();
}
