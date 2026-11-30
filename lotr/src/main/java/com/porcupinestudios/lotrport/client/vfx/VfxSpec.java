package com.porcupinestudios.lotrport.client.vfx;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.util.GsonHelper;

/**
 * A region look's visual effects: the {@code vfx} block of an atmosphere file ({@code assets/<ns>/atmosphere/*.json},
 * read by {@code client/Atmosphere}). Every look whose biomes match adds its particles, so a file with only a
 * {@code vfx} block ({@code "layer": "vfx"}) adds effects without replacing a region's fog and grade. All optional:
 * <ul>
 * <li>{@code mist}: a height fog lying in valleys (depth-based after the world without a shader pack; folded into the
 * fog with one): {@code density} (per block at full), {@code top} (y), or {@code top_above_sea}, {@code falloff}
 * (blocks it thins over above the top), {@code color}, {@code times} (strength at night, dawn, day and dusk);</li>
 * <li>{@code particles}: emitters, each {@code type} (a particle id: {@code lotr_port:firefly} or a vanilla one),
 * {@code rate} (a second, round the player), {@code place} ({@code air}, {@code ground}, {@code canopy} (under
 * leaves), {@code low} (on low ground under the mist's top)), {@code radius}, {@code height} ([min, max] over the
 * place), {@code when} ({@code any}, {@code day}, {@code night}, {@code twilight}), {@code weather} ({@code any},
 * {@code rain}, {@code clear}), {@code colors} (one is picked a particle), {@code strength} (alpha scale);</li>
 * <li>{@code storm}: what rain becomes here ({@code kind} {@code sand}, {@code snow} or {@code ash}): {@code fog_end}
 * (share of the view distance at full rain), {@code color}, {@code particles} (a tick at full rain), {@code wind};</li>
 * <li>{@code aurora} (0..1 at night), {@code shafts} (sun shafts, 0..1), {@code wind} (strength, 1 = normal).</li>
 * </ul>
 */
public record VfxSpec(Mist mist, List<Emitter> particles, Storm storm, float aurora, float shafts, float wind) {
    /** {@code packWisps}: mist wisps a second standing in for the depth mist while a shader pack is on (packs draw
     * particles, not our mist pass); 0 for none. */
    public record Mist(float density, float top, boolean aboveSea, float falloff, int color, float[] times,
            float packWisps) {}

    public record Emitter(String type, float rate, String place, float radius, float minHeight, float maxHeight,
            String when, String weather, int[] colors, float strength) {}

    /** {@code sheet}: how opaque the storm's sheets are where they are drawn as weather ({@link StormSheets}), 0 none. */
    public record Storm(String kind, float fogEnd, int color, float particles, float wind, float sheet) {}

    public static final VfxSpec NONE = new VfxSpec(null, List.of(), null, 0, 0, 1);

    public static VfxSpec read(JsonObject o) {
        if (o == null) {
            return NONE;
        }
        Mist mist = null;
        if (o.has("mist")) {
            JsonObject m = o.getAsJsonObject("mist");
            float[] times = {1, 1, 1, 1};
            if (m.has("times")) {
                JsonArray t = m.getAsJsonArray("times");
                for (int i = 0; i < 4; i++) {
                    times[i] = t.get(i).getAsFloat();
                }
            }
            boolean aboveSea = m.has("top_above_sea");
            mist = new Mist(GsonHelper.getAsFloat(m, "density", 0.02f),
                    aboveSea ? GsonHelper.getAsFloat(m, "top_above_sea") : GsonHelper.getAsFloat(m, "top", 70),
                    aboveSea, GsonHelper.getAsFloat(m, "falloff", 6), color(m, "color", 0xD0D8E0), times,
                    GsonHelper.getAsFloat(m, "pack_wisps", 24));
        }
        List<Emitter> list = new ArrayList<>();
        if (o.has("particles")) {
            for (JsonElement e : o.getAsJsonArray("particles")) {
                JsonObject p = e.getAsJsonObject();
                float[] h = {0, 2};
                if (p.has("height")) {
                    h[0] = p.getAsJsonArray("height").get(0).getAsFloat();
                    h[1] = p.getAsJsonArray("height").get(1).getAsFloat();
                }
                int[] colors = new int[0];
                if (p.has("colors")) {
                    JsonArray c = p.getAsJsonArray("colors");
                    colors = new int[c.size()];
                    for (int i = 0; i < colors.length; i++) {
                        colors[i] = parse(c.get(i).getAsString());
                    }
                }
                list.add(new Emitter(GsonHelper.getAsString(p, "type"), GsonHelper.getAsFloat(p, "rate", 4),
                        GsonHelper.getAsString(p, "place", "air"), GsonHelper.getAsFloat(p, "radius", 20), h[0], h[1],
                        GsonHelper.getAsString(p, "when", "any"), GsonHelper.getAsString(p, "weather", "any"), colors,
                        GsonHelper.getAsFloat(p, "strength", 1)));
            }
        }
        Storm storm = null;
        if (o.has("storm")) {
            JsonObject s = o.getAsJsonObject("storm");
            storm = new Storm(GsonHelper.getAsString(s, "kind", "sand"), GsonHelper.getAsFloat(s, "fog_end", 0.2f),
                    color(s, "color", 0xC8A870), GsonHelper.getAsFloat(s, "particles", 30),
                    GsonHelper.getAsFloat(s, "wind", 3), GsonHelper.getAsFloat(s, "sheet", 0.8f));
        }
        return new VfxSpec(mist, List.copyOf(list), storm, GsonHelper.getAsFloat(o, "aurora", 0),
                GsonHelper.getAsFloat(o, "shafts", 0), GsonHelper.getAsFloat(o, "wind", 1));
    }

    /** These effects and another's together: particles added, the first's mist, storm and numbers kept. */
    public VfxSpec with(VfxSpec other) {
        List<Emitter> all = new ArrayList<>(particles);
        all.addAll(other.particles);
        return new VfxSpec(mist != null ? mist : other.mist, List.copyOf(all), storm != null ? storm : other.storm,
                Math.max(aurora, other.aurora), Math.max(shafts, other.shafts), mist != null || storm != null ? wind
                        : Math.max(wind, other.wind));
    }

    private static int color(JsonObject o, String key, int fallback) {
        return o.has(key) ? parse(o.get(key).getAsString()) : fallback;
    }

    static int parse(String s) {
        return Integer.parseInt(s.startsWith("#") ? s.substring(1) : s, 16);
    }
}
