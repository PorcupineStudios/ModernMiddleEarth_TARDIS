package com.porcupinestudios.ringbearer.api.time;

import com.porcupinestudios.ringbearer.api.RingBearerApi;
import com.porcupinestudios.ringbearer.api.history.TimeShiftEvent;
import com.porcupinestudios.ringbearer.api.provider.Providers;
import java.util.ArrayList;
import java.util.List;
import java.util.OptionalLong;
import java.util.function.Consumer;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;

/**
 * Runs the {@link TimeLayer}s. A time machine (the TARDIS, or anything else that moves players in time) keeps who is
 * where through its {@code TimeProvider} and calls {@link #shift} whenever a player's moment changes; this does the
 * rest: every layer in order, then {@link TimeShiftEvent} for listeners that aren't layers. It also keeps travellers
 * up to date: their layers tick once a second, and rejoin on login, respawn and dimension change.
 */
public final class TimeLayers {
    private TimeLayers() {}

    /** The layers the API brings itself (added to the registered ones by {@link Providers}). */
    public static List<TimeLayer> builtIn() {
        return List.of(PlayerClock.INSTANCE, com.porcupinestudios.ringbearer.api.age.AgeLayer.INSTANCE);
    }

    public static void register(IEventBus gameBus) {
        gameBus.addListener((ServerTickEvent.Post e) -> {
            if (e.getServer().getTickCount() % 20 == 0) {
                for (ServerPlayer p : e.getServer().getPlayerList().getPlayers()) {
                    OptionalLong t = Providers.timeOf(p);
                    if (t.isPresent()) {
                        each(l -> l.tick(p, t.getAsLong()));
                    }
                }
            }
        });
        gameBus.addListener((PlayerEvent.PlayerLoggedInEvent e) -> rejoin(e.getEntity()));
        gameBus.addListener((PlayerEvent.PlayerChangedDimensionEvent e) -> rejoin(e.getEntity()));
        gameBus.addListener((PlayerEvent.PlayerRespawnEvent e) -> rejoin(e.getEntity()));
    }

    /**
     * A player's moment changed from {@code from} to {@code to} (empty = the present). Call it after the time machine
     * has recorded the change, so {@code Providers.timeOf} already answers {@code to}.
     */
    public static void shift(ServerPlayer player, OptionalLong from, OptionalLong to) {
        TimeShift shift = new TimeShift(player, from, to, player.server.overworld().getGameTime());
        each(l -> l.shift(shift));
        NeoForge.EVENT_BUS.post(new TimeShiftEvent(player, to));
    }

    /** Every layer's line about a moment. */
    public static List<Component> describe(MinecraftServer server, long moment, @Nullable ServerPlayer player) {
        List<Component> out = new ArrayList<>();
        each(l -> l.describe(server, moment, player).ifPresent(out::add));
        return out;
    }

    private static void rejoin(net.minecraft.world.entity.player.Player player) {
        if (player instanceof ServerPlayer p) {
            OptionalLong t = Providers.timeOf(p);
            if (t.isPresent()) {
                each(l -> l.rejoin(p, t.getAsLong()));
                NeoForge.EVENT_BUS.post(new TimeShiftEvent(p, t));
            }
        }
    }

    /** Runs something on every layer; one that throws is logged and the rest still run. */
    private static void each(Consumer<TimeLayer> action) {
        for (TimeLayer layer : Providers.timeLayers()) {
            try {
                action.accept(layer);
            } catch (RuntimeException e) {
                RingBearerApi.LOG.error("Time layer {} failed", layer.id(), e);
            }
        }
    }
}
