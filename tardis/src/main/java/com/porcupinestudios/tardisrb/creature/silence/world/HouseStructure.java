package com.porcupinestudios.tardisrb.creature.silence.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.creature.silence.Silence;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.TemplateStructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;

/**
 * A lonely house with a floor too many: one of the Silence's time ships, its crew gone, hidden as the upper storey
 * (template {@code silence/house}, written by {@code tools/silence_house.py}). Stands on open, level ground.
 */
public class HouseStructure extends Structure {
    /** The template's sides. */
    static final int SIZE = 15;

    public static final MapCodec<HouseStructure> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(settingsCodec(i),
            ResourceLocation.CODEC.optionalFieldOf("template", TardisRB.id("silence/house"))
                    .forGetter(s -> s.template),
            Codec.intRange(0, 64).optionalFieldOf("max_slope", 3).forGetter(s -> s.maxSlope))
            .apply(i, HouseStructure::new));

    private final ResourceLocation template;
    private final int maxSlope;

    public HouseStructure(StructureSettings settings, ResourceLocation template, int maxSlope) {
        super(settings);
        this.template = template;
        this.maxSlope = maxSlope;
    }

    @Override
    protected Optional<GenerationStub> findGenerationPoint(GenerationContext c) {
        BlockPos mid = c.chunkPos().getMiddleBlockPosition(0);
        int low = Integer.MAX_VALUE;
        int high = Integer.MIN_VALUE;
        for (int dx = -6; dx <= 6; dx += 6) {
            for (int dz = -6; dz <= 6; dz += 6) {
                int y = height(c, mid.offset(dx, 0, dz), Heightmap.Types.WORLD_SURFACE_WG);
                if (y != height(c, mid.offset(dx, 0, dz), Heightmap.Types.OCEAN_FLOOR_WG)) {
                    return Optional.empty();
                }
                low = Math.min(low, y);
                high = Math.max(high, y);
            }
        }
        if (high - low > maxSlope || low < c.chunkGenerator().getSeaLevel() - 1) {
            return Optional.empty();
        }
        Rotation rotation = Rotation.getRandom(c.random());
        int y = (low + high + 1) / 2;
        BlockPos corner = new BlockPos(mid.getX(), y, mid.getZ()).subtract(StructureTemplate.transform(
                new BlockPos(SIZE / 2, 0, SIZE / 2), Mirror.NONE, rotation, BlockPos.ZERO));
        return Optional.of(new GenerationStub(mid.atY(y), b -> b.addPiece(new House(c.structureTemplateManager(),
                template, corner, rotation))));
    }

    private static int height(GenerationContext c, BlockPos at, Heightmap.Types type) {
        return c.chunkGenerator().getFirstOccupiedHeight(at.getX(), at.getZ(), type, c.heightAccessor(),
                c.randomState());
    }

    @Override
    public StructureType<?> type() {
        return Silence.HOUSE.get();
    }

    /** The house, and stone under it where the ground falls away. */
    public static class House extends TemplateStructurePiece {
        House(StructureTemplateManager manager, ResourceLocation template, BlockPos corner, Rotation rotation) {
            super(Silence.HOUSE_PIECE.get(), 0, manager, template, template.toString(), settings(rotation), corner);
        }

        public House(StructureTemplateManager manager, CompoundTag tag) {
            super(Silence.HOUSE_PIECE.get(), tag, manager, id -> settings(Rotation.valueOf(tag.getString("Rot"))));
        }

        private static StructurePlaceSettings settings(Rotation rotation) {
            return new StructurePlaceSettings().setRotation(rotation);
        }

        @Override
        protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
            super.addAdditionalSaveData(context, tag);
            tag.putString("Rot", placeSettings.getRotation().name());
        }

        @Override
        public void postProcess(WorldGenLevel level, StructureManager structures, ChunkGenerator generator,
                RandomSource random, BoundingBox box, ChunkPos chunk, BlockPos pivot) {
            super.postProcess(level, structures, generator, random, box, chunk, pivot);
            for (int x = boundingBox.minX() + 2; x <= boundingBox.maxX() - 2; x++) {
                for (int z = boundingBox.minZ() + 2; z <= boundingBox.maxZ() - 2; z++) {
                    fillColumnDown(level, Blocks.COBBLESTONE.defaultBlockState(), x - boundingBox.minX(), -1,
                            z - boundingBox.minZ(), box);
                }
            }
        }

        /** This piece has no direction of its own, so the column is counted from the corner of its box. */
        @Override
        protected BlockPos.MutableBlockPos getWorldPos(int x, int y, int z) {
            return new BlockPos.MutableBlockPos(boundingBox.minX() + x, boundingBox.minY() + y, boundingBox.minZ() + z);
        }

        @Override
        protected void handleDataMarker(String name, BlockPos pos, ServerLevelAccessor level, RandomSource random,
                BoundingBox box) {}
    }
}
