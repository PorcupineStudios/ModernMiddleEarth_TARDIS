package com.porcupinestudios.tardisrb.creature.silurian;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;

/** The shelter itself, or ({@code above}) what shows of it on the surface: a lift in a ring of stones on blue grass. */
public final class ShelterPiece extends StructurePiece {
    private static final int RING = 6;

    private final BlockPos middle;
    private final long seed;
    private final boolean above;
    private final ShelterPlan plan;

    ShelterPiece(BlockPos middle, long seed, boolean above, int surface) {
        super(Silurians.SHELTER_PIECE.get(), 0, box(middle, above, surface));
        this.middle = middle;
        this.seed = seed;
        this.above = above;
        plan = new ShelterPlan(seed);
    }

    ShelterPiece(CompoundTag tag) {
        super(Silurians.SHELTER_PIECE.get(), tag);
        middle = new BlockPos(tag.getInt("mx"), tag.getInt("my"), tag.getInt("mz"));
        seed = tag.getLong("seed");
        above = tag.getBoolean("above");
        plan = new ShelterPlan(seed);
    }

    private static BoundingBox box(BlockPos m, boolean above, int surface) {
        if (above) {
            int x = m.getX() + ShelterPlan.LIFT_X;
            int z = m.getZ() + ShelterPlan.LIFT_Z;
            return new BoundingBox(x - RING, surface - 12, z - RING, x + RING, surface + 16, z + RING);
        }
        int r = ShelterPlan.REACH;
        return new BoundingBox(m.getX() - r, m.getY() - 1, m.getZ() - r, m.getX() + r, m.getY() + ShelterPlan.TOP, m.getZ() + r);
    }

    @Override
    protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
        tag.putInt("mx", middle.getX());
        tag.putInt("my", middle.getY());
        tag.putInt("mz", middle.getZ());
        tag.putLong("seed", seed);
        tag.putBoolean("above", above);
    }

    @Override
    public void postProcess(WorldGenLevel level, StructureManager structures, ChunkGenerator generator, RandomSource random,
            BoundingBox chunk, ChunkPos chunkPos, BlockPos pivot) {
        if (above) {
            surface(level, chunk);
        } else {
            build(level, chunk, middle, plan, random);
        }
    }

    /** Builds the part of a shelter inside a box, by its plan. Tests use it too, on a plain level. */
    static void build(net.minecraft.world.level.ServerLevelAccessor level, BoundingBox part, BlockPos middle, ShelterPlan plan,
            RandomSource random) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        int r = ShelterPlan.REACH;
        for (int x = Math.max(-r, part.minX() - middle.getX()); x <= Math.min(r, part.maxX() - middle.getX()); x++) {
            for (int z = Math.max(-r, part.minZ() - middle.getZ()); z <= Math.min(r, part.maxZ() - middle.getZ()); z++) {
                for (int y = -1; y <= ShelterPlan.TOP; y++) {
                    BlockState state = plan.at(x, y, z);
                    if (state == null) {
                        continue;
                    }
                    p.set(middle.getX() + x, middle.getY() + y, middle.getZ() + z);
                    level.setBlock(p, state, 2);
                    if (state.is(Blocks.CHEST)) {
                        RandomizableContainer.setBlockEntityLootTable(level, random, p,
                                ResourceKey.create(Registries.LOOT_TABLE, ShelterPlan.loot()));
                    } else if (state.getBlock() instanceof PodBlock && level.getBlockEntity(p) instanceof PodEntity pod) {
                        var who = plan.sleeper(x, z);
                        pod.setOccupant(who);
                        if (who.isEmpty()) {
                            level.setBlock(p, state.setValue(PodBlock.OCCUPIED, false), 2);
                        }
                    } else if (state.getBlock() instanceof PodBlock && plan.sleeper(x, z).isEmpty()) {
                        level.setBlock(p, state.setValue(PodBlock.OCCUPIED, false), 2);
                    }
                }
            }
        }
        for (BlockPos at : plan.raptors()) {
            BlockPos to = middle.offset(at);
            if (part.isInside(to)) {
                ShelterRaptor raptor = Silurians.RAPTOR.get().create(level.getLevel());
                if (raptor != null) {
                    raptor.moveTo(to.getX() + 0.5, to.getY(), to.getZ() + 0.5, random.nextFloat() * 360, 0);
                    raptor.setHome(middle.above());
                    level.addFreshEntityWithPassengers(raptor);
                }
            }
        }
    }

    /** The ring on the surface: grass gone blue, standing stones, some fallen, and the lift in the middle. */
    private void surface(WorldGenLevel level, BoundingBox chunk) {
        int cx = middle.getX() + ShelterPlan.LIFT_X;
        int cz = middle.getZ() + ShelterPlan.LIFT_Z;
        for (int x = Math.max(cx - RING, chunk.minX()); x <= Math.min(cx + RING, chunk.maxX()); x++) {
            for (int z = Math.max(cz - RING, chunk.minZ()); z <= Math.min(cz + RING, chunk.maxZ()); z++) {
                double r = Math.hypot(x - cx, z - cz);
                BlockPos top = new BlockPos(x, level.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, x, z) - 1, z);
                RandomSource here = RandomSource.create(seed ^ top.atY(0).asLong());
                if (r <= RING - here.nextFloat() * 2 && level.getBlockState(top).is(net.minecraft.tags.BlockTags.DIRT)) {
                    level.setBlock(top, Silurians.BLUE_GRASS.get().defaultBlockState(), 2);
                }
                if (x == cx && z == cz) {
                    level.setBlock(top, Silurians.TILES.get().defaultBlockState(), 2);
                    level.setBlock(top.above(), Silurians.LIFT.get().defaultBlockState(), 2);
                    continue;
                }
                double turn = Math.atan2(z - cz, x - cx) / Math.PI * 3;
                if (r >= 4.5 && r < 5.5 && Math.abs(turn - Math.rint(turn)) < 0.1) {
                    int height = here.nextInt(4);
                    for (int y = 1; y <= height; y++) {
                        level.setBlock(top.above(y), ShelterPlan.standing(y - 1).defaultBlockState(), 2);
                    }
                    if (height < 3) {
                        level.setBlock(top.above(height + 1), ShelterPlan.slab(), 2);
                    }
                }
            }
        }
    }
}
