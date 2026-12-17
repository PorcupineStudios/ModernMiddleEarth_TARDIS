package com.porcupinestudios.ringbearer.api.map.ink;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

/** The ink map's pure parts: styles and their inheritance, the camera, saved regions and the tile shading. */
class InkMapTest {
    private static final ResourceLocation PLAINS = ResourceLocation.withDefaultNamespace("plains");
    private static final ResourceLocation STONE = ResourceLocation.withDefaultNamespace("stone");

    private static JsonObject shipped() {
        var in = InkMapTest.class.getResourceAsStream("/assets/ringbearer_api/map_styles/ink.json");
        return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
    }

    private static InkStyle parse(JsonObject j) {
        return InkStyle.CODEC.parse(JsonOps.INSTANCE, j).getOrThrow();
    }

    @Test
    void shippedStyleParsesToTheBuiltInLook() {
        InkStyle s = parse(shipped());
        assertEquals(InkStyle.DEFAULT.paper(), s.paper());
        assertEquals(InkStyle.DEFAULT.shading(), s.shading());
        assertEquals(InkStyle.DEFAULT.shadow(), s.shadow());
        assertEquals("ringbearer_api:pin", s.concepts().get("waypoint"));
        assertEquals(0xFFE5D4AC, s.paper().color());
    }

    @Test
    void childStylesChangeOnlyWhatTheyName() {
        Map<ResourceLocation, JsonObject> raw = new LinkedHashMap<>();
        ResourceLocation base = ResourceLocation.fromNamespaceAndPath("ringbearer_api", "ink");
        ResourceLocation hoth = ResourceLocation.fromNamespaceAndPath("starwars", "hoth_survey");
        ResourceLocation night = ResourceLocation.fromNamespaceAndPath("starwars", "hoth_night");
        raw.put(night, JsonParser.parseString("{\"parent\":\"starwars:hoth_survey\",\"shadow\":{\"strength\":0.6}}")
                .getAsJsonObject());
        raw.put(hoth, JsonParser.parseString("{\"parent\":\"ringbearer_api:ink\",\"paper\":{\"color\":\"#dfe8ee\"},"
                + "\"concepts\":{\"waypoint\":\"starwars:beacon\"}}").getAsJsonObject());
        raw.put(base, shipped());
        List<String> problems = new ArrayList<>();
        Map<ResourceLocation, JsonObject> done = StyleMerge.resolve(raw, problems);
        assertTrue(problems.isEmpty(), problems.toString());
        InkStyle n = parse(done.get(night));
        assertEquals(0xFFDFE8EE, n.paper().color());
        assertEquals(0.18f, n.paper().blend(), 1e-6); // the base's, kept through two parents
        assertEquals(0.6f, n.shadow().strength(), 1e-6);
        assertEquals(315f, n.shadow().azimuth(), 1e-6);
        assertEquals("starwars:beacon", n.concepts().get("waypoint"));
        assertEquals("ringbearer_api:cross", n.concepts().get("death"));
        assertFalse(done.get(night).has("parent"));
    }

    @Test
    void missingParentsAndLoopsAreReportedNotThrown() {
        Map<ResourceLocation, JsonObject> raw = new LinkedHashMap<>();
        ResourceLocation a = ResourceLocation.fromNamespaceAndPath("x", "a");
        ResourceLocation b = ResourceLocation.fromNamespaceAndPath("x", "b");
        ResourceLocation c = ResourceLocation.fromNamespaceAndPath("x", "c");
        raw.put(a, JsonParser.parseString("{\"parent\":\"x:b\"}").getAsJsonObject());
        raw.put(b, JsonParser.parseString("{\"parent\":\"x:a\"}").getAsJsonObject());
        raw.put(c, JsonParser.parseString("{\"parent\":\"x:gone\"}").getAsJsonObject());
        List<String> problems = new ArrayList<>();
        Map<ResourceLocation, JsonObject> done = StyleMerge.resolve(raw, problems);
        assertTrue(done.isEmpty());
        assertEquals(3, problems.size(), problems.toString());
    }

    @Test
    void badColoursAreRefused() {
        JsonObject j = JsonParser.parseString("{\"paper\":{\"color\":\"beige\"}}").getAsJsonObject();
        assertTrue(InkStyle.CODEC.parse(JsonOps.INSTANCE, j).error().isPresent());
        assertEquals(0x80FF0000, InkStyle.parseColor("#80ff0000").getOrThrow());
        assertEquals(255, InkStyle.wash("#ffffff@1").orElseThrow()[1]);
        assertTrue(InkStyle.wash("#ffffff@lots").isEmpty());
    }

    @Test
    void zoomKeepsTheBlockUnderTheCursor() {
        MapView v = new MapView(-8, 3, 0);
        v.window(0, 0, 400, 200);
        v.centerX = 1000;
        v.centerZ = -50;
        double bx = v.blockX(300);
        double bz = v.blockZ(40);
        v.zoomAt(2, 300, 40);
        assertEquals(4, v.scale(), 1e-9);
        assertEquals(bx, v.blockX(300), 1e-9);
        assertEquals(bz, v.blockZ(40), 1e-9);
        assertEquals(300, v.screenX(bx), 1e-9);
        v.zoomAt(10, 0, 0);
        assertEquals(3, v.zoom(), 1e-9);
    }

