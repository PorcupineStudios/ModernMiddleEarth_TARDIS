package com.porcupinestudios.ringbearer.api.data;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.porcupinestudios.ringbearer.api.exposure.Rooms;
import java.util.List;
import org.junit.jupiter.api.Test;

class MergedJsonLoaderTest {
    private static JsonObject json(String s) {
        return JsonParser.parseString(s).getAsJsonObject();
    }

    @Test
    void laterFilesAddToListsAndObjectsAndReplaceNumbers() {
        JsonObject api = json("{\"max\": 10, \"leaky\": [\"a\"], \"walls\": {\"x\": 1, \"y\": 2}}");
        JsonObject mod = json("{\"max\": 20, \"leaky\": [\"b\"], \"walls\": {\"y\": 3, \"z\": 4}, \"extra\": true}");
        JsonObject out = MergedJsonLoader.merge(List.of(api, mod));
        assertEquals(20, out.get("max").getAsInt());
        assertEquals(2, out.getAsJsonArray("leaky").size());
        assertEquals("b", out.getAsJsonArray("leaky").get(1).getAsString());
        assertEquals(1, out.getAsJsonObject("walls").get("x").getAsInt());
        assertEquals(3, out.getAsJsonObject("walls").get("y").getAsInt());
        assertEquals(4, out.getAsJsonObject("walls").get("z").getAsInt());
        assertTrue(out.get("extra").getAsBoolean());
        // first-match lists keep the API's entries first
        assertEquals("x", out.getAsJsonObject("walls").keySet().iterator().next());
        // the inputs are left as they were
        assertEquals(1, api.getAsJsonArray("leaky").size());
        assertEquals(2, api.getAsJsonObject("walls").get("y").getAsInt());
    }

    @Test
    void globMatchesRunsOfCharacters() {
        assertTrue(Rooms.glob("lotr_port:thatch*", "lotr_port:thatch_slab"));
        assertTrue(Rooms.glob("*glass_pane*", "minecraft:red_stained_glass_pane"));
        assertTrue(Rooms.glob("*_bricks", "minecraft:stone_bricks"));
        assertFalse(Rooms.glob("*_bricks", "minecraft:stone_brick_wall"));
        assertFalse(Rooms.glob("lotr_port:*_bars", "minecraft:iron_bars"));
    }
}
