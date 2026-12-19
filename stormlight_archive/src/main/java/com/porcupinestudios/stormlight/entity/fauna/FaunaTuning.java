package com.porcupinestudios.stormlight.entity.fauna;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.porcupinestudios.stormlight.StormlightArchive;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;

/**
 * How the fauna behave: {@code data/stormlight_archive/fauna/<creature>.json} (written by the export), reloaded with
 * {@code /reload} (KubeJS and datapacks can retune a pack's axehounds live). Attributes stay in
 * {@code creature/<name>.json} ({@code CreatureStats}), fixed at startup as the game requires. Every number has a
 * default here, so a missing file or key never breaks a creature.
 */
public final class FaunaTuning {
    private static volatile Map<String, JsonObject> files = Map.of();

    private final String creature;

    private FaunaTuning(String creature) {
        this.creature = creature;
    }

    public static FaunaTuning of(String creature) {
        return new FaunaTuning(creature);
    }

    /** A number from the creature's file, or {@code fallback}. */
    public double num(String key, double fallback) {
        JsonObject o = files.get(creature);
        JsonElement e = o == null ? null : o.get(key);
        return e != null && e.isJsonPrimitive() && e.getAsJsonPrimitive().isNumber() ? e.getAsDouble() : fallback;
    }

    /**
     * A point (three numbers) from the file's {@code points} table: model pixels, absolute at rest, as the rig's
     * {@code bonePoint} takes them (a claw's tip, the jaws), written by {@code tools/fauna.py}; or {@code fallback}.
     */
    public float[] point(String key, float... fallback) {
        JsonObject o = files.get(creature);
        JsonElement pts = o == null ? null : o.get("points");
        if (pts == null || !pts.isJsonObject() || !pts.getAsJsonObject().has(key)) {
            return fallback;
        }
        var a = pts.getAsJsonObject().getAsJsonArray(key);
        return new float[] {a.get(0).getAsFloat(), a.get(1).getAsFloat(), a.get(2).getAsFloat()};
    }

    /** A list from the creature's file (a table of size classes), or null. */
    @javax.annotation.Nullable
    public com.google.gson.JsonArray array(String key) {
        JsonObject o = files.get(creature);
        JsonElement e = o == null ? null : o.get(key);
        return e != null && e.isJsonArray() ? e.getAsJsonArray() : null;
    }

    public int ticks(String key, int fallback) {
        return (int) Math.round(num(key, fallback));
    }

    static final class Loader extends SimpleJsonResourceReloadListener {
        Loader() {
            super(new com.google.gson.Gson(), "fauna");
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
