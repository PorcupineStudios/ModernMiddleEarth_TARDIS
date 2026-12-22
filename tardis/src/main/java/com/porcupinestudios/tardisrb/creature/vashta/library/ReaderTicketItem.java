package com.porcupinestudios.tardisrb.creature.vashta.library;

import com.porcupinestudios.tardisrb.TardisRB;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.structure.Structure;

/**
 * A reader's ticket: finds the nearest Great Library once, remembers it, and from then on says which way it is. Used
 * while sneaking, it looks again.
 */
final class ReaderTicketItem extends Item {
    private static final String[] POINTS = {"south", "south_west", "west", "north_west", "north", "north_east", "east",
            "south_east"};

    ReaderTicketItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player instanceof ServerPlayer p) {
            GlobalPos to = stack.get(LibraryContent.BRANCH);
            if (to == null || p.isShiftKeyDown() || !to.dimension().equals(level.dimension())) {
                p.getCooldowns().addCooldown(this, 100);
                BlockPos found = nearest(p.serverLevel(), p.blockPosition());
                if (found == null) {
                    Libraries.tell(p, "ticket.none", "No branch of the Library in reach of here.");
                    return InteractionResultHolder.consume(stack);
                }
                to = GlobalPos.of(level.dimension(), found);
                stack.set(LibraryContent.BRANCH, to);
                Libraries.sound(p.serverLevel(), p.blockPosition(), SoundEvents.BOOK_PAGE_TURN, 1);
            }
            say(p, to.pos());
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    /** The hall of the nearest library, or null. Looks through the seed; the land is not generated. */
    static BlockPos nearest(ServerLevel level, BlockPos from) {
        List<? extends Holder<Structure>> all = level.registryAccess().registryOrThrow(Registries.STRUCTURE).holders()
                .filter(h -> h.value() instanceof LibraryStructure).toList();
        if (all.isEmpty()) {
            return null;
        }
        var found = level.getChunkSource().getGenerator().findNearestMapStructure(level, HolderSet.direct(all), from,
                LibraryTuning.get().ticketRange(), false);
        return found == null ? null : found.getFirst();
    }

    private static void say(ServerPlayer p, BlockPos to) {
        double dx = to.getX() + 8 - p.getX(), dz = to.getZ() + 8 - p.getZ();
        int point = Math.floorMod(Math.round((float) (Math.toDegrees(Math.atan2(-dx, dz)) / 45)), 8);
        String name = POINTS[point];
        Libraries.tell(p, "ticket", "The nearest branch is %s blocks %s.", Math.round(Math.hypot(dx, dz)),
                Libraries.line("point." + name, name.replace('_', '-')));
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Libraries.line("ticket.tip", "Admits one. Use to be shown the way, sneak to look again.").copy()
                .withStyle(ChatFormatting.GRAY));
    }
}
