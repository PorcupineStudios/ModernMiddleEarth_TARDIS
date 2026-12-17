package com.porcupinestudios.stormlight.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.MultifaceBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;

/**
 * A crust on the rock faces turned one way only ({@code stormlight_archive:faced_crust}; docs/plans/roshar-regions/makabak.md):
 * canon, in Tashikk vines coat the leeward side of a wall and give way to brittles on the storm side. Tries random spots
 * round the origin; wherever solid rock has open air on the configured side, the multiface block (vines, brittles)
 * clings to that face. Block, side, spread and tries come from the feature's JSON.
 */
public class FacedCrustFeature extends Feature<FacedCrustFeature.Config> {
    public record Config(BlockState block, Direction side, int spread, int tries) implements FeatureConfiguration {
        public static final Codec<Config> CODEC = RecordCodecBuilder.create(i -> i.group(
                BlockState.CODEC.fieldOf("block").forGetter(Config::block),
                Direction.CODEC.fieldOf("side").forGetter(Config::side),
                Codec.intRange(1, 8).fieldOf("spread").forGetter(Config::spread),
                Codec.intRange(1, 256).fieldOf("tries").forGetter(Config::tries)).apply(i, Config::new));
    }

    public FacedCrustFeature() {
        super(Config.CODEC);
    }

    @Override
    public boolean place(FeaturePlaceContext<Config> ctx) {
        WorldGenLevel level = ctx.level();
        RandomSource r = ctx.random();
        Config c = ctx.config();
        if (!(c.block().getBlock() instanceof MultifaceBlock)) {
            return false;
        }
        Direction toward = c.side().getOpposite();                  // the face of the crust block that touches the rock
        BlockState crust = c.block();
        for (Direction d : Direction.values()) {
            crust = crust.setValue(MultifaceBlock.getFaceProperty(d), d == toward);
        }
        int placed = 0, s = c.spread();
        for (int i = 0; i < c.tries(); i++) {
            BlockPos rock = ctx.origin().offset(r.nextInt(2 * s + 1) - s, r.nextInt(5) - 1, r.nextInt(2 * s + 1) - s);
            BlockPos at = rock.relative(c.side());
            if (level.getBlockState(rock).isFaceSturdy(level, rock, c.side()) && level.isEmptyBlock(at)) {
                level.setBlock(at, crust, 2);
                placed++;
            }
        }
        return placed > 0;
    }
}
