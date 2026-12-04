package com.porcupinestudios.stormlight.world;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.function.IntBinaryOperator;
import java.util.stream.Stream;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate;

/**
 * Biome sources that read a map: {@code stormlight_archive:roshar} and {@code stormlight_archive:shadesmar}. One array
 * lookup per quart column, no climate noise; the biome is the same at every height, so the last 16 columns asked on a
 * thread are kept (a chunk asks for every 4x4x4 cell of every section).
 */
public abstract sealed class MapBiomes extends BiomeSource permits MapBiomes.Roshar, MapBiomes.Shadesmar {
    private final List<Holder<Biome>> biomes;
    private final IntBinaryOperator index;
    private final ThreadLocal<long[]> keys = ThreadLocal.withInitial(() -> new long[16]);
    @SuppressWarnings("unchecked")
    private final ThreadLocal<Holder<Biome>[]> cached = ThreadLocal.withInitial(() -> new Holder[16]);

    MapBiomes(HolderGetter<Biome> lookup, List<ResourceLocation> ids, IntBinaryOperator index) {
        this.biomes = ids.stream().<Holder<Biome>>map(id -> lookup.getOrThrow(ResourceKey.create(Registries.BIOME, id)))
                .toList();
        this.index = index;
    }

    @Override
    protected Stream<Holder<Biome>> collectPossibleBiomes() {
        return biomes.stream().distinct();
    }

    @Override
    public Holder<Biome> getNoiseBiome(int x, int y, int z, Climate.Sampler sampler) {
        int slot = (x & 3) | (z & 3) << 2;
        long key = (long) x << 32 | (z & 0xFFFFFFFFL);
        long[] k = keys.get();
        Holder<Biome>[] c = cached.get();
        if (k[slot] != key || c[slot] == null) {
            k[slot] = key;
            c[slot] = biomes.get(index.applyAsInt(x << 2, z << 2));
        }
        return c[slot];
    }

    /** Roshar's biomes from {@link RosharMap}. */
    public static final class Roshar extends MapBiomes {
        public static final MapCodec<Roshar> CODEC = RecordCodecBuilder.mapCodec(i -> i
                .group(RegistryOps.retrieveGetter(Registries.BIOME))
                .apply(i, i.stable(Roshar::new)));

        public Roshar(HolderGetter<Biome> lookup) {
            super(lookup, RosharMap.get().entries().stream().map(RosharMap.Entry::biome).toList(),
                    RosharMap.get()::biomeIndexAt);
        }

        @Override
        protected MapCodec<? extends BiomeSource> codec() {
            return CODEC;
        }
    }

    /** Shadesmar's biomes from {@link ShadesmarMap}. */
    public static final class Shadesmar extends MapBiomes {
        public static final MapCodec<Shadesmar> CODEC = RecordCodecBuilder.mapCodec(i -> i
                .group(RegistryOps.retrieveGetter(Registries.BIOME))
                .apply(i, i.stable(Shadesmar::new)));

        public Shadesmar(HolderGetter<Biome> lookup) {
            super(lookup, ShadesmarMap.get().entries().stream().map(ShadesmarMap.Entry::biome).toList(),
                    ShadesmarMap.get()::biomeIndexAt);
        }

        @Override
        protected MapCodec<? extends BiomeSource> codec() {
            return CODEC;
        }
    }
}
