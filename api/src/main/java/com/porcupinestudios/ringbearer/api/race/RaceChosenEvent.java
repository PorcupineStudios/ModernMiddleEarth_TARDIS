package com.porcupinestudios.ringbearer.api.race;

import java.util.Optional;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.Event;

/**
 * A player chose a race for themselves ({@link Races#choose}; not an operator's change, nor a disguise). Fired on the
 * game bus after the race is on them.
 */
public final class RaceChosenEvent extends Event {
    private final ServerPlayer player;
    private final ResourceLocation race;
    private final Optional<ResourceLocation> before;

    public RaceChosenEvent(ServerPlayer player, ResourceLocation race, Optional<ResourceLocation> before) {
        this.player = player;
        this.race = race;
        this.before = before;
    }

    public ServerPlayer player() {
        return player;
    }

    public ResourceLocation race() {
        return race;
    }

    /** Whether this is their first race (starting gifts, homes). */
    public boolean first() {
        return before.isEmpty();
    }

    public Optional<ResourceLocation> before() {
        return before;
    }
}
