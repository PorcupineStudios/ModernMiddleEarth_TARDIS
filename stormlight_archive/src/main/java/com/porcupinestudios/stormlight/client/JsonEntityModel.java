package com.porcupinestudios.stormlight.client;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.util.Mth;

/**
 * A creature's rig from a JSON file in the mod jar ({@code assets/stormlight_archive/models/entity/<name>.json}, written
 * by the creature's tool, e.g. {@code tools/chull.py}): bones with a parent, a pivot (relative to the parent's, in model
 * pixels, y down, -z forward) and a rotation in degrees, each with boxes (origin relative to the pivot, size, texture
 * offset, and "grow", how much bigger than its texture it is drawn). Parents come before their children. The bones become named model parts, so a model's animations find
 * them by name. Read when the game registers layer definitions (before resource packs load), so it is the jar's copy.
 */
public final class JsonEntityModel {
    private JsonEntityModel() {
    }

    public static LayerDefinition load(String name) {
        String path = "/assets/stormlight_archive/models/entity/" + name + ".json";
        JsonObject json;
        try (InputStream in = JsonEntityModel.class.getResourceAsStream(path)) {
            if (in == null) {
                throw new IllegalStateException("missing " + path);
            }
            json = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (java.io.IOException e) {
            throw new IllegalStateException("could not read " + path, e);
        }
        MeshDefinition mesh = new MeshDefinition();
        Map<String, PartDefinition> parts = new HashMap<>();
        for (JsonElement e : json.getAsJsonArray("bones")) {
            JsonObject b = e.getAsJsonObject();
            CubeListBuilder cubes = CubeListBuilder.create();
            for (JsonElement be : b.getAsJsonArray("boxes")) {
                JsonObject box = be.getAsJsonObject();
                float[] o = floats(box, "origin");
                float[] s = floats(box, "size");
                float[] uv = floats(box, "uv");
                cubes.texOffs((int) uv[0], (int) uv[1]).addBox(o[0], o[1], o[2], s[0], s[1], s[2],
                        new CubeDeformation(box.has("grow") ? box.get("grow").getAsFloat() : 0));
            }
            float[] p = floats(b, "pivot");
            float[] r = floats(b, "rotation");
            PartPose pose = PartPose.offsetAndRotation(p[0], p[1], p[2],
                    r[0] * Mth.DEG_TO_RAD, r[1] * Mth.DEG_TO_RAD, r[2] * Mth.DEG_TO_RAD);
            PartDefinition parent = b.get("parent").isJsonNull() ? mesh.getRoot() : parts.get(b.get("parent").getAsString());
            if (parent == null) {
                throw new IllegalStateException(path + ": bone " + b.get("name") + " comes before its parent");
            }
            String bone = b.get("name").getAsString();
            parts.put(bone, parent.addOrReplaceChild(bone, cubes, pose));
        }
        float[] t = floats(json, "texture");
        return LayerDefinition.create(mesh, (int) t[0], (int) t[1]);
    }

    private static float[] floats(JsonObject o, String key) {
        var a = o.getAsJsonArray(key);
        float[] out = new float[a.size()];
        for (int i = 0; i < out.length; i++) {
            out[i] = a.get(i).getAsFloat();
        }
        return out;
    }
}
