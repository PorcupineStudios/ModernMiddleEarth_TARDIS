package com.porcupinestudios.stormlight.entity.spren;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.porcupinestudios.stormlight.StormlightArchive;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;

/**
 * How the intelligent spren behave: {@code data/stormlight_archive/spren/common.json} for all of them and
 * {@code spren/<kind>.json} for names, voice and how many lines they have to say. Written by {@code tools/spren.py},
 * reloaded with {@code /reload}. Every value has a default, so a missing file or key breaks nothing.
 */
public final class SprenTuning {
    private static volatile Map<String, JsonObject> files = Map.of();

    private SprenTuning() {
    }

    private static JsonElement get(String file, String key) {
        JsonObject o = files.get(file);
        return o == null ? null : o.get(key);
    }

    /** A number for every kind ({@code common.json}). */
    public static double num(String key, double fallback) {
        return num("common", key, fallback);
    }

    static double num(String file, String key, double fallback) {
        JsonElement e = get(file, key);
        return e != null && e.isJsonPrimitive() && e.getAsJsonPrimitive().isNumber() ? e.getAsDouble() : fallback;
    }

    static String text(SprenKind kind, String key, String fallback) {
        JsonElement e = get(kind.id(), key);
        return e != null && e.isJsonPrimitive() ? e.getAsString() : fallback;
    }

    public static List<String> names(SprenKind kind) {
        List<String> out = new ArrayList<>();
        JsonElement e = get(kind.id(), "names");
        if (e != null && e.isJsonArray()) {
            e.getAsJsonArray().forEach(n -> out.add(n.getAsString()));
        }
        return out;
    }

    /** How many idle lines a kind has ({@code spren.stormlight_archive.<kind>.talk.<n>}, from 1). */
    public static int talkLines(SprenKind kind) {
        return (int) num(kind.id(), "talk_lines", 0);
    }

    static final class Loader extends SimpleJsonResourceReloadListener {
        Loader() {
            super(new com.google.gson.Gson(), "spren");
        }

        @Override
        protected void apply(Map<ResourceLocation, JsonElement> found, ResourceManager manager, ProfilerFiller profiler) {
            Map<String, JsonObject> out = new HashMap<>();
            found.forEach((id, e) -> {
                if (id.getNamespace().equals(StormlightArchive.MOD_ID) && e.isJsonObject()) {
                    out.put(id.getPath(), e.getAsJsonObject());
                }
            });
            files = Map.copyOf(out);
        }
    }
}
