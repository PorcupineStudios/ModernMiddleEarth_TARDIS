package com.porcupinestudios.tardisrb.engine;

import com.porcupinestudios.tardisrb.block.RepairStationBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The TARDIS engine, the Create room's furnace-boiler under the console (Kayla, 2026-12-09; plan:
 * docs/plans/engine-room-and-rooms.md). Two of these stand on the engine's axis: the firebox ({@code engine}, on the
 * pit floor) and the drum ({@code engine_top}, up to the grating); their models reach over the invisible core casing
 * round them (art: {@code tools/engine_room.py}). Like the repair core it replaces in this room, clicking it opens
 * the repairs and upgrades tree. Its ports ({@link EnginePortBlock}) stand apart from it, round the basement.
 */
public class EngineBlock extends Block {
    public EngineBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
            BlockHitResult hit) {
        return RepairStationBlock.open(level, pos, player);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return Shapes.block();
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
