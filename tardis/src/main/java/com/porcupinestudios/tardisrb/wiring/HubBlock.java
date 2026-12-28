package com.porcupinestudios.tardisrb.wiring;

import com.porcupinestudios.ringbearer.api.logic.Signal;
import com.porcupinestudios.ringbearer.api.logic.SignalPorts;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Where buses meet: a closed box with a lid. Lay any number of buses to it and everything on their far ends is joined by
 * name, each strand going only down the buses that lead to where it is needed. It adds no delay.
 */
public final class HubBlock extends Block {
    public static final BooleanProperty OPEN = BlockStateProperties.OPEN;
    private static final VoxelShape SHAPE = net.minecraft.world.phys.shapes.Shapes.or(box(2, 0, 2, 14, 10, 14),
            box(2.4, 0, 0, 13.6, 6, 16), box(0, 0, 2.4, 16, 6, 13.6));

    /** A hub has no ports of its own. */
    static final SignalPorts NOTHING = new SignalPorts() {
        @Override
        public List<Port> ports() {
            return List.of();
        }

        @Override
        public boolean hub() {
            return true;
        }

        @Override
        public double read(String port) {
            return Signal.NONE;
        }

        @Override
        public void write(String port, double value) {}
    };

    public HubBlock(Properties p) {
        super(p);
        registerDefaultState(stateDefinition.any().setValue(OPEN, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        b.add(OPEN);
    }

    @Override
    protected VoxelShape getShape(BlockState s, BlockGetter level, BlockPos pos, CollisionContext c) {
        return SHAPE;
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState s, Level level, BlockPos pos, Player player,
            InteractionHand hand, BlockHitResult hit) {
        return WireSpoolItem.tool(stack) ? ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION
                : ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    /** Lifts the lid, or shuts it. */
    @Override
    protected InteractionResult useWithoutItem(BlockState s, Level level, BlockPos pos, Player player,
            BlockHitResult hit) {
        level.setBlock(pos, s.cycle(OPEN), Block.UPDATE_ALL);
        WireSpoolItem.sound(level, player, s.getValue(OPEN) ? 0.8F : 1.1F);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
