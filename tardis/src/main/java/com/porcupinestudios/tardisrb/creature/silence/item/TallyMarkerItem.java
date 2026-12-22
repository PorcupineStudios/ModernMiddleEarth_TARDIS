package com.porcupinestudios.tardisrb.creature.silence.item;

import com.porcupinestudios.tardisrb.creature.silence.Silence;
import com.porcupinestudios.tardisrb.creature.silence.SilenceTuning;
import com.porcupinestudios.tardisrb.creature.silence.block.TallyWallBlock;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

/**
 * A pen for writing on yourself. Carried, it puts a tally mark on your skin at the start of every encounter with a
 * Silent, and you never remember doing it. Used, you count the marks. They show on your model, wash off in water, and
 * each one makes their suggestions easier to shake off.
 */
public class TallyMarkerItem extends Item {
    public TallyMarkerItem(Properties properties) {
        super(properties);
    }

    /** Draws one mark. */
    public static void mark(ServerPlayer p, ItemStack pen) {
        Silence.setTally(p, Silence.tally(p) + 1);
        if (!p.isCreative()) {
            pen.hurtAndBreak(1, p.serverLevel(), p, i -> { });
        }
    }

    /** Water and rain take the marks off, one at a time. */
    public static void wash(ServerPlayer p) {
        if (Silence.tally(p) > 0 && p.isInWaterOrRain()
                && p.tickCount % SilenceTuning.get().gear().washTicks() == 0) {
            Silence.setTally(p, Silence.tally(p) - 1);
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
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        if (player instanceof ServerPlayer p) {
            int n = Silence.tally(p);
            p.displayClientMessage(n == 0 ? Component.translatable("item.tardis_rb.tally_marker.none")
                    : Component.translatable(n == 1 ? "item.tardis_rb.tally_marker.one"
                            : "item.tardis_rb.tally_marker.count", n), true);
        }
        return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("item.tardis_rb.tally_marker.tip").withStyle(ChatFormatting.GRAY));
    }
}
