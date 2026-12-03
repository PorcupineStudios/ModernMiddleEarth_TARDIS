package com.porcupinestudios.ringrealms.world;

import com.mojang.serialization.MapCodec;
import com.porcupinestudios.ringrealms.def.Defs;
import com.porcupinestudios.ringrealms.sim.Places;
import com.porcupinestudios.ringrealms.state.Colonies;
import com.porcupinestudios.ringrealms.state.Colony;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A Room Marker or a Site Marker: a small block set inside a room (or a fenced area). Placing it marks the place for
 * the nearest colony its placer owns; using it measures it again; breaking it unmarks it.
 */
public class MarkerBlock extends Block {
    public static final MapCodec<MarkerBlock> ROOM_CODEC = simpleCodec(p -> new MarkerBlock(p, true));
    public static final MapCodec<MarkerBlock> SITE_CODEC = simpleCodec(p -> new MarkerBlock(p, false));
    private static final VoxelShape SHAPE = Block.box(5, 0, 5, 11, 10, 11);
    private final boolean room;

    public MarkerBlock(Properties properties, boolean room) {
        super(properties);
        this.room = room;
    }

    @Override
    protected MapCodec<? extends Block> codec() {
        return room ? ROOM_CODEC : SITE_CODEC;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return SHAPE;
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return net.minecraft.world.phys.shapes.Shapes.empty();
    }

    private Optional<Colony> colony(ServerLevel level, BlockPos pos, Player player) {
        return Colonies.get(level.getServer()).near(level.dimension(), pos, Defs.settings().sim().colonyRadius())
                .filter(c -> c.charter.owner().equals(player.getUUID()) || player.hasPermissions(2));
    }

    private void mark(ServerLevel level, BlockPos pos, ServerPlayer player) {
        Optional<Colony> c = colony(level, pos, player);
        if (c.isEmpty()) {
            player.displayClientMessage(Component.translatable("ringrealms.marker.no_colony"), true);
            return;
        }
        Component result = room ? Places.markRoom(level, c.get(), pos) : Places.markSite(level, c.get(), pos);
        Colonies.get(level.getServer()).setDirty();
        player.displayClientMessage(result, true);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (level instanceof ServerLevel sl && placer instanceof ServerPlayer p) {
            mark(sl, pos, p);
        }
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
            BlockHitResult hit) {
        if (level instanceof ServerLevel sl && player instanceof ServerPlayer p) {
            mark(sl, pos, p);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        if (!state.is(newState.getBlock()) && level instanceof ServerLevel sl) {
            Colonies all = Colonies.get(sl.getServer());
            for (Colony c : all.all()) {
                if (c.charter.dimension().equals(sl.dimension()) && Places.unmark(c, pos)) {
                    all.setDirty();
                }
            }
        }
        super.onRemove(state, level, pos, newState, moved);
    }
}
