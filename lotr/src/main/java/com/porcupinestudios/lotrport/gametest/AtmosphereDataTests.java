package com.porcupinestudios.lotrport.gametest;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.porcupinestudios.lotrport.LotrPort;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * The atmosphere files' visual effects ({@code assets/lotr_port/atmosphere/*.json}, their {@code vfx} blocks, read by
 * the client's {@code client/vfx/VfxSpec}) are sound, so a typo fails here instead of showing nothing in game: every
 * particle type exists, places, times, weathers and storm kinds are known, colours parse and numbers are in range.
 * Read as plain JSON from the mod's files, so the server never loads a client class.
 */
@GameTestHolder(LotrPort.MOD_ID)
@PrefixGameTestTemplate(false)
public final class AtmosphereDataTests {
    private static final String EMPTY = "empty";
    private static final Set<String> PLACES = Set.of("air", "ground", "canopy", "low");
    private static final Set<String> WHEN = Set.of("any", "day", "night", "twilight");
    private static final Set<String> WEATHER = Set.of("any", "rain", "clear");
    private static final Set<String> STORMS = Set.of("sand", "snow", "ash");

    private AtmosphereDataTests() {}

    @GameTest(template = EMPTY, timeoutTicks = 400)
    public static void vfxBlocksAreSound(GameTestHelper helper) throws Exception {
        Path dir = ModList.get().getModFileById(LotrPort.MOD_ID).getFile().findResource("assets", LotrPort.MOD_ID,
                "atmosphere");
        List<String> problems = new ArrayList<>();
        int files = 0;
        int withVfx = 0;
        try (Stream<Path> list = Files.list(dir)) {
            for (Path p : list.filter(f -> f.toString().endsWith(".json")).toList()) {
                files++;
                JsonObject o;
                try (Reader r = Files.newBufferedReader(p)) {
                    o = JsonParser.parseReader(r).getAsJsonObject();
                }
                if (!o.has("vfx")) {
                    continue;
                }
                withVfx++;
                String name = p.getFileName().toString();
                JsonObject v = o.getAsJsonObject("vfx");
                if (v.has("mist")) {
                    JsonObject m = v.getAsJsonObject("mist");
                    double d = m.get("density").getAsDouble();
                    if (d <= 0 || d > 0.2) {
                        problems.add(name + ": mist density " + d);
                    }
                    if (!m.has("top") && !m.has("top_above_sea")) {
                        problems.add(name + ": mist without a top");
                    }
                    if (m.has("times") && m.getAsJsonArray("times").size() != 4) {
                        problems.add(name + ": mist times need 4 values");
                    }
                    colour(m, "color", name, problems);
                }
                if (v.has("particles")) {
                    for (JsonElement e : v.getAsJsonArray("particles")) {
                        JsonObject p2 = e.getAsJsonObject();
                        String type = p2.get("type").getAsString();
                        if (!BuiltInRegistries.PARTICLE_TYPE.containsKey(ResourceLocation.parse(type))) {
                            problems.add(name + ": no particle type " + type);
                        }
                        check(p2, "place", PLACES, name, problems);
                        check(p2, "when", WHEN, name, problems);
                        check(p2, "weather", WEATHER, name, problems);
                        if (p2.has("rate") && (p2.get("rate").getAsDouble() < 0 || p2.get("rate").getAsDouble() > 200)) {
                            problems.add(name + ": rate " + p2.get("rate"));
                        }
                        if (p2.has("colors")) {
                            for (JsonElement c : p2.getAsJsonArray("colors")) {
                                parse(c.getAsString(), name, problems);
                            }
                        }
                    }
                }
                if (v.has("storm")) {
                    JsonObject s = v.getAsJsonObject("storm");
                    check(s, "kind", STORMS, name, problems);
                    double end = s.has("fog_end") ? s.get("fog_end").getAsDouble() : 0.2;
                    if (end <= 0 || end > 1) {
                        problems.add(name + ": storm fog_end " + end);
                    }
                    colour(s, "color", name, problems);
                }
                for (String k : new String[] { "aurora", "shafts" }) {
                    if (v.has(k) && (v.get(k).getAsDouble() < 0 || v.get(k).getAsDouble() > 1)) {
                        problems.add(name + ": " + k + " " + v.get(k));
                    }
                }
            }
        }
        LotrPort.LOG.info("[atmosphere] {} files, {} with visual effects, problems: {}", files, withVfx, problems);
        helper.assertTrue(withVfx >= 20, "only " + withVfx + " atmosphere files have visual effects");
        helper.assertTrue(problems.isEmpty(), "bad visual effects: " + problems);
        helper.succeed();
    }

    private static void check(JsonObject o, String key, Set<String> allowed, String file, List<String> problems) {
        if (o.has(key) && !allowed.contains(o.get(key).getAsString())) {
            problems.add(file + ": " + key + " " + o.get(key).getAsString());
        }
    }

    private static void colour(JsonObject o, String key, String file, List<String> problems) {
        if (o.has(key)) {
            parse(o.get(key).getAsString(), file, problems);
        }
    }

    private static void parse(String s, String file, List<String> problems) {
        try {
            Integer.parseInt(s.startsWith("#") ? s.substring(1) : s, 16);
        } catch (NumberFormatException e) {
            problems.add(file + ": colour " + s);
        }
    }
}
