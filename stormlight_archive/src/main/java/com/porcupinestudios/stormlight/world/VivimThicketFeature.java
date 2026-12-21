package com.porcupinestudios.stormlight.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.porcupinestudios.stormlight.block.VivimBlock;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;

/**
 * A vivim hedge ({@code stormlight_archive:vivim_thicket}; docs/plans/roshar-regions/alethkar.md). Canon: vivim trees
 * wind their branches together into an almost impenetrable wall (OB 10); canon calls them trees and has a vivim forest
 * by Hearthstone (Coppermind). Ours, kept low by the no-tall-trees-outside-Shinovar rule: a low, wandering band of tangled
 * branches running north and south, across the storms' path, a few blocks thick and short (no tall trees outside
 * Shinovar), rooted stems along the ground and branches crossing between them, small leaves on top and on the lee
 * (west) side. Every branch is then joined to its neighbours (block/VivimBlock), so the band is one lattice. All sizes
 * come from the feature's JSON.
 */
public class VivimThicketFeature extends Feature<VivimThicketFeature.Config> {
    public record Config(BlockState branch, BlockState leaves, int minLength, int maxLength, int minHeight,
            int maxHeight, int maxThickness, float fill, float leafChance) implements FeatureConfiguration {
        public static final Codec<Config> CODEC = RecordCodecBuilder.create(i -> i.group(
                BlockState.CODEC.fieldOf("branch").forGetter(Config::branch),
                BlockState.CODEC.fieldOf("leaves").forGetter(Config::leaves),
                Codec.intRange(2, 40).fieldOf("min_length").forGetter(Config::minLength),
                Codec.intRange(2, 40).fieldOf("max_length").forGetter(Config::maxLength),
                Codec.intRange(1, 6).fieldOf("min_height").forGetter(Config::minHeight),
                Codec.intRange(1, 6).fieldOf("max_height").forGetter(Config::maxHeight),
                Codec.intRange(1, 5).fieldOf("max_thickness").forGetter(Config::maxThickness),
                Codec.floatRange(0, 1).fieldOf("fill").forGetter(Config::fill),
                Codec.floatRange(0, 1).fieldOf("leaf_chance").forGetter(Config::leafChance)).apply(i, Config::new));
    }

    public VivimThicketFeature() {
        super(Config.CODEC);
    }

    @Override
    public boolean place(FeaturePlaceContext<Config> ctx) {
        WorldGenLevel level = ctx.level();
        RandomSource r = ctx.random();
        Config c = ctx.config();
        BlockPos o = ctx.origin();
        int length = c.minLength() + r.nextInt(Math.max(1, c.maxLength() - c.minLength() + 1));
        // stay within the blocks a feature may write to (23 from the chunk's centre), with room for the wobble
        int cz = (o.getZ() >> 4) * 16 + 8, cx = (o.getX() >> 4) * 16 + 8;
        int z0 = Math.max(cz - 20, o.getZ() - length / 2), z1 = Math.min(cz + 20, z0 + length - 1);
        int height = c.minHeight() + r.nextInt(Math.max(1, c.maxHeight() - c.minHeight() + 1));
        double drift = (r.nextDouble() - 0.5) * 0.6, phase = r.nextDouble() * 6.3;
        List<BlockPos> placed = new ArrayList<>();
        for (int z = z0; z <= z1; z++) {
            int t = z - z0;
            int x0 = o.getX() + (int) Math.round(drift * t + Math.sin(phase + t * 0.45) * 1.2);
            x0 = Math.max(cx - 20, Math.min(cx + 18, x0));
            int thick = 1 + r.nextInt(c.maxThickness());
            // the band thins and drops at its ends
            boolean end = t < 2 || z1 - z < 2;
            int h = Math.max(1, end ? height - 1 : height - (r.nextInt(4) == 0 ? 1 : 0));
            for (int dx = 0; dx < (end ? Math.max(1, thick - 1) : thick); dx++) {
                int x = x0 + dx;
                int ground = FeatureSurface.height(level, x, z);
                BlockPos base = new BlockPos(x, ground, z);
                for (int k = 0; k < 3 && replaceable(level, base.below()); k++) {          // under stonegrass tufts
                    base = base.below();
                }
                if (!level.getBlockState(base.below()).isFaceSturdy(level, base.below(), Direction.UP)) {
                    continue;
                }
                boolean stem = (x + z) % 2 == 0 || r.nextFloat() < c.fill();
                for (int y = 0; y < h; y++) {
                    BlockPos p = base.above(y);
                    // stems rise whole; between them only some cells hold a crossing branch, so the lattice has gaps
                    if ((stem || (y > 0 && r.nextFloat() < c.fill())) && replaceable(level, p)) {
                        level.setBlock(p, c.branch(), 2);
                        placed.add(p);
                    }
                }
                BlockPos top = base.above(h);
                if (r.nextFloat() < c.leafChance() && replaceable(level, top)
                        && level.getBlockState(top.below()).is(c.branch().getBlock())) {
                    level.setBlock(top, c.leaves(), 2);
                }
                if (dx == 0 && r.nextFloat() < c.leafChance() * 0.6f) {          // the lee (west) face
                    BlockPos lee = base.above(r.nextInt(h)).west();
                    if (replaceable(level, lee)) {
                        level.setBlock(lee, c.leaves(), 2);
                    }
                }
            }
        }
        if (placed.isEmpty()) {
            return false;
        }
        for (BlockPos p : placed) {
            if (level.getBlockState(p).getBlock() instanceof VivimBlock v) {
                level.setBlock(p, v.connected(level, p), 2);
            }
        }
        return true;
    }

    private static boolean replaceable(WorldGenLevel level, BlockPos p) {
        BlockState s = level.getBlockState(p);
        return s.isAir() || (s.canBeReplaced() && s.getFluidState().isEmpty());
    }
}
