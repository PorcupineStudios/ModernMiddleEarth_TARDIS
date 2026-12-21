package com.porcupinestudios.ringbearer.api.client.map;

import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;
import com.porcupinestudios.ringbearer.api.RingBearerApi;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.level.Level;

/**
 * The star systems and planet globes the map knows: from code (a mod that works them out, like the TARDIS mod from its
 * flyable systems; registered again whenever its data changes) and from client resources
 * ({@code assets/<ns>/map_systems/*.json}). A system from code replaces a resource one with the same id.
 */
public final class MapSystems extends SimpleJsonResourceReloadListener {
    public static final MapSystems INSTANCE = new MapSystems();

    private static final Map<ResourceLocation, MapSystem> FROM_CODE = new LinkedHashMap<>();
    private static volatile Map<ResourceLocation, MapSystem> fromFiles = Map.of();
    private static final Map<ResourceKey<Level>, Supplier<MapGlobe>> GLOBES = new LinkedHashMap<>();

    private MapSystems() {
        super(new com.google.gson.Gson(), "map_systems");
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller profiler) {
        Map<ResourceLocation, MapSystem> out = new LinkedHashMap<>();
        files.forEach((id, j) -> MapSystem.FILE.parse(JsonOps.INSTANCE, j)
                .resultOrPartial(e -> RingBearerApi.LOG.warn("Map system {}: {}", id, e))
                .ifPresent(s -> out.put(id, s.withId(id))));
        fromFiles = Map.copyOf(out);
    }

    public static synchronized void register(MapSystem system) {
        FROM_CODE.put(system.id(), system);
    }

    public static synchronized void unregister(ResourceLocation id) {
        FROM_CODE.remove(id);
    }

    public static synchronized List<MapSystem> all() {
        Map<ResourceLocation, MapSystem> m = new LinkedHashMap<>(fromFiles);
        m.putAll(FROM_CODE);
        return new ArrayList<>(m.values());
    }

    public static Optional<MapSystem> byId(ResourceLocation id) {
        return all().stream().filter(s -> s.id().equals(id)).findFirst();
    }

    /** The system a dimension is a body of (or is, for a space dimension), if any. */
    public static Optional<MapSystem> of(ResourceKey<Level> dimension) {
        for (MapSystem s : all()) {
            if (s.bodyOf(dimension).isPresent() || s.space().filter(dimension::equals).isPresent()) {
                return Optional.of(s);
            }
        }
        return Optional.empty();
    }

    /** Says a dimension is a planet with this surface (asked each time, so a picture that arrives later shows). */
    public static synchronized void globe(ResourceKey<Level> dimension, Supplier<MapGlobe> globe) {
        GLOBES.put(dimension, globe);
    }

    public static synchronized void removeGlobe(ResourceKey<Level> dimension) {
        GLOBES.remove(dimension);
    }

    public static synchronized Optional<MapGlobe> globeOf(ResourceKey<Level> dimension) {
        Supplier<MapGlobe> g = GLOBES.get(dimension);
        return g == null ? Optional.empty() : Optional.ofNullable(g.get());
    }
}
