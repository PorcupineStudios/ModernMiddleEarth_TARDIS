package com.porcupinestudios.tardisrb.engine;

import com.porcupinestudios.tardisrb.block.TardisBlocks;
import com.simibubi.create.content.kinetics.base.HorizontalKineticBlock;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import com.simibubi.create.foundation.block.IBE;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The engine's drive ports (docs/engine.md), Create blocks with a shaft out of their front ({@code facing}): the
 * drive input takes rotation and charges the TARDIS by it ({@link DriveInputBlockEntity}), the drive output turns
 * shafts from the engine's steam ({@link DriveOutputBlockEntity}).
 */
public class DrivePortBlock extends HorizontalKineticBlock implements IBE<KineticBlockEntity>, EnginePort {
    private final boolean output;

    public DrivePortBlock(Properties properties, boolean output) {
        super(properties);
        this.output = output;
    }

    @Override
    public EnginePortBlock.Kind kind() {
        return output ? EnginePortBlock.Kind.DRIVE_OUT : EnginePortBlock.Kind.DRIVE_IN;
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(HORIZONTAL_FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    public Direction.Axis getRotationAxis(BlockState state) {
        return state.getValue(HORIZONTAL_FACING).getAxis();
    }

    @Override
    public boolean hasShaftTowards(LevelReader level, BlockPos pos, BlockState state, Direction face) {
        return face == state.getValue(HORIZONTAL_FACING);
    }

    @Override
    public Class<KineticBlockEntity> getBlockEntityClass() {
        return KineticBlockEntity.class;
    }

    @Override
    @SuppressWarnings({"unchecked", "rawtypes"})
    public BlockEntityType<? extends KineticBlockEntity> getBlockEntityType() {
        return output ? (BlockEntityType) TardisBlocks.DRIVE_OUTPUT_BE.get()
                : (BlockEntityType) TardisBlocks.DRIVE_INPUT_BE.get();
    }
}
