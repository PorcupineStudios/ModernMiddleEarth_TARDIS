package com.porcupinestudios.ringbearer.api.client.map;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/**
 * Something drawn over the map: place names, waypoints, a mod's overlay (Roshar's Shattered Plains), later roads,
 * borders, colonies and weather. Layers draw in {@link #order} over the painted map and the explored tiles, and a
 * player turns them on and off in the legend. A server can hide a layer from a player ({@code map/MapAccess}): give
 * the layer the same id. Register with {@link MapLayers#register}.
 */
public interface MapLayer {
    ResourceLocation id();

    Component name();

    /** Lower draws first. Built-ins: labels 100, waypoints 200, deaths 210, player 1000. */
    int order();

    default boolean shownByDefault() {
        return true;
    }

    /** Whether this layer has anything for the map shown (Roshar's plains only on Roshar's map). */
    default boolean appliesTo(MapContext ctx) {
        return true;
    }

    void draw(MapContext ctx);

    /** A line for the hover text at a block, if this layer has something there. */
    default java.util.Optional<Component> hover(MapContext ctx, double blockX, double blockZ) {
        return java.util.Optional.empty();
    }
}
