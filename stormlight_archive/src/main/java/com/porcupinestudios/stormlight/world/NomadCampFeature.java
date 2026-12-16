package com.porcupinestudios.stormlight.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;

/**
 * A Hexi nomad camp ({@code stormlight_archive:nomad_camp}; docs/plans/roshar-regions/hexi.md; canon: nomads live in
 * Hexi's backwaters, and the rest is our guess). A crescent windbreak of piled stone opens to the west, the lee, and
 * shelters two or three low hide tents round a cold fire pit: tents a block and a ridge high, staked low so a storm
 * passes over them, their doors facing the fire. Centred on its chunk so it stays within reach of the feature.
 */
public class NomadCampFeature extends Feature<NomadCampFeature.Config> {
    public record Config(BlockState hide, BlockState wall, BlockState fire, BlockState rug, int radius)
            implements FeatureConfiguration {
        public static final Codec<Config> CODEC = RecordCodecBuilder.create(i -> i.group(
                BlockState.CODEC.fieldOf("hide").forGetter(Config::hide),
                BlockState.CODEC.fieldOf("wall").forGetter(Config::wall),
                BlockState.CODEC.fieldOf("fire").forGetter(Config::fire),
                BlockState.CODEC.fieldOf("rug").forGetter(Config::rug),
                Codec.intRange(5, 12).fieldOf("radius").forGetter(Config::radius)).apply(i, Config::new));
    }

    public NomadCampFeature() {
        super(Config.CODEC);
    }

    @Override
    public boolean place(FeaturePlaceContext<Config> ctx) {
        WorldGenLevel level = ctx.level();
        RandomSource r = ctx.random();
        Config c = ctx.config();
        int cx = (ctx.origin().getX() >> 4) * 16 + 8, cz = (ctx.origin().getZ() >> 4) * 16 + 8;
        BlockPos centre = top(level, cx, cz);
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        // the windbreak: an arc on the east side, two high, gaps here and there
        int rad = c.radius();
        for (double a = -1.1; a <= 1.1; a += 0.5 / rad) {
            int x = cx + (int) Math.round(Math.cos(a) * rad), z = cz + (int) Math.round(Math.sin(a) * rad);
            BlockPos g = top(level, x, z);
            if (r.nextInt(9) == 0) {
                continue;
            }
            level.setBlock(g, c.wall(), 2);
            if (Math.abs(a) < 0.8 || r.nextBoolean()) {
                level.setBlock(g.above(), c.wall(), 2);
            }
        }
        level.setBlock(centre, c.fire(), 2);
        // tents round the fire, on its west and to the sides, doors toward it
        int tents = 2 + r.nextInt(2);
        double start = Math.PI * (0.6 + r.nextDouble() * 0.2);
        for (int t = 0; t < tents; t++) {
            double a = start + t * (Math.PI * 0.8 / Math.max(1, tents - 1));
            int tx = cx + (int) Math.round(Math.cos(a) * (rad - 3)), tz = cz + (int) Math.round(Math.sin(a) * (rad - 3));
            Direction door = Direction.getNearest(cx - tx, 0, cz - tz);
            tent(level, top(level, tx, tz), door, c, m);
        }
        return true;
    }

    /** A low hide tent: three long, two hide walls a block high, a ridge over them, open at the door end. */
    private static void tent(WorldGenLevel level, BlockPos base, Direction door, Config c, BlockPos.MutableBlockPos m) {
        Direction side = door.getClockWise();
        for (int along = -1; along <= 1; along++) {
            BlockPos row = base.relative(door, along);
            set(level, m, row.relative(side, 1), c.hide());
            set(level, m, row.relative(side, -1), c.hide());
            set(level, m, row.above(), c.hide());
            set(level, m, row, c.rug());
            if (along == -1) {
                set(level, m, row.relative(door.getOpposite()), c.hide());   // the closed back
            }
        }
    }

    private static void set(WorldGenLevel level, BlockPos.MutableBlockPos m, BlockPos p, BlockState s) {
        BlockState here = level.getBlockState(p);
        if (here.isAir() || here.canBeReplaced()) {
            level.setBlock(p, s, 2);
        }
    }

    /** The first open block above the ground (under grass and small plants counts as open). */
    private static BlockPos top(WorldGenLevel level, int x, int z) {
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos(x, level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z), z);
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
