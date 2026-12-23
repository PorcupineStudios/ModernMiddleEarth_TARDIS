package com.porcupinestudios.tardisrb.creature.angel;

import java.util.ArrayDeque;
import java.util.Deque;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;

/**
 * The whole maze as one piece: a grid of corridors three wide, a chamber in the middle, and a winding stair up from the
 * middle of the north side. Everything is a function of the seed and the place, so each chunk builds its own part and
 * they fit.
 */
public class AngelMazePiece extends StructurePiece {
    /** Corridor and one wall. */
    private static final int PITCH = 4;
    /** From the floor's blocks to the ceiling's. */
    static final int HIGH = 5;
    /** The chamber's ceiling. */
    private static final int CHAMBER = 9;
    /** The ring of steps round the stair's pillar, from the corridor's side. */
    private static final int[][] RING = {{0, 1}, {-1, 1}, {-1, 0}, {-1, -1}, {0, -1}, {1, -1}, {1, 0}, {1, 1}};

    private final BlockPos corner;
    private final int door;
    private final long seed;
    private final AngelMaze.Shape shape;
    /** Per cell: 1 open to the east, 2 open to the south. */
    private byte[][] open;

    public AngelMazePiece(BlockPos corner, int door, long seed, AngelMaze.Shape shape) {
        super(AngelContent.MAZE_PIECE.get(), 0, box(corner, door, shape));
        this.corner = corner;
        this.door = door;
        this.seed = seed;
        this.shape = shape;
        setOrientation(null);
    }

    public AngelMazePiece(StructurePieceSerializationContext context, CompoundTag tag) {
        super(AngelContent.MAZE_PIECE.get(), tag);
        corner = BlockPos.of(tag.getLong("Corner"));
        door = tag.getInt("Door");
        seed = tag.getLong("Seed");
        shape = AngelMaze.Shape.CODEC.codec().parse(NbtOps.INSTANCE, tag.get("Shape")).getOrThrow();
        setOrientation(null);
    }

