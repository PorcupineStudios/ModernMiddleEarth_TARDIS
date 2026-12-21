package com.porcupinestudios.stormlight.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;

/**
 * A yu-nerig pupating on the shore ({@code stormlight_archive:yu_nerig_pupa}; docs/plans/roshar-regions/herdaz.md).
 * Canon (Coppermind, via search): yu-nerig are sea greatshells that come ashore at the tips of Herdaz's peninsulas to
 * pupate. Ours: a long low shell lying on the land within {@code shore_reach} blocks of the sea, its length pointing
 * at the water it came from, ringed in segments of two shell blocks, crem gathered on its back. Some have already split
 * along the top and stand hollow, the creature gone back to the sea.
 */
public class YuNerigPupaFeature extends Feature<YuNerigPupaFeature.Config> {
    public record Config(BlockState shell, BlockState ring, BlockState crem, int minLength, int maxLength,
            int shoreReach, float hatchedChance, float cremChance) implements FeatureConfiguration {
        public static final Codec<Config> CODEC = RecordCodecBuilder.create(i -> i.group(
                BlockState.CODEC.fieldOf("shell").forGetter(Config::shell),
                BlockState.CODEC.fieldOf("ring").forGetter(Config::ring),
                BlockState.CODEC.fieldOf("crem").forGetter(Config::crem),
                Codec.intRange(4, 14).fieldOf("min_length").forGetter(Config::minLength),
                Codec.intRange(4, 14).fieldOf("max_length").forGetter(Config::maxLength),
                Codec.intRange(2, 12).fieldOf("shore_reach").forGetter(Config::shoreReach),
                Codec.floatRange(0, 1).fieldOf("hatched_chance").forGetter(Config::hatchedChance),
                Codec.floatRange(0, 1).fieldOf("crem_chance").forGetter(Config::cremChance)).apply(i, Config::new));
    }

    public YuNerigPupaFeature() {
        super(Config.CODEC);
    }

    @Override
    public boolean place(FeaturePlaceContext<Config> ctx) {
        WorldGenLevel level = ctx.level();
        RandomSource r = ctx.random();
        Config c = ctx.config();
        BlockPos o = ctx.origin();
        int y = FeatureSurface.height(level, o.getX(), o.getZ());
        BlockPos base = new BlockPos(o.getX(), y, o.getZ());
        if (!level.getBlockState(base.below()).isFaceSturdy(level, base.below(), Direction.UP)) {
            return false;
        }
        Direction toSea = seaward(level, base, c.shoreReach());
        if (toSea == null) {
            return false;
        }
        int length = c.minLength() + r.nextInt(Math.max(1, c.maxLength() - c.minLength() + 1));
        double halfLen = length / 2.0, halfWide = Math.max(2, length / 3.0), high = Math.max(2, length / 3.5);
        boolean hatched = r.nextFloat() < c.hatchedChance();
        Direction side = toSea.getClockWise();
        int reach = (int) Math.ceil(halfLen) + 1;
        for (int a = -reach; a <= reach; a++) {               // a along the body (seaward +), b across it, h up
            for (int b = -reach; b <= reach; b++) {
                for (int h = 0; h <= high + 1; h++) {
                    double e = (a / halfLen) * (a / halfLen) + (b / halfWide) * (b / halfWide) + (h / high) * (h / high);
                    if (e > 1) {
                        continue;
                    }
                    BlockPos p = base.relative(toSea, a).relative(side, b).above(h);
                    double inner = (a / (halfLen - 1)) * (a / (halfLen - 1)) + (b / (halfWide - 1)) * (b / (halfWide - 1))
                            + (h / (high - 1)) * (h / (high - 1));
                    boolean wall = inner > 1 || h == 0;
                    if (!wall) {
                        level.setBlock(p, hatched ? Blocks.AIR.defaultBlockState() : c.shell(), 2);
                        continue;
                    }
                    if (hatched && Math.abs(b) <= 1 && h >= high - 1.5) {
                        level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);   // split along the back
                        continue;
                    }
                    boolean ringed = Math.floorMod(a + reach, 4) < 2;
                    BlockState s = ringed ? c.ring() : c.shell();
                    if (h >= high - 1 && r.nextFloat() < c.cremChance()) {
                        s = c.crem();                                       // crem on its back
                    }
                    level.setBlock(p, s, 2);
                }
            }
        }
        return true;
    }

    /** The direction of the nearest sea water within reach of the spot, or null when it is inland. */
    static Direction seaward(WorldGenLevel level, BlockPos base, int reach) {
        for (int d = 2; d <= reach; d++) {
            for (Direction dir : Direction.Plane.HORIZONTAL) {
                BlockPos p = base.relative(dir, d);
                for (int dy = 0; dy >= -2; dy--) {
                    if (level.getFluidState(p.above(dy)).is(FluidTags.WATER)) {
                        return dir;
                    }
                }
            }
        }
        return null;
    }
}
