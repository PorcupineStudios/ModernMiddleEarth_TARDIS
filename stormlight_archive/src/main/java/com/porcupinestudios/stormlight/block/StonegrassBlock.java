package com.porcupinestudios.stormlight.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Stonegrass: tinted tufts on rock or crem that pull in near movement. The client's own renderer
 * ({@code client/StonegrassRenderer}) draws them so they can move without block updates or chunk rebuilds; with
 * that off (client config), the block draws as a plain baked cross like any plant.
 */
public class StonegrassBlock extends RockPlantBlock {
    public static final MapCodec<StonegrassBlock> CODEC = simpleCodec(StonegrassBlock::new);
    /** Set by the client at startup: true while the motion renderer draws the tufts (then chunks draw nothing). */
    public static volatile boolean drawnByRenderer;

    public StonegrassBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<? extends Block> codec() {
        return CODEC;
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return drawnByRenderer ? RenderShape.INVISIBLE : RenderShape.MODEL;
    }
}
