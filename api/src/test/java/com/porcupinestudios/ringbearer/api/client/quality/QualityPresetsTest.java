package com.porcupinestudios.ringbearer.api.client.quality;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.client.GraphicsStatus;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

/** The shipped detection rules against sample computers, and how preset files merge. */
class QualityPresetsTest {
    private static JsonObject rules() {
        var in = QualityPresetsTest.class.getResourceAsStream("/assets/ringbearer_api/quality/detection.json");
        return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
    }

    private static String tier(String gpu, String vendor, long vram, long heapGb, long ramGb, int threads) {
        return Recommender.recommend(new Hardware(gpu, vendor, vram, false, heapGb * 1024, ramGb * 1024, threads),
                rules()).tier();
    }

    @Test
    void sampleComputers() {
        assertEquals("ultra", tier("NVIDIA GeForce RTX 4090/PCIe/SSE2", "NVIDIA Corporation", 24564, 12, 64, 24));
        assertEquals("high", tier("NVIDIA GeForce RTX 3060/PCIe/SSE2", "NVIDIA Corporation", 12288, 8, 32, 16));
        assertEquals("medium", tier("NVIDIA GeForce GTX 1650/PCIe/SSE2", "NVIDIA Corporation", 4096, 8, 16, 8));
        assertEquals("low", tier("Intel(R) UHD Graphics 620", "Intel", -1, 4, 8, 8));
        assertEquals("medium", tier("AMD Radeon 780M Graphics", "ATI Technologies Inc.", -1, 6, 16, 16));
        assertEquals("potato", tier("llvmpipe (LLVM 15.0.7, 256 bits)", "Mesa", -1, 4, 16, 8));
        assertEquals("high", tier("Apple M2 Pro", "Apple", -1, 8, 32, 12));
        assertEquals("medium", tier("Apple M1", "Apple", -1, 6, 16, 8));
        assertEquals("high", tier("Intel(R) Arc(TM) A770 Graphics", "Intel", -1, 8, 32, 16));
    }

    @Test
    void memoryForMinecraftHoldsAStrongComputerBack() {
        Recommender.Result r = Recommender.recommend(new Hardware("NVIDIA GeForce RTX 4080/PCIe/SSE2", "NVIDIA",
                16376, false, 4096, 32768, 16), rules());
        assertEquals("low", r.tier());
        assertEquals("heap", r.limits().get(0).signal());
    }

    @Test
    void sharedMemoryIsNotVideoMemory() {
        // Mesa's llvmpipe and APUs report the computer's memory through AMD's extension
        Recommender.Result soft = Recommender.recommend(new Hardware("llvmpipe (LLVM 20.1.2, 256 bits)", "Mesa",
                190_000, true, 8192, 196_000, 16), rules());
        assertEquals("potato", soft.tier());
        assertFalse(soft.vramTrusted());
        Recommender.Result apu = Recommender.recommend(new Hardware("AMD Radeon 780M Graphics", "AMD", 24_000, true,
                12_288, 32_768, 16), rules());
        assertEquals("medium", apu.tier());
        assertFalse(apu.vramTrusted());
        assertTrue(Recommender.recommend(new Hardware("NVIDIA GeForce RTX 3060/PCIe/SSE2", "NVIDIA", 12288, false,
                8192, 32768, 16), rules()).vramTrusted());
    }

    @Test
    void presetFilesMergeById() {
        JsonObject api = JsonParser.parseString("{\"id\":\"high\",\"order\":3,\"settings\":[{\"target\":\"minecraft\"}]}")
                .getAsJsonObject();
        JsonObject low = JsonParser.parseString("{\"id\":\"low\",\"order\":1,\"settings\":[]}").getAsJsonObject();
        JsonObject lotr = JsonParser.parseString("{\"id\":\"high\",\"order\":9,\"settings\":[{\"target\":\"neoforge_config\"}]}")
                .getAsJsonObject();
        List<Map.Entry<ResourceLocation, JsonObject>> files = new ArrayList<>();
        files.add(Map.entry(ResourceLocation.fromNamespaceAndPath("lotr_port", "quality/presets/high.json"), lotr));
        files.add(Map.entry(ResourceLocation.fromNamespaceAndPath("ringbearer_api", "quality/presets/high.json"), api));
        files.add(Map.entry(ResourceLocation.fromNamespaceAndPath("ringbearer_api", "quality/presets/low.json"), low));
        List<QualityPresets.Preset> merged = QualityPresets.merge(files);
        assertEquals(List.of("low", "high"), merged.stream().map(QualityPresets.Preset::id).toList());
        QualityPresets.Preset high = merged.get(1);
        assertEquals(3, high.order(), "the API's order wins");
        assertEquals("minecraft", high.settings().get(0).get("target").getAsString());
        assertEquals("neoforge_config", high.settings().get(1).get("target").getAsString());
    }

    @Test
    void shippedPresetsAreAllThere() {
        for (String id : List.of("potato", "low", "medium", "high", "ultra")) {
            assertTrue(QualityPresetsTest.class.getResource("/assets/ringbearer_api/quality/presets/" + id + ".json") != null, id);
        }
    }

    @Test
    void configPathsByEnding() {
        Map<String, Integer> all = Map.of("client.fanParticleDensity", 1, "a.x", 2, "b.x", 3);
        assertEquals(1, PresetApplier.find(all, "fanParticleDensity"));
        assertEquals(2, PresetApplier.find(all, "a.x"));
        assertNull(PresetApplier.find(all, "x"), "ambiguous");
    }

    @Test
    void valuesConvert() {
        assertEquals(GraphicsStatus.FANCY,
                PresetApplier.convert(new JsonPrimitive("fancy"), GraphicsStatus.class, GraphicsStatus.FAST));
        assertEquals(0.5f, PresetApplier.convert(new JsonPrimitive(0.5), float.class, 1f));
        assertEquals(12, PresetApplier.convert(new JsonPrimitive(12), Integer.class, 8));
    }
}
