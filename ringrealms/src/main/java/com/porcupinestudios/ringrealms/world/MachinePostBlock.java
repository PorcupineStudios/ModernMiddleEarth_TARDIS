package com.porcupinestudios.ringrealms.world;

import com.mojang.serialization.MapCodec;
import com.porcupinestudios.ringrealms.def.Defs;
import com.porcupinestudios.ringrealms.sim.Machines;
import com.porcupinestudios.ringrealms.state.Colonies;
import com.porcupinestudios.ringrealms.state.Colony;
import com.porcupinestudios.ringrealms.state.MachinePost;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;

/**
 * A machine post: placed by a machine and wired to what stops it (a Create clutch, which disconnects while powered).
 * It gives a redstone signal, stopping the machine, unless the colony has an operator at it and the machine isn't
 * worn out (see {@link Machines}). Use it to see its state.
 */
public class MachinePostBlock extends Block {
    public static final MapCodec<MachinePostBlock> CODEC = simpleCodec(MachinePostBlock::new);
    public static final BooleanProperty POWERED = BlockStateProperties.POWERED;

    public MachinePostBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(POWERED, true));
    }

    @Override
    protected MapCodec<? extends Block> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        b.add(POWERED);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return defaultBlockState().setValue(POWERED, true);
    }

    @Override
    protected boolean isSignalSource(BlockState state) {
        return true;
    }

    @Override
    protected int getSignal(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
        return state.getValue(POWERED) ? 15 : 0;
    }

    @Override
    protected int getDirectSignal(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
        return getSignal(state, level, pos, direction);
    }

    private static Optional<Colony> colony(ServerLevel level, BlockPos pos) {
        return Colonies.get(level.getServer()).near(level.dimension(), pos,
                Defs.settings().machines().colonyRadius());
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (level instanceof ServerLevel sl) {
            Optional<Colony> c = colony(sl, pos).filter(col -> !(placer instanceof ServerPlayer p)
                    || col.charter.owner().equals(p.getUUID()) || p.hasPermissions(2));
            c.ifPresent(col -> {
                Machines.add(col, pos);
                Colonies.get(sl.getServer()).setDirty();
            });
            if (placer instanceof ServerPlayer p) {
                p.displayClientMessage(c.isPresent()
                        ? Component.translatable("ringrealms.machine.added", c.get().name)
                        : Component.translatable("ringrealms.marker.no_colony"), true);
            }
        }
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
            BlockHitResult hit) {
        if (level instanceof ServerLevel sl && player instanceof ServerPlayer p) {
            Optional<MachinePost> m = colony(sl, pos).flatMap(c -> c.machines.stream()
                    .filter(x -> x.pos.equals(pos)).findFirst());
            p.displayClientMessage(m.map(x -> Component.translatable("ringrealms.machine.state",
                    Component.translatable(x.running ? "ringrealms.machine.running" : "ringrealms.machine.stopped"),
                    Math.round(x.wear), Math.round(Defs.settings().machines().maxWear())))
                    .orElse(Component.translatable("ringrealms.marker.no_colony")), true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        if (!state.is(newState.getBlock()) && level instanceof ServerLevel sl) {
            Colonies all = Colonies.get(sl.getServer());
            for (Colony c : all.all()) {
                if (c.charter.dimension().equals(sl.dimension()) && Machines.remove(c, pos)) {
                    all.setDirty();
                }
            }
        }
        super.onRemove(state, level, pos, newState, moved);
    }
}
