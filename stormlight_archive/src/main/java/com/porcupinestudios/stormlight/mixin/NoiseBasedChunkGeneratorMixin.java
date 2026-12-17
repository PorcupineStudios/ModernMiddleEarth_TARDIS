package com.porcupinestudios.stormlight.mixin;

import com.google.common.base.Suppliers;
import com.porcupinestudios.stormlight.StormlightArchive;
import com.porcupinestudios.stormlight.world.RiverFluidPicker;
import java.util.function.Supplier;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.levelgen.Aquifer;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Roshar's rivers stand above sea level: for Roshar's noise settings ({@code stormlight_archive:roshar}) the
 * generator's fluids come from {@link RiverFluidPicker}, which keeps the sea and adds the rivers' still water.
 * Every other dimension is left alone.
 */
@Mixin(NoiseBasedChunkGenerator.class)
public abstract class NoiseBasedChunkGeneratorMixin {
    private static final ResourceLocation ROSHAR = ResourceLocation.fromNamespaceAndPath(StormlightArchive.MOD_ID, "roshar");

    @Shadow
    @Final
    @Mutable
    private Supplier<Aquifer.FluidPicker> globalFluidPicker;

    @Inject(method = "<init>", at = @At("TAIL"))
    private void stormlight$riverFluids(BiomeSource biomeSource, Holder<NoiseGeneratorSettings> settings,
            CallbackInfo ci) {
        if (settings.unwrapKey().map(k -> k.location().equals(ROSHAR)).orElse(false)) {
            Supplier<Aquifer.FluidPicker> sea = globalFluidPicker;
            globalFluidPicker = Suppliers.memoize(() -> new RiverFluidPicker(sea.get(), settings.value().seaLevel(),
                    settings.value().defaultFluid()));
        }
    }
}
