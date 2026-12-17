package com.porcupinestudios.stormlight.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;

/**
 * Thaylen coast: shipwrights' villages and lighthouses ({@code stormlight_archive:thaylen_harbour};
 * docs/plans/roshar-regions/thaylenah.md). Canon: highstorms reach Thaylenah weak, so Thaylen City could build so much in
 * wood, its docks and lofts especially (Oathbringer 58); Klna builds ships (Coppermind via search); lighthouses stand
 * along Longbrow's Straits (Oathbringer Interlude 1). Ours: a village of two-storey timber houses with pitched roofs (no
 * other people on Roshar dare build like this), a pier, and a ship's hull on the slip, half planked, its ribs showing;
 * or, one time in three, a tall slender marble lighthouse, unlike the squat ones of the storm-beaten east.
 */
public class ThaylenHarbourFeature extends Feature<ThaylenHarbourFeature.Config> {
    public record Config(BlockState frame, BlockState wall, BlockState roof, BlockState deck, BlockState hull,
                         BlockState rib, BlockState tower, BlockState lamp, int lighthouseOneIn)
            implements FeatureConfiguration {
        public static final Codec<Config> CODEC = RecordCodecBuilder.create(i -> i.group(
                BlockState.CODEC.fieldOf("frame").forGetter(Config::frame),
                BlockState.CODEC.fieldOf("wall").forGetter(Config::wall),
                BlockState.CODEC.fieldOf("roof").forGetter(Config::roof),
                BlockState.CODEC.fieldOf("deck").forGetter(Config::deck),
                BlockState.CODEC.fieldOf("hull").forGetter(Config::hull),
                BlockState.CODEC.fieldOf("rib").forGetter(Config::rib),
                BlockState.CODEC.fieldOf("tower").forGetter(Config::tower),
                BlockState.CODEC.fieldOf("lamp").forGetter(Config::lamp),
                Codec.intRange(1, 100).fieldOf("lighthouse_one_in").forGetter(Config::lighthouseOneIn)).apply(i, Config::new));
    }

    private static final int REACH = 13;

    public ThaylenHarbourFeature() {
        super(Config.CODEC);
    }

    @Override
    public boolean place(FeaturePlaceContext<Config> ctx) {
        WorldGenLevel level = ctx.level();
        RandomSource r = ctx.random();
        Config c = ctx.config();
        int cx = (ctx.origin().getX() >> 4) * 16 + 8, cz = (ctx.origin().getZ() >> 4) * 16 + 8;
        Shore.Sea sea = Shore.nearest(level, cx, cz, REACH);
        if (sea == null || sea.distance() < 4) {
            return false;
        }
        Direction s = sea.dir(), t = s.getClockWise();
        BlockPos land = Shore.ground(level, cx + s.getStepX() * (sea.distance() - 1), cz + s.getStepZ() * (sea.distance() - 1));
        if (r.nextInt(c.lighthouseOneIn()) == 0) {
            lighthouse(level, land.relative(s.getOpposite(), 2), s, c);
            return true;
        }
        pier(level, land, s, t, c);
        hull(level, land.relative(s.getOpposite(), 2).relative(t, 5), s, t, c);
        for (int h = 0; h < 2; h++) {
            BlockPos at = land.relative(s.getOpposite(), 7 + r.nextInt(2)).relative(t, -5 - h * 11);
            house(level, Shore.ground(level, at.getX(), at.getZ()), s, t, c);
        }
        return true;
    }

    /** A plank pier two wide out over the water, on posts. */
    private static void pier(WorldGenLevel level, BlockPos land, Direction s, Direction t, Config c) {
        int deckY = land.getY() - 1;
        for (int i = 1; i <= 8; i++) {
            for (int w = 0; w <= 1; w++) {
                BlockPos p = land.relative(s, i).relative(t, -w).atY(deckY);
                level.setBlock(p, c.deck(), 2);
                level.setBlock(p.above(), Blocks.AIR.defaultBlockState(), 2);
                if (i % 3 == 0) {
                    for (BlockPos q = p.below(); q.getY() > level.getMinBuildHeight() && !level.getBlockState(q).isSolid(); q = q.below()) {
                        level.setBlock(q, c.frame().hasProperty(BlockStateProperties.AXIS)
                                ? c.frame().setValue(BlockStateProperties.AXIS, Direction.Axis.Y) : c.frame(), 2);
                    }
                }
            }
        }
    }

    /**
     * A ship on the slip: its keel along the sea direction, stern inland; eleven long, five across, three deep. The
     * landward half is planked, the seaward half only ribs so far.
     */
    private static void hull(WorldGenLevel level, BlockPos bow, Direction s, Direction t, Config c) {
        int length = 11, y0 = bow.getY();
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (int a = 0; a < length; a++) {
            double shape = Math.sin(Math.PI * (a + 0.5) / length);
            int half = Math.max(1, (int) Math.round(2.4 * Math.pow(shape, 0.6)));
            boolean planked = a >= length / 2;           // a counts inland from the bow
            BlockPos row = bow.relative(s.getOpposite(), a);
            BlockPos g = Shore.ground(level, row.getX(), row.getZ());
            for (int y = g.getY(); y < y0; y++) {         // blocks under the keel where the ground dips
                level.setBlock(m.set(row.getX(), y, row.getZ()), c.frame(), 2);
            }
            for (int y = 0; y <= 3; y++) {
                int hw = y == 0 ? Math.max(0, half - 1) : half;
                for (int w = -hw; w <= hw; w++) {
                    boolean shell = Math.abs(w) == hw || y == 0;
                    if (!shell) {
                        continue;
                    }
                    m.set(row.relative(t, w).getX(), y0 + y, row.relative(t, w).getZ());
                    if (planked) {
                        level.setBlock(m, c.hull(), 2);
                    } else if (a % 2 == 0 || y == 0) {
                        level.setBlock(m, y == 0 ? c.hull() : c.rib(), 2);
                    }
                }
            }
        }
        // ribs: update fence shapes
        for (int a = 0; a < length; a++) {
            for (int y = 1; y <= 3; y++) {
                for (int w = -3; w <= 3; w++) {
                    BlockPos p = bow.relative(s.getOpposite(), a).relative(t, w).atY(y0 + y);
                    if (level.getBlockState(p).is(c.rib().getBlock())) {
                        level.setBlock(p, Block.updateFromNeighbourShapes(level.getBlockState(p), level, p), 2);
                    }
                }
            }
        }
    }

