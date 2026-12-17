package com.porcupinestudios.tardisrb.compat.cyberman.mixin;

import com.porcupinestudios.tardisrb.compat.cyberman.ModAssets;
import com.sapphic.zetaverse.cybus.mod.tardis.TardisExteriors;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Whether an exterior's files are there: The Cyberman Mod looks only in its own jar, so without this every other mod's
 * exterior is "missing geometry" and their box wears the TT Capsule instead. Answers from any mod ({@link ModAssets}).
 */
@Mixin(value = TardisExteriors.class, remap = false)
public abstract class TardisExteriorsMixin {
    @Inject(method = "resource", at = @At("HEAD"), cancellable = true)
    private static void tardis_rb$otherMods(ResourceLocation id, CallbackInfoReturnable<Boolean> cir) {
        if (!ModAssets.theirs(id) && ModAssets.find(id).isPresent()) {
            cir.setReturnValue(true);
        }
    }
}
