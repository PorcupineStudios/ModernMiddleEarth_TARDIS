package com.porcupinestudios.stormlight.world;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.material.Fluids;

/**
 * The weirs' falls ({@code stormlight_archive:river_spill}, in every Roshar biome at the fluid springs step, placed once
 * a chunk). The game smooths the land between cell corners 4 blocks apart, so a weir's crest comes out a little
 * uneven and its downstream face a slope of steps, which water running over it leaves dry in patches. So here, across
 * the river's width: the crest is filled with still water to the upper reach's level, the face is cut sheer for
 * {@code FACE} blocks below the crest (air above the lower reach, water below it), and the water at the crest's edge is
 * woken, the way springs are, so the whole river pours over as one curtain into the reach below.
 */
public class RiverSpillFeature extends Feature<NoneFeatureConfiguration> {
    /** How far below the crest's end the face is cut sheer. */
    static final double FACE = 6;

    public RiverSpillFeature() {
        super(NoneFeatureConfiguration.CODEC);
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> ctx) {
        WorldGenLevel level = ctx.level();
        BlockPos origin = ctx.origin();
        int x0 = origin.getX() & ~15, z0 = origin.getZ() & ~15;
        RosharRivers rivers = RosharRivers.get();
        BlockState water = Blocks.WATER.defaultBlockState();
        BlockState air = Blocks.AIR.defaultBlockState();
        boolean any = false;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int dz = 0; dz < 16; dz++) {
            for (int dx = 0; dx < 16; dx++) {
                int x = x0 + dx, z = z0 + dz;
                RosharRivers.Weir w = rivers.weirNear(x, z, FACE);
                if (w == null || w.distance() >= w.half()) {
                    continue;
                }
                if (w.along() <= rivers.weirLength()) {
                    // the crest: still water up to the upper reach, set running where it can fall
                    for (int y = w.upper() - 1; y > w.lower() - 12; y--) {
                        p.set(x, y, z);
                        BlockState here = level.getBlockState(p);
                        if (!here.isAir() && !here.getFluidState().is(Fluids.WATER)) {
                            break;
                        }
                        level.setBlock(p, water, 2);
                        level.scheduleTick(p.immutable(), Fluids.WATER, 0);
                        any = true;
                    }
                } else {
                    // the face: sheer, open above the lower reach and water below it
                    for (int y = w.upper() - 1; y > w.lower() - 12; y--) {
                        p.set(x, y, z);
                        BlockState here = level.getBlockState(p);
                        if (y >= w.lower()) {
                            if (!here.isAir()) {
                                level.setBlock(p, air, 2);
                            }
                        } else if (here.isAir() || !here.getFluidState().isEmpty() || y >= w.lower() - 3) {
                            level.setBlock(p, water, 2);
                        } else {
                            break;
                        }
                    }
                    any = true;
                }
            }
        }
        return any;
    }
}
