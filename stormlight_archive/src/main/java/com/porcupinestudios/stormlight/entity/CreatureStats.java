package com.porcupinestudios.stormlight.entity;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.porcupinestudios.stormlight.StormlightArchive;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

/**
 * A creature's numbers, from {@code data/stormlight_archive/creature/<name>.json} in the mod jar (written by
 * {@code tools/export_mod_data.py}). Read once at startup: attributes are fixed when the game registers them, so these
 * don't change on {@code /reload}. What the creature eats is a tag ({@code stormlight_archive:chull_food}), which does.
 */
public final class CreatureStats {
    private final JsonObject json;

    private CreatureStats(JsonObject json) {
        this.json = json;
    }

    public static CreatureStats load(String name) {
        String path = "/data/" + StormlightArchive.MOD_ID + "/creature/" + name + ".json";
        try (InputStream in = CreatureStats.class.getResourceAsStream(path)) {
            if (in == null) {
                throw new IllegalStateException("missing " + path);
            }
            return new CreatureStats(JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8))
                    .getAsJsonObject());
        } catch (java.io.IOException e) {
            throw new IllegalStateException("could not read " + path, e);
        }
    }

    /** The whole file, for nested tables (a chull's growth stages). */
    public JsonObject json() {
        return json;
    }

    public double get(String key) {
        return json.get(key).getAsDouble();
    }
}
