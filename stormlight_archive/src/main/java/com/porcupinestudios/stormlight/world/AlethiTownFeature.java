package com.porcupinestudios.stormlight.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;

/**
 * An Alethi town ({@code stormlight_archive:alethi_town}; docs/plans/roshar-regions/alethkar.md). Canon (TWoK 16 and
 * 37, Oathbringer 5, paraphrased): a hub town of about a hundred buildings set in rows, each shaped like a wedge with
 * its low side to the storm (east), roofed with thick tarred wood; the north and south sides have few windows and the
 * west fronts are nearly all window; a breakwall shields the town; in its centre the commonwater, a big hole cut in
 * the rock to catch rain; the citylord's manor. After the Everstorm some houses stood roofless or were gone.
 *
 * <p>Ours is a small town that fits one feature (within 22 blocks of the chunk centre): rows of wedge houses round a
 * cut commonwater, a larger two-storey manor on the west street, a ring breakwall that stands taller on the storm side,
 * gates west, north and south. Some lots stand empty and some houses are roofless ruins. Sizes, layout and stone are
 * our guesses; all tuning sits in the feature's JSON.
 */
public class AlethiTownFeature extends Feature<AlethiTownFeature.Config> {
    public record Config(BlockState wall, BlockState corner, BlockState roof, BlockState roofFill, BlockState window,
                         BlockState door, BlockState breakwall, int wallRadius, int stormWall, int leeWall,
                         int commonwater, float empty, float ruined) implements FeatureConfiguration {
        public static final Codec<Config> CODEC = RecordCodecBuilder.create(i -> i.group(
                BlockState.CODEC.fieldOf("wall").forGetter(Config::wall),
                BlockState.CODEC.fieldOf("corner").forGetter(Config::corner),
                BlockState.CODEC.fieldOf("roof").forGetter(Config::roof),
                BlockState.CODEC.fieldOf("roof_fill").forGetter(Config::roofFill),
                BlockState.CODEC.fieldOf("window").forGetter(Config::window),
                BlockState.CODEC.fieldOf("door").forGetter(Config::door),
                BlockState.CODEC.fieldOf("breakwall").forGetter(Config::breakwall),
                Codec.intRange(8, 21).fieldOf("wall_radius").forGetter(Config::wallRadius),
                Codec.intRange(1, 8).fieldOf("storm_wall").forGetter(Config::stormWall),
                Codec.intRange(1, 8).fieldOf("lee_wall").forGetter(Config::leeWall),
                Codec.intRange(1, 6).fieldOf("commonwater").forGetter(Config::commonwater),
                Codec.floatRange(0, 1).fieldOf("empty").forGetter(Config::empty),
                Codec.floatRange(0, 1).fieldOf("ruined").forGetter(Config::ruined)).apply(i, Config::new));
    }

    /** House footprint: DEPTH along x (west front to east back), WIDTH along z; the east wall is LOW high. */
    static final int DEPTH = 5, WIDTH = 5, LOW = 2;
    /** Manor footprint and its low wall (two storeys under one wedge). */
    static final int MANOR_DEPTH = 7, MANOR_WIDTH = 9, MANOR_LOW = 4;
    /** How high above the yard the town clears what stood there (trees, outcrops). */
    static final int CLEAR = 12;

    public AlethiTownFeature() {
        super(Config.CODEC);
    }

    /** A house lot: its north-west corner relative to the town centre, and whether it is the manor. */
    record Lot(int x, int z, int depth, int width, int low, boolean manor) {
    }

    /** The town's lots for a breakwall of radius {@code radius}: rows of houses clear of the commonwater, the streets
     *  and the manor, every corner inside the wall. Pure, so a test can count them. */
    static List<Lot> lots(int radius, int commonwater) {
        List<Lot> out = new ArrayList<>();
        int mx = -radius + 3, mz = -MANOR_WIDTH / 2;
        out.add(new Lot(mx, mz, MANOR_DEPTH, MANOR_WIDTH, MANOR_LOW, true));
        int inner = radius - 2;
        // rows outward from the two streets (each three wide through the centre), lanes between them
        List<Integer> xs = new ArrayList<>(), zs = new ArrayList<>();
        for (int k = 0; k < 4; k++) {
            xs.add(2 + k * (DEPTH + 2));
            xs.add(-1 - DEPTH - k * (DEPTH + 2));
            zs.add(2 + k * (WIDTH + 1));
            zs.add(-1 - WIDTH - k * (WIDTH + 1));
        }
        for (int x : xs) {
            for (int z : zs) {
                int x1 = x + DEPTH - 1, z1 = z + WIDTH - 1;
                if (!inside(x, z, inner) || !inside(x1, z, inner) || !inside(x, z1, inner) || !inside(x1, z1, inner)) {
                    continue;
                }
                int rr = commonwater + 1;
                if (x <= rr && x1 >= -rr && z <= rr && z1 >= -rr) {
                    continue;                                                    // the square round the commonwater
                }
                if (x <= mx + MANOR_DEPTH && x1 >= mx - 1 && z <= mz + MANOR_WIDTH && z1 >= mz - 1) {
                    continue;                                                    // the manor's lot
                }
                out.add(new Lot(x, z, DEPTH, WIDTH, LOW, false));
            }
        }
        return out;
    }

