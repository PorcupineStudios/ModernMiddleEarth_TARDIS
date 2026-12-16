package com.porcupinestudios.stormlight.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;

/**
 * A little storm port on the crumbling eastern edge ({@code stormlight_archive:storm_port};
 * docs/plans/roshar-regions/stormbarrens.md). Canon (Oathbringer Interlude 1): Puuli keeps a lighthouse, Defiance, at a
 * little port on the crumbling eastern edge of Roshar, and lives in a fine stone hut; lighthouses there are squat,
 * short and powerful, and enduring; after the Everstorm he drags a cart about the port gathering what the storm left:
 * wood, scraps of rockbud, branches, a tattered sail pulled from the surf and spread on the rocks.
 * Ours: a squat, broad lighthouse on the shore (below), two or three low flat-roofed stone huts inland with their doors
 * to the west, away from the storms (our guess, after the east's life that turns from them), and storm wrack about them.
 */
public class StormPortFeature extends Feature<StormPortFeature.Config> {
    public record Config(BlockState tower, BlockState coat, BlockState hut, BlockState roof, BlockState lamp, BlockState wood,
                         BlockState sail, BlockState wrack) implements FeatureConfiguration {
        public static final Codec<Config> CODEC = RecordCodecBuilder.create(i -> i.group(
                BlockState.CODEC.fieldOf("tower").forGetter(Config::tower),
                BlockState.CODEC.fieldOf("coat").forGetter(Config::coat),
                BlockState.CODEC.fieldOf("hut").forGetter(Config::hut),
                BlockState.CODEC.fieldOf("roof").forGetter(Config::roof),
                BlockState.CODEC.fieldOf("lamp").forGetter(Config::lamp),
                BlockState.CODEC.fieldOf("wood").forGetter(Config::wood),
                BlockState.CODEC.fieldOf("sail").forGetter(Config::sail),
                BlockState.CODEC.fieldOf("wrack").forGetter(Config::wrack)).apply(i, Config::new));
    }

    /** How far from the chunk centre the shore may be (the tower and huts stay within the chunks a feature may touch). */
    private static final int REACH = 14;

    public StormPortFeature() {
        super(Config.CODEC);
    }

    @Override
    public boolean place(FeaturePlaceContext<Config> ctx) {
        WorldGenLevel level = ctx.level();
        RandomSource r = ctx.random();
        Config c = ctx.config();
        int cx = (ctx.origin().getX() >> 4) * 16 + 8, cz = (ctx.origin().getZ() >> 4) * 16 + 8;
        if (water(level, cx, cz)) {
            return false;
        }
        Direction sea = null;
        int shore = Integer.MAX_VALUE;
        for (Direction d : Direction.Plane.HORIZONTAL) {
            for (int i = 1; i <= REACH; i++) {
                if (water(level, cx + d.getStepX() * i, cz + d.getStepZ() * i)) {
                    if (i < shore) {
                        shore = i;
                        sea = d;
                    }
                    break;
                }
            }
        }
        if (sea == null || shore < 4) {
            return false;
        }
        Direction side = sea.getClockWise();
        // the lighthouse: its foot three back from the water's edge
        BlockPos foot = ground(level, cx + sea.getStepX() * (shore - 3), cz + sea.getStepZ() * (shore - 3));
        lighthouse(level, foot, sea, c);
        // the huts, inland of it, side by side along the shore
        int huts = 2 + r.nextInt(2);
        for (int h = 0; h < huts; h++) {
            int along = (h - (huts - 1) / 2) * 8 + r.nextInt(3) - 1;
            BlockPos at = foot.relative(sea.getOpposite(), 9 + r.nextInt(3)).relative(side, along);
            hut(level, ground(level, at.getX(), at.getZ()), c);
        }
        // storm wrack about the port: beams, a sail spread on the rocks, scraps
        for (int k = 0; k < 10; k++) {
            BlockPos p = foot.relative(sea.getOpposite(), 2 + r.nextInt(8)).relative(side, r.nextInt(17) - 8);
            BlockPos g = ground(level, p.getX(), p.getZ());
            if (!level.getBlockState(g).isAir() || !level.getBlockState(g.below()).isSolid()) {
                continue;
            }
            if (k < 3) {
                Direction lie = r.nextBoolean() ? sea : side;
                BlockState beam = c.wood().hasProperty(BlockStateProperties.AXIS)
                        ? c.wood().setValue(BlockStateProperties.AXIS, lie.getAxis()) : c.wood();
                for (int i = 0; i < 2 + r.nextInt(2); i++) {
                    BlockPos b = g.relative(lie, i);
                    if (level.getBlockState(b).isAir() && level.getBlockState(b.below()).isSolid()) {
                        level.setBlock(b, beam, 2);
                    }
                }
            } else if (k == 3) {
                for (int a = 0; a < 3; a++) {
                    for (int b = 0; b < 2; b++) {
                        BlockPos s = g.relative(side, a).relative(sea, b);
                        BlockPos sg = ground(level, s.getX(), s.getZ());
                        if (level.getBlockState(sg).isAir() && level.getBlockState(sg.below()).isSolid()) {
                            level.setBlock(sg, c.sail(), 2);
                        }
                    }
                }
            } else {
                level.setBlock(g, c.wrack(), 2);
            }
        }
        return true;
    }

