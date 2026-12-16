package com.porcupinestudios.stormlight.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;

/**
 * An Unkalaki (Horneater) hamlet by a warm crater pool ({@code stormlight_archive:unkalaki_town};
 * docs/plans/roshar-regions/horneater.md). Canon (TWoK 46, WoR 46): the peaks are thickly settled at their tops, with
 * villages clustered by vents and round the warm crater lakes whose heat makes the land livable; the rock is untainted
 * dark slate. Our guesses: low round huts of piled slate, corbelled into a dome against the cold and the storms, their
 * doors toward the pool; a cook pot by each door (Horneaters are known for their cooking) and a lantern. Centred on its chunk; placed only
 * where it finds pool water within 12 blocks of the chunk's middle.
 */
public class UnkalakiTownFeature extends Feature<UnkalakiTownFeature.Config> {
    public record Config(BlockState wall, BlockState cap, BlockState pot, BlockState lamp, int minHuts, int maxHuts)
            implements FeatureConfiguration {
        public static final Codec<Config> CODEC = RecordCodecBuilder.create(i -> i.group(
                BlockState.CODEC.fieldOf("wall").forGetter(Config::wall),
                BlockState.CODEC.fieldOf("cap").forGetter(Config::cap),
                BlockState.CODEC.fieldOf("pot").forGetter(Config::pot),
                BlockState.CODEC.fieldOf("lamp").forGetter(Config::lamp),
                Codec.intRange(1, 8).fieldOf("min_huts").forGetter(Config::minHuts),
                Codec.intRange(1, 8).fieldOf("max_huts").forGetter(Config::maxHuts)).apply(i, Config::new));
    }

    private static final int SEARCH = 12, REACH = 12, LIMIT = 20;

    public UnkalakiTownFeature() {
        super(Config.CODEC);
    }

    @Override
    public boolean place(FeaturePlaceContext<Config> ctx) {
        WorldGenLevel level = ctx.level();
        RandomSource r = ctx.random();
        Config c = ctx.config();
        BlockPos o = new BlockPos((ctx.origin().getX() >> 4) * 16 + 8, 0, (ctx.origin().getZ() >> 4) * 16 + 8);
        // the pool: the middle of the open water near the origin
        long sx = 0, sz = 0, n = 0;
        for (int dx = -SEARCH; dx <= SEARCH; dx++) {
            for (int dz = -SEARCH; dz <= SEARCH; dz++) {
                if (surfaceIsWater(level, o.getX() + dx, o.getZ() + dz)) {
                    sx += o.getX() + dx;
                    sz += o.getZ() + dz;
                    n++;
                }
            }
        }
        if (n < 6) {
            return false;
        }
        int px = (int) (sx / n), pz = (int) (sz / n);
        int huts = c.minHuts() + r.nextInt(Math.max(1, c.maxHuts() - c.minHuts() + 1));
        double start = r.nextDouble() * Mth.TWO_PI;
        int built = 0;
        for (int h = 0; h < huts; h++) {
            double a = start + h * Mth.TWO_PI / huts + (r.nextDouble() - 0.5) * 0.4;
            // walk out from the pool's middle to dry ground, then three blocks on: the hut's middle
            BlockPos site = null;
            for (int d = 1, dry = 0; d <= REACH; d++) {
                int x = px + (int) Math.round(Math.cos(a) * d), z = pz + (int) Math.round(Math.sin(a) * d);
                dry = surfaceIsWater(level, x, z) ? 0 : dry + 1;
                if (dry == 4) {
                    site = top(level, x, z);
                    break;
                }
            }
            if (site == null || Math.abs(site.getX() - o.getX()) > LIMIT || Math.abs(site.getZ() - o.getZ()) > LIMIT) {
                continue;
            }
            hut(level, site, Direction.getNearest(px - site.getX(), 0, pz - site.getZ()), c);
            built++;
        }
        return built > 0;
    }

    /** A domed hut: a ring of radius 2 two high, a ring of 1 above it, a cap; door toward the pool, pot and lamp by it. */
    private static void hut(WorldGenLevel level, BlockPos base, Direction door, Config c) {
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                int d2 = dx * dx + dz * dz;
                if (d2 > 5) {
                    continue;      // the round footprint
                }
                for (int y = -3; y < 0; y++) {     // a footing where the slope drops away
                    BlockPos p = base.offset(dx, y, dz);
                    if (!level.getBlockState(p).isSolid()) {
                        level.setBlock(p, c.wall(), 2);
                    }
                }
                boolean ring = d2 >= 4;
                for (int y = 0; y < 4; y++) {
                    // walls two high on the ring; at 2 the dome closes in (the shoulder over the ring and the ring
                    // inside it); at 3 the cap over the middle; air inside
                    BlockState s;
                    if (y < 2) {
                        s = ring ? c.wall() : Blocks.AIR.defaultBlockState();
                    } else if (y == 2) {
                        s = d2 == 0 ? Blocks.AIR.defaultBlockState() : c.wall();
                    } else {
                        s = d2 == 0 ? c.cap() : d2 <= 2 ? c.wall() : Blocks.AIR.defaultBlockState();
                    }
                    level.setBlock(base.offset(dx, y, dz), s, 2);
                }
            }
        }
        // the door, two high, toward the pool
        BlockPos doorAt = base.relative(door, 2);
        level.setBlock(doorAt, Blocks.AIR.defaultBlockState(), 2);
        level.setBlock(doorAt.above(), Blocks.AIR.defaultBlockState(), 2);
        BlockPos out = base.relative(door, 3);
        BlockPos pot = top(level, out.relative(door.getClockWise()).getX(), out.relative(door.getClockWise()).getZ());
        if (level.getBlockState(pot.below()).isSolid()) {
            level.setBlock(pot, c.pot(), 2);
        }
        BlockState lamp = c.lamp().hasProperty(BlockStateProperties.HANGING)
                ? c.lamp().setValue(BlockStateProperties.HANGING, false) : c.lamp();
        BlockPos lampAt = top(level, out.relative(door.getCounterClockWise()).getX(), out.relative(door.getCounterClockWise()).getZ());
        if (level.getBlockState(lampAt.below()).isSolid()) {
            level.setBlock(lampAt, lamp, 2);
        }
    }

    private static boolean surfaceIsWater(WorldGenLevel level, int x, int z) {
        int y = level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z) - 1;
        return level.getBlockState(new BlockPos(x, y, z)).is(Blocks.WATER);
    }

    /** The first open block above the ground (snow layers, moss and plants count as open). */
    private static BlockPos top(WorldGenLevel level, int x, int z) {
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos(x, level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z), z);
        while (m.getY() > level.getMinBuildHeight() + 1) {
            BlockState below = level.getBlockState(m.below());
            if (!below.isAir() && !below.canBeReplaced() && !below.is(net.minecraft.tags.BlockTags.LEAVES)
                    && !below.is(net.minecraft.tags.BlockTags.LOGS)) {
                break;
            }
            m.move(0, -1, 0);
        }
        return m.immutable();
    }
}
