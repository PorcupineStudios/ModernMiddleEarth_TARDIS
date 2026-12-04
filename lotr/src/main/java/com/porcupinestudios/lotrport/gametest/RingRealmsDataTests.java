package com.porcupinestudios.lotrport.gametest;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.porcupinestudios.lotrport.LotrPort;
import java.io.Reader;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * The data the LOTR port gives Ring Realms (which it never depends on): every land file under
 * {@code data/lotr_port/ringrealms/region} names biomes, goods and recipe items that exist, every land has a good,
 * and the crops, currency and value files name real items.
 */
@GameTestHolder(LotrPort.MOD_ID)
@PrefixGameTestTemplate(false)
public final class RingRealmsDataTests {
    private RingRealmsDataTests() {}

    private static Map<ResourceLocation, Resource> files(GameTestHelper h, String folder) {
        return h.getLevel().getServer().getResourceManager()
                .listResources("ringrealms/" + folder, id -> id.getPath().endsWith(".json"));
    }

    private static JsonObject read(Resource r) throws Exception {
        try (Reader in = r.openAsReader()) {
            return JsonParser.parseReader(in).getAsJsonObject();
        }
    }

    private static void item(List<String> bad, ResourceLocation file, String id) {
        ResourceLocation rl = ResourceLocation.tryParse(id);
        if (rl == null || !BuiltInRegistries.ITEM.containsKey(rl)) {
            bad.add(file + ": no item " + id);
        }
    }

    @GameTest(template = "empty")
    public static void landFilesNameRealThings(GameTestHelper h) throws Exception {
        var biomes = h.getLevel().registryAccess().registryOrThrow(Registries.BIOME);
        List<String> bad = new ArrayList<>();
        int lands = 0;
        for (var e : files(h, "region").entrySet()) {
            if (!e.getKey().getNamespace().equals(LotrPort.MOD_ID)) {
                continue;
            }
            lands++;
            JsonObject j = read(e.getValue());
            for (JsonElement b : j.getAsJsonArray("biomes")) {
                ResourceLocation id = ResourceLocation.parse(b.getAsString());
                if (!biomes.containsKey(ResourceKey.create(Registries.BIOME, id))) {
                    bad.add(e.getKey() + ": no biome " + id);
                }
            }
            if (!j.has("goods") || j.getAsJsonArray("goods").isEmpty()) {
                bad.add(e.getKey() + ": no goods");
            } else {
                j.getAsJsonArray("goods").forEach(g -> item(bad, e.getKey(), g.getAsString()));
            }
            if (j.has("recipes")) {
                for (var job : j.getAsJsonObject("recipes").entrySet()) {
                    for (JsonElement r : job.getValue().getAsJsonArray()) {
                        for (String part : new String[] {"consumes", "produces"}) {
                            r.getAsJsonObject().getAsJsonObject(part).keySet()
                                    .forEach(id -> item(bad, e.getKey(), id));
                        }
                    }
                }
            }
        }
        for (var e : files(h, "crop").entrySet()) {
            if (e.getKey().getNamespace().equals(LotrPort.MOD_ID)) {
                JsonObject j = read(e.getValue());
                item(bad, e.getKey(), j.get("seed").getAsString());
                if (!BuiltInRegistries.BLOCK.containsKey(ResourceLocation.parse(j.get("block").getAsString()))) {
                    bad.add(e.getKey() + ": no block " + j.get("block").getAsString());
                }
            }
        }
        for (String folder : new String[] {"value", "currency"}) {
            for (var e : files(h, folder).entrySet()) {
                if (e.getKey().getNamespace().equals(LotrPort.MOD_ID)) {
                    JsonObject j = read(e.getValue());
                    (folder.equals("currency") ? j.getAsJsonObject("coins") : j).keySet()
                            .forEach(id -> item(bad, e.getKey(), id));
                }
            }
        }
        if (lands < 33) {
            bad.add("only " + lands + " lands");
        }
        if (!bad.isEmpty()) {
            h.fail(String.join("; ", bad.subList(0, Math.min(10, bad.size()))));
            return;
        }
        h.succeed();
    }
}