    @Test
    void regionsSaveAndLoadTheSame() {
        MapRegion r = new MapRegion(-3, 7);
        r.set(0, 0, 70, 0xFF336699, 0, PLAINS, STONE);
        r.set(511, 511, -20, 0xFF112233, 12, ResourceLocation.withDefaultNamespace("ocean"),
                ResourceLocation.withDefaultNamespace("sand"));
        r.explore(0, 0);
        r.explore(31, 31);
        assertTrue(r.dirty());
        MapRegion back = MapRegion.load(r.save());
        assertNotNull(back);
        assertEquals(-3, back.rx);
        assertEquals(7, back.rz);
        assertEquals(70, back.height(0, 0));
        assertEquals(0xFF336699, back.color(0, 0));
        assertEquals(-20, back.height(511, 511));
        assertEquals(12, back.water(511, 511));
        assertEquals(PLAINS, back.biome(0, 0));
        assertEquals("minecraft:sand", back.block(511, 511).toString());
        assertEquals(MapRegion.UNKNOWN, back.height(5, 5));
        assertTrue(back.explored(31, 31));
        assertFalse(back.explored(1, 0));
        var tag = r.save();
        tag.putInt("dataVersion", MapRegion.DATA_VERSION + 1);
        assertNull(MapRegion.load(tag), "a newer save is not read as this version");
    }

    /** A region with every chunk explored, flat at y 64, one colour. */
    private static MapRegion flat(int color) {
        MapRegion r = new MapRegion(0, 0);
        for (int z = 0; z < MapRegion.SIZE; z++) {
            for (int x = 0; x < MapRegion.SIZE; x++) {
                r.set(x, z, 64, color, 0, PLAINS, STONE);
            }
        }
        for (int cz = 0; cz < MapRegion.CHUNKS; cz++) {
            for (int cx = 0; cx < MapRegion.CHUNKS; cx++) {
                r.explore(cx, cz);
            }
        }
        return r;
    }

    private static int brightness(int c) {
        return ((c >> 16) & 0xFF) + ((c >> 8) & 0xFF) + (c & 0xFF);
    }

    private static InkStyle noGrain() {
        InkStyle d = InkStyle.DEFAULT;
        return new InkStyle(new InkStyle.Paper(d.paper().color(), d.paper().blend(), 0),
                new InkStyle.Ink(d.ink().line(), d.ink().outlineStep(), d.ink().outline(), 0, d.ink().fog()),
                d.shading(), d.shadow(), d.water(), d.detail(), d.space(), d.washes(), d.concepts(), d.markings());
    }

    @Test
    void flatGroundIsEvenAndUnexploredIsClear() {
        MapRegion r = flat(0xFF808080);
        r.set(100, 100, 64, 0xFF808080, 0, PLAINS, STONE);
        MapRegion partly = new MapRegion(0, 0);
        partly.set(3, 3, 64, 0xFF808080, 0, PLAINS, STONE);
        partly.explore(0, 0);
        TileShader.Biomes b = TileShader.Biomes.plain(1, 0xFF3F76E4);
        int[] px = TileShader.shade(TileWindow.of(r, k -> null), noGrain(), b);
        assertEquals(px[100 * 512 + 100], px[300 * 512 + 300]);
        int[] part = TileShader.shade(TileWindow.of(partly, k -> null), noGrain(), b);
        assertNotEquals(0, part[3 * 512 + 3]);
        assertEquals(0, part[20 * 512 + 20], "a chunk nobody explored stays clear");
    }

    @Test
    void aWallCastsAShadowAwayFromTheSunAndIsInked() {
        MapRegion r = flat(0xFF808080);
        for (int z = 200; z < 210; z++) {
            for (int x = 200; x < 210; x++) {
                r.set(x, z, 84, 0xFF808080, 0, PLAINS, STONE);
            }
        }
        int[] px = TileShader.shade(TileWindow.of(r, k -> null), noGrain(), TileShader.Biomes.plain(1, 0xFF3F76E4));
        int open = px[100 * 512 + 100];
        // the sun stands in the north-west: south-east of the tower is in its shadow, north-west is not
        assertTrue(brightness(px[215 * 512 + 215]) < brightness(open), "shadow south-east of the wall");
        assertEquals(open, px[190 * 512 + 190], "no shadow north-west of the wall");
        // the tower's rim steps down 20 blocks: inked (darker than its own flat middle)
        assertTrue(brightness(px[209 * 512 + 205]) < brightness(px[205 * 512 + 205]));
    }

    @Test
    void deeperWaterIsDarker() {
        MapRegion r = flat(0xFFC2B280);
        for (int x = 0; x < 512; x++) {
            r.set(x, 300, 62, 0xFFC2B280, 2, PLAINS, STONE);
            r.set(x, 400, 62, 0xFFC2B280, 12, PLAINS, STONE);
        }
        int[] px = TileShader.shade(TileWindow.of(r, k -> null), noGrain(), TileShader.Biomes.plain(1, 0xFF3F76E4));
        assertTrue(brightness(px[400 * 512 + 256]) < brightness(px[300 * 512 + 256]));
    }

    @Test
    void neighboursFillTheWindowBorder() {
        MapRegion centre = flat(0xFF808080);
        MapRegion east = new MapRegion(1, 0);
        east.set(0, 10, 99, 0xFF123456, 0, PLAINS, STONE);
        TileWindow w = TileWindow.of(centre, k -> k == MapRegion.key(1, 0) ? east : null);
        int i = (10 + TileWindow.PAD) * TileWindow.SIDE + TileWindow.PAD + MapRegion.SIZE;
        assertEquals(99, w.height[i]);
        assertEquals(0xFF123456, w.color[i]);
        assertEquals(MapRegion.UNKNOWN, w.height[(10 + TileWindow.PAD) * TileWindow.SIDE + 2]);
    }

    @Test
    void detailFadesInBetweenItsZooms() {
        InkStyle.Detail d = new InkStyle.Detail(-6, -4);
        assertEquals(0, d.alpha(-7), 1e-6);
        assertEquals(0.5, d.alpha(-5), 1e-6);
        assertEquals(1, d.alpha(0), 1e-6);
    }
}
