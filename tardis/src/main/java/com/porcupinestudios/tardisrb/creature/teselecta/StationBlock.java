package com.porcupinestudios.tardisrb.creature.teselecta;

import com.mojang.serialization.MapCodec;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** One of a Teselecta's stations: what using it does is its {@link Station}. They work only aboard a ship. */
public class StationBlock extends HorizontalDirectionalBlock {
    /** What a station does for a player aboard {@code vessel}. */
    @FunctionalInterface
    interface Station {
        void use(ServerPlayer player, Fleet.Vessel vessel, ItemStack held);
    }

    private final Station station;
    private final VoxelShape shape;

    public StationBlock(Properties properties, VoxelShape shape, Station station) {
        super(properties);
        this.station = station;
        this.shape = shape;
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.SOUTH));
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return simpleCodec(p -> new StationBlock(p, shape, station));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return shape;
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack held, BlockState state, Level level, BlockPos pos,
            Player player, InteractionHand hand, BlockHitResult hit) {
        if (hand != InteractionHand.MAIN_HAND) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        use(level, pos, player, held);
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
            BlockHitResult hit) {
        use(level, pos, player, ItemStack.EMPTY);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    private void use(Level level, BlockPos pos, Player player, ItemStack held) {
        if (player instanceof ServerPlayer p) {
            Optional<Fleet.Vessel> v = Fleet.at(level, pos);
            if (v.isEmpty()) {
                p.displayClientMessage(Component.translatable("teselecta.station_dead"), true);
                return;
            }
            level.playSound(null, pos, SoundEvents.COPPER_BULB_TURN_ON, SoundSource.BLOCKS, 0.8F, 1.4F);
            station.use(p, v.get(), held);
        }
    }

    // ---- the stations

    static boolean refuse(ServerPlayer p, Fleet.Vessel v) {
        if (Fleet.cleared(p, v)) {
            return false;
        }
        p.displayClientMessage(Component.translatable("teselecta.unauthorised"), true);
        return true;
    }

    private static boolean notCrew(ServerPlayer p, Fleet.Vessel v) {
        if (p.isCreative() || v.allows(p.getUUID())
                && v.machine(p.server).map(m -> m.crew() == Teselecta.Crew.OWNED).orElse(true)) {
            return false;
        }
        p.displayClientMessage(Component.translatable("teselecta.not_yours"), true);
        return true;
    }

    /** The captain's chair: out to the controls. */
    static void helm(ServerPlayer p, Fleet.Vessel v, ItemStack held) {
        if (!refuse(p, v) && !notCrew(p, v)) {
            Fleet.get(p.server).takeHelm(p, v);
        }
    }

    static void wardrobe(ServerPlayer p, Fleet.Vessel v, ItemStack held) {
        if (!refuse(p, v) && !notCrew(p, v)) {
            v.machine(p.server).ifPresent(m -> TeselectaNet.openWardrobe(p, m));
        }
    }

    /** Your own record, for anyone cleared to be here. */
    static void records(ServerPlayer p, Fleet.Vessel v, ItemStack held) {
        if (!refuse(p, v)) {
            Justice.readout(p, true).stream().limit(3 + Justice.charges(p).size())
                    .forEach(c -> p.displayClientMessage(c, false));
        }
    }

    /**
     * Security: with the officers gone, whoever has a wristband takes the ship. For its own people it switches the
     * antibodies, and sneaking it makes a wristband from a tile.
     */
    static void security(ServerPlayer p, Fleet.Vessel v, ItemStack held) {
        if (refuse(p, v)) {
            return;
        }
        Optional<Teselecta> machine = v.machine(p.server);
        boolean owned = machine.map(m -> m.crew() == Teselecta.Crew.OWNED).orElse(true) && v.captain() != null;
        if (!owned) {
            if (JusticeOfficer.aboard(p, v)) {
                p.displayClientMessage(Component.translatable("teselecta.officers_aboard"), true);
            } else {
                machine.ifPresent(m -> m.claim(p));
                p.displayClientMessage(Component.translatable("teselecta.seized"), false);
            }
            return;
        }
        if (notCrew(p, v)) {
            return;
        }
        if (held.is(TeselectaContent.TILE.get())) {
            held.consume(1, p);
            p.getInventory().placeItemBackInInventory(new ItemStack(TeselectaContent.WRISTBAND.get()));
            return;
        }
        v.setAntibodies(!v.antibodies());
        p.displayClientMessage(Component.translatable(
                v.antibodies() ? "teselecta.antibodies_on" : "teselecta.antibodies_off"), true);
    }

    /** The reactor: burns fuel for the machine; empty-handed, says how it stands. */
    static void reactor(ServerPlayer p, Fleet.Vessel v, ItemStack held) {
        v.machine(p.server).ifPresent(m -> {
            int fuel = TeselectaTuning.get().fuels(held);
            if (fuel > 0 && m.power() < TeselectaTuning.get().power().max()) {
                m.setPower(m.power() + fuel);
                held.consume(1, p);
            }
            p.displayClientMessage(Component.translatable("teselecta.status",
                    Math.round(100 * m.getHealth() / m.getMaxHealth()),
                    Math.round(100F * m.power() / TeselectaTuning.get().power().max())), true);
        });
    }

    /** The receiver: out again, for anyone with a wristband. */
    static void receiver(ServerPlayer p, Fleet.Vessel v, ItemStack held) {
        if (!refuse(p, v)) {
            Fleet.get(p.server).leave(p, v);
        }
    }
}
