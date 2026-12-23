package com.porcupinestudios.stormlight.radiant;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.Event;

/** Posted on the game bus, on the server, after a bond changed: for the spren, sounds, stories. */
public final class RadiantEvent extends Event {
    /** COURTED: a spren takes an interest. STRAINED: a lapse. MENDED: amends accepted. BETRAYED: the spren died. */
    public enum Kind { COURTED, BONDED, SWORN, STRAINED, MENDED, BETRAYED }

    private final ServerPlayer player;
    private final Kind kind;
    private final ResourceLocation order;
    private final ResourceLocation spren;

    RadiantEvent(ServerPlayer player, Kind kind, ResourceLocation order, ResourceLocation spren) {
        this.player = player;
        this.kind = kind;
        this.order = order;
        this.spren = spren;
    }

    public ServerPlayer player() {
        return player;
    }

    public Kind kind() {
        return kind;
    }

    public ResourceLocation order() {
        return order;
    }

    /** The kind of spren it is about. */
    public ResourceLocation spren() {
        return spren;
    }
}
