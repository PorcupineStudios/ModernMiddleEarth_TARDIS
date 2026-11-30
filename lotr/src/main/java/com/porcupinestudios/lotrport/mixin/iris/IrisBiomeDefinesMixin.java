package com.porcupinestudios.lotrport.mixin.iris;

import com.porcupinestudios.lotrport.compat.iris.IrisBiomes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Right before Iris (1.8) builds a shader pack's defines (the {@code BIOME_<NAME>} list among them, from its biome id
 * map), {@link IrisBiomes#register} puts Middle-earth's biomes in that map, so every pack load, the first included,
 * defines them. Optional: without Iris, or with an Iris whose method differs, nothing happens ({@code @Pseudo},
 * require 0).
 */
@Pseudo
@Mixin(targets = "net.irisshaders.iris.shaderpack.IrisDefines", remap = false)
public abstract class IrisBiomeDefinesMixin {
    @Inject(method = "createIrisReplacements", at = @At("HEAD"), remap = false, require = 0)
    private static void lotrPort$biomes(CallbackInfoReturnable<?> cir) {
        IrisBiomes.register();
    }
}
