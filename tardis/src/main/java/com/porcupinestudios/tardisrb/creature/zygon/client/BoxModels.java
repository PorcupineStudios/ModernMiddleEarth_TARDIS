package com.porcupinestudios.tardisrb.creature.zygon.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.io.Reader;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.GsonHelper;

/**
 * Entity models from {@code assets/<ns>/zygon/model/*.json}, written with their textures by {@code tools/zygons.py},
 * so the boxes and the painting on them come from one place. Read when renderers are made, so F3+T reloads them.
 */
final class BoxModels {
    private BoxModels() {}

    /** The baked root. These files ship with the mod, so one that can't be read is a broken jar: it fails loudly. */
    static ModelPart load(ResourceManager resources, ResourceLocation file) {
        try (Reader in = resources.openAsReader(file)) {
            return read(GsonHelper.parse(in)).bakeRoot();
        } catch (IOException | RuntimeException e) {
            throw new IllegalStateException("Zygon model " + file + " can't be read", e);
        }
    }

    private static LayerDefinition read(JsonObject json) {
        MeshDefinition mesh = new MeshDefinition();
        Map<String, PartDefinition> made = new HashMap<>();
        for (JsonElement el : GsonHelper.getAsJsonArray(json, "bones")) { // parents come before their children
            JsonObject bone = el.getAsJsonObject();
            String parent = GsonHelper.getAsString(bone, "parent", "");
            String name = GsonHelper.getAsString(bone, "name");
            CubeListBuilder cubes = CubeListBuilder.create();
            for (JsonElement c : GsonHelper.getAsJsonArray(bone, "cubes", new JsonArray())) {
                JsonObject cube = c.getAsJsonObject();
                float[] at = floats(cube, "origin");
                float[] size = floats(cube, "size");
                float[] uv = floats(cube, "uv");
                cubes.texOffs((int) uv[0], (int) uv[1]).addBox(at[0], at[1], at[2], size[0], size[1], size[2],
                        new CubeDeformation(GsonHelper.getAsFloat(cube, "inflate", 0)));
            }
            float[] pivot = floats(bone, "pivot");
            float[] turn = floats(bone, "rotation");
            float rad = (float) Math.PI / 180;
            PartDefinition under = parent.isEmpty() ? mesh.getRoot() : made.get(parent);
            made.put(name, under.addOrReplaceChild(name, cubes, PartPose.offsetAndRotation(pivot[0], pivot[1], pivot[2],
                    turn[0] * rad, turn[1] * rad, turn[2] * rad)));
        }
        float[] texture = floats(json, "texture");
        return LayerDefinition.create(mesh, (int) texture[0], (int) texture[1]);
    }

    private static float[] floats(JsonObject from, String key) {
        JsonArray a = GsonHelper.getAsJsonArray(from, key, null);
        if (a == null) {
            return new float[3];
        }
        float[] out = new float[a.size()];
        for (int i = 0; i < out.length; i++) {
            out[i] = a.get(i).getAsFloat();
        }
        return out;
    }
}
