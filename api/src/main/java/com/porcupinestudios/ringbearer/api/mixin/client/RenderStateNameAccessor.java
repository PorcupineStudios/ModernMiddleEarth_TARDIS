package com.porcupinestudios.ringbearer.api.mixin.client;

import net.minecraft.client.renderer.RenderStateShard;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(RenderStateShard.class)
public interface RenderStateNameAccessor {
    @Accessor("name")
    String ringbearer$name();
}
