package com.porcupinestudios.stormlight.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;

/**
 * A lavis farm ({@code stormlight_archive:lavis_farm}; docs/plans/roshar-regions/herdaz.md, alethkar.md): rows of lavis
 * polyps on beds of seed paste spread over the rock (canon: farmers set the seeds in a paste of crem and the polyps
 * grow on it; the fields feed whole towns), bare rock furrows between, and a low dry-stone breakwall along the
 * stormward east side. The rows run east to west, with the storm. Some polyps are already harvested. Centred on its
 * chunk so it stays within the chunks a feature may touch.
 */
public class LavisFarmFeature extends Feature<LavisFarmFeature.Config> {
    public record Config(BlockState polyp, BlockState bed, BlockState wall, int minWidth, int maxWidth, int minLength,
            int maxLength, int rowSpacing, float harvested) implements FeatureConfiguration {
        public static final Codec<Config> CODEC = RecordCodecBuilder.create(i -> i.group(
                BlockState.CODEC.fieldOf("polyp").forGetter(Config::polyp),
                BlockState.CODEC.fieldOf("bed").forGetter(Config::bed),
                BlockState.CODEC.fieldOf("wall").forGetter(Config::wall),
                Codec.intRange(4, 28).fieldOf("min_width").forGetter(Config::minWidth),
                Codec.intRange(4, 28).fieldOf("max_width").forGetter(Config::maxWidth),
                Codec.intRange(4, 28).fieldOf("min_length").forGetter(Config::minLength),
                Codec.intRange(4, 28).fieldOf("max_length").forGetter(Config::maxLength),
                Codec.intRange(2, 6).fieldOf("row_spacing").forGetter(Config::rowSpacing),
                Codec.floatRange(0, 1).fieldOf("harvested").forGetter(Config::harvested)).apply(i, Config::new));
    }

    public LavisFarmFeature() {
        super(Config.CODEC);
    }

    @Override
    public boolean place(FeaturePlaceContext<Config> ctx) {
        WorldGenLevel level = ctx.level();
        RandomSource r = ctx.random();
        Config c = ctx.config();
        int cx = (ctx.origin().getX() >> 4) * 16 + 8, cz = (ctx.origin().getZ() >> 4) * 16 + 8;
        int length = Mth.nextInt(r, c.minLength(), Math.max(c.minLength(), c.maxLength()));   // east-west
        int width = Mth.nextInt(r, c.minWidth(), Math.max(c.minWidth(), c.maxWidth()));       // north-south
        int x0 = cx - length / 2, z0 = cz - width / 2;
        int ground = surface(level, cx, cz);
        // a farm wants level, open rock: give up where the ground isn't flat at the corners
        for (int[] k : new int[][] {{0, 0}, {length, 0}, {0, width}, {length, width}}) {
            if (Math.abs(surface(level, x0 + k[0], z0 + k[1]) - ground) > 1) {
                return false;
            }
        }
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (int dz = 0; dz <= width; dz++) {
            boolean row = dz % c.rowSpacing() == 1 % c.rowSpacing();
            for (int dx = 0; dx <= length; dx++) {
                int x = x0 + dx, z = z0 + dz;
                int y = surface(level, x, z);
                m.set(x, y, z);
                // clear growth off the field
                for (int up = 1; up <= 2; up++) {
                    BlockState above = level.getBlockState(m.setY(y + up));
                    if (!above.isAir() && above.canBeReplaced()) {
                        level.setBlock(m, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 2);
                    }
                }
                m.setY(y);
                if (row && dx > 0) {
                    level.setBlock(m, c.bed(), 2);
                    if (r.nextFloat() >= c.harvested()) {
                        level.setBlock(m.setY(y + 1), c.polyp(), 2);
                    }
                }
            }
            // the breakwall: a block high, two where the row ends meet it, a gap now and then for the carts
            int wx = x0 + length + 1;
            int wy = surface(level, wx, z0 + dz) + 1;
            if (r.nextInt(12) != 0) {
                level.setBlock(m.set(wx, wy, z0 + dz), c.wall(), 2);
                if (row && r.nextBoolean()) {
                    level.setBlock(m.set(wx, wy + 1, z0 + dz), c.wall(), 2);
                }
            }
        }
        return true;
    }

    /** The top solid block of a column, under any grass or small plants. */
    private static int surface(WorldGenLevel level, int x, int z) {
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos(x, level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z) - 1, z);
        while (m.getY() > level.getMinBuildHeight() && (level.getBlockState(m).isAir() || level.getBlockState(m).canBeReplaced())) {
            m.move(0, -1, 0);
        }
        return m.getY();
    }
}
