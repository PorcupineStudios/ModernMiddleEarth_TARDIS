package com.porcupinestudios.stormlight.world;

import com.mojang.serialization.MapCodec;
import net.minecraft.util.KeyDispatchDataCodec;
import net.minecraft.world.level.levelgen.DensityFunction;

/** Density function {@code stormlight_archive:roshar_density}: Roshar's rock in 3D, {@link RosharRock}. */
public record RosharDensity() implements DensityFunction.SimpleFunction {
    public static final MapCodec<RosharDensity> MAP_CODEC = MapCodec.unit(RosharDensity::new);
    public static final KeyDispatchDataCodec<RosharDensity> CODEC = KeyDispatchDataCodec.of(MAP_CODEC);

    @Override
    public double compute(FunctionContext context) {
        return RosharRock.at(context.blockX(), context.blockY(), context.blockZ());
    }

    @Override
    public double minValue() {
        return -64;
    }

    @Override
    public double maxValue() {
        return 64;
    }

    @Override
    public KeyDispatchDataCodec<? extends DensityFunction> codec() {
        return CODEC;
    }
}
