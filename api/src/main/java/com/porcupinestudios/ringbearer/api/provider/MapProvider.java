package com.porcupinestudios.ringbearer.api.provider;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

/**
 * A world map the shared map key (M, {@code client/MapKey}) can open. The key asks the server, which opens the map of
 * the place the player is in: the first provider that says {@link Fit#HERE}, else the first that says
 * {@link Fit#ANYWHERE}, else none (the player is told there is no map of this place). The LOTR port's Middle-earth
 * map says HERE in Middle-earth and ANYWHERE elsewhere (as LOTR's map always opened); the Stormlight Archive's says
 * HERE on Roshar and in Shadesmar. A mod adding a world adds a provider in {@link RegisterProvidersEvent#map}; its
 * {@link #open} sends whatever its own map screen needs (its own packet), so the API knows nothing of any screen.
 * Asked on the server only.
 */
public interface MapProvider {
    /** How well a map fits where a player is. */
    enum Fit {
        /** The player is in this map's world: open this one. */
        HERE,
        /** Not this map's world, but this map may open anywhere when no map fits better. */
        ANYWHERE,
        /** Not for this place. */
        NONE
    }

    /** A name for the map, for logs and {@code /ringbearer_map}-style tools ({@code lotr_port:middle_earth}). */
    ResourceLocation id();

    Fit fit(ServerPlayer player);

    /** Opens the map for the player: sends the client what its screen needs. */
    void open(ServerPlayer player);
}
