package com.porcupinestudios.stormlight.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.HalfTransparentBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * Shadesmar's sea of glass beads. Nothing stands on it: bodies wade and sink, slowed sideways. It is in
 * {@code minecraft:climbable}, so holding jump climbs back up through it (a first stand-in for swimming in beads;
 * ships and the ripple renderer come later, docs/plans/stormlight-archive.md). Faces between beads are not drawn.
 */
public class BeadsBlock extends HalfTransparentBlock {
    public static final MapCodec<BeadsBlock> CODEC = simpleCodec(BeadsBlock::new);

    public BeadsBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<? extends HalfTransparentBlock> codec() {
        return CODEC;
    }

    @Override
    protected void entityInside(BlockState state, Level level, BlockPos pos, Entity entity) {
        entity.makeStuckInBlock(state, new Vec3(0.7, 1.0, 0.7));
    }
}
