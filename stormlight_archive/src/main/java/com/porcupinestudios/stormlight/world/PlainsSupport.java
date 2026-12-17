package com.porcupinestudios.stormlight.world;

import com.mojang.serialization.MapCodec;
import net.minecraft.util.KeyDispatchDataCodec;
import net.minecraft.world.level.levelgen.DensityFunction;

/**
 * Density function {@code stormlight_archive:plains_support}: {@code -1} at rock on the Shattered Plains that nothing
 * holds up ({@link LooseRock}), {@link #KEEP} everywhere else. Roshar's final density is
 * {@code min(interpolated(roshar_density), plains_support)}.
 */
public record PlainsSupport() implements DensityFunction.SimpleFunction {
    public static final MapCodec<PlainsSupport> MAP_CODEC = MapCodec.unit(PlainsSupport::new);
    public static final KeyDispatchDataCodec<PlainsSupport> CODEC = KeyDispatchDataCodec.of(MAP_CODEC);
    static final double KEEP = 64;

    @Override
    public double compute(FunctionContext context) {
        return LooseRock.loose(context.blockX(), context.blockY(), context.blockZ()) ? -1 : KEEP;
    }

    @Override
    public double minValue() {
        return -1;
    }

    @Override
    public double maxValue() {
        return KEEP;
    }

    @Override
    public KeyDispatchDataCodec<? extends DensityFunction> codec() {
        return CODEC;
    }
}
