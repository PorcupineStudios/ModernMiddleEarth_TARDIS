package com.porcupinestudios.stormlight.surge;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.porcupinestudios.stormlight.StormlightArchive;
import java.util.HashMap;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;

/**
 * The Surges' numbers, {@code data/stormlight_archive/surge/*.json}, reloaded with {@code /reload}. A Surge's file is
 * layers, each replacing keys of the one before: {@code base}, {@code ideals} (every Ideal up to the Radiant's),
 * {@code orders.<order>.set}, {@code orders.<order>.ideals}, and {@code lesser} for a squire. An order's tier is only
 * ever such a layer. {@code grip.json} and {@code soulcasting/} are tables ({@link #file}, {@link #match}).
 */
public final class SurgeData extends SimpleJsonResourceReloadListener {
    private static volatile Map<String, JsonObject> files = Map.of();
    private static final Map<String, SurgeTier> TIERS = new ConcurrentHashMap<>();
    /** Goes up on each reload, so loadouts sent to clients are sent again. */
    private static volatile int generation;

    SurgeData() {
        super(new Gson(), "surge");
    }

    public static int generation() {
        return generation;
    }

    /** A table under {@code surge/} by its path without {@code .json}; empty if it is missing. */
    public static JsonObject file(String path) {
        return files.getOrDefault(path, new JsonObject());
    }

    /** The Surge with this Radiant's layers over it. */
    public static SurgeTier tier(Surge surge, SurgeUser.Access access) {
        String order = orderKey(access.order());
        return TIERS.computeIfAbsent(surge.key + '/' + order + '/' + access.ideal() + '/' + access.lesser(), k -> {
            JsonObject f = file(surge.key);
            SurgeTier t = SurgeTier.EMPTY.with(object(f, "base"));
            t = ideals(t, f, access.ideal());
            JsonObject own = object(object(f, "orders"), order);
            t = ideals(t.with(object(own, "set")), own, access.ideal());
            return access.lesser() ? t.with(object(f, "lesser")) : t;
        });
    }

    /** The order's name in the data: its id's path, in the singular ({@code windrunner}). */
    static String orderKey(ResourceLocation order) {
        String p = order.getPath();
        return p.endsWith("s") ? p.substring(0, p.length() - 1) : p;
    }

    private static SurgeTier ideals(SurgeTier t, JsonObject from, int ideal) {
        TreeMap<Integer, JsonObject> steps = new TreeMap<>();
        for (Map.Entry<String, JsonElement> e : object(from, "ideals").entrySet()) {
            steps.put(Integer.parseInt(e.getKey()), e.getValue().getAsJsonObject());
        }
        for (JsonObject step : steps.headMap(ideal, true).values()) {
            t = t.with(step);
        }
        return t;
    }

    static JsonObject object(JsonObject o, String key) {
        return o.get(key) instanceof JsonObject c ? c : new JsonObject();
    }

    /** The first entry of a table whose key (an id, or {@code #tag}) {@code is} says fits, or null. */
    static JsonElement match(JsonObject table, Predicate<ResourceLocation> id, Predicate<ResourceLocation> tag) {
        for (Map.Entry<String, JsonElement> e : table.entrySet()) {
            String k = e.getKey();
            if (k.startsWith("#") ? tag.test(ResourceLocation.parse(k.substring(1))) : id.test(ResourceLocation.parse(k))) {
                return e.getValue();
            }
        }
        return null;
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> found, ResourceManager manager, ProfilerFiller profiler) {
        Map<String, JsonObject> read = new HashMap<>();
        found.forEach((id, e) -> {
            if (id.getNamespace().equals(StormlightArchive.MOD_ID) && e.isJsonObject()) {
                read.put(id.getPath(), e.getAsJsonObject());
            }
        });
        files = Map.copyOf(read);
        TIERS.clear();
        generation++;
    }
}
