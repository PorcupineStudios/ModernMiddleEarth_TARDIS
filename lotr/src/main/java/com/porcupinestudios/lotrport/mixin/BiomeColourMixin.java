package com.porcupinestudios.lotrport.mixin;

import com.porcupinestudios.lotrport.client.SeasonLook;
import net.minecraft.world.level.biome.Biome;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Grass and leaves take the season's colours in Middle-earth (client/SeasonLook). Client only. */
@Mixin(Biome.class)
public abstract class BiomeColourMixin {
    @Inject(method = "getGrassColor", at = @At("RETURN"), cancellable = true)
    private void lotrPort$seasonGrass(double x, double z, CallbackInfoReturnable<Integer> cir) {
        cir.setReturnValue(SeasonLook.grass((Biome) (Object) this, cir.getReturnValueI(), x, z));
    }

    @Inject(method = "getFoliageColor", at = @At("RETURN"), cancellable = true)
    private void lotrPort$seasonFoliage(CallbackInfoReturnable<Integer> cir) {
        cir.setReturnValue(SeasonLook.foliage((Biome) (Object) this, cir.getReturnValueI()));
    }
}