    @Override
    protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
        tag.putLong("Corner", corner.asLong());
        tag.putInt("Door", door);
        tag.putLong("Seed", seed);
        tag.put("Shape", AngelMaze.Shape.CODEC.codec().encodeStart(NbtOps.INSTANCE, shape).getOrThrow());
    }

    /** Blocks along one side. */
    static int side(int cells) {
        return cells * PITCH + 1;
    }

    private static BoundingBox box(BlockPos corner, int door, AngelMaze.Shape shape) {
        int side = side(shape.cells()) - 1;
        return new BoundingBox(corner.getX(), corner.getY(), corner.getZ(), corner.getX() + side,
                Math.max(corner.getY() + CHAMBER, door + 3), corner.getZ() + side);
    }

    // ---------------------------------------------------------------- the maze

    /** The passages: a tree over the cells (no way round in circles), a few walls more knocked through, the chamber. */
    private byte[][] passages() {
        if (open != null) {
            return open;
        }
        int n = shape.cells();
        byte[][] o = new byte[n][n];
        boolean[][] been = new boolean[n][n];
        RandomSource random = RandomSource.create(seed);
        Deque<int[]> way = new ArrayDeque<>();
        way.push(new int[] {n / 2, 0});
        been[n / 2][0] = true;
        while (!way.isEmpty()) {
            int[] at = way.peek();
            int from = random.nextInt(4);
            boolean went = false;
            for (int i = 0; i < 4 && !went; i++) {
                Direction d = Direction.from2DDataValue((from + i) % 4);
                int x = at[0] + d.getStepX();
                int z = at[1] + d.getStepZ();
                if (x >= 0 && z >= 0 && x < n && z < n && !been[x][z]) {
                    been[x][z] = true;
                    join(o, at[0], at[1], d);
                    way.push(new int[] {x, z});
                    went = true;
                }
            }
            if (!went) {
                way.pop();
            }
        }
        // some loops: running from one angel you should not always be running into a wall
        for (int i = 0; i < n; i++) {
            join(o, random.nextInt(n - 1), random.nextInt(n - 1), random.nextBoolean() ? Direction.EAST
                    : Direction.SOUTH);
        }
        open = o;
        return o;
    }

    private static void join(byte[][] o, int x, int z, Direction d) {
        switch (d) {
            case EAST -> o[x][z] |= 1;
            case WEST -> o[x - 1][z] |= 1;
            case SOUTH -> o[x][z] |= 2;
            default -> o[x][z - 1] |= 2;
        }
    }

    private boolean way(int x, int z, Direction d) {
        byte[][] o = passages();
        int n = shape.cells();
        return switch (d) {
            case EAST -> x < n - 1 && (o[x][z] & 1) != 0;
            case WEST -> x > 0 && (o[x - 1][z] & 1) != 0;
            case SOUTH -> z < n - 1 && (o[x][z] & 2) != 0;
            default -> z > 0 && (o[x][z - 1] & 2) != 0;
        };
    }

    private boolean chamber(int cx, int cz) {
        int m = shape.cells() / 2;
        return Math.abs(cx - m) <= 1 && Math.abs(cz - m) <= 1;
    }

    /** Whether a column (from the corner) is corridor rather than wall. */
    private boolean hollow(int x, int z) {
        int n = shape.cells();
        if (x <= 0 || z <= 0 || x >= n * PITCH || z >= n * PITCH) {
            return false;
        }
        int m = n / 2;
        if (x > (m - 1) * PITCH && x < (m + 2) * PITCH && z > (m - 1) * PITCH && z < (m + 2) * PITCH) {
            return true;
        }
        boolean wallX = x % PITCH == 0;
        boolean wallZ = z % PITCH == 0;
        if (wallX && wallZ) {
            return false;
        }
        if (wallX) {
            return way(x / PITCH - 1, z / PITCH, Direction.EAST);
        }
        return !wallZ || way(x / PITCH, z / PITCH - 1, Direction.SOUTH);
    }

    // ---------------------------------------------------------------- building

    private RandomSource at(int x, int y, int z) {
        return RandomSource.create(Mth.getSeed(x, y, z) ^ seed);
    }

    private static BlockState stone(RandomSource r, boolean floor) {
        float f = r.nextFloat();
        if (floor) {
            return (f < 0.3 ? Blocks.COBBLESTONE : f < 0.5 ? Blocks.MOSSY_COBBLESTONE : f < 0.62 ? Blocks.GRAVEL
                    : f < 0.8 ? Blocks.CRACKED_STONE_BRICKS : Blocks.STONE_BRICKS).defaultBlockState();
        }
        return (f < 0.45 ? Blocks.STONE_BRICKS : f < 0.68 ? Blocks.CRACKED_STONE_BRICKS : f < 0.88
                ? Blocks.MOSSY_STONE_BRICKS : Blocks.ANDESITE).defaultBlockState();
    }

    @Override
    public void postProcess(WorldGenLevel level, StructureManager structures, ChunkGenerator generator,
            RandomSource random, BoundingBox chunk, ChunkPos chunkPos, BlockPos pivot) {
        int side = side(shape.cells());
        int m = shape.cells() / 2;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int x = Math.max(0, chunk.minX() - corner.getX()); x < Math.min(side, chunk.maxX() - corner.getX() + 1);
                x++) {
            for (int z = Math.max(0, chunk.minZ() - corner.getZ()); z < Math.min(side,
                    chunk.maxZ() - corner.getZ() + 1); z++) {
                boolean hollow = hollow(x, z);
                boolean hall = x >= (m - 1) * PITCH && x <= (m + 2) * PITCH && z >= (m - 1) * PITCH
                        && z <= (m + 2) * PITCH;
                int top = hall ? CHAMBER : HIGH;
                for (int y = 0; y <= top; y++) {
                    p.set(corner.getX() + x, corner.getY() + y, corner.getZ() + z);
                    boolean shell = y == 0 || y == top || !hollow;
                    level.setBlock(p, shell ? stone(at(p.getX(), p.getY(), p.getZ()), y == 0)
                            : Blocks.CAVE_AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                }
            }
        }
        for (int cx = 0; cx < shape.cells(); cx++) {
            for (int cz = 0; cz < shape.cells(); cz++) {
                if (!chamber(cx, cz) && !(cx == m && cz == 0)) {
                    corridor(level, chunk, cx, cz);
                }
            }
        }
        hall(level, chunk, corner.offset(m * PITCH + 2, 1, m * PITCH + 2));
        stair(level, chunk, corner.offset(m * PITCH + 2, 0, 2));
    }

    /** What stands in one cell of the maze. */
    private void corridor(WorldGenLevel level, BoundingBox chunk, int cx, int cz) {
        RandomSource r = at(cx, 1000, cz);
        BlockPos mid = corner.offset(cx * PITCH + 2, 1, cz * PITCH + 2);
        int ways = 0;
        Direction out = Direction.NORTH;
        for (Direction d : Direction.Plane.HORIZONTAL) {
            if (way(cx, cz, d)) {
                ways++;
                out = d;
            }
        }
        Direction to = Direction.from2DDataValue(r.nextInt(4));
        BlockPos nook = mid.relative(to).relative(to.getClockWise());
        BlockPos other = mid.relative(to.getOpposite()).relative(to.getCounterClockWise());
        if (ways == 1) {
            // at the end of the way, facing whoever comes
            angel(level, chunk, mid.relative(out.getOpposite()), out.toYRot(), r);
        } else if (r.nextFloat() < shape.angels()) {
            // in a corner, out of the way until it isn't
            angel(level, chunk, nook, r.nextInt(8) * 45, r);
        }
        if (r.nextFloat() < shape.lights()) {
            set(level, chunk, other, Blocks.CANDLE.defaultBlockState().setValue(CandleBlock.CANDLES,
                    1 + r.nextInt(4)).setValue(CandleBlock.LIT, true));
        } else if (r.nextFloat() < 0.15F) {
            set(level, chunk, other, (r.nextBoolean() ? Blocks.BONE_BLOCK : Blocks.MOSS_CARPET).defaultBlockState());
        }
        if (r.nextFloat() < 0.25F) {
            set(level, chunk, mid.relative(to, 1).relative(to.getCounterClockWise()).above(HIGH - 2),
                    Blocks.COBWEB.defaultBlockState());
        }
    }

    /** The chamber: angels in a ring round what they were buried with. */
    private void hall(WorldGenLevel level, BoundingBox chunk, BlockPos mid) {
        RandomSource r = at(0, 2000, 0);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                set(level, chunk, mid.offset(dx, 0, dz), Blocks.CHISELED_STONE_BRICKS.defaultBlockState());
            }
        }
        set(level, chunk, mid.above(), Blocks.CRYING_OBSIDIAN.defaultBlockState());
        set(level, chunk, mid.above(2), Blocks.AMETHYST_CLUSTER.defaultBlockState());
        for (Direction d : new Direction[] {Direction.EAST, Direction.WEST}) {
            BlockPos at = mid.above().relative(d);
            if (chunk.isInside(at)) {
                createChest(level, chunk, at(at.getX(), at.getY(), at.getZ()), at, shape.loot(), null);
            }
        }
        int ring = 6;
        for (int i = 0; i < ring; i++) {
            double a = Math.PI * 2 * (i + 0.5) / ring;
            BlockPos at = mid.offset((int) Math.round(Math.cos(a) * 4), 0, (int) Math.round(Math.sin(a) * 4));
            float yaw = (float) (Mth.atan2(mid.getZ() - at.getZ(), mid.getX() - at.getX()) * Mth.RAD_TO_DEG) - 90;
            angel(level, chunk, at, yaw, r);
        }
        for (int dx = -4; dx <= 4; dx += 8) {
            for (int dz = -4; dz <= 4; dz += 8) {
                set(level, chunk, mid.offset(dx, CHAMBER - 2, dz), Blocks.SOUL_LANTERN.defaultBlockState()
                        .setValue(LanternBlock.HANGING, true));
            }
        }
    }

    /** Half steps winding round a pillar from the maze's floor to the grass. */
    private void stair(WorldGenLevel level, BoundingBox chunk, BlockPos foot) {
        int climb = door - 1 - foot.getY(); // to the ground's own top block
        for (int y = 1; y <= climb + 3; y++) {
            for (int dx = -2; dx <= 2; dx++) {
                for (int dz = -2; dz <= 2; dz++) {
                    BlockPos at = foot.offset(dx, y, dz);
                    boolean wall = Math.abs(dx) == 2 || Math.abs(dz) == 2;
                    if (wall && y > HIGH && (y <= climb || y == climb + 1 && dz != 2
                            && at(at.getX(), 3000, at.getZ()).nextFloat() < 0.7F) || dx == 0 && dz == 0 && y <= climb) {
                        set(level, chunk, at, stone(at(at.getX(), at.getY(), at.getZ()), false));
                    } else if (!wall && y >= HIGH || !wall && y < HIGH || wall && y > climb) {
                        set(level, chunk, at, Blocks.CAVE_AIR.defaultBlockState());
                    }
                }
            }
        }
        for (int i = 0; i < climb * 2; i++) {
            int[] at = RING[i % RING.length];
            RandomSource r = at(at[0], 4000 + i, at[1]);
            BlockState step = (r.nextInt(3) == 0 ? Blocks.MOSSY_STONE_BRICK_SLAB : Blocks.STONE_BRICK_SLAB)
                    .defaultBlockState();
            set(level, chunk, foot.offset(at[0], 1 + i / 2, at[1]), step.setValue(SlabBlock.TYPE,
                    i % 2 == 0 ? SlabType.BOTTOM : SlabType.TOP));
        }
    }

    private void set(WorldGenLevel level, BoundingBox chunk, BlockPos at, BlockState state) {
        if (chunk.isInside(at)) {
            level.setBlock(at, state, Block.UPDATE_CLIENTS);
        }
    }

    private void angel(WorldGenLevel level, BoundingBox chunk, BlockPos at, float yaw, RandomSource r) {
        float fed = r.nextFloat() * shape.fed();
        if (!chunk.isInside(at)) {
            return;
        }
        WeepingAngel a = AngelContent.ANGEL.get().create(level.getLevel());
        if (a != null) {
            a.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, yaw, 0);
            a.setFed(fed);
            level.addFreshEntity(a);
        }
    }
}
