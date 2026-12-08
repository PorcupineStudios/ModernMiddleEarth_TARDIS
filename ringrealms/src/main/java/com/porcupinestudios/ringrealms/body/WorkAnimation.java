package com.porcupinestudios.ringrealms.body;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * A colonist's work animation, read from a Bedrock/Blockbench animation file ({@code animation.json}, format 1.8.0):
 * {@code {"animations":{"animation.colonist.hoe":{"loop":true,"animation_length":1.2,"bones":{"rightArm":
 * {"rotation":{"0.0":[110,10,0],"0.35":[30,10,0]}}}}}}}. Bones are the player model's: {@code head}, {@code body},
 * {@code rightArm}, {@code leftArm}, {@code rightLeg}, {@code leftLeg} (any case, underscores allowed). Channels are
 * {@code rotation} (degrees) and {@code position} (pixels), as a fixed {@code [x,y,z]} or keyframes by time in
 * seconds, linearly blended; a keyframe may be {@code {"pre":[..],"post":[..]}}. Molang expressions are not read
 * (they count as 0). Only bones the animation names are moved, so a walk keeps its legs under a carry.
 *
 * <p>Rotations follow Blockbench's Java convention (as its Modded Entity export and GeckoLib): the model's x and y
 * turn the other way to the file's, so a positive x raises an arm forward and a negative x bows the head.
 *
 * <p>Plain Java with no game classes, so it is unit-tested ({@code WorkAnimationTest}); the client loads the files.
 */
public record WorkAnimation(boolean loop, float length, Map<String, Bone> bones) {
    public static final List<String> BONES = List.of("head", "body", "rightarm", "leftarm", "rightleg", "leftleg");

    public record Bone(Channel rotation, Channel position) {}

    /** Keyframes: times in seconds, ascending, each with an {@code [x,y,z]}. */
    public record Channel(float[] times, float[][] values) {
        static final Channel NONE = new Channel(new float[0], new float[0][]);

        public boolean present() {
            return times.length > 0;
        }

        /** The value at {@code t}, blended between the keyframes around it and held past the ends. */
        public float[] at(float t) {
            int n = times.length;
            if (n == 1 || t <= times[0]) {
                return values[0];
            }
            if (t >= times[n - 1]) {
                return values[n - 1];
            }
            int i = 1;
            while (times[i] < t) {
                i++;
            }
            float a = times[i - 1];
            float f = (t - a) / Math.max(1e-6f, times[i] - a);
            float[] p = values[i - 1];
            float[] q = values[i];
            return new float[] {p[0] + (q[0] - p[0]) * f, p[1] + (q[1] - p[1]) * f, p[2] + (q[2] - p[2]) * f};
        }
    }

    /** The bone's name as this class keeps it: lower case, no underscores. */
    public static String boneName(String name) {
        return name.toLowerCase(Locale.ROOT).replace("_", "");
    }

    /** The time within the animation at {@code seconds} since it began: wrapped when it loops, else held at the end. */
    public float time(float seconds) {
        if (length <= 0) {
            return 0;
        }
        return loop ? seconds % length : Math.min(seconds, length);
    }

    /**
     * The animations in one file, by short name: {@code animation.colonist.hoe} and {@code animation.hoe} are both
     * {@code hoe}. Problems (an unknown bone, a Molang string) go to {@code warnings}.
     */
    public static Map<String, WorkAnimation> parse(JsonObject file, List<String> warnings) {
        Map<String, WorkAnimation> out = new LinkedHashMap<>();
        JsonObject anims = file.has("animations") ? file.getAsJsonObject("animations") : file;
        for (Map.Entry<String, JsonElement> e : anims.entrySet()) {
            if (!e.getValue().isJsonObject()) {
                continue;
            }
            JsonObject a = e.getValue().getAsJsonObject();
            Map<String, Bone> bones = new LinkedHashMap<>();
            float last = 0;
            if (a.has("bones")) {
                for (Map.Entry<String, JsonElement> b : a.getAsJsonObject("bones").entrySet()) {
                    String bone = boneName(b.getKey());
                    if (!BONES.contains(bone)) {
                        warnings.add(e.getKey() + ": no bone " + b.getKey());
                        continue;
                    }
                    JsonObject ch = b.getValue().getAsJsonObject();
                    Channel rot = channel(ch.get("rotation"), e.getKey(), warnings);
                    Channel pos = channel(ch.get("position"), e.getKey(), warnings);
                    bones.put(bone, new Bone(rot, pos));
                    for (Channel c : List.of(rot, pos)) {
                        if (c.present()) {
                            last = Math.max(last, c.times()[c.times().length - 1]);
                        }
                    }
                }
            }
            // "hold_on_last_frame" (Blockbench's other choice) plays once and holds, as false does
            boolean loop = a.has("loop") && a.get("loop").isJsonPrimitive() && a.get("loop").getAsJsonPrimitive().isBoolean()
                    && a.get("loop").getAsBoolean();
            float length = a.has("animation_length") ? a.get("animation_length").getAsFloat() : last;
            out.put(shortName(e.getKey()), new WorkAnimation(loop, length, bones));
        }
        return out;
    }

    static String shortName(String key) {
        String s = key;
        if (s.startsWith("animation.")) {
            s = s.substring("animation.".length());
        }
        if (s.startsWith("colonist.")) {
            s = s.substring("colonist.".length());
        }
        return s;
    }

    private static Channel channel(JsonElement el, String anim, List<String> warnings) {
        if (el == null) {
            return Channel.NONE;
        }
        if (!el.isJsonObject()) {
            return new Channel(new float[] {0}, new float[][] {vec(el, anim, warnings)});
        }
        List<Map.Entry<Float, float[]>> keys = new ArrayList<>();
        for (Map.Entry<String, JsonElement> k : el.getAsJsonObject().entrySet()) {
            float t;
            try {
                t = Float.parseFloat(k.getKey());
            } catch (NumberFormatException ex) {
                warnings.add(anim + ": keyframe time " + k.getKey());
                continue;
            }
            JsonElement v = k.getValue();
            if (v.isJsonObject()) {
                JsonObject o = v.getAsJsonObject();
                v = o.has("post") ? o.get("post") : o.has("pre") ? o.get("pre") : o.get("vector");
            }
            keys.add(Map.entry(t, vec(v, anim, warnings)));
        }
        keys.sort(Map.Entry.comparingByKey());
        float[] times = new float[keys.size()];
        float[][] values = new float[keys.size()][];
        for (int i = 0; i < keys.size(); i++) {
            times[i] = keys.get(i).getKey();
            values[i] = keys.get(i).getValue();
        }
        return keys.isEmpty() ? Channel.NONE : new Channel(times, values);
    }

    private static float[] vec(JsonElement v, String anim, List<String> warnings) {
        float[] out = new float[3];
        if (v == null) {
            return out;
        }
        if (v.isJsonArray()) {
            JsonArray a = v.getAsJsonArray();
            for (int i = 0; i < 3 && i < a.size(); i++) {
                out[i] = num(a.get(i), anim, warnings);
            }
        } else {
            float f = num(v, anim, warnings);
            out[0] = f;
            out[1] = f;
            out[2] = f;
        }
        return out;
    }

    private static float num(JsonElement v, String anim, List<String> warnings) {
        try {
            return v.getAsFloat();
        } catch (RuntimeException ex) {
            warnings.add(anim + ": Molang isn't read, counted as 0: " + v);
            return 0;
        }
    }
}