    /** How many lots, the manor included, a town of this size lays out. */
    public static int lotCount(int radius, int commonwater) {
        return lots(radius, commonwater).size();
    }

    private static boolean inside(int x, int z, int r) {
        return x * x + z * z <= r * r;
    }

    @Override
    public boolean place(FeaturePlaceContext<Config> ctx) {
        WorldGenLevel level = ctx.level();
        RandomSource r = ctx.random();
        Config c = ctx.config();
        int cx = (ctx.origin().getX() >> 4) * 16 + 8, cz = (ctx.origin().getZ() >> 4) * 16 + 8;
        int y0 = FeatureSurface.height(level, cx, cz);
        if (!level.getBlockState(new BlockPos(cx, y0 - 1, cz)).getFluidState().isEmpty()) {
            return false;
        }
        int rad = c.wallRadius();
        List<BlockPos> panes = new ArrayList<>();
        // clear plants and drifts inside the wall and level the yard to the centre's height
        for (int dx = -rad; dx <= rad; dx++) {
            for (int dz = -rad; dz <= rad; dz++) {
                if (!inside(dx, dz, rad)) {
                    continue;
                }
                int x = cx + dx, z = cz + dz;
                int h = FeatureSurface.height(level, x, z);
                BlockState ground = level.getBlockState(new BlockPos(x, Math.min(h, y0) - 1, z));
                if (!ground.isSolid() || ground.is(net.minecraft.tags.BlockTags.LEAVES)
                        || ground.is(net.minecraft.tags.BlockTags.LOGS)) {
                    ground = c.wall();
                }
                for (int y = Math.min(h, y0) - 1; y < y0; y++) {                 // fill dips with the column's ground
                    level.setBlock(new BlockPos(x, y, z), ground, 2);
                }
                for (int y = y0; y < y0 + CLEAR; y++) {                          // clear rises, plants and trees
                    BlockPos p = new BlockPos(x, y, z);
                    if (!level.getBlockState(p).isAir()) {
                        level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
                    }
                }
            }
        }
        breakwall(level, cx, cz, y0, c);
        commonwater(level, cx, cz, y0, c);
        for (Lot lot : lots(rad, c.commonwater())) {
            if (!lot.manor() && r.nextFloat() < c.empty()) {
                continue;
            }
            boolean ruin = !lot.manor() && r.nextFloat() < c.ruined();
            house(level, cx + lot.x(), cz + lot.z(), y0, lot, ruin, r, c, panes);
        }
        for (BlockPos p : panes) {
            if (level.getBlockState(p).is(c.window().getBlock())) {
                level.setBlock(p, Block.updateFromNeighbourShapes(level.getBlockState(p), level, p), 2);
            }
        }
        return true;
    }

    /** The breakwall: a ring, two thick and {@code storm_wall} high on the east (storm) half, thinning and dropping
     *  to {@code lee_wall} on the west; gates three wide west, north and south. */
    private static void breakwall(WorldGenLevel level, int cx, int cz, int y0, Config c) {
        int rad = c.wallRadius();
        for (int dx = -rad - 1; dx <= rad + 1; dx++) {
            for (int dz = -rad - 1; dz <= rad + 1; dz++) {
                double d = Math.sqrt(dx * dx + dz * dz);
                double east = dx / Math.max(1.0, d);                             // 1 east, -1 west
                double thick = east > 0 ? 2.0 : 1.2;
                if (d > rad + 0.5 || d < rad + 0.5 - thick) {
                    continue;
                }
                if ((Math.abs(dz) <= 1 && dx < 0) || (Math.abs(dx) <= 1)) {
                    continue;                                                    // gates: west, north, south
                }
                int h = (int) Math.round(c.leeWall() + (c.stormWall() - c.leeWall()) * (east + 1) / 2);
                int x = cx + dx, z = cz + dz;
                for (int y = y0 - 1; y < y0 + h; y++) {
                    level.setBlock(new BlockPos(x, y, z), c.breakwall(), 2);
                }
            }
        }
    }