    /** A two-storey timber house, seven along the shore and five deep, a pitched roof, its door to the sea. */
    private static void house(WorldGenLevel level, BlockPos g, Direction s, Direction t, Config c) {
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        BlockState post = c.frame().hasProperty(BlockStateProperties.AXIS)
                ? c.frame().setValue(BlockStateProperties.AXIS, Direction.Axis.Y) : c.frame();
        for (int a = -3; a <= 3; a++) {                   // along the shore (t)
            for (int b = -2; b <= 2; b++) {               // toward the sea (s)
                BlockPos col = g.relative(t, a).relative(s, b);
                for (int y = -2; y < 0; y++) {
                    if (!level.getBlockState(col.above(y)).isSolid()) {
                        level.setBlock(col.above(y), c.frame(), 2);
                    }
                }
                boolean edge = Math.abs(a) == 3 || Math.abs(b) == 2, corner = Math.abs(a) == 3 && Math.abs(b) == 2;
                for (int y = 0; y < 7; y++) {
                    boolean floor = y == 3;
                    boolean door = b == 2 && a == 0 && (y == 0 || y == 1);
                    boolean window = (y == 1 || y == 5) && Math.abs(b) == 2 && Math.abs(a) == 2       // two a floor, each side
                            || y == 5 && Math.abs(a) == 3 && b == 0;                  // and one in each gable end's loft
                    BlockState st = corner ? post : floor ? c.wall() : window ? Blocks.GLASS.defaultBlockState()
                            : edge && !door ? c.wall() : Blocks.AIR.defaultBlockState();
                    level.setBlock(col.above(y), st, 2);
                }
            }
        }
        // the roof: a ridge along the shore, slopes to the sea and away, eaves one past the walls
        for (int a = -4; a <= 4; a++) {
            for (int b = -3; b <= 3; b++) {
                BlockPos col = g.relative(t, a).relative(s, b);
                int y = 7 + (3 - Math.abs(b));
                BlockState st;
                if (b == 0) {
                    st = c.wall();
                } else if (c.roof().hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
                    st = c.roof().setValue(BlockStateProperties.HORIZONTAL_FACING, b < 0 ? s : s.getOpposite());
                } else {
                    st = c.roof();
                }
                level.setBlock(col.above(y), st, 2);
                if (Math.abs(a) <= 3 && Math.abs(b) <= 2) {   // the gable ends and the loft under the roof
                    for (int fill = 7; fill < y; fill++) {
                        level.setBlock(col.above(fill), Math.abs(a) == 3 ? c.wall() : Blocks.AIR.defaultBlockState(), 2);
                    }
                }
            }
        }
    }

    /** A tall slender lighthouse of pale stone, a lamp in an open gallery, a pointed cap; door to the land. */
    private static void lighthouse(WorldGenLevel level, BlockPos foot, Direction s, Config c) {
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        int top = 18;
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                int d2 = dx * dx + dz * dz;
                if (d2 > 5) {
                    continue;
                }
                for (int y = -3; y < 0; y++) {
                    if (!level.getBlockState(m.set(foot.getX() + dx, foot.getY() + y, foot.getZ() + dz)).isSolid()) {
                        level.setBlock(m, c.tower(), 2);
                    }
                }
                for (int y = 0; y <= top + 3; y++) {
                    m.set(foot.getX() + dx, foot.getY() + y, foot.getZ() + dz);
                    BlockState st;
                    if (y < top) {
                        st = d2 >= 4 || y == 0 ? c.tower() : Blocks.AIR.defaultBlockState();
                    } else if (y == top) {
                        st = c.tower();                              // the gallery floor
                    } else if (y == top + 1) {
                        st = d2 == 0 ? c.lamp() : Blocks.AIR.defaultBlockState();
                    } else if (y == top + 2) {
                        st = d2 <= 2 ? c.tower() : Blocks.AIR.defaultBlockState();
                    } else {
                        st = d2 == 0 ? c.tower() : Blocks.AIR.defaultBlockState();
                    }
                    level.setBlock(m, st, 2);
                }
            }
        }
        BlockPos door = foot.relative(s.getOpposite(), 2);
        level.setBlock(door.above(1), Blocks.AIR.defaultBlockState(), 2);
        level.setBlock(door.above(2), Blocks.AIR.defaultBlockState(), 2);
        // windows up the tower, facing the sea
        for (int y = 5; y < top; y += 5) {
            level.setBlock(foot.relative(s, 2).above(y), Blocks.AIR.defaultBlockState(), 2);
        }
    }
}
