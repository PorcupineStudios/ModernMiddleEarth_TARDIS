package com.porcupinestudios.ringbearer.api.client.map;

import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;
import com.porcupinestudios.ringbearer.api.RingBearerApi;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;

/**
 * The galaxies the map knows: from code and from client resources ({@code assets/<ns>/map_galaxies/*.json}). A galaxy
 * from code replaces a resource one with the same id.
 */
public final class MapGalaxies extends SimpleJsonResourceReloadListener {
    public static final MapGalaxies INSTANCE = new MapGalaxies();

    private static final Map<ResourceLocation, MapGalaxy> FROM_CODE = new LinkedHashMap<>();
    private static volatile Map<ResourceLocation, MapGalaxy> fromFiles = Map.of();

    private MapGalaxies() {
        super(new com.google.gson.Gson(), "map_galaxies");
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller profiler) {
        Map<ResourceLocation, MapGalaxy> out = new LinkedHashMap<>();
        files.forEach((id, j) -> MapGalaxy.FILE.parse(JsonOps.INSTANCE, j)
                .resultOrPartial(e -> RingBearerApi.LOG.warn("Map galaxy {}: {}", id, e))
                .ifPresent(g -> out.put(id, g.withId(id))));
        fromFiles = Map.copyOf(out);
    }

    public static synchronized void register(MapGalaxy galaxy) {
        FROM_CODE.put(galaxy.id(), galaxy);
    }

    public static synchronized void unregister(ResourceLocation id) {
        FROM_CODE.remove(id);
    }

    public static synchronized List<MapGalaxy> all() {
        Map<ResourceLocation, MapGalaxy> m = new LinkedHashMap<>(fromFiles);
        m.putAll(FROM_CODE);
        return new ArrayList<>(m.values());
    }

    /** The galaxy a system is charted in, if any. */
    public static Optional<MapGalaxy> of(ResourceLocation system) {
        for (MapGalaxy g : all()) {
            if (g.starOf(system).isPresent()) {
                return Optional.of(g);
            }
        }
        return Optional.empty();
    }
}
