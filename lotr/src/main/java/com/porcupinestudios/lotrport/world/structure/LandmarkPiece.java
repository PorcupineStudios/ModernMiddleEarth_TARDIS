package com.porcupinestudios.lotrport.world.structure;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;

/**
 * The parts of a landmark's site built from code rather than templates ({@link LandmarkSite}): the Last Homely
 * House's arcaded bridge over its terrace stream (a deck a block over the water, railings, three arches of pillars
 * after the paintings' arcade), a domed pavilion near the terrace's edge, and paved walks between the houses.
 */
public final class LandmarkPiece extends StructurePiece {
    enum Kind { BRIDGE, PAVILION, WALK }

    private final Kind kind;
    /** Bridge: centre (x, y, z), axis (Direction 2D index), span, width. Pavilion: centre, radius. Walk: width, y. */
    private final int[] params;
    /** Walk: its points (x, z). */
    private final List<int[]> points;

    private LandmarkPiece(Kind kind, int[] params, List<int[]> points, BoundingBox box) {
        super(LotrStructures.LANDMARK_PIECE.get(), 0, box);
        this.kind = kind;
        this.params = params;
        this.points = points;
    }

    public LandmarkPiece(CompoundTag tag) {
        super(LotrStructures.LANDMARK_PIECE.get(), tag);
        this.kind = Kind.valueOf(tag.getString("Kind"));
        this.params = tag.getIntArray("Params");
        this.points = new ArrayList<>();
        for (Tag t : tag.getList("Points", Tag.TAG_INT_ARRAY)) {
            points.add(((IntArrayTag) t).getAsIntArray());
        }
    }

    static LandmarkPiece bridge(BlockPos centre, Direction axis, int span, int width) {
        int h = span / 2;
        int e = width / 2 + 1;
        Direction across = axis.getClockWise();
        BlockPos a = centre.relative(axis, -h).relative(across, -e);
        BlockPos b = centre.relative(axis, h).relative(across, e);
        BoundingBox box = new BoundingBox(Math.min(a.getX(), b.getX()), centre.getY() - 1, Math.min(a.getZ(), b.getZ()),
                Math.max(a.getX(), b.getX()), centre.getY() + 7, Math.max(a.getZ(), b.getZ()));
        return new LandmarkPiece(Kind.BRIDGE, new int[] { centre.getX(), centre.getY(), centre.getZ(),
                axis.get2DDataValue(), span, width }, List.of(), box);
    }

    static LandmarkPiece pavilion(BlockPos centre, int radius) {
        BoundingBox box = new BoundingBox(centre.getX() - radius - 1, centre.getY() - 4, centre.getZ() - radius - 1,
                centre.getX() + radius + 1, centre.getY() + 11, centre.getZ() + radius + 1);
        return new LandmarkPiece(Kind.PAVILION, new int[] { centre.getX(), centre.getY(), centre.getZ(), radius },
                List.of(), box);
    }

    static LandmarkPiece walk(List<int[]> points, int width, int y) {
        int x0 = Integer.MAX_VALUE;
        int z0 = Integer.MAX_VALUE;
        int x1 = Integer.MIN_VALUE;
        int z1 = Integer.MIN_VALUE;
        for (int[] p : points) {
            x0 = Math.min(x0, p[0]);
            z0 = Math.min(z0, p[1]);
            x1 = Math.max(x1, p[0]);
            z1 = Math.max(z1, p[1]);
        }
        int r = width / 2 + 1;
        BoundingBox box = new BoundingBox(x0 - r, y - 12, z0 - r, x1 + r, y + 12, z1 + r);
        return new LandmarkPiece(Kind.WALK, new int[] { width, y }, List.copyOf(points), box);
    }

