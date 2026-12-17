package com.porcupinestudios.ringbearer.api.map.ink;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;

/**
 * Style inheritance: a style's JSON is laid over its {@code "parent"}'s, object by object (a child names only what it
 * changes; a value that isn't an object replaces the parent's whole). Pure, so tests need no game.
 */
public final class StyleMerge {
    private StyleMerge() {}

    /** The parent's JSON with the child's laid over it (neither is changed). */
    public static JsonObject over(JsonObject parent, JsonObject child) {
        JsonObject out = parent.deepCopy();
        for (Map.Entry<String, JsonElement> e : child.entrySet()) {
            if (e.getKey().equals("parent")) {
                continue;
            }
            JsonElement p = out.get(e.getKey());
            if (p != null && p.isJsonObject() && e.getValue().isJsonObject()) {
                out.add(e.getKey(), over(p.getAsJsonObject(), e.getValue().getAsJsonObject()));
            } else {
                out.add(e.getKey(), e.getValue().deepCopy());
            }
        }
        out.remove("parent");
        return out;
    }

    /**
     * Every style resolved through its parents. A missing parent or a loop is reported in {@code problems} and that
     * style is left out.
     */
    public static Map<ResourceLocation, JsonObject> resolve(Map<ResourceLocation, JsonObject> raw, List<String> problems) {
        Map<ResourceLocation, JsonObject> done = new LinkedHashMap<>();
        for (ResourceLocation id : raw.keySet()) {
            resolve(id, raw, done, new ArrayList<>(), problems);
        }
        return done;
    }

    private static JsonObject resolve(ResourceLocation id, Map<ResourceLocation, JsonObject> raw,
            Map<ResourceLocation, JsonObject> done, List<ResourceLocation> chain, List<String> problems) {
        if (done.containsKey(id)) {
            return done.get(id);
        }
        JsonObject j = raw.get(id);
        if (j == null) {
            problems.add("Map style " + chain.get(chain.size() - 1) + " has a missing parent " + id);
            return null;
        }
        if (chain.contains(id)) {
            problems.add("Map styles inherit in a loop: " + chain);
            return null;
        }
        chain.add(id);
        JsonObject result = j;
        if (j.has("parent")) {
            ResourceLocation pid = ResourceLocation.tryParse(j.get("parent").getAsString());
            JsonObject parent = pid == null ? null : resolve(pid, raw, done, chain, problems);
            if (parent == null) {
                chain.remove(chain.size() - 1);
                return null;
            }
            result = over(parent, j);
        }
        chain.remove(chain.size() - 1);
        done.put(id, result);
        return result;
    }
}
