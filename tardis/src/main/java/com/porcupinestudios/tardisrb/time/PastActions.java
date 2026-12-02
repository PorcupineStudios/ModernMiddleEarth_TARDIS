package com.porcupinestudios.tardisrb.time;

import com.porcupinestudios.ringbearer.api.paradox.Paradox;
import com.porcupinestudios.ringbearer.api.paradox.ParadoxAction;
import com.porcupinestudios.ringbearer.api.paradox.Past;
import com.porcupinestudios.ringbearer.api.provider.Providers;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerContainerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;

/**
 * What players do in a past, priced by the paradox meter ({@link Paradox#judge}): breaking and placing blocks, taking
 * from containers, killing. A refused action (safe travel, a mod's veto) doesn't happen. A free change (nobody touches
 * that block later) carries forward: the same change is made in the present, unless the past has started to unravel
 * (no causality). From {@code collapse_coming}, every paradoxical action strikes back at whoever did it.
 */
final class PastActions {
    private record Opened(ServerLevel level, BlockPos pos, List<ItemStack> before) {}

    private static final Map<UUID, Opened> OPEN = new HashMap<>();

    private PastActions() {}

    static void register() {
        NeoForge.EVENT_BUS.addListener(EventPriority.LOW, PastActions::onBreak);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOW, PastActions::onPlace);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOW, (PlayerInteractEvent.RightClickBlock e) -> {
            if (!e.isCanceled() && e.getEntity() instanceof ServerPlayer p && past(p).isPresent()
                    && p.level().getBlockEntity(e.getPos()) instanceof Container c) {
                OPEN.put(p.getUUID(), new Opened(p.serverLevel(), e.getPos().immutable(), copy(c)));
            }
        });
        NeoForge.EVENT_BUS.addListener((PlayerContainerEvent.Close e) -> {
            Opened o = OPEN.remove(e.getEntity().getUUID());
            if (o != null && e.getEntity() instanceof ServerPlayer p) {
                onClose(p, o);
            }
        });
        NeoForge.EVENT_BUS.addListener((LivingDeathEvent e) -> {
            if (e.getSource().getEntity() instanceof ServerPlayer p && !(e.getEntity() instanceof ServerPlayer)) {
                past(p).ifPresent(past -> judge(p, ParadoxAction.other(p, past, ParadoxAction.KILL, 1,
                        net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(e.getEntity().getType())
                                + (e.getEntity().hasCustomName() ? "|named" : ""))));
            }
        });
    }

    private static Optional<Past> past(ServerPlayer p) {
        return Providers.pastOf(p);
    }

    private static void onBreak(BlockEvent.BreakEvent e) {
        if (e.isCanceled() || !(e.getPlayer() instanceof ServerPlayer p) || !(e.getLevel() instanceof ServerLevel l)) {
            return;
        }
        Optional<Past> past = past(p);
        if (past.isEmpty()) {
            return;
        }
        BlockEntity be = l.getBlockEntity(e.getPos());
        List<ItemStack> drops = Block.getDrops(e.getState(), l, e.getPos(), be, p, p.getMainHandItem());
        Paradox.Outcome out = judge(p, ParadoxAction.block(p, past.get(), ParadoxAction.BREAK, l, e.getPos(),
                e.getState(), drops));
        if (out.refused()) {
            e.setCanceled(true);
        } else if (!out.paradoxical()) {
            carry(p, l, past.get(), e.getPos(), e.getState(),
                    net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
        }
    }

    private static void onPlace(BlockEvent.EntityPlaceEvent e) {
        if (e.isCanceled() || !(e.getEntity() instanceof ServerPlayer p) || !(e.getLevel() instanceof ServerLevel l)) {
            return;
        }
        Optional<Past> past = past(p);
        if (past.isEmpty()) {
            return;
        }
        Paradox.Outcome out = judge(p, ParadoxAction.block(p, past.get(), ParadoxAction.PLACE, l, e.getPos(),
                e.getPlacedBlock(), List.of()));
        if (out.refused()) {
            e.setCanceled(true);
        } else if (!out.paradoxical()) {
            carry(p, l, past.get(), e.getPos(), e.getBlockSnapshot().getState(), e.getPlacedBlock());
        }
    }

    private static void onClose(ServerPlayer p, Opened o) {
        Optional<Past> past = past(p);
        if (past.isEmpty() || !(o.level().getBlockEntity(o.pos()) instanceof Container c)) {
            return;
        }
        Map<Item, Integer> diff = new HashMap<>();
        Map<Item, ItemStack> sample = new HashMap<>();
        for (ItemStack s : o.before()) {
            diff.merge(s.getItem(), s.getCount(), Integer::sum);
            sample.putIfAbsent(s.getItem(), s);
        }
        for (ItemStack s : copy(c)) {
            diff.merge(s.getItem(), -s.getCount(), Integer::sum);
        }
        List<ItemStack> taken = new ArrayList<>();
        diff.forEach((item, n) -> {
            if (n > 0) {
                taken.add(sample.get(item).copyWithCount(n));
            }
        });
        if (!taken.isEmpty()) {
            judge(p, ParadoxAction.block(p, past.get(), ParadoxAction.TAKE, o.level(), o.pos(),
                    o.level().getBlockState(o.pos()), taken));
        }
    }

    /** Prices an action, tells the player, and strikes back from {@code collapse_coming}. */
    static Paradox.Outcome judge(ServerPlayer p, ParadoxAction action) {
        MinecraftServer server = p.server;
        Paradox paradox = Paradox.get(server);
        Paradox.Outcome out = paradox.judge(server, action);
        if (out.refused()) {
            p.displayClientMessage(Component.translatableWithFallback("tardis_rb.paradox.refused",
                    "Something holds your hand back: that would change what is to come.")
                    .withStyle(ChatFormatting.GRAY), true);
            return out;
        }
        if (out.paradoxical() && out.points() > 0) {
            double meter = paradox.meter(action.past().id());
            p.displayClientMessage(Component.translatableWithFallback(out.why(), "That contradicts what is to come.")
                    .append(Component.literal(String.format(" (+%.1f, paradox %.0f)", out.points(), meter)))
                    .withStyle(ChatFormatting.DARK_PURPLE), true);
            p.serverLevel().playSound(null, p.blockPosition(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS,
                    0.6F, 0.5F);
            PastTuning t = PastTuning.get();
            if (meter >= t.stages().collapseComing()) {
                p.hurt(p.damageSources().magic(), (float) (out.points() * t.effects().backlash()));
            }
        }
        return out;
    }

    /** The same change in the present, if the present still has the block the past had (causality). */
    private static void carry(ServerPlayer who, ServerLevel past, Past at, BlockPos pos, BlockState before, BlockState after) {
        MinecraftServer server = past.getServer();
        double meter = Paradox.get(server).meter(at.id());
        if (meter >= PastTuning.get().stages().unravelling()) {
            return; // no causality: nothing done here reaches the present
        }
        ServerLevel present = server.getLevel(at.source());
        if (present != null && present.getBlockState(pos) == before) {
            present.setBlock(pos, after, Block.UPDATE_ALL);
            com.porcupinestudios.ringbearer.api.record.BlockLog.get(server).claim(present, pos,
                    com.porcupinestudios.ringbearer.api.record.BlockLog.player(who.getUUID()));
        }
    }

    private static List<ItemStack> copy(Container c) {
        List<ItemStack> out = new ArrayList<>();
        for (int i = 0; i < c.getContainerSize(); i++) {
            if (!c.getItem(i).isEmpty()) {
                out.add(c.getItem(i).copy());
            }
        }
        return out;
    }

}
