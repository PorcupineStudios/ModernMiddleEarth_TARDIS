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
 * An abandoned Herdazian farmstead ({@code stormlight_archive:herdaz_ruin}; docs/plans/roshar-regions/herdaz.md). Canon:
 * Herdaz was fought over for years, and the Fused set out to crush it (Rhythm of War 1); farming country is our guess. Ours (a guess, in
 * keeping with the region's feral lavis): two or three roofless granite houses with walls broken down to stumps,
 * rubble fallen round them, moss and wild lavis growing inside, and a broken field wall running off from them. The same
 * layout, in mossy old stone, makes the ruins of old Natanatan ({@code natan_ruins}).
 */
public class HerdazRuinFeature extends Feature<HerdazRuinFeature.Config> {
    public record Config(BlockState wall, BlockState rubble, List<BlockState> overgrowth) implements FeatureConfiguration {
        public static final Codec<Config> CODEC = RecordCodecBuilder.create(i -> i.group(
                BlockState.CODEC.fieldOf("wall").forGetter(Config::wall),
                BlockState.CODEC.fieldOf("rubble").forGetter(Config::rubble),
                BlockState.CODEC.listOf().fieldOf("overgrowth").forGetter(Config::overgrowth)).apply(i, Config::new));
    }

    public HerdazRuinFeature() {
        super(Config.CODEC);
    }

    @Override
    public boolean place(FeaturePlaceContext<Config> ctx) {
        WorldGenLevel level = ctx.level();
        RandomSource r = ctx.random();
        Config c = ctx.config();
        int cx = (ctx.origin().getX() >> 4) * 16 + 8, cz = (ctx.origin().getZ() >> 4) * 16 + 8;
        int houses = 2 + r.nextInt(2);
        for (int h = 0; h < houses; h++) {
            int x = cx + r.nextInt(17) - 8, z = cz + r.nextInt(17) - 8;
            house(level, x, z, 3 + r.nextInt(2), 2 + r.nextInt(2), r, c);
        }
        // a field wall, knee high and gapped, running off east or west
        int dir = r.nextBoolean() ? 1 : -1;
        int z = cz + r.nextInt(9) - 4;
        for (int i = 6; i < 22; i++) {
            if (r.nextInt(4) == 0) {
                continue;
            }
            BlockPos g = ground(level, cx + dir * i, z);
            level.setBlock(g, r.nextInt(3) == 0 ? c.rubble() : c.wall(), 2);
        }
        return true;
    }

    /** A roofless house: walls whose height falls off at random from three to nothing, a doorway, rubble, overgrowth. */
    private static void house(WorldGenLevel level, int x0, int z0, int hx, int hz, RandomSource r, Config c) {
        for (int dx = -hx; dx <= hx; dx++) {
            for (int dz = -hz; dz <= hz; dz++) {
                BlockPos g = ground(level, x0 + dx, z0 + dz);
                boolean edge = Math.abs(dx) == hx || Math.abs(dz) == hz;
                if (!edge) {
                    if (r.nextInt(3) == 0) {
                        BlockState plant = c.overgrowth().get(r.nextInt(c.overgrowth().size()));
                        if (level.getBlockState(g).isAir() || level.getBlockState(g).canBeReplaced()) {
                            level.setBlock(g, plant, 2);
                        }
                    }
                    continue;
                }
                boolean door = dz == hz && dx == 0;
                int height = door ? 0 : Math.max(0, 3 - r.nextInt(5));
                for (int y = 0; y < height; y++) {
                    level.setBlock(g.above(y), c.wall(), 2);
                }
                if (height < 2 && r.nextInt(3) == 0) {      // what fell from it lies beside it
                    int ox = Math.abs(dx) == hx ? Integer.signum(dx) : 0, oz = Math.abs(dz) == hz ? Integer.signum(dz) : 0;
                    BlockPos fallen = ground(level, x0 + dx + ox, z0 + dz + oz);
                    if (level.getBlockState(fallen).isAir() || level.getBlockState(fallen).canBeReplaced()) {
                        level.setBlock(fallen, c.rubble(), 2);
                    }
                }
            }
        }
    }

    private static BlockPos ground(WorldGenLevel level, int x, int z) {
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos(x, FeatureSurface.height(level, x, z), z);
        while (m.getY() > level.getMinBuildHeight() + 1) {
            BlockState below = level.getBlockState(m.below());
            if (!below.isAir() && !below.canBeReplaced() && !below.is(net.minecraft.tags.BlockTags.LEAVES)
                    && !below.is(net.minecraft.tags.BlockTags.LOGS) && !below.is(Blocks.WATER)) {
                break;
            }
            m.move(0, -1, 0);
        }
        return m.immutable();
    }
}
