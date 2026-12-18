package com.porcupinestudios.ringbearer.api.data;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.porcupinestudios.ringbearer.api.RingBearerApi;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;

/**
 * Loads one settings file that every mod may add to: {@code <folder>/<name>.json} in every namespace, merged into one
 * object, the API's own first and then the others by namespace. Objects merge key by key, lists are joined, and
 * anything else is replaced by the later file, so a mod adds its blocks to a list and a datapack can still change a
 * number. Works for server data ({@code AddReloadListenerEvent}) and client resources
 * ({@code RegisterClientReloadListenersEvent}) alike. Reloads with {@code /reload} or F3+T.
 */
public class MergedJsonLoader extends SimpleJsonResourceReloadListener {
    private static final Gson GSON = new Gson();

    private final String name;
    private final Consumer<JsonObject> sink;

    /**
     * @param folder the folder under {@code data/<ns>/} or {@code assets/<ns>/}, e.g. {@code ringbearer/exposure}
     * @param name the file's name without {@code .json}
     * @param sink gets the merged object after each reload (an empty object when no file exists)
     */
    public MergedJsonLoader(String folder, String name, Consumer<JsonObject> sink) {
        super(GSON, folder);
        this.name = name;
        this.sink = sink;
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager rm, ProfilerFiller profiler) {
        List<ResourceLocation> ids = new ArrayList<>();
        for (var e : files.entrySet()) {
            if (e.getKey().getPath().equals(name)) {
                if (e.getValue().isJsonObject()) {
                    ids.add(e.getKey());
                } else {
                    RingBearerApi.LOG.warn("Skipping {}: not a JSON object", e.getKey());
                }
            }
        }
        ids.sort(Comparator.comparing((ResourceLocation id) -> !id.getNamespace().equals(RingBearerApi.MOD_ID))
                .thenComparing(ResourceLocation::getNamespace));
        List<JsonObject> objs = new ArrayList<>();
        for (ResourceLocation id : ids) {
            objs.add(files.get(id).getAsJsonObject());
        }
        sink.accept(merge(objs));
    }

    /** Merges objects in order (see the class). The inputs are not changed. */
    public static JsonObject merge(List<JsonObject> files) {
        JsonObject out = new JsonObject();
        for (JsonObject f : files) {
            mergeInto(out, f);
        }
        return out;
    }

    private static void mergeInto(JsonObject into, JsonObject from) {
        for (var e : from.entrySet()) {
            JsonElement have = into.get(e.getKey());
            JsonElement add = e.getValue();
            if (have != null && have.isJsonObject() && add.isJsonObject()) {
                mergeInto(have.getAsJsonObject(), add.getAsJsonObject());
            } else if (have != null && have.isJsonArray() && add.isJsonArray()) {
                have.getAsJsonArray().addAll(add.getAsJsonArray().deepCopy());
            } else {
                into.add(e.getKey(), add.deepCopy());
            }
        }
    }
}
