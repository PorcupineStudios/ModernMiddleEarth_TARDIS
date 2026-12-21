package com.porcupinestudios.stormlight.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.placement.PlacementContext;
import net.minecraft.world.level.levelgen.placement.PlacementModifier;
import net.minecraft.world.level.levelgen.placement.PlacementModifierType;

/**
 * Keeps a position only if a given biome lies within {@code distance} blocks to the west of it
 * ({@code stormlight_archive:biome_to_west}; docs/plans/roshar-regions/misted.md): the Misted Mountains' Earth-life
 * pockets grow only on the side that faces Shinovar, in the lee of the storms, never on the storm side. Asks the
 * world's biome source directly, so it works for positions outside the chunks being generated. With {@code east} true it
 * looks east instead (Shinovar's forest belt at the Misted Mountains' foot).
 */
public class BiomeUpwindPlacement extends PlacementModifier {
    public static final MapCodec<BiomeUpwindPlacement> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            ResourceKey.codec(Registries.BIOME).fieldOf("biome").forGetter(p -> p.biome),
            Codec.intRange(16, 8192).fieldOf("distance").forGetter(p -> p.distance),
            Codec.intRange(4, 1024).fieldOf("step").forGetter(p -> p.step),
            Codec.BOOL.optionalFieldOf("east", false).forGetter(p -> p.east)).apply(i, BiomeUpwindPlacement::new));
    public static PlacementModifierType<BiomeUpwindPlacement> TYPE;

    private final ResourceKey<Biome> biome;
    private final int distance, step;
    private final boolean east;

    public BiomeUpwindPlacement(ResourceKey<Biome> biome, int distance, int step, boolean east) {
        this.east = east;
        this.biome = biome;
        this.distance = distance;
        this.step = step;
    }

    @Override
    public Stream<BlockPos> getPositions(PlacementContext ctx, RandomSource random, BlockPos pos) {
        var source = ctx.generator().getBiomeSource();
        var sampler = ctx.getLevel().getLevel().getChunkSource().randomState().sampler();
        for (int d = step; d <= distance; d += step) {
            Holder<Biome> b = source.getNoiseBiome(QuartPos.fromBlock(pos.getX() + (east ? d : -d)), QuartPos.fromBlock(pos.getY()),
                    QuartPos.fromBlock(pos.getZ()), sampler);
            if (b.is(biome) || b.unwrapKey().map(k -> RosharMap.get().parentOf(k.location()).equals(biome.location())).orElse(false)) {
                return Stream.of(pos);
            }
        }
        return Stream.empty();
    }

    @Override
    public PlacementModifierType<?> type() {
        return TYPE;
    }
}
