package com.porcupinestudios.ringbearer.api.client.map;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;

/** The map's layers, and which the player has turned off this session. */
public final class MapLayers {
    private static final List<MapLayer> LAYERS = new ArrayList<>();
    private static final Map<ResourceLocation, Boolean> SHOWN = new HashMap<>();

    private MapLayers() {}

    public static synchronized void register(MapLayer layer) {
        LAYERS.removeIf(l -> l.id().equals(layer.id()));
        LAYERS.add(layer);
        LAYERS.sort(Comparator.comparingInt(MapLayer::order));
    }

    public static synchronized List<MapLayer> all() {
        return List.copyOf(LAYERS);
    }

    public static boolean shown(MapLayer layer) {
        return SHOWN.getOrDefault(layer.id(), layer.shownByDefault());
    }

    public static void toggle(MapLayer layer) {
        SHOWN.put(layer.id(), !shown(layer));
    }
}
