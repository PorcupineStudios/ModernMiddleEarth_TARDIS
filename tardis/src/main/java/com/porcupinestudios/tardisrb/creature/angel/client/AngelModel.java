package com.porcupinestudios.tardisrb.creature.angel.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.porcupinestudios.tardisrb.creature.angel.AngelPose;
import com.porcupinestudios.tardisrb.creature.angel.WeepingAngel;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.util.Mth;

/**
 * The angel's body from {@code creature_models/weeping_angel.json} (written by {@code tools/weeping_angel.py}): bones,
 * boxes and the turns of each pose. An angel never moves while it is looked at, so there is nothing to animate: it is in one pose, or
 * another. Read from the jar when layer definitions are registered, before resource packs load.
 */
final class AngelModel extends HierarchicalModel<WeepingAngel> {
    private static final String FILE = "/assets/tardis_rb/creature_models/weeping_angel.json";

    private record Turn(ModelPart part, float x, float y, float z) {}

    private record Pose(List<Turn> turns, List<ModelPart> hidden) {}

    private final ModelPart root;
    private final Map<AngelPose, Pose> poses = new EnumMap<>(AngelPose.class);
    private List<ModelPart> hidden = List.of();

    AngelModel(ModelPart root) {
        this.root = root;
        JsonObject json = read();
        Map<String, ModelPart> parts = new HashMap<>();
        for (JsonElement e : json.getAsJsonArray("bones")) {
            JsonObject b = e.getAsJsonObject();
            ModelPart parent = b.get("parent").isJsonNull() ? root : parts.get(b.get("parent").getAsString());
            String name = b.get("name").getAsString();
            parts.put(name, parent.getChild(name));
        }
        for (AngelPose p : AngelPose.values()) {
            JsonObject o = json.getAsJsonObject("poses").getAsJsonObject(p.name().toLowerCase(Locale.ROOT));
            List<Turn> turns = new ArrayList<>();
            o.getAsJsonObject("turn").entrySet().forEach(t -> {
                float[] v = floats(t.getValue().getAsJsonArray());
                turns.add(new Turn(parts.get(t.getKey()), v[0] * Mth.DEG_TO_RAD, v[1] * Mth.DEG_TO_RAD,
                        v[2] * Mth.DEG_TO_RAD));
            });
            List<ModelPart> hide = new ArrayList<>();
            o.getAsJsonArray("hide").forEach(h -> hide.add(parts.get(h.getAsString())));
            poses.put(p, new Pose(turns, hide));
        }
    }

    private static JsonObject read() {
        try (InputStream in = AngelModel.class.getResourceAsStream(FILE)) {
            if (in == null) {
                throw new IllegalStateException("missing " + FILE);
            }
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (java.io.IOException e) {
            throw new IllegalStateException("could not read " + FILE, e);
        }
    }

    private static float[] floats(JsonArray a) {
        float[] out = new float[a.size()];
        for (int i = 0; i < out.length; i++) {
            out[i] = a.get(i).getAsFloat();
        }
        return out;
    }

    static LayerDefinition layer() {
        JsonObject json = read();
        MeshDefinition mesh = new MeshDefinition();
        Map<String, PartDefinition> parts = new HashMap<>();
        for (JsonElement e : json.getAsJsonArray("bones")) {
            JsonObject b = e.getAsJsonObject();
            CubeListBuilder cubes = CubeListBuilder.create();
            for (JsonElement be : b.getAsJsonArray("boxes")) {
                JsonObject box = be.getAsJsonObject();
                float[] o = floats(box.getAsJsonArray("origin"));
                float[] px = floats(box.getAsJsonArray("size"));
                float[] real = floats(box.getAsJsonArray("real"));
                float[] uv = floats(box.getAsJsonArray("uv"));
                // the texture's whole texels, stretched or shrunk onto the box's true size
                float gx = (real[0] - px[0]) / 2;
                float gy = (real[1] - px[1]) / 2;
                float gz = (real[2] - px[2]) / 2;
                cubes.texOffs((int) uv[0], (int) uv[1]).addBox(o[0] + gx, o[1] + gy, o[2] + gz, px[0], px[1], px[2],
                        new CubeDeformation(gx, gy, gz));
            }
            float[] p = floats(b.getAsJsonArray("pivot"));
            float[] r = floats(b.getAsJsonArray("rotation"));
            PartDefinition parent = b.get("parent").isJsonNull() ? mesh.getRoot()
                    : parts.get(b.get("parent").getAsString());
            String name = b.get("name").getAsString();
            parts.put(name, parent.addOrReplaceChild(name, cubes, PartPose.offsetAndRotation(p[0], p[1], p[2],
                    r[0] * Mth.DEG_TO_RAD, r[1] * Mth.DEG_TO_RAD, r[2] * Mth.DEG_TO_RAD)));
        }
        float[] t = floats(json.getAsJsonArray("texture"));
        return LayerDefinition.create(mesh, (int) t[0], (int) t[1]);
    }

    @Override
    public ModelPart root() {
        return root;
    }

    @Override
    public void setupAnim(WeepingAngel angel, float limbSwing, float limbSwingAmount, float age, float headYaw,
            float headPitch) {
        stand(angel.angelPose());
    }

    /** Takes a pose. */
    void stand(AngelPose as) {
        root.getAllParts().forEach(ModelPart::resetPose);
        hidden.forEach(p -> p.visible = true);
        Pose pose = poses.get(as);
        for (Turn t : pose.turns) {
            t.part.xRot += t.x;
            t.part.yRot += t.y;
            t.part.zRot += t.z;
        }
        hidden = pose.hidden;
        hidden.forEach(p -> p.visible = false);
    }
}
