package com.porcupinestudios.tardisrb.creature.kantrofarri.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.porcupinestudios.tardisrb.TardisRB;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

/**
 * Models written by {@code tardis/tools/kantrofarri.py} together with their textures, as {@code creature/<name>.json}
 * in this mod's assets. Everything hangs from a bone {@code all}, which the animation places.
 */
final class JsonModel {
    private JsonModel() {}

    static LayerDefinition read(String name) {
        String path = "/assets/" + TardisRB.MOD_ID + "/creature/" + name + ".json";
        JsonObject file;
        try (var in = JsonModel.class.getResourceAsStream(path)) {
            if (in == null) {
                throw new IllegalStateException("No model " + path);
            }
            file = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition all = mesh.getRoot().addOrReplaceChild("all", CubeListBuilder.create(), PartPose.ZERO);
        Map<String, PartDefinition> bones = new HashMap<>();
        for (JsonElement e : file.getAsJsonArray("bones")) {
            JsonObject b = e.getAsJsonObject();
            CubeListBuilder cubes = CubeListBuilder.create();
            for (JsonElement ce : b.getAsJsonArray("cubes")) {
                JsonObject c = ce.getAsJsonObject();
                float[] uv = floats(c, "uv");
                float[] from = floats(c, "from");
                float[] size = floats(c, "size");
                cubes.texOffs((int) uv[0], (int) uv[1]).addBox(from[0], from[1], from[2], size[0], size[1], size[2],
                        new CubeDeformation(c.get("grow").getAsFloat()));
            }
            float[] p = floats(b, "pivot");
            float[] r = floats(b, "rotation");
            PartDefinition parent = b.has("parent") ? bones.get(b.get("parent").getAsString()) : all;
            String id = b.get("name").getAsString();
            bones.put(id, parent.addOrReplaceChild(id, cubes, PartPose.offsetAndRotation(p[0], p[1], p[2], r[0], r[1],
                    r[2])));
        }
        int texture = file.get("texture").getAsInt();
        return LayerDefinition.create(mesh, texture, texture);
    }

    private static float[] floats(JsonObject o, String key) {
        JsonArray a = o.getAsJsonArray(key);
        float[] out = new float[a.size()];
        for (int i = 0; i < out.length; i++) {
            out[i] = a.get(i).getAsFloat();
        }
        return out;
    }
}
