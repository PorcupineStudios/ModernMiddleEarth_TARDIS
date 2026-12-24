package com.porcupinestudios.tardisrb.creature.silurian;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;

/** A Silurian shelter deep under dry land, {@code depth_min} to {@code depth_max} blocks down ({@link ShelterPlan}). */
public final class ShelterStructure extends Structure {
    public static final MapCodec<ShelterStructure> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(settingsCodec(i),
            Codec.INT.optionalFieldOf("depth_min", 38).forGetter(s -> s.min),
            Codec.INT.optionalFieldOf("depth_max", 56).forGetter(s -> s.max)
    ).apply(i, ShelterStructure::new));

    private final int min;
    private final int max;

    ShelterStructure(StructureSettings settings, int min, int max) {
        super(settings);
        this.min = min;
        this.max = Math.max(min, max);
    }

    @Override
    protected Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
        ChunkPos chunk = context.chunkPos();
        int x = chunk.getMiddleBlockX();
        int z = chunk.getMiddleBlockZ();
        int surface = context.chunkGenerator().getFirstOccupiedHeight(x + ShelterPlan.LIFT_X, z + ShelterPlan.LIFT_Z,
                Heightmap.Types.OCEAN_FLOOR_WG, context.heightAccessor(), context.randomState());
        int floor = Math.max(surface - context.random().nextIntBetweenInclusive(min, max),
                context.heightAccessor().getMinBuildHeight() + 8);
        if (surface < context.chunkGenerator().getSeaLevel() || surface - floor < min / 2) {
            return Optional.empty();
        }
        BlockPos middle = new BlockPos(x, floor, z);
        long seed = context.random().nextLong();
        return Optional.of(new GenerationStub(middle, pieces -> {
            pieces.addPiece(new ShelterPiece(middle, seed, false, surface));
            pieces.addPiece(new ShelterPiece(middle, seed, true, surface));
        }));
    }

    @Override
    public StructureType<?> type() {
        return Silurians.SHELTER.get();
    }
}
