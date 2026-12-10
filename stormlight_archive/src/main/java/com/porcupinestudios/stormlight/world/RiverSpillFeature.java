package com.porcupinestudios.stormlight.world;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.material.Fluids;

/**
 * The weirs' falls ({@code stormlight_archive:river_spill}, in every Roshar biome at the fluid springs step, placed once
 * a chunk): the chunk generator lays the rivers' water still, so the water in a weir's spillway that has open air
 * beside it is woken here, the way springs are, and runs over the weir into the reach below. Only weirs' water is
 * touched: everywhere else the rivers' water never meets air ({@code RiversTest}).
 */
public class RiverSpillFeature extends Feature<NoneFeatureConfiguration> {
    public RiverSpillFeature() {
        super(NoneFeatureConfiguration.CODEC);
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> ctx) {
        WorldGenLevel level = ctx.level();
        BlockPos origin = ctx.origin();
        int x0 = origin.getX() & ~15, z0 = origin.getZ() & ~15;
        RosharRivers rivers = RosharRivers.get();
        RosharMap map = RosharMap.get();
        int sea = map.seaLevel();
        boolean any = false;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        BlockPos.MutableBlockPos q = new BlockPos.MutableBlockPos();
        for (int dz = 0; dz < 16; dz++) {
            for (int dx = 0; dx < 16; dx++) {
                int x = x0 + dx, z = z0 + dz;
                int fluid = rivers.fluidLevel(x, z);
                if (fluid <= sea || !rivers.weirAt(x, z)) {
                    continue;
                }
                for (int y = fluid - 1; y >= fluid - 2; y--) {
                    p.set(x, y, z);
                    if (!level.getFluidState(p).is(Fluids.WATER)) {
                        continue;
                    }
                    for (Direction d : Direction.Plane.HORIZONTAL) {
                        q.setWithOffset(p, d);
                        if (level.isEmptyBlock(q)) {
                            level.scheduleTick(p.immutable(), Fluids.WATER, 0);
                            any = true;
                            break;
                        }
                    }
                }
            }
        }
        return any;
    }
}
