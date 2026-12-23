package com.porcupinestudios.tardisrb.creature.silence.item;

import com.porcupinestudios.tardisrb.creature.silence.block.TallyWallBlock;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;

/**
 * A pen for keeping count on walls ({@link TallyWallBlock}). Carried, it adds a mark to the nearest wall at the start of
 * every encounter with a Silent, and you never remember doing it.
 */
public class TallyMarkerItem extends Item {
    public TallyMarkerItem(Properties properties) {
        super(properties);
    }

    /** The pen comes out by itself: the nearest tally wall gets one more. */
    public static void mark(ServerPlayer p, ItemStack pen) {
        if (TallyWallBlock.count(p.serverLevel(), p.blockPosition()) && !p.isCreative()) {
            pen.hurtAndBreak(1, p.serverLevel(), p, i -> { });
        }
    }

    /** Drawn on a wall: a mark there, or one more. */
    @Override
    public InteractionResult useOn(UseOnContext c) {
        if (c.getPlayer() == null || !c.getPlayer().mayUseItemAt(c.getClickedPos(), c.getClickedFace(),
                c.getItemInHand())) {
            return InteractionResult.PASS;
        }
        if (c.getLevel() instanceof ServerLevel level) {
            if (!TallyWallBlock.draw(level, c.getClickedPos(), c.getClickedFace(), c.getPlayer())) {
                return InteractionResult.PASS;
            }
            if (!c.getPlayer().isCreative()) {
                c.getItemInHand().hurtAndBreak(1, level, c.getPlayer(), i -> { });
            }
            return InteractionResult.CONSUME;
        }
        return TallyWallBlock.canDraw(c.getLevel(), c.getClickedPos(), c.getClickedFace())
                ? InteractionResult.SUCCESS : InteractionResult.PASS;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("item.tardis_rb.tally_marker.tip").withStyle(ChatFormatting.GRAY));
    }
}
