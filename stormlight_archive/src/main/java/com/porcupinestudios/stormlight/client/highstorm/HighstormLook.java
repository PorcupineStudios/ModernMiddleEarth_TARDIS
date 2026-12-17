package com.porcupinestudios.stormlight.client.highstorm;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.porcupinestudios.stormlight.StormlightArchive;
import java.io.Reader;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.util.GsonHelper;

/**
 * How a highstorm looks, from the client resource {@code assets/stormlight_archive/highstorm/sky.json} (a resource
 * pack can replace it; F3+T reloads it). Defaults here only so a broken file still draws a storm.
 */
public record HighstormLook(double sight, List<Layer> layers, float night, float haze, double dimFrom, float dim,
        Lightning lightning, StormFog fog, DhFoot dhFoot) {

    /** One sheet of the wall: the foot of water and debris, or a mass of cloud behind it. */
    public record Layer(boolean foot, double behind, double height, double tile, double scroll, float[] colour) {}

    public record Lightning(double perSecond, double boltChance, double crawlerChance, float[] glow, float[] bolt,
            double glowRadius, double thunderWithin) {}

    public record StormFog(float distance, float[] colour, float[] flash, double flashesPerSecond) {}

    public record DhFoot(float[] colour, double depth, double length) {}

    public static final HighstormLook DEFAULT = new HighstormLook(3000, List.of(
            new Layer(false, 300, 620, 1400, 0.004, new float[] { 0.6f, 0.64f, 0.74f }),
            new Layer(false, 140, 430, 950, -0.007, new float[] { 0.5f, 0.54f, 0.63f }),
            new Layer(false, 45, 260, 560, 0.012, new float[] { 0.42f, 0.45f, 0.53f }),
            new Layer(true, 0, 95, 240, 0.03, new float[] { 0.38f, 0.41f, 0.48f })), 0.2f, 0.5f, 3000, 0.55f,
            new Lightning(1.4, 0.5, 0.3, new float[] { 0.55f, 0.68f, 1 }, new float[] { 0.72f, 0.84f, 1 }, 0.55, 2500),
            new StormFog(28, new float[] { 0.17f, 0.19f, 0.23f }, new float[] { 0.52f, 0.58f, 0.74f }, 0.5),
            new DhFoot(new float[] { 0.11f, 0.12f, 0.15f }, 40, 5120));

    private static HighstormLook current = DEFAULT;

    public static HighstormLook get() {
        return current;
    }

    /** The foot layer (the front sheet), or the last layer when none is marked as the foot. */
    public Layer foot() {
        for (Layer l : layers) {
            if (l.foot()) {
                return l;
            }
        }
        return layers.get(layers.size() - 1);
    }

    public static final ResourceManagerReloadListener RELOAD = HighstormLook::reload;

    private static void reload(ResourceManager rm) {
        var id = StormlightArchive.id("highstorm/sky.json");
        var res = rm.getResource(id);
        if (res.isEmpty()) {
            current = DEFAULT;
            return;
        }
        try (Reader r = res.get().openAsReader()) {
            current = parse(JsonParser.parseReader(r).getAsJsonObject());
        } catch (Exception e) {
            StormlightArchive.LOG.warn("Couldn't read {}: {}; drawing highstorms as built in", id, e.toString());
            current = DEFAULT;
        }
    }

    static HighstormLook parse(JsonObject o) {
        HighstormLook d = DEFAULT;
        List<Layer> layers = new ArrayList<>();
        for (JsonElement e : GsonHelper.getAsJsonArray(o, "layers", new JsonArray())) {
            JsonObject l = e.getAsJsonObject();
            layers.add(new Layer("foot".equals(GsonHelper.getAsString(l, "kind", "mass")),
                    GsonHelper.getAsDouble(l, "behind", 0), GsonHelper.getAsDouble(l, "height", 150),
                    Math.max(8, GsonHelper.getAsDouble(l, "tile", 300)), GsonHelper.getAsDouble(l, "scroll", 0),
                    colour(l, "colour", new float[] { 0.6f, 0.64f, 0.72f })));
        }
        if (layers.isEmpty()) {
            layers = d.layers;
        }
        JsonObject li = GsonHelper.getAsJsonObject(o, "lightning", new JsonObject());
        Lightning dl = d.lightning;
        Lightning lightning = new Lightning(GsonHelper.getAsDouble(li, "flashes_per_second", dl.perSecond),
                GsonHelper.getAsDouble(li, "bolt_chance", dl.boltChance),
                GsonHelper.getAsDouble(li, "crawler_chance", dl.crawlerChance), colour(li, "glow", dl.glow),
                colour(li, "bolt", dl.bolt), GsonHelper.getAsDouble(li, "glow_radius", dl.glowRadius),
                GsonHelper.getAsDouble(li, "thunder_within", dl.thunderWithin));
        JsonObject fo = GsonHelper.getAsJsonObject(o, "storm_fog", new JsonObject());
        StormFog df = d.fog;
        StormFog fog = new StormFog(GsonHelper.getAsFloat(fo, "distance", df.distance), colour(fo, "colour", df.colour),
                colour(fo, "flash", df.flash), GsonHelper.getAsDouble(fo, "flashes_per_second", df.flashesPerSecond));
        JsonObject dh = GsonHelper.getAsJsonObject(o, "dh_foot", new JsonObject());
        DhFoot dhFoot = new DhFoot(colour(dh, "colour", d.dhFoot.colour),
                GsonHelper.getAsDouble(dh, "depth", d.dhFoot.depth), GsonHelper.getAsDouble(dh, "length", d.dhFoot.length));
        return new HighstormLook(GsonHelper.getAsDouble(o, "sight_blocks", d.sight), List.copyOf(layers),
                GsonHelper.getAsFloat(o, "night", d.night), GsonHelper.getAsFloat(o, "haze", d.haze),
                GsonHelper.getAsDouble(o, "dim_from_blocks", d.dimFrom), GsonHelper.getAsFloat(o, "dim", d.dim),
                lightning, fog, dhFoot);
    }

    private static float[] colour(JsonObject o, String key, float[] fallback) {
        if (!o.has(key)) {
            return fallback;
        }
        JsonArray a = o.getAsJsonArray(key);
        return new float[] { a.get(0).getAsFloat(), a.get(1).getAsFloat(), a.get(2).getAsFloat() };
    }
}
