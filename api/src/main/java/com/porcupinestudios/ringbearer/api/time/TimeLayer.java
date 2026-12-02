package com.porcupinestudios.ringbearer.api.time;

import java.util.Optional;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

/**
 * One kind of state that is different at another moment, and what a time traveller gets of it: the sky's time of day,
 * the weather, alignment, the map's borders... Register one with {@code RegisterProvidersEvent.timeLayer}; the
 * time machine (or anything else that moves a player in time) calls {@link TimeLayers#shift}, and every layer does
 * its part. How to write one: {@code api/docs/time-layers.md}.
 *
 * <p>Rules: work the moment's state out from the seed, the {@link Chronology} and the history log's deltas rather than
 * storing snapshots; keep what you must keep per player small and in a saved file of your own (a crash or logout in a
 * past must not lose it); never throw (a failing layer is logged and skipped, the others still run).
 */
public interface TimeLayer {
    /** Runs first: the clock and anything that only needs the date. */
    int ORDER_CLOCK = 0;
    /** The world round the player: weather, borders, sky. */
    int ORDER_WORLD = 100;
    /** The player's own state: alignment, reputation, quests. */
    int ORDER_PLAYER = 200;

    /** A unique id, for logs and {@code /tardis time where}. */
    ResourceLocation id();

    /** Lower runs first ({@link #ORDER_CLOCK}, {@link #ORDER_WORLD}, {@link #ORDER_PLAYER}). */
    default int order() {
        return ORDER_WORLD;
    }

    /** A player moved from one moment to another (see {@link TimeShift}). */
    default void shift(TimeShift shift) {}

    /**
     * A player who is still in another moment logged back in or changed dimension: send their client whatever it lost
     * (it was given the present's state).
     */
    default void rejoin(ServerPlayer player, long moment) {}

    /** Once a second for each player in another moment (their moment moves on as the present does). */
    default void tick(ServerPlayer player, long moment) {}

    /** One line about this layer at a moment, for {@code /tardis time where} and screens; empty to say nothing. */
    default Optional<Component> describe(MinecraftServer server, long moment, @Nullable ServerPlayer player) {
        return Optional.empty();
    }
}
