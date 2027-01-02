package com.porcupinestudios.tardisengine;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.logging.LogUtils;
import com.porcupinestudios.tardisengine.sim.Fluid;
import com.porcupinestudios.tardisengine.sim.FluidJson;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.tags.TagKey;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.slf4j.Logger;

/**
 * Every number of the engine ({@code data/<ns>/engine/}): fluids, parts, hot blocks and what a hatch takes. Reloads with
 * {@code /reload}.
 */
public final class EngineData extends SimpleJsonResourceReloadListener {
    private static final Logger LOG = LogUtils.getLogger();

    /** A part's own numbers; the ones a part doesn't name are 0. */
    public record Part(double strength, double metal, double conduct, double shock, double push, double catches, double leak) {
        static final Part NONE = new Part(20, 0.1, 0.03, 0, 0, 0, 0);
    }

    public record Source(TagKey<Block> tag, Block block, double temperature, double conduct) {
        boolean is(BlockState s) {
            return tag != null ? s.is(tag) : s.is(block);
        }
    }

    public record Load(Item item, String fluid, double buckets, double temperature, Item leaves) {
    }

    public static volatile Map<String, Fluid> fluids = Map.of();
    private static volatile Map<String, Part> parts = Map.of();
    private static volatile JsonObject numbers = new JsonObject();
    private static volatile List<Source> sources = List.of();
    private static volatile List<Load> loads = List.of();
    /** Goes up with every reload, so running engines rebuild with the new numbers. */
    public static volatile int version;

    public EngineData() {
        super(new Gson(), "engine");
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller profiler) {
        Map<String, Fluid> f = new HashMap<>();
        Map<String, Part> p = new HashMap<>();
        List<Source> s = new ArrayList<>();
        List<Load> l = new ArrayList<>();
        files.forEach((id, json) -> {
            try {
                JsonObject o = json.getAsJsonObject();
                if (id.getPath().startsWith("fluid/")) {
                    String name = id.getPath().substring(6);
                    f.put(name, FluidJson.read(name, o));
                } else if (o.has("parts")) {
                    o.getAsJsonObject("parts").entrySet().forEach(e -> p.put(e.getKey(), part(e.getValue().getAsJsonObject())));
                    numbers = o;
                } else if (o.has("sources")) {
                    o.getAsJsonArray("sources").forEach(e -> source(e.getAsJsonObject(), s));
                } else if (o.has("loads")) {
                    o.getAsJsonArray("loads").forEach(e -> load(e.getAsJsonObject(), l));
                }
            } catch (RuntimeException e) {
                LOG.error("Engine data {} could not be read: {}", id, e.toString());
            }
        });
        for (Fluid fluid : f.values()) {
            for (Fluid.Change c : fluid.changes()) {
                if (!f.containsKey(c.to())) {
                    LOG.error("Engine fluid {} turns into {}, which doesn't exist", fluid.id(), c.to());
                }
            }
        }
        fluids = Map.copyOf(f);
        parts = Map.copyOf(p);
        sources = List.copyOf(s);
        loads = List.copyOf(l);
        version++;
    }

    private static Part part(JsonObject o) {
        return new Part(num(o, "strength"), num(o, "metal"), num(o, "conduct"), num(o, "shock"), num(o, "push"), num(o, "catches"),
                num(o, "leak"));
    }

    private static double num(JsonObject o, String k) {
        return o.has(k) ? o.get(k).getAsDouble() : 0;
    }

    // hot blocks of a mod that isn't installed are left out
    private static void source(JsonObject o, List<Source> out) {
        String b = o.get("block").getAsString();
        if (b.startsWith("#")) {
            out.add(new Source(TagKey.create(Registries.BLOCK, ResourceLocation.parse(b.substring(1))), null, num(o, "temperature"),
                    num(o, "conduct")));
        } else {
            BuiltInRegistries.BLOCK.getOptional(ResourceLocation.parse(b))
                    .ifPresent(x -> out.add(new Source(null, x, num(o, "temperature"), num(o, "conduct"))));
        }
    }

    private static void load(JsonObject o, List<Load> out) {
        BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(o.get("item").getAsString())).ifPresent(x -> out.add(new Load(x,
                o.get("fluid").getAsString(), num(o, "buckets"), num(o, "temperature"), o.has("leaves")
                        ? BuiltInRegistries.ITEM.get(ResourceLocation.parse(o.get("leaves").getAsString())) : Items.AIR)));
    }

    public static Part part(BlockState s) {
        return parts.getOrDefault(BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath(), Part.NONE);
    }

    public static Source sourceOf(BlockState s) {
        if (s.isAir()) {
            return null;
        }
        for (Source x : sources) {
            if (x.is(s)) {
                return x;
            }
        }
        return null;
    }

    public static Load loadOf(ItemStack stack) {
        for (Load l : loads) {
            if (stack.is(l.item())) {
                return l;
            }
        }
        return null;
    }

    /** A number of {@code parts.json}, such as {@code num("tap", "punch")}. */
    public static double num(String group, String key) {
        JsonObject o = numbers.getAsJsonObject(group);
        return o == null ? 0 : num(o, key);
    }

    public static int glow(double t) {
        JsonArray a = numbers.getAsJsonArray("glow");
        int g = 0;
        if (a != null) {
            for (JsonElement e : a) {
                if (t >= e.getAsDouble()) {
                    g++;
                }
            }
        }
        return Math.min(3, g);
    }

    /** The ranges a sensor head can be set to, each {lowest, highest}. */
    public static double[][] ranges(String head) {
        JsonObject o = numbers.getAsJsonObject("heads");
        JsonArray a = o == null ? null : o.getAsJsonArray(head);
        if (a == null || a.isEmpty()) {
            return new double[][] {{0, 15}};
        }
        double[][] r = new double[a.size()][];
        for (int i = 0; i < r.length; i++) {
            JsonArray x = a.get(i).getAsJsonArray();
            r[i] = new double[] {x.get(0).getAsDouble(), x.get(1).getAsDouble()};
        }
        return r;
    }
}
