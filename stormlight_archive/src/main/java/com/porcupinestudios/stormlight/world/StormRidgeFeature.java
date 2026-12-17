package com.porcupinestudios.stormlight.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;

/**
 * A storm-carved rock ridge ({@code stormlight_archive:storm_ridge}; docs/plans/roshar-regions/stormbarrens.md), like a
 * desert yardang: a blunt, jagged head facing the Origin in the east, tapering low and narrow to the west in the lee,
 * its top broken into steps. Block, length, height and width ranges come from the feature's JSON.
 */
public class StormRidgeFeature extends Feature<StormRidgeFeature.Config> {
    public record Config(BlockState block, int minLength, int maxLength, int minHeight, int maxHeight, int maxHalfWidth)
            implements FeatureConfiguration {
        public static final Codec<Config> CODEC = RecordCodecBuilder.create(i -> i.group(
                BlockState.CODEC.fieldOf("block").forGetter(Config::block),
                Codec.intRange(4, 48).fieldOf("min_length").forGetter(Config::minLength),
                Codec.intRange(4, 48).fieldOf("max_length").forGetter(Config::maxLength),
                Codec.intRange(1, 16).fieldOf("min_height").forGetter(Config::minHeight),
                Codec.intRange(1, 16).fieldOf("max_height").forGetter(Config::maxHeight),
                Codec.intRange(0, 6).fieldOf("max_half_width").forGetter(Config::maxHalfWidth)).apply(i, Config::new));
    }

    public StormRidgeFeature() {
        super(Config.CODEC);
    }

    @Override
    public boolean place(FeaturePlaceContext<Config> ctx) {
        WorldGenLevel level = ctx.level();
        RandomSource r = ctx.random();
        Config c = ctx.config();
        BlockPos head = ctx.origin();
        if (!level.getBlockState(head.below()).isSolid()) {
            return false;
        }
        int length = c.minLength() + r.nextInt(Math.max(1, c.maxLength() - c.minLength() + 1));
        // the tail runs west: keep it within the chunks a feature may write to (23 blocks west of the chunk's centre)
        int westmost = ((head.getX() >> 4) * 16 + 8) - 23;
        length = Math.max(1, Math.min(length, head.getX() - westmost + 1));
        int height = c.minHeight() + r.nextInt(Math.max(1, c.maxHeight() - c.minHeight() + 1));
        int placed = 0;
        for (int i = 0; i < length; i++) {
            float t = i / (float) length;                       // 0 at the head, 1 at the tail
            int h = Math.max(1, Math.round(height * (float) Math.pow(1 - t, 0.7)) - (r.nextInt(4) == 0 ? 1 : 0));
            int w = Math.round(c.maxHalfWidth() * (float) Math.sqrt(1 - t));
            for (int dz = -w; dz <= w; dz++) {
                // lower along the flanks, so the cross-section is a ridge, not a wall
                int top = Math.max(1, h - Math.abs(dz) * Math.max(1, h / (w + 1)) - (r.nextInt(3) == 0 ? 1 : 0));
                BlockPos col = head.offset(-i, 0, dz);
                BlockPos ground = col.below();
                int sink = 0;
                while (!level.getBlockState(ground).isSolid() && sink < 3) {      // fill down to the ground
                    ground = ground.below();
                    sink++;
                }
                for (BlockPos p = ground.above(); p.getY() < col.getY() + top; p = p.above()) {
                    if (level.isEmptyBlock(p) || level.getBlockState(p).canBeReplaced()) {
                        level.setBlock(p, c.block(), 2);
                        placed++;
                    }
                }
            }
        }
        return placed > 0;
    }
}
