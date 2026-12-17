package com.porcupinestudios.tardisrb.compat.cyberman.mixin;

import com.google.gson.JsonObject;
import com.porcupinestudios.tardisrb.compat.cyberman.ModAssets;
import com.sapphic.zetaverse.cybus.mod.tardis.DoorGeometry;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The Cyberman Mod measures an exterior (hitboxes, the door's leaves, the portal) from its model file, which it reads
 * from its own jar only; for another mod's exterior this reads it from that mod ({@link ModAssets}). Optional, like the
 * others here: if their alpha changes this method, other mods' exteriors fall back to theirs as before.
 */
@Mixin(value = DoorGeometry.class, remap = false)
public abstract class DoorGeometryMixin {
    @Inject(method = "json", at = @At("HEAD"), cancellable = true)
    private static void tardis_rb$otherMods(ResourceLocation id, CallbackInfoReturnable<JsonObject> cir) {
        if (!ModAssets.theirs(id)) {
            ModAssets.json(id).ifPresent(cir::setReturnValue);
        }
    }
}
