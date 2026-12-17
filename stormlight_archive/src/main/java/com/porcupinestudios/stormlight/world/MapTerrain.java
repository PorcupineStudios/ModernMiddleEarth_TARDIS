package com.porcupinestudios.stormlight.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.util.KeyDispatchDataCodec;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.levelgen.DensityFunction;

/**
 * Density function {@code stormlight_archive:map_terrain}: the surface height of a column, read from a realm's map
 * ({@code "realm": "roshar"} or {@code "shadesmar"}). The noise settings JSON turns it into terrain (surface minus y),
 * so the shape stays in data. It depends only on x and z: wrap it in {@code minecraft:flat_cache}. Hills come from
 * noise that repeats once round the world, so the seam never shows.
 */
public record MapTerrain(Realm realm) implements DensityFunction.SimpleFunction {
    public static final MapCodec<MapTerrain> MAP_CODEC = RecordCodecBuilder.mapCodec(i -> i
            .group(Realm.CODEC.fieldOf("realm").forGetter(MapTerrain::realm))
            .apply(i, MapTerrain::new));
    public static final KeyDispatchDataCodec<MapTerrain> CODEC = KeyDispatchDataCodec.of(MAP_CODEC);

    public enum Realm implements StringRepresentable {
        ROSHAR("roshar"),
        SHADESMAR("shadesmar");

        public static final Codec<Realm> CODEC = StringRepresentable.fromEnum(Realm::values);
        private final String name;

        Realm(String name) {
            this.name = name;
        }

        @Override
        public String getSerializedName() {
            return name;
        }
    }

    @Override
    public double compute(FunctionContext context) {
        return realm == Realm.ROSHAR
                ? RosharMap.get().surfaceAt(context.blockX(), context.blockZ())
                : ShadesmarMap.get().groundAt(context.blockX(), context.blockZ());
    }

    @Override
    public double minValue() {
        return -64;
    }

    @Override
    public double maxValue() {
        return 448;
    }

    @Override
    public KeyDispatchDataCodec<? extends DensityFunction> codec() {
        return CODEC;
    }
}
