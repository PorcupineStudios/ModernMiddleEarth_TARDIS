package com.porcupinestudios.tardisrb.creature.silence.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.creature.silence.Silence;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.TemplateStructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;

/**
 * A nest of the Silence: a buried chamber (template {@code silence/nest}, written by {@code tools/silence_nest.py})
 * and a ladder shaft from its passage up to an old hatch in the ground, the only sign of it above.
 */
public class NestStructure extends Structure {
    /** The template's size, and where the shaft's middle is from its corner (at the passage's floor). */
    static final int SIZE = 25;
    static final BlockPos SHAFT = new BlockPos(12, 1, -2);

    public static final MapCodec<NestStructure> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(settingsCodec(i),
            ResourceLocation.CODEC.optionalFieldOf("template", TardisRB.id("silence/nest"))
                    .forGetter(s -> s.template),
            Codec.intRange(8, 256).optionalFieldOf("min_depth", 26).forGetter(s -> s.minDepth),
            Codec.intRange(8, 256).optionalFieldOf("max_depth", 44).forGetter(s -> s.maxDepth),
            Codec.intRange(0, 256).optionalFieldOf("max_slope", 6).forGetter(s -> s.maxSlope))
            .apply(i, NestStructure::new));

    private final ResourceLocation template;
    private final int minDepth;
    private final int maxDepth;
    private final int maxSlope;

    public NestStructure(StructureSettings settings, ResourceLocation template, int minDepth, int maxDepth,
            int maxSlope) {
        super(settings);
        this.template = template;
        this.minDepth = minDepth;
        this.maxDepth = Math.max(minDepth, maxDepth);
        this.maxSlope = maxSlope;
    }

    @Override
    protected Optional<GenerationStub> findGenerationPoint(GenerationContext c) {
        RandomSource r = c.random();
        Rotation rotation = Rotation.getRandom(r);
        BlockPos shaft = c.chunkPos().getMiddleBlockPosition(0);
        int surface = c.chunkGenerator().getFirstOccupiedHeight(shaft.getX(), shaft.getZ(),
                Heightmap.Types.WORLD_SURFACE_WG, c.heightAccessor(), c.randomState());
        int bed = c.chunkGenerator().getFirstOccupiedHeight(shaft.getX(), shaft.getZ(),
                Heightmap.Types.OCEAN_FLOOR_WG, c.heightAccessor(), c.randomState());
        // not under water, and not at the bottom of a sinkhole: the hatch stands on open, fairly level ground
        if (surface != bed || surface < c.chunkGenerator().getSeaLevel() - 1 || !level(c, shaft, surface)) {
            return Optional.empty();
        }
        int y = surface - minDepth - r.nextInt(maxDepth - minDepth + 1);
        if (y < c.heightAccessor().getMinBuildHeight() + 6) {
            return Optional.empty();
        }
        // the template's corner, so that its passage meets the shaft
        BlockPos corner = new BlockPos(shaft.getX(), y, shaft.getZ()).subtract(
                StructureTemplate.transform(SHAFT, net.minecraft.world.level.block.Mirror.NONE, rotation,
                        BlockPos.ZERO));
        return Optional.of(new GenerationStub(new BlockPos(shaft.getX(), surface, shaft.getZ()), b -> {
            b.addPiece(new Room(c.structureTemplateManager(), template, corner, rotation));
            b.addPiece(new Shaft(new BlockPos(shaft.getX(), y, shaft.getZ()), surface,
                    rotation.rotate(Direction.NORTH)));
        }));
    }

    private boolean level(GenerationContext c, BlockPos at, int surface) {
        for (Direction d : Direction.Plane.HORIZONTAL) {
            int y = c.chunkGenerator().getFirstOccupiedHeight(at.getX() + d.getStepX() * 5, at.getZ() + d.getStepZ() * 5,
                    Heightmap.Types.WORLD_SURFACE_WG, c.heightAccessor(), c.randomState());
            if (Math.abs(y - surface) > maxSlope) {
                return false;
            }
        }
        return true;
    }

    @Override
    public StructureType<?> type() {
        return Silence.NEST.get();
    }

    /** The chamber. */
    public static class Room extends TemplateStructurePiece {
        Room(StructureTemplateManager manager, ResourceLocation template, BlockPos corner, Rotation rotation) {
            super(Silence.NEST_ROOM.get(), 0, manager, template, template.toString(), settings(rotation), corner);
        }

        public Room(StructureTemplateManager manager, CompoundTag tag) {
            super(Silence.NEST_ROOM.get(), tag, manager, id -> settings(Rotation.valueOf(tag.getString("Rot"))));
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
        protected void handleDataMarker(String name, BlockPos pos, ServerLevelAccessor level, RandomSource random,
                BoundingBox box) {}
    }

    /** The way in: a walled ladder shaft from the hatch to the passage ({@code back}: the side the ladder is on). */
    public static class Shaft extends StructurePiece {
        private final BlockPos foot;
        private final int top;
        private final Direction back;

        Shaft(BlockPos foot, int top, Direction back) {
            super(Silence.NEST_SHAFT.get(), 0, new BoundingBox(foot.getX() - 3, foot.getY() - 1, foot.getZ() - 3,
                    foot.getX() + 3, top + 4, foot.getZ() + 3));
            this.foot = foot;
            this.top = top;
            this.back = back;
        }

        public Shaft(CompoundTag tag) {
            super(Silence.NEST_SHAFT.get(), tag);
            foot = new BlockPos(tag.getInt("X"), tag.getInt("Y"), tag.getInt("Z"));
            top = tag.getInt("Top");
            back = Direction.from2DDataValue(tag.getInt("Back"));
        }

        @Override
        protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
            tag.putInt("X", foot.getX());
            tag.putInt("Y", foot.getY());
            tag.putInt("Z", foot.getZ());
            tag.putInt("Top", top);
            tag.putInt("Back", back.get2DDataValue());
        }

        private static void set(WorldGenLevel level, BoundingBox box, BlockPos p, BlockState s) {
            if (box.isInside(p)) {
                level.setBlock(p, s, 2);
            }
        }

        private static BlockState wall(RandomSource r, boolean high) {
            int n = r.nextInt(10);
            if (high) {
                return (n < 4 ? Blocks.COBBLESTONE : n < 7 ? Blocks.MOSSY_COBBLESTONE : n < 9 ? Blocks.STONE_BRICKS
                        : Blocks.CRACKED_STONE_BRICKS).defaultBlockState();
            }
            return (n < 4 ? Blocks.DEEPSLATE_BRICKS : n < 7 ? Blocks.COBBLED_DEEPSLATE : n < 9 ? Blocks.TUFF_BRICKS
                    : Blocks.CRACKED_DEEPSLATE_BRICKS).defaultBlockState();
        }

        @Override
        public void postProcess(WorldGenLevel level, StructureManager structures, ChunkGenerator generator,
                RandomSource random, BoundingBox box, ChunkPos chunk, BlockPos pivot) {
            // the same walls whichever chunk asks
            RandomSource r = RandomSource.create(foot.asLong());
            Direction front = back.getOpposite();
            for (int y = foot.getY() - 1; y <= top; y++) {
                boolean high = y > top - 10;
                for (int dx = -2; dx <= 2; dx++) {
                    for (int dz = -2; dz <= 2; dz++) {
                        BlockPos p = new BlockPos(foot.getX() + dx, y, foot.getZ() + dz);
                        BlockState wall = wall(r, high);
                        int side = Math.max(Math.abs(dx), Math.abs(dz));
                        // the passage: three wide, three high, towards the chamber
                        int out = dx * front.getStepX() + dz * front.getStepZ();
                        int across = Math.abs(dx * front.getStepZ()) + Math.abs(dz * front.getStepX());
                        boolean passage = y >= foot.getY() && y < foot.getY() + 3 && out == 2 && across <= 1;
                        if (y < foot.getY() || side == 2 && !passage) {
                            set(level, box, p, wall);
                        } else {
                            set(level, box, p, Blocks.AIR.defaultBlockState());
                        }
                    }
                }
                if (y >= foot.getY()) {
                    set(level, box, new BlockPos(foot.getX(), y, foot.getZ()).relative(back),
                            Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, front));
                }
            }
            // the hatch: a worn stone kerb, trapdoors over the hole, one of them left open
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    BlockPos p = new BlockPos(foot.getX() + dx, top + 1, foot.getZ() + dz);
                    boolean ladder = p.equals(new BlockPos(foot.getX(), top + 1, foot.getZ()).relative(back));
                    set(level, box, p, Blocks.SPRUCE_TRAPDOOR.defaultBlockState().setValue(TrapDoorBlock.OPEN, ladder)
                            .setValue(TrapDoorBlock.FACING, front));
                    for (int y = 2; y <= 3; y++) {
                        set(level, box, p.above(y - 1), Blocks.AIR.defaultBlockState());
                    }
                }
            }
            for (int dx = -2; dx <= 2; dx++) {
                for (int dz = -2; dz <= 2; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) == 2) {
                        int n = r.nextInt(10);
                        BlockPos p = new BlockPos(foot.getX() + dx, top + 1, foot.getZ() + dz);
                        if (n < 7) {
                            set(level, box, p, (n < 3 ? Blocks.MOSSY_COBBLESTONE_SLAB : n < 6 ? Blocks.COBBLESTONE_SLAB
                                    : Blocks.MOSSY_COBBLESTONE_WALL).defaultBlockState());
                        }
                    }
                }
            }
        }
    }
}
