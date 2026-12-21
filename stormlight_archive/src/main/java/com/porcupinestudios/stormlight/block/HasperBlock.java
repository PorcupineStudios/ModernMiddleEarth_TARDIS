package com.porcupinestudios.stormlight.block;

import com.porcupinestudios.stormlight.entity.CreatureStats;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.GlowLichenBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Haspers (canon, TWoK 3 and 44: small two-shelled creatures that cling to stone in clusters and seem to grow out of
 * nowhere when the rains come, like their cousins the tiny snails; OB 13: steamed in the shell and eaten). A cluster
 * clings to rock like lichen; in the rain it spreads to the next face over ({@code spread_chance}) until a few blocks
 * round hold {@code crowd_max} clusters; in the dry, now and then one dies off ({@code dry_die_chance}), so they
 * swell in wet spells and thin out after. Broken, a cluster gives haspers to steam. Numbers: creature/hasper.json.
 */
public class HasperBlock extends GlowLichenBlock {
    private static final CreatureStats STATS = CreatureStats.load("hasper");

    public HasperBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected boolean isRandomlyTicking(BlockState state) {
        return true;
    }

    @Override
    protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        grow(state, level, pos, random, level.isRainingAt(pos) || level.isRainingAt(pos.above()));
    }

    /** One random tick's change, wet (rained on) or dry. */
    public void grow(BlockState state, ServerLevel level, BlockPos pos, RandomSource random, boolean wet) {
        if (wet) {
            if (random.nextDouble() < STATS.get("spread_chance") && crowd(level, pos) < STATS.get("crowd_max")) {
                getSpreader().spreadFromRandomFaceTowardRandomDirection(state, level, pos, random);
            }
        } else if (random.nextDouble() < STATS.get("dry_die_chance") && crowd(level, pos) > STATS.get("dry_keep")) {
            level.removeBlock(pos, false);
        }
    }

    /** Clusters within crowd_radius. */
    public int crowd(ServerLevel level, BlockPos pos) {
        int r = (int) STATS.get("crowd_radius"), n = 0;
        for (BlockPos p : BlockPos.betweenClosed(pos.offset(-r, -r, -r), pos.offset(r, r, r))) {
            if (level.getBlockState(p).is(this)) {
                n++;
            }
        }
        return n;
    }
}
