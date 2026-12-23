package com.porcupinestudios.tardisrb.creature.sontaran.client;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.util.Mth;

/** Reads the bones {@code tardis/tools/sontaran.py} writes. From the jar: layers are made before resource packs load. */
final class ModelFile {
    private ModelFile() {}

    /** Adds the file's bones to a mesh. Parents come before children; one not in the file is the mesh's own. */
    static LayerDefinition read(String file, MeshDefinition mesh) {
        JsonObject json;
        try (InputStream in = ModelFile.class.getResourceAsStream(file)) {
            if (in == null) {
                throw new IllegalStateException("missing " + file);
            }
            json = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (IOException e) {
            throw new IllegalStateException("could not read " + file, e);
        }
        Map<String, PartDefinition> parts = new HashMap<>();
        for (JsonElement e : json.getAsJsonArray("bones")) {
            JsonObject bone = e.getAsJsonObject();
            CubeListBuilder cubes = CubeListBuilder.create();
            for (JsonElement be : bone.getAsJsonArray("boxes")) {
                float[] o = floats(be.getAsJsonObject(), "origin");
                float[] s = floats(be.getAsJsonObject(), "size");
                float[] uv = floats(be.getAsJsonObject(), "uv");
                cubes.texOffs((int) uv[0], (int) uv[1]).addBox(o[0], o[1], o[2], s[0], s[1], s[2]);
            }
            float[] p = floats(bone, "pivot");
            float[] r = floats(bone, "rotation");
            PartDefinition parent = mesh.getRoot();
            if (!bone.get("parent").isJsonNull()) {
                String above = bone.get("parent").getAsString();
                parent = parts.containsKey(above) ? parts.get(above) : mesh.getRoot().getChild(above);
            }
            String name = bone.get("name").getAsString();
            parts.put(name, parent.addOrReplaceChild(name, cubes, PartPose.offsetAndRotation(p[0], p[1], p[2],
                    r[0] * Mth.DEG_TO_RAD, r[1] * Mth.DEG_TO_RAD, r[2] * Mth.DEG_TO_RAD)));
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
