package com.porcupinestudios.tardisrb.wiring;

import com.porcupinestudios.ringbearer.api.logic.LogicTuning;
import com.porcupinestudios.ringbearer.api.logic.SignalPorts;
import com.porcupinestudios.tardisrb.wiring.WireSpoolItem.Spool;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

/**
 * Lays a {@link Bus}: click one machine, then the other, and everything on them that fits together by name is joined.
 * Every tier is one of these; how many lines it holds is data ({@link LogicTuning#lines}). A bigger one laid between the
 * same machines takes the old one's place.
 */
public final class BusItem extends Item {
    private static final int VIA = 16;
    /** How many ports are named in one message. */
    private static final int NAMED = 8;

    public BusItem(Properties p) {
        super(p);
    }

    public int lines() {
        return LogicTuning.get().lines(BuiltInRegistries.ITEM.getKey(this));
    }

    /** The smallest bus that holds this many lines, or null when none does. */
    public static BusItem holding(int lines) {
        return Wiring.BUSES.stream().map(b -> b.get()).filter(b -> b.lines() >= lines)
                .min(java.util.Comparator.comparingInt(BusItem::lines)).orElse(null);
    }

    @Override
    public InteractionResult useOn(UseOnContext c) {
        Level level = c.getLevel();
        Player player = c.getPlayer();
        if (player == null || !player.mayBuild()) {
            return InteractionResult.PASS;
        }
        Spool s = WireSpoolItem.spool(c.getItemInHand());
        SignalPorts ports = WireSpoolItem.machine(level, c.getClickedPos());
        if (ports == null && s.startIn(level).isEmpty()) {
            return InteractionResult.PASS;
        }
        if (level instanceof ServerLevel server) {
            click(server, player, c, s, ports != null);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    private void click(ServerLevel level, Player player, UseOnContext c, Spool s, boolean machine) {
        ItemStack stack = c.getItemInHand();
        BlockPos home = WireSpoolItem.home(level, c.getClickedPos());
        Optional<End> start = s.startIn(level);
        WireNet net = WireNet.get(level);
        if (!machine) {
            if (s.via().size() < VIA) {
                List<BlockPos> via = new ArrayList<>(s.via());
                via.add(c.getClickedPos().relative(c.getClickedFace()));
                stack.set(Wiring.SPOOL_DATA.get(), new Spool(0, s.start(), s.world(), via));
                WireSpoolItem.say(player, Component.translatable("tardis_rb.bus.via", via.size()));
                WireSpoolItem.sound(level, player, 1.4F);
            }
        } else if (start.isEmpty() && player.isSecondaryUseActive()) {
            int n = net.cutBuses(level, home);
            WireSpoolItem.say(player, Component.translatable(n == 0 ? "tardis_rb.bus.none" : "tardis_rb.bus.cut", n));
            WireSpoolItem.sound(level, player, 0.6F);
        } else if (start.isEmpty()) {
            stack.set(Wiring.SPOOL_DATA.get(), new Spool(0, Optional.of(new End(home, "")),
                    Optional.of(level.dimension()), List.of()));
            WireSpoolItem.say(player, Component.translatable("tardis_rb.bus.from"));
            WireSpoolItem.sound(level, player, 1.2F);
        } else {
            Optional<Component> problem = net.layBus(level, start.get().pos(), home, lines(), s.via());
            if (problem.isPresent()) {
                WireSpoolItem.say(player, problem.get().copy().withStyle(ChatFormatting.RED));
                WireSpoolItem.sound(level, player, 0.5F);
                return;
            }
            stack.set(Wiring.SPOOL_DATA.get(), Spool.FRESH);
            Bus laid = net.buses().get(net.buses().size() - 1);
            WireSpoolItem.say(player, Component.translatable("tardis_rb.bus.done", net.used(laid.id()),
                    laid.size()));
            leftOut(player, "tardis_rb.bus.left_lines", net.loose(level, laid, true));
            leftOut(player, "tardis_rb.bus.left_inputs", net.loose(level, laid, false));
            WireSpoolItem.sound(level, player, 1.6F);
        }
    }

    /** Says in the chat what the bus did not join, so that nobody has to look for it. */
    private static void leftOut(Player player, String key, List<Component> names) {
        if (names.isEmpty()) {
            return;
        }
        net.minecraft.network.chat.MutableComponent all = Component.empty();
        for (int i = 0; i < Math.min(NAMED, names.size()); i++) {
            all.append(i == 0 ? "" : ", ").append(names.get(i));
        }
        if (names.size() > NAMED) {
            all.append(" ").append(Component.translatable("tardis_rb.wire.more", names.size() - NAMED));
        }
        player.displayClientMessage(Component.translatable(key, all).withStyle(ChatFormatting.GRAY), false);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (WireSpoolItem.spool(stack).start().isEmpty()) {
            return InteractionResultHolder.pass(stack);
        }
        if (!level.isClientSide) {
            stack.set(Wiring.SPOOL_DATA.get(), Spool.FRESH);
            WireSpoolItem.say(player, Component.translatable("tardis_rb.bus.let_go"));
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext c, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("tardis_rb.bus.holds", lines()).withStyle(ChatFormatting.GOLD));
        for (int i = 1; i <= 3; i++) {
            lines.add(Component.translatable("tardis_rb.bus.tip" + i).withStyle(ChatFormatting.GRAY));
        }
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return WireSpoolItem.spool(stack).start().isPresent();
    }
}