    /** The commonwater: a round hole cut into the rock, stepped in, with rain water standing below the rim. */
    private static void commonwater(WorldGenLevel level, int cx, int cz, int y0, Config c) {
        int rad = c.commonwater(), depth = rad + 2;
        for (int dx = -rad; dx <= rad; dx++) {
            for (int dz = -rad; dz <= rad; dz++) {
                double d = Math.sqrt(dx * dx + dz * dz);
                if (d > rad + 0.4) {
                    continue;
                }
                int floor = y0 - 1 - Math.min(depth, (int) Math.round((rad + 0.4 - d) * 2) + 1);
                for (int y = y0 - 1; y > floor; y--) {
                    level.setBlock(new BlockPos(cx + dx, y, cz + dz),
                            y < y0 - 1 ? Blocks.WATER.defaultBlockState() : Blocks.AIR.defaultBlockState(), 2);
                }
                level.setBlock(new BlockPos(cx + dx, floor, cz + dz), c.wall(), 2);
            }
        }
    }

    /** A wedge house: the west front all window round a door, plain sides, a low east back, a tarred roof sloping
     *  down to the east. A ruin loses its roof and the tops of its walls. */
    private static void house(WorldGenLevel level, int x0, int z0, int y0, Lot lot, boolean ruin, RandomSource r,
                              Config c, List<BlockPos> panes) {
        int depth = lot.depth(), width = lot.width(), low = lot.low();
        int high = low + depth - 1;                                              // west wall height
        int doorZ = z0 + width / 2;
        for (int dx = 0; dx < depth; dx++) {
            int roofY = y0 + low + (depth - 1 - dx);                             // roof sits on top of the wall here
            for (int dz = 0; dz < width; dz++) {
                int x = x0 + dx, z = z0 + dz;
                level.setBlock(new BlockPos(x, y0 - 1, z), c.wall(), 2);           // floor
                boolean west = dx == 0, east = dx == depth - 1, side = dz == 0 || dz == width - 1;
                boolean cornerCol = (west || east) && side;
                int top = roofY - 1;
                if (ruin) {
                    top = Math.min(top, y0 + 1 + r.nextInt(Math.max(1, roofY - y0 - 1)));
                }
                if (west || east || side) {
                    for (int y = y0; y <= top; y++) {
                        BlockPos p = new BlockPos(x, y, z);
                        if (west && !cornerCol && z == doorZ && y < y0 + 2) {
                            BlockState d = c.door();
                            if (d.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
                                d = d.setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST);
                            }
                            if (d.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)) {
                                d = d.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF,
                                        y == y0 ? DoubleBlockHalf.LOWER : DoubleBlockHalf.UPPER);
                            }
                            level.setBlock(p, d, 2);
                        } else if (west && !cornerCol && y > y0 && y < top && !ruin) {
                            level.setBlock(p, c.window(), 2);                     // the west front is nearly all window
                            panes.add(p);
                        } else if (lot.manor() && side && !cornerCol && (dx % 3 == 1) && (y - y0) % 4 == 1) {
                            level.setBlock(p, c.window(), 2);                     // a few narrow side windows
                            panes.add(p);
                        } else {
                            level.setBlock(p, cornerCol || (lot.manor() && (y - y0) == 3 && (west || side))
                                    ? c.corner() : c.wall(), 2);
                        }
                    }
                } else if (lot.manor() && !ruin) {
                    level.setBlock(new BlockPos(x, y0 + 3, z), c.roofFill(), 2);    // the manor's upper floor
                }
                if (ruin) {
                    continue;
                }
                // the roof: stairs rising west, one block per step, eaves over the east back
                level.setBlock(new BlockPos(x, roofY, z), stair(c.roof(), Direction.WEST), 2);
                if (dx < depth - 1) {
                    level.setBlock(new BlockPos(x, roofY - 1, z), side || west ? c.wall() : c.roofFill(), 2);
                }
                if (west) {
                    level.setBlock(new BlockPos(x - 1, roofY, z), c.roofFill(), 2);   // the ridge overhangs the front
                }
            }
        }
        if (!ruin) {
            for (int dz = 0; dz < width; dz++) {                                 // eaves past the low east back
                level.setBlock(new BlockPos(x0 + depth, y0 + low - 1, z0 + dz), stair(c.roof(), Direction.WEST), 2);
            }
        }
        // a step of the roof wood in front of the door
        level.setBlock(new BlockPos(x0 - 1, y0, doorZ), Blocks.AIR.defaultBlockState(), 2);
        level.setBlock(new BlockPos(x0 - 1, y0 + 1, doorZ), Blocks.AIR.defaultBlockState(), 2);
    }

    private static BlockState stair(BlockState s, Direction facing) {
        if (s.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
            s = s.setValue(BlockStateProperties.HORIZONTAL_FACING, facing);
        }
        if (s.hasProperty(BlockStateProperties.HALF)) {
            s = s.setValue(BlockStateProperties.HALF, Half.BOTTOM);
        }
        return s;
    }
}
