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

    /** Whether the player has this layer on (the map's options; kept in the client config). */
    public static boolean shown(MapLayer layer) {
        Boolean s = SHOWN.get(layer.id());
        if (s == null) {
            String id = layer.id().toString();
            s = layer.shownByDefault() ? !MapClientConfig.LAYERS_OFF.get().contains(id)
                    : MapClientConfig.LAYERS_ON.get().contains(id);
            SHOWN.put(layer.id(), s);
        }
        return s;
    }

    public static void set(MapLayer layer, boolean on) {
        SHOWN.put(layer.id(), on);
        String id = layer.id().toString();
        java.util.List<String> off = new ArrayList<>(MapClientConfig.LAYERS_OFF.get());
        java.util.List<String> onList = new ArrayList<>(MapClientConfig.LAYERS_ON.get());
        off.remove(id);
        onList.remove(id);
        if (on != layer.shownByDefault()) {
            (on ? onList : off).add(id);
        }
        MapClientConfig.LAYERS_OFF.set(off);
        MapClientConfig.LAYERS_ON.set(onList);
        MapClientConfig.SPEC.save();
    }

    public static void toggle(MapLayer layer) {
        set(layer, !shown(layer));
    }
}
