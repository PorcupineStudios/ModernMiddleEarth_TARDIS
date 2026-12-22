package com.porcupinestudios.stormlight.entity.spren;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/**
 * A player speaks to an intelligent spren (right click), on the server, on the game bus. Cancel it to answer in place of
 * the spren's idle words, for example with {@link RadiantSpren#speak}: bonds and oaths hook in here.
 */
public class SprenInteractEvent extends PlayerEvent implements ICancellableEvent {
    private final RadiantSpren spren;

    public SprenInteractEvent(ServerPlayer player, RadiantSpren spren) {
        super(player);
        this.spren = spren;
    }

    public RadiantSpren spren() {
        return spren;
    }

    public ServerPlayer serverPlayer() {
        return (ServerPlayer) getEntity();
    }
}