    @Override
    protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
        tag.putString("Kind", kind.name());
        tag.putIntArray("Params", params);
        ListTag list = new ListTag();
        for (int[] p : points) {
            list.add(new IntArrayTag(p));
        }
        tag.put("Points", list);
    }

    private static BlockState block(String id) {
        Block b = BuiltInRegistries.BLOCK.get(ResourceLocation.parse(id));
        return (b == Blocks.AIR && !id.equals("minecraft:air") ? Blocks.STONE_BRICKS : b).defaultBlockState();
    }

    private static void set(WorldGenLevel level, BoundingBox box, BlockPos.MutableBlockPos p, BlockState s) {
        if (box.isInside(p)) {
            level.setBlock(p, s, 2);
        }
    }

    @Override
    public void postProcess(WorldGenLevel level, StructureManager structures, ChunkGenerator generator,
            RandomSource random, BoundingBox box, ChunkPos chunk, BlockPos pivot) {
        switch (kind) {
            case BRIDGE -> bridge(level, box);
            case PAVILION -> pavilion(level, box);
            case WALK -> walk(level, box);
        }
    }

    private void bridge(WorldGenLevel level, BoundingBox box) {
        BlockPos centre = new BlockPos(params[0], params[1], params[2]);
        Direction axis = Direction.from2DDataValue(params[3]);
        Direction across = axis.getClockWise();
        int h = params[4] / 2;
        int w = params[5] / 2;
        int e = w + 1;
        int deck = centre.getY() + 1;
        BlockState brick = block("lotr_port:high_elven_brick");
        BlockState slab = block("lotr_port:high_elven_brick_slab");
        BlockState pillar = block("lotr_port:high_elven_pillar");
        BlockState wall = block("lotr_port:high_elven_brick_wall");
        BlockState stairs = block("lotr_port:high_elven_brick_stairs");
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int i = -h; i <= h; i++) {
            boolean arch = i == -(h - 1) || i == 0 || i == h - 1;
            for (int j = -e; j <= e; j++) {
                BlockPos base = centre.relative(axis, i).relative(across, j);
                boolean end = Math.abs(i) == h;
                boolean side = Math.abs(j) == e;
                // the deck: a half step up at each end where you walk on
                BlockState d = end && !side && slab.hasProperty(SlabBlock.TYPE)
                        ? slab.setValue(SlabBlock.TYPE, SlabType.BOTTOM) : brick;
                set(level, box, p.set(base.getX(), deck, base.getZ()), d);
                for (int y = deck + 1; y <= deck + 4; y++) {
                    set(level, box, p.set(base.getX(), y, base.getZ()), Blocks.AIR.defaultBlockState());
                }
                if (side && !end) {
                    if (arch) {
                        for (int y = deck + 1; y <= deck + 3; y++) {
                            set(level, box, p.set(base.getX(), y, base.getZ()), pillar);
                        }
                        set(level, box, p.set(base.getX(), deck + 4, base.getZ()), brick);
                    } else {
                        set(level, box, p.set(base.getX(), deck + 1, base.getZ()), wall);
                    }
                }
                if (arch && !end && !side) {
                    // the arch over the walk: steps turned under towards each pillar, a slab at the crown
                    BlockState top;
                    if (Math.abs(j) == w && w > 0 && stairs.hasProperty(StairBlock.FACING)) {
                        top = stairs.setValue(StairBlock.FACING, j > 0 ? across : across.getOpposite())
                                .setValue(StairBlock.HALF, Half.TOP);
                    } else {
                        top = slab.hasProperty(SlabBlock.TYPE) ? slab.setValue(SlabBlock.TYPE, SlabType.TOP) : brick;
                    }
                    set(level, box, p.set(base.getX(), deck + 4, base.getZ()), top);
                    if (slab.hasProperty(SlabBlock.TYPE)) {
                        set(level, box, p.set(base.getX(), deck + 5, base.getZ()),
                                slab.setValue(SlabBlock.TYPE, SlabType.BOTTOM));
                    }
                }
            }
        }
    }

    private void pavilion(WorldGenLevel level, BoundingBox box) {
        int cx = params[0];
        int y = params[1];
        int cz = params[2];
        int r = params[3];
        BlockState floor = block("lotr_port:smooth_chalk");
        BlockState pillar = block("lotr_port:high_elven_pillar");
        BlockState brick = block("lotr_port:high_elven_brick");
        BlockState slab = block("lotr_port:high_elven_brick_slab");
        BlockState roof = block("lotr_port:white_clay_tiling");
        BlockState roofSlab = block("lotr_port:white_clay_tiling_slab");
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        List<int[]> pillars = new ArrayList<>();
        for (int k = 0; k < 8; k++) {
            double a = k * Math.PI / 4;
            pillars.add(new int[] { (int) Math.round((r - 0.5) * Math.cos(a)),
                    (int) Math.round((r - 0.5) * Math.sin(a)) });
        }
        for (int dx = -r - 1; dx <= r + 1; dx++) {
            for (int dz = -r - 1; dz <= r + 1; dz++) {
                double d = Math.sqrt(dx * dx + dz * dz);
                int x = cx + dx;
                int z = cz + dz;
                if (d <= r + 0.4) {
                    set(level, box, p.set(x, y, z), floor);
                    for (int f = y - 1; f >= y - 4; f--) { // a footing where the ground dips
                        p.set(x, f, z);
                        BlockState s = level.getBlockState(p);
                        if (!s.isAir() && !s.canBeReplaced()) {
                            break;
                        }
                        set(level, box, p, brick);
                    }
                    for (int f = y + 1; f <= y + 4; f++) {
                        set(level, box, p.set(x, f, z), Blocks.AIR.defaultBlockState());
                    }
                }
                if (d >= r - 1.2 && d <= r + 0.4) { // the ring over the pillars
                    set(level, box, p.set(x, y + 5, z), slab.hasProperty(SlabBlock.TYPE)
                            ? slab.setValue(SlabBlock.TYPE, SlabType.TOP) : brick);
                }
                if (d >= r - 2.2 && d < r - 1.2) {
                    set(level, box, p.set(x, y + 6, z), roof);
                }
                if (d >= r - 3.2 && d < r - 2.2) {
                    set(level, box, p.set(x, y + 7, z), roof);
                }
                if (d < r - 3.2) {
                    set(level, box, p.set(x, y + 8, z), roofSlab.hasProperty(SlabBlock.TYPE)
                            ? roofSlab.setValue(SlabBlock.TYPE, SlabType.BOTTOM) : roof);
                }
            }
        }
        for (int[] q : pillars) {
            for (int f = y + 1; f <= y + 4; f++) {
                set(level, box, p.set(cx + q[0], f, cz + q[1]), pillar);
            }
            set(level, box, p.set(cx + q[0], y + 5, cz + q[1]), brick);
        }
        set(level, box, p.set(cx, y + 9, cz), block("lotr_port:high_elven_pillar_slab"));
    }

    private void walk(WorldGenLevel level, BoundingBox box) {
        double half = params[0] / 2.0;
        BlockState paving = block("lotr_port:high_elven_brick");
        BlockState mossy = block("lotr_port:mossy_high_elven_brick");
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int x = box.minX(); x <= box.maxX(); x++) {
            for (int z = box.minZ(); z <= box.maxZ(); z++) {
                if (!near(x + 0.5, z + 0.5, half)) {
                    continue;
                }
                int top = level.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, x, z) - 1;
                p.set(x, top, z);
                BlockState s = level.getBlockState(p);
                // only the ground: never a building's floor, nor water (the terrace stream is bridged)
                if (!(s.is(BlockTags.DIRT) || s.is(Blocks.GRAVEL) || s.is(BlockTags.BASE_STONE_OVERWORLD))) {
                    continue;
                }
                long hsh = x * 0x9E3779B97F4A7C15L ^ z * 0xC2B2AE3D27D4EB4FL;
                hsh ^= hsh >>> 29;
                set(level, box, p, (hsh & 7) == 0 ? mossy : paving);
                p.set(x, top + 1, z);
                BlockState above = level.getBlockState(p);
                if (!above.isAir() && above.canBeReplaced()) {
                    set(level, box, p, Blocks.AIR.defaultBlockState());
                }
            }
        }
    }

    /** Whether a point is within {@code half} blocks of the walk's line. */
    private boolean near(double x, double z, double half) {
        for (int i = 0; i + 1 < points.size(); i++) {
            double ax = points.get(i)[0] + 0.5;
            double az = points.get(i)[1] + 0.5;
            double bx = points.get(i + 1)[0] + 0.5;
            double bz = points.get(i + 1)[1] + 0.5;
            double dx = bx - ax;
            double dz = bz - az;
            double len2 = dx * dx + dz * dz;
            double t = len2 == 0 ? 0 : Math.max(0, Math.min(1, ((x - ax) * dx + (z - az) * dz) / len2));
            double ex = ax + dx * t - x;
            double ez = az + dz * t - z;
            if (ex * ex + ez * ez <= half * half) {
                return true;
            }
        }
        return false;
    }
}
