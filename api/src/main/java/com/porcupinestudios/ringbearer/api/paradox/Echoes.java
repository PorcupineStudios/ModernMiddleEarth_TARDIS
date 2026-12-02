package com.porcupinestudios.ringbearer.api.paradox;

import com.porcupinestudios.ringbearer.api.ApiComponents;
import com.porcupinestudios.ringbearer.api.provider.Providers;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.neoforged.neoforge.event.entity.player.PlayerContainerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Echo items: duplicates a past made (the drops of a paradoxical break, the items of a paradoxical take; the mod that
 * runs the past marks them with {@link #mark}). In their own past they are ordinary items, but they can't be built
 * with. Carrying them out ({@link #carryHome}, which the time travel mod calls as a traveller leaves a past) is the
 * {@link ParadoxAction#CARRY} action, priced at their value; from then on they fade after {@code echoes.fade} ticks,
 * wherever they are held: in a player's inventory or ender chest, on the ground, or in a container someone opens.
 */
public final class Echoes {
    public static final String CARRIED = "ringbearer_api.paradox.carried";

    private Echoes() {}

    public static void register(IEventBus gameBus) {
        gameBus.addListener((ServerTickEvent.Post e) -> {
            if (e.getServer().getTickCount() % 20 == 0) {
                fadeHeld(e.getServer());
            }
        });
        gameBus.addListener((EntityJoinLevelEvent e) -> {
            if (!(e.getLevel() instanceof ServerLevel level) || !(e.getEntity() instanceof ItemEntity item)) {
                return;
            }
            Echo echo = item.getItem().get(ApiComponents.ECHO.get());
            if (echo == null || !echo.carried()) {
                return;
            }
            long left = echo.fadesAt() - level.getServer().overworld().getGameTime();
            if (left <= 0) {
                e.setCanceled(true);
            } else {
                item.lifespan = (int) Math.min(item.lifespan, item.getAge() + left);
            }
        });
        gameBus.addListener((PlayerContainerEvent.Open e) -> {
            if (e.getEntity() instanceof ServerPlayer p) {
                long now = p.server.overworld().getGameTime();
                for (Slot slot : e.getContainer().slots) {
                    if (faded(slot.getItem(), now)) {
                        slot.set(ItemStack.EMPTY);
                    }
                }
            }
        });
        gameBus.addListener((PlayerInteractEvent.RightClickBlock e) -> {
            if (e.getItemStack().getItem() instanceof BlockItem && isEcho(e.getItemStack())) {
                e.setUseItem(TriState.FALSE); // an echo can't be built with
            }
        });
        gameBus.addListener(Echoes::tooltip);
    }

    /** The CARRY rule: carrying echoes out of their past costs their value times {@code echoes.carry}. */
    public static List<ParadoxRule> rules() {
        return List.of((a, s) -> a.kind().equals(ParadoxAction.CARRY) && !a.items().isEmpty()
                ? new ParadoxRule.Verdict(BlockRules.value(a.items(), s) * s.echoes().carry(), CARRIED)
                : ParadoxRule.Verdict.FREE);
    }

    public static boolean isEcho(ItemStack stack) {
        return !stack.isEmpty() && stack.has(ApiComponents.ECHO.get());
    }

    public static Optional<Echo> echo(ItemStack stack) {
        return Optional.ofNullable(stack.get(ApiComponents.ECHO.get()));
    }

    /** Makes a stack an echo of {@code past} (it glints). */
    public static ItemStack mark(ItemStack stack, String past) {
        if (!stack.isEmpty() && !isEcho(stack)) {
            stack.set(ApiComponents.ECHO.get(), new Echo(past, 0));
            stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
        }
        return stack;
    }

    /**
     * Marks {@code count} items like {@code like} in a player's inventory as echoes (what they just took from a
     * container), splitting stacks where it needs to.
     */
    public static void markTaken(ServerPlayer player, ItemStack like, int count, String past) {
        var inv = player.getInventory();
        for (int i = 0; i < inv.getContainerSize() && count > 0; i++) {
            ItemStack s = inv.getItem(i);
            if (s.isEmpty() || isEcho(s) || !ItemStack.isSameItemSameComponents(s, like)) {
                continue;
            }
            if (s.getCount() <= count) {
                count -= s.getCount();
                mark(s, past);
            } else {
                ItemStack echo = mark(s.split(count), past);
                count = 0;
                if (!inv.add(echo)) {
                    player.drop(echo, false);
                }
            }
        }
    }

    /**
     * A traveller leaves {@code past}: the echoes they carry that haven't left a past yet go with them, priced as
     * {@link ParadoxAction#CARRY}, and start to fade. If the action is refused (safe travel), they stay behind.
     * Gives how many stacks were carried.
     */
    public static int carryHome(ServerPlayer player, Past past) {
        MinecraftServer server = player.server;
        var inv = player.getInventory();
        List<ItemStack> carried = new ArrayList<>();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            if (echo(s).filter(e -> !e.carried()).isPresent()) {
                carried.add(s);
            }
        }
        if (carried.isEmpty()) {
            return 0;
        }
        Paradox.Outcome out = Paradox.get(server).judge(server, new ParadoxAction(player, past, ParadoxAction.CARRY,
                player.serverLevel(), Optional.empty(), Blocks.AIR.defaultBlockState(),
                carried.stream().map(ItemStack::copy).toList(), 0, ""));
        if (out.refused()) {
            carried.forEach(s -> s.setCount(0));
            player.sendSystemMessage(Component.translatableWithFallback("ringbearer_api.echo.left_behind",
                    "The echoes you held stay in their own time.").withStyle(ChatFormatting.GRAY));
            return 0;
        }
        long fadesAt = server.overworld().getGameTime() + Math.max(1, Paradox.settings().echoes().fade());
        for (ItemStack s : carried) {
            s.set(ApiComponents.ECHO.get(), new Echo(s.get(ApiComponents.ECHO.get()).past(), fadesAt));
        }
        player.sendSystemMessage(Component.translatableWithFallback("ringbearer_api.echo.carried",
                "You carry echoes out of their time; they will fade.").withStyle(ChatFormatting.DARK_PURPLE));
        return carried.size();
    }

    /** Whether a stack is an echo whose time ran out. */
    public static boolean faded(ItemStack stack, long now) {
        return echo(stack).filter(e -> e.carried() && now >= e.fadesAt()).isPresent();
    }

    /** Removes faded echoes from a container; gives how many stacks went. */
    public static int fade(Container c, long now) {
        int n = 0;
        for (int i = 0; i < c.getContainerSize(); i++) {
            if (faded(c.getItem(i), now)) {
                c.setItem(i, ItemStack.EMPTY);
                n++;
            }
        }
        return n;
    }

    private static void fadeHeld(MinecraftServer server) {
        long now = server.overworld().getGameTime();
        long fade = Math.max(1, Paradox.settings().echoes().fade());
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            boolean inPast = Providers.pastOf(p).isPresent();
            var inv = p.getInventory();
            for (int i = 0; i < inv.getContainerSize(); i++) {
                ItemStack s = inv.getItem(i);
                Optional<Echo> echo = echo(s);
                if (echo.isPresent() && !echo.get().carried() && !inPast) {
                    // out of the past by a way that didn't carry it (death, a log-in): it fades all the same
                    s.set(ApiComponents.ECHO.get(), new Echo(echo.get().past(), now + fade));
                }
            }
            if (fade(inv, now) + fade(p.getEnderChestInventory(), now) > 0) {
                p.displayClientMessage(Component.translatableWithFallback("ringbearer_api.echo.faded",
                        "An echo fades away.").withStyle(ChatFormatting.GRAY), true);
            }
            if (faded(p.containerMenu.getCarried(), now)) {
                p.containerMenu.setCarried(ItemStack.EMPTY);
            }
        }
    }

    private static void tooltip(ItemTooltipEvent e) {
        Optional<Echo> echo = echo(e.getItemStack());
        if (echo.isEmpty()) {
            return;
        }
        e.getToolTip().add(Component.translatableWithFallback("ringbearer_api.echo.tooltip", "Echo of another time")
                .withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.ITALIC));
        if (echo.get().carried() && e.getEntity() != null) {
            long left = Math.max(0, echo.get().fadesAt() - e.getEntity().level().getGameTime());
            e.getToolTip().add(Component.translatableWithFallback("ringbearer_api.echo.fades_in", "Fades in %s s",
                    (left + 19) / 20).withStyle(ChatFormatting.GRAY));
        } else {
            e.getToolTip().add(Component.translatableWithFallback("ringbearer_api.echo.in_past",
                    "Fades once carried out of its time").withStyle(ChatFormatting.GRAY));
        }
    }
}
