package com.porcupinestudios.ringrealms.world;

import com.mojang.serialization.MapCodec;
import com.porcupinestudios.ringrealms.net.RRNet;
import com.porcupinestudios.ringrealms.sim.Founding;
import com.porcupinestudios.ringrealms.sim.Schematics;
import com.porcupinestudios.ringrealms.state.Colonies;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/**
 * The Town Hall: placing it founds a colony (if its owner may), using it opens the colony's screen, and using it with
 * a deployed Create schematic gives the builders that blueprint.
 */
public class TownHallBlock extends Block {
    public static final MapCodec<TownHallBlock> CODEC = simpleCodec(TownHallBlock::new);

    public TownHallBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<? extends Block> codec() {
        return CODEC;
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (!(level instanceof ServerLevel sl) || !(placer instanceof ServerPlayer player)) {
            return;
        }
        String name = stack.has(net.minecraft.core.component.DataComponents.CUSTOM_NAME)
                ? stack.getHoverName().getString() : player.getGameProfile().getName() + "'s colony";
        Founding.Result r = Founding.found(sl, pos, player.getUUID(), name, false);
        if (r.ok()) {
            player.displayClientMessage(Component.translatable("ringrealms.found.ok", name,
                    r.colony().colonists.size()), true);
            giveLedger(player);
        } else {
            player.displayClientMessage(r.problem(), true);
            sl.destroyBlock(pos, !player.isCreative());
        }
    }

    /** A founder without a Steward's Ledger gets one, to open the colony screen from anywhere. */
    public static void giveLedger(ServerPlayer player) {
        if (player.getInventory().contains(new ItemStack(com.porcupinestudios.ringrealms.RRContent.LEDGER.get()))) {
            return;
        }
        ItemStack book = new ItemStack(com.porcupinestudios.ringrealms.RRContent.LEDGER.get());
        if (!player.getInventory().add(book)) {
            player.drop(book, false);
        }
        player.displayClientMessage(Component.translatable("ringrealms.ledger.given"), false);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
            BlockHitResult hit) {
        if (level instanceof ServerLevel sl && player instanceof ServerPlayer sp) {
            Colonies.get(sl.getServer()).atHall(sl.dimension(), pos).ifPresent(c -> RRNet.open(sp, c));
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
            Player player, InteractionHand hand, BlockHitResult hit) {
        if (!Schematics.isSchematic(stack)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (level instanceof ServerLevel sl && player instanceof ServerPlayer sp) {
            Colonies.get(sl.getServer()).atHall(sl.dimension(), pos).ifPresent(c -> {
                if (!c.charter.owner().equals(sp.getUUID())) {
                    return;
                }
                sp.displayClientMessage(Schematics.order(sl, c, stack, sp), true);
                Colonies.get(sl.getServer()).setDirty();
            });
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }
}