    /**
     * A squat lighthouse like Defiance (canon, Oathbringer Interlude 1; Fandom: Defiance): only two storeys, squat as a
     * bunker, good stonework under a skin of crem; its light is mirrors at the rim shining out through a hole. Ours: a
     * broad round tower eight high, crem over the stone outside, a floor between the storeys, a low domed roof, and a
     * sphere lamp at the rim of the upper storey shining out to sea through a hole; the door away from the sea.
     */
    private static void lighthouse(WorldGenLevel level, BlockPos foot, Direction sea, Config c) {
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                int d2 = dx * dx + dz * dz;
                if (d2 > 10) {
                    continue;
                }
                for (int y = -3; y < 0; y++) {               // footings down to the rock
                    if (!level.getBlockState(m.set(foot.getX() + dx, foot.getY() + y, foot.getZ() + dz)).isSolid()) {
                        level.setBlock(m, c.tower(), 2);
                    }
                }
                boolean outer = d2 >= 7, wall = d2 >= 5;
                for (int y = 0; y <= 8; y++) {
                    m.set(foot.getX() + dx, foot.getY() + y, foot.getZ() + dz);
                    BlockState st;
                    if (y == 8) {
                        st = d2 <= 4 ? c.coat() : null;                         // the low dome
                    } else if (y == 7 || y == 0 || y == 4) {
                        st = outer ? c.coat() : c.tower();                      // floors and roof
                    } else {
                        st = outer ? c.coat() : wall ? c.tower() : Blocks.AIR.defaultBlockState();
                    }
                    if (st != null) {
                        level.setBlock(m, st, 2);
                    }
                }
            }
        }
        // the light: a sphere lamp at the rim of the upper storey, shining out through a hole to the sea
        level.setBlock(foot.relative(sea, 1).above(6), c.lamp(), 2);
        for (int k = 2; k <= 3; k++) {
            level.setBlock(foot.relative(sea, k).above(6), Blocks.AIR.defaultBlockState(), 2);
        }
        // a ladder hole between the storeys, and the door away from the sea
        level.setBlock(foot.above(4), Blocks.AIR.defaultBlockState(), 2);
        for (int k = 2; k <= 3; k++) {
            BlockPos door = foot.relative(sea.getOpposite(), k);
            level.setBlock(door.above(1), Blocks.AIR.defaultBlockState(), 2);
            level.setBlock(door.above(2), Blocks.AIR.defaultBlockState(), 2);
        }
    }

    /** A low stone hut, five by five, three high inside, a flat roof; its door on the west, away from the storms. */
    private static void hut(WorldGenLevel level, BlockPos g, Config c) {
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                for (int y = -2; y < 0; y++) {
                    if (!level.getBlockState(m.set(g.getX() + dx, g.getY() + y, g.getZ() + dz)).isSolid()) {
                        level.setBlock(m, c.hut(), 2);
                    }
                }
                boolean edge = Math.abs(dx) == 2 || Math.abs(dz) == 2;
                for (int y = 0; y < 3; y++) {
                    boolean door = dx == -2 && dz == 0 && y < 2;
                    boolean window = y == 1 && dz == 0 && dx == 2 ? false : y == 1 && Math.abs(dz) == 2 && dx == 0;
                    level.setBlock(m.set(g.getX() + dx, g.getY() + y, g.getZ() + dz),
                            edge && !door && !window ? c.hut() : Blocks.AIR.defaultBlockState(), 2);
                }
                level.setBlock(m.set(g.getX() + dx, g.getY() + 3, g.getZ() + dz), c.roof(), 2);
            }
        }
    }

    private static boolean water(WorldGenLevel level, int x, int z) {
        int y = FeatureSurface.height(level, x, z) - 1;
        return level.getBlockState(new BlockPos(x, y, z)).is(Blocks.WATER);
    }

    private static BlockPos ground(WorldGenLevel level, int x, int z) {
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos(x, FeatureSurface.height(level, x, z), z);
        while (m.getY() > level.getMinBuildHeight() + 1) {
            BlockState below = level.getBlockState(m.below());
            if (!below.isAir() && !below.canBeReplaced()) {
                break;
            }
            m.move(0, -1, 0);
        }
        return m.immutable();
    }
}
