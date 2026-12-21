package com.porcupinestudios.ringbearer.api.client.map;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

/** The painted maps by dimension. Register from a client entry point. */
public final class MapAtlases {
    private static final Map<ResourceKey<Level>, MapAtlas> ATLASES = new LinkedHashMap<>();

    private MapAtlases() {}

    public static synchronized void register(MapAtlas atlas) {
        ATLASES.put(atlas.dimension(), atlas);
    }

    /** The dimension's painted map, or plain paper. */
    public static synchronized MapAtlas of(ResourceKey<Level> dimension) {
        MapAtlas a = ATLASES.get(dimension);
        return a != null ? a : plain(dimension);
    }

    public static synchronized Collection<MapAtlas> all() {
        return java.util.List.copyOf(ATLASES.values());
    }

    public static MapAtlas plain(ResourceKey<Level> dimension) {
        return new MapAtlas() {
            @Override
            public ResourceKey<Level> dimension() {
                return dimension;
            }

            @Override
            public Component title() {
                String key = "dimension." + dimension.location().getNamespace() + "." + dimension.location().getPath();
                return Component.translatableWithFallback(key, dimension.location().getPath().replace('_', ' '));
            }
        };
    }
}
