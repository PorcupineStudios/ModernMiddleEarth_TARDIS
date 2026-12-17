package com.porcupinestudios.ringbearer.api.client.quality;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.porcupinestudios.ringbearer.api.RingBearerApi;
import java.io.Reader;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;

/**
 * The quality presets and the hardware rules for "Recommended", read from client resources so resource packs (and
 * KubeJS assets) can change them and F3+T reloads them:
 * <ul>
 * <li>{@code assets/<ns>/quality/presets/<file>.json}: {@code {"id": "high", "order": 3, "settings": [...]}}. Files of
 * every namespace with the same id are merged (their settings lists joined), so each mod ships the settings of its own
 * config next to the API's; a resource pack replaces one file by shipping the same path.</li>
 * <li>{@code assets/ringbearer_api/quality/detection.json}: the rules {@link Recommender} reads.</li>
 * </ul>
 * How to write them: {@code api/docs/quality-presets.md}.
 */
public final class QualityPresets extends SimplePreparableReloadListener<QualityPresets.Loaded> {
    public record Preset(String id, int order, List<JsonObject> settings) {}

    public record Loaded(List<Preset> presets, JsonObject detection) {}

    private static volatile Loaded loaded = new Loaded(List.of(), new JsonObject());

    public static List<Preset> presets() {
        return loaded.presets();
    }

    public static Preset get(String id) {
        for (Preset p : loaded.presets()) {
            if (p.id().equals(id)) {
                return p;
            }
        }
        return null;
    }

    public static JsonObject detection() {
        return loaded.detection();
    }

    @Override
    protected Loaded prepare(ResourceManager manager, ProfilerFiller profiler) {
        List<Map.Entry<ResourceLocation, JsonObject>> files = new ArrayList<>();
        for (Map.Entry<ResourceLocation, Resource> e : manager.listResources("quality/presets",
                rl -> rl.getPath().endsWith(".json")).entrySet()) {
            JsonObject json = read(e.getKey(), e.getValue());
            if (json != null) {
                files.add(Map.entry(e.getKey(), json));
            }
        }
        JsonObject detection = manager.getResource(ResourceLocation.fromNamespaceAndPath(RingBearerApi.MOD_ID,
                "quality/detection.json")).map(r -> read(null, r)).orElse(null);
        return new Loaded(merge(files), detection == null ? new JsonObject() : detection);
    }

    @Override
    protected void apply(Loaded result, ResourceManager manager, ProfilerFiller profiler) {
        loaded = result;
        RingBearerApi.LOG.info("[quality] {} presets loaded: {}", result.presets().size(),
                result.presets().stream().map(p -> p.id() + " (" + p.settings().size() + " settings)").toList());
    }

    private static JsonObject read(ResourceLocation id, Resource resource) {
        try (Reader r = resource.openAsReader()) {
            JsonElement json = JsonParser.parseReader(r);
            return json.isJsonObject() ? json.getAsJsonObject() : null;
        } catch (Exception e) {
            RingBearerApi.LOG.warn("[quality] could not read {}: {}", id, e.toString());
            return null;
        }
    }

    /**
     * Joins preset files by id: the API's own files first (they give the order), then the other namespaces in name
     * order. A preset with no order in any file goes last.
     */
    static List<Preset> merge(List<Map.Entry<ResourceLocation, JsonObject>> files) {
        List<Map.Entry<ResourceLocation, JsonObject>> sorted = new ArrayList<>(files);
        sorted.sort(Comparator.comparing((Map.Entry<ResourceLocation, JsonObject> e) ->
                        !e.getKey().getNamespace().equals(RingBearerApi.MOD_ID))
                .thenComparing(e -> e.getKey().toString()));
        Map<String, Integer> order = new LinkedHashMap<>();
        Map<String, List<JsonObject>> settings = new LinkedHashMap<>();
        for (Map.Entry<ResourceLocation, JsonObject> e : sorted) {
            JsonObject json = e.getValue();
            if (!json.has("id")) {
                RingBearerApi.LOG.warn("[quality] {} has no id", e.getKey());
                continue;
            }
            String id = json.get("id").getAsString();
            if (json.has("order")) {
                order.putIfAbsent(id, json.get("order").getAsInt());
            }
            List<JsonObject> list = settings.computeIfAbsent(id, k -> new ArrayList<>());
            if (json.has("settings")) {
                for (JsonElement s : json.getAsJsonArray("settings")) {
                    if (s.isJsonObject()) {
                        list.add(s.getAsJsonObject());
                    }
                }
            }
        }
        List<Preset> out = new ArrayList<>();
        settings.forEach((id, list) -> out.add(new Preset(id, order.getOrDefault(id, Integer.MAX_VALUE),
                List.copyOf(list))));
        out.sort(Comparator.comparingInt(Preset::order));
        return List.copyOf(out);
    }
}
