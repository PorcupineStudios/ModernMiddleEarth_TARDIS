package com.porcupinestudios.tardisrb.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/**
 * The heart cradle (Kayla 2026-12-10: the base basement must be "more neutral than a steam-engine. that's create's
 * basement"; docs/dead-tardis.md): what stands under the dead TARDIS's console, the empty cradle where its
 * consciousness sat. Two of these stand on the core's axis (the plinth on the pit floor, the claws and crown above);
 * their models reach over the invisible core casing round them (art: {@code tools/heart_cradle.py}). Like the
 * repair core and the engine, clicking it opens the repairs and upgrades tree.
 */
public final class HeartCradleBlock extends Block {
    public HeartCradleBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
            BlockHitResult hit) {
        return RepairStationBlock.open(level, pos, player);
    }

    @Override
    protected boolean propagatesSkylightDown(BlockState state, BlockGetter level, BlockPos pos) {
        return true;
    }

    @Override
    protected float getShadeBrightness(BlockState state, BlockGetter level, BlockPos pos) {
        return 1.0F;
    }
}
