package com.porcupinestudios.stormlight.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;

/**
 * A Veden lighteyes' estate with a walled garden ({@code stormlight_archive:veden_estate};
 * docs/plans/roshar-regions/jahkeved.md). Canon: House Davar grew rich on marble (faked with a Soulcaster, TWoK 7), so marble walls for Veden estates in general are our guess;
 * Shallan grew up on such an estate, drawing in its gardens, and the world guide's Vedeny garden holds valaplumes and
 * Eyes of Ishi; garden shalebark comes in bright kinds. Ours: a square garden wall of the local marble with a gate on
 * the west, a flat-roofed two-storey marble manor with a parapet in the east half (flat and low to the east against the
 * storms: our guess), and in the west half a paved walk to a pool, between beds of bright shalebark, Eyes of Ishi and
 * rockbuds.
 */
public class VedenEstateFeature extends Feature<VedenEstateFeature.Config> {
    public record Config(BlockState wall, BlockState cap, BlockState path, BlockState window, List<BlockState> plants)
            implements FeatureConfiguration {
        public static final Codec<Config> CODEC = RecordCodecBuilder.create(i -> i.group(
                BlockState.CODEC.fieldOf("wall").forGetter(Config::wall),
                BlockState.CODEC.fieldOf("cap").forGetter(Config::cap),
                BlockState.CODEC.fieldOf("path").forGetter(Config::path),
                BlockState.CODEC.fieldOf("window").forGetter(Config::window),
                BlockState.CODEC.listOf().fieldOf("plants").forGetter(Config::plants)).apply(i, Config::new));
    }

    private static final int R = 11;

    public VedenEstateFeature() {
        super(Config.CODEC);
    }

    @Override
    public boolean place(FeaturePlaceContext<Config> ctx) {
        WorldGenLevel level = ctx.level();
        RandomSource r = ctx.random();
        Config c = ctx.config();
        int cx = (ctx.origin().getX() >> 4) * 16 + 8, cz = (ctx.origin().getZ() >> 4) * 16 + 8;
        int y = groundY(level, cx, cz);
        if (level.getBlockState(new BlockPos(cx, y - 1, cz)).is(Blocks.WATER)) {
            return false;
        }
        // level the ground: rock up to the floor, air above
        for (int dx = -R; dx <= R; dx++) {
            for (int dz = -R; dz <= R; dz++) {
                for (int yy = y - 4; yy < y; yy++) {
                    BlockPos p = new BlockPos(cx + dx, yy, cz + dz);
                    if (!level.getBlockState(p).isSolid()) {
                        level.setBlock(p, c.wall(), 2);
                    }
                }
                for (int yy = y; yy < y + 10; yy++) {
                    level.setBlock(new BlockPos(cx + dx, yy, cz + dz), Blocks.AIR.defaultBlockState(), 2);
                }
            }
        }
        // the garden wall, three high and capped, a gate three wide on the west
        for (int dx = -R; dx <= R; dx++) {
            for (int dz = -R; dz <= R; dz++) {
                if (Math.max(Math.abs(dx), Math.abs(dz)) != R || (dx == -R && Math.abs(dz) <= 1)) {
                    continue;
                }
                for (int h = 0; h < 3; h++) {
                    level.setBlock(new BlockPos(cx + dx, y + h, cz + dz), c.wall(), 2);
                }
                level.setBlock(new BlockPos(cx + dx, y + 3, cz + dz), c.cap(), 2);
            }
        }
        manor(level, new BlockPos(cx + 2, y, cz - 4), c);
        // the walk from the gate to the manor door, a pool on it, beds either side
        for (int dx = -R + 1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                level.setBlock(new BlockPos(cx + dx, y - 1, cz + dz), c.path(), 2);
            }
        }
        for (int dx = -6; dx <= -4; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                level.setBlock(new BlockPos(cx + dx, y - 1, cz + dz), Blocks.WATER.defaultBlockState(), 2);
            }
        }
        for (int dx = -R + 2; dx <= 0; dx++) {
            for (int dz = 3; dz <= R - 2; dz++) {
                for (int side = -1; side <= 1; side += 2) {
                    if ((dz % 3) == 2) {
                        level.setBlock(new BlockPos(cx + dx, y - 1, cz + side * dz), c.path(), 2);      // a narrow walk between beds
                        continue;
                    }
                    if (r.nextInt(4) != 0) {
                        level.setBlock(new BlockPos(cx + dx, y, cz + side * dz), c.plants().get(r.nextInt(c.plants().size())), 2);
                    }
                }
            }
        }
        return true;
    }

    /** The manor: nine by nine, two storeys (seven high), windows on both floors, a door west, a flat roof and parapet. */
    private static void manor(WorldGenLevel level, BlockPos nw, Config c) {
        int w = 8, d = 8, h = 7;
        java.util.List<BlockPos> panes = new java.util.ArrayList<>();
        for (int dx = 0; dx <= w; dx++) {
            for (int dz = 0; dz <= d; dz++) {
                boolean edge = dx == 0 || dx == w || dz == 0 || dz == d;
                for (int y = 0; y < h; y++) {
                    BlockPos p = nw.offset(dx, y, dz);
                    if (!edge) {
                        if (y == 3) {
                            level.setBlock(p, c.wall(), 2);                // the upper floor
                        }
                        continue;
                    }
                    boolean corner = (dx == 0 || dx == w) && (dz == 0 || dz == d);
                    boolean door = dx == 0 && dz == d / 2 && y < 2;
                    boolean window = !corner && (y == 1 || y == 5) && ((dx == 0 || dx == w) ? dz % 2 == 0 : dx % 2 == 0) && !door;
                    level.setBlock(p, door ? Blocks.AIR.defaultBlockState() : window ? c.window() : c.wall(), 2);
                    if (window) {
                        panes.add(p.immutable());
                    }
                }
                level.setBlock(nw.offset(dx, h, dz), edge ? c.wall() : c.cap(), 2);
                if (edge) {
                    level.setBlock(nw.offset(dx, h + 1, dz), c.cap(), 2);     // the parapet
                }
            }
        }
        for (BlockPos p : panes) {      // the panes join the walls beside them
            level.setBlock(p, net.minecraft.world.level.block.Block.updateFromNeighbourShapes(level.getBlockState(p), level, p), 2);
        }
    }

    private static int groundY(WorldGenLevel level, int x, int z) {
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos(x, FeatureSurface.height(level, x, z), z);
        while (m.getY() > level.getMinBuildHeight() + 1) {
            BlockState below = level.getBlockState(m.below());
            if (!below.isAir() && !below.canBeReplaced() && !below.is(net.minecraft.tags.BlockTags.LEAVES)
                    && !below.is(net.minecraft.tags.BlockTags.LOGS)) {
                break;
            }
            m.move(0, -1, 0);
        }
        return m.getY();
    }
}
