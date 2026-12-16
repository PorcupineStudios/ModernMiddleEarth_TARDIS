package com.porcupinestudios.stormlight.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;

/**
 * Stone ridges in the Purelake with a holy grotto ({@code stormlight_archive:purelake_grotto};
 * docs/plans/roshar-regions/purelake.md). Canon (TWoK Interlude 1): Purelakers ride out a highstorm by pushing their
 * raft into a crevice between two ridges of stone and huddling beside it; they worship Nu Ralik only inside a holy
 * grotto. Ours: two ridges of lakebed stone running north to south (across the storm's path) with a narrow water-filled
 * crevice between them, a raft pushed into it, and in the western ridge a small hollow grotto, door to the lee, its floor
 * the lake's water, with candles on a ledge and a glow of sea pickles. How the grotto looks inside is our guess.
 */
public class PurelakeGrottoFeature extends Feature<PurelakeGrottoFeature.Config> {
    public record Config(BlockState rock, BlockState ledge, BlockState candle, BlockState glow, BlockState raft, int length)
            implements FeatureConfiguration {
        public static final Codec<Config> CODEC = RecordCodecBuilder.create(i -> i.group(
                BlockState.CODEC.fieldOf("rock").forGetter(Config::rock),
                BlockState.CODEC.fieldOf("ledge").forGetter(Config::ledge),
                BlockState.CODEC.fieldOf("candle").forGetter(Config::candle),
                BlockState.CODEC.fieldOf("glow").forGetter(Config::glow),
                BlockState.CODEC.fieldOf("raft").forGetter(Config::raft),
                Codec.intRange(7, 20).fieldOf("length").forGetter(Config::length)).apply(i, Config::new));
    }

    public PurelakeGrottoFeature() {
        super(Config.CODEC);
    }

    @Override
    public boolean place(FeaturePlaceContext<Config> ctx) {
        WorldGenLevel level = ctx.level();
        RandomSource r = ctx.random();
        Config c = ctx.config();
        int cx = (ctx.origin().getX() >> 4) * 16 + 8, cz = (ctx.origin().getZ() >> 4) * 16 + 8;
        BlockPos water = surface(level, cx, cz);
        if (water == null) {
            return false;
        }
        int bed = water.getY();
        while (level.getBlockState(new BlockPos(cx, bed - 1, cz)).is(Blocks.WATER)) {
            bed--;
        }
        int half = c.length() / 2;
        // the west ridge (x -4..-2, taller, holds the grotto) and the east ridge (x 2..3); crevice at x -1..1
        for (int dz = -half; dz <= half; dz++) {
            double t = Math.abs(dz) / (double) half;
            int west = water.getY() + 1 + (int) Math.round((1 - t * t) * 5) + r.nextInt(2);
            int east = water.getY() + (int) Math.round((1 - t * t) * 4) + r.nextInt(2);
            for (int dx = -5; dx <= -2; dx++) {
                int top = west - (dx == -5 ? 2 : dx == -2 ? 1 : 0);
                column(level, cx + dx, cz + dz, bed, top, c.rock());
            }
            for (int dx = 2; dx <= 4; dx++) {
                int top = east - (dx == 4 ? 2 : 0);
                column(level, cx + dx, cz + dz, bed, top, c.rock());
            }
        }
        // the raft, pushed into the crevice
        for (int dz = -1; dz <= 1; dz++) {
            for (int dx = -1; dx <= 0; dx++) {
                BlockPos p = new BlockPos(cx + dx, water.getY() + 1, cz + dz);
                if (level.getBlockState(p).isAir()) {
                    level.setBlock(p, c.raft(), 2);
                }
            }
        }
        // the grotto: a hollow in the west ridge's middle, its floor the lake, its door on the west
        for (int dx = -4; dx <= -3; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                for (int y = bed; y <= water.getY() + 2; y++) {
                    BlockPos p = new BlockPos(cx + dx, y, cz + dz);
                    level.setBlock(p, y <= water.getY() ? Blocks.WATER.defaultBlockState() : Blocks.AIR.defaultBlockState(), 2);
                }
            }
        }
        for (int y = water.getY() + 1; y <= water.getY() + 2; y++) {
            level.setBlock(new BlockPos(cx - 5, y, cz), Blocks.AIR.defaultBlockState(), 2);      // the door
        }
        level.setBlock(new BlockPos(cx - 5, water.getY(), cz), Blocks.WATER.defaultBlockState(), 2);     // its threshold
        // the ledge along the back (east) wall, candles on it, sea pickles in the water below
        for (int dz = -1; dz <= 1; dz++) {
            BlockPos ledge = new BlockPos(cx - 3, water.getY() + 1, cz + dz);
            level.setBlock(ledge, c.ledge(), 2);
            if (dz != 0 || r.nextBoolean()) {
                level.setBlock(ledge.above(), c.candle(), 2);
            }
            BlockPos glow = new BlockPos(cx - 4, bed, cz + dz);
            if (level.getBlockState(glow).is(Blocks.WATER) && dz != 0) {
                level.setBlock(glow, c.glow(), 2);
            }
        }
        return true;
    }

    private static void column(WorldGenLevel level, int x, int z, int bed, int top, BlockState rock) {
        for (int y = bed; y <= top; y++) {
            level.setBlock(new BlockPos(x, y, z), rock, 2);
        }
    }

    /** The topmost water block of the column, or null if the column's top isn't water. */
    private static BlockPos surface(WorldGenLevel level, int x, int z) {
        BlockPos p = new BlockPos(x, level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z) - 1, z);
        return level.getBlockState(p).is(Blocks.WATER) ? p : null;
    }
}
