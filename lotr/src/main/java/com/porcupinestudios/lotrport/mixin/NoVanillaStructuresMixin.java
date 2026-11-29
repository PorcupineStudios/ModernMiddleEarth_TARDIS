package com.porcupinestudios.lotrport.mixin;

import com.porcupinestudios.lotrport.world.NoVanillaStructures;
import java.util.Optional;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.levelgen.structure.Structure;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Vanilla structures find no place in Middle-earth ({@link NoVanillaStructures}). */
@Mixin(Structure.class)
public abstract class NoVanillaStructuresMixin {
    @Inject(method = "findValidGenerationPoint", at = @At("HEAD"), cancellable = true)
    private void lotrPort$noVanilla(Structure.GenerationContext context,
            CallbackInfoReturnable<Optional<Structure.GenerationStub>> cir) {
        var registry = context.registryAccess().registryOrThrow(Registries.STRUCTURE);
        if (NoVanillaStructures.blocks(registry, (Structure) (Object) this, context.biomeSource())) {
            cir.setReturnValue(Optional.empty());
        }
    }
}
