package com.porcupinestudios.ringbearer.api.client.map;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import com.porcupinestudios.ringbearer.api.RingBearerApi;
import com.porcupinestudios.ringbearer.api.map.ink.InkStyle;
import com.porcupinestudios.ringbearer.api.map.ink.StyleMerge;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;

/**
 * The map's style packs, client resources {@code assets/<ns>/map_styles/<name>.json}, each laid over its
 * {@code "parent"} ({@link StyleMerge}). A resource pack adds or changes a style; F3+T reloads them. Which style
 * draws a dimension: the player's choice (client config {@code map.style}), else the world's
 * ({@link MapAtlas#style}), else {@link #DEFAULT}.
 */
public final class MapStyles extends SimpleJsonResourceReloadListener {
    public static final ResourceLocation DEFAULT = RingBearerApi.id("ink");
    public static final MapStyles INSTANCE = new MapStyles();

    private static volatile Map<ResourceLocation, InkStyle> styles = Map.of();
    private static volatile Map<ResourceLocation, JsonObject> json = Map.of();
    private static volatile int generation;

    private MapStyles() {
        super(new com.google.gson.Gson(), "map_styles");
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller profiler) {
        Map<ResourceLocation, JsonObject> raw = new LinkedHashMap<>();
        files.forEach((id, e) -> {
            if (e.isJsonObject()) {
                raw.put(id, e.getAsJsonObject());
            } else {
                RingBearerApi.LOG.warn("Map style {} is not a JSON object", id);
            }
        });
        List<String> problems = new ArrayList<>();
        Map<ResourceLocation, JsonObject> resolved = StyleMerge.resolve(raw, problems);
        Map<ResourceLocation, InkStyle> out = new LinkedHashMap<>();
        resolved.forEach((id, j) -> InkStyle.CODEC.parse(JsonOps.INSTANCE, j)
                .resultOrPartial(err -> RingBearerApi.LOG.warn("Map style {}: {}", id, err))
                .ifPresent(s -> out.put(id, s)));
        problems.forEach(p -> RingBearerApi.LOG.warn(p));
        MapBlockColors.clear(); // textures may have changed too
        styles = Map.copyOf(out);
        json = Map.copyOf(resolved);
        generation++;
        RingBearerApi.LOG.debug("Loaded {} map styles", out.size());
    }

    /** The style, or the default (or the built-in look if even that is missing). */
    public static InkStyle get(ResourceLocation id) {
        InkStyle s = styles.get(id);
        if (s == null) {
            s = styles.get(DEFAULT);
        }
        return s != null ? s : InkStyle.DEFAULT;
    }

    /** The style's resolved JSON, for markings' settings and names. */
    public static JsonObject json(ResourceLocation id) {
        JsonObject j = json.get(id);
        return j != null ? j : new JsonObject();
    }

    public static List<ResourceLocation> ids() {
        return List.copyOf(styles.keySet());
    }

    /** Raises on each reload: tiles drawn before are out of date. */
    public static int generation() {
        return generation;
    }

    /** The style that draws a dimension's map now. */
    public static ResourceLocation chosen(MapAtlas atlas) {
        String c = MapClientConfig.STYLE.get();
        if (!c.isEmpty()) {
            ResourceLocation id = ResourceLocation.tryParse(c);
            if (id != null && styles.containsKey(id)) {
                return id;
            }
        }
        return atlas.style();
    }
}
