package com.porcupinestudios.ringbearer.api.map.ink;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import com.porcupinestudios.ringbearer.api.client.map.MapGalaxy;
import com.porcupinestudios.ringbearer.api.client.map.MapGlobe;
import com.porcupinestudios.ringbearer.api.client.map.MapSystem;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

/** The globe camera and the orrery's sums: no game needed. */
class SpaceMapTest {
    @Test
    void globePointsGoRoundTrip() {
        GlobeCamera cam = new GlobeCamera(0.7, 0.4, 120);
        cam.centerX = 300;
        cam.centerY = 200;
        for (double lon = -3; lon <= 3; lon += 0.5) {
            for (double lat = -1.2; lat <= 1.2; lat += 0.4) {
                double[] p = cam.project(lon, lat);
                if (p[2] <= 0.05) {
                    continue; // the far side has no screen point of its own
                }
                double[] back = cam.unproject(p[0], p[1]);
                assertNotNull(back);
                assertEquals(lon, back[0], 1e-6);
                assertEquals(lat, back[1], 1e-6);
            }
        }
        assertNull(cam.unproject(300 + 121, 200), "off the globe");
    }

    @Test
    void theCameraFacesItsOwnSpotAndDragTurnsIt() {
        GlobeCamera cam = new GlobeCamera(1.0, 0.3, 100);
        double[] mid = cam.project(1.0, 0.3);
        assertEquals(0, mid[0], 1e-9);
        assertEquals(0, mid[1], 1e-9);
        assertEquals(1, mid[2], 1e-9);
        cam.drag(100 * 0.5, 0);
        assertEquals(0.5, cam.lon, 1e-9, "dragging right brings the west round");
        cam.drag(0, 1e6);
        assertTrue(cam.lat < Math.PI / 2, "latitude stops short of the pole");
    }

    @Test
    void aGlobeMapsBlocksToLongitudeAndLatitude() {
        MapGlobe g = new MapGlobe(-1000, -500, 2000, 1000, Optional.empty());
        assertEquals(0, g.lon(0), 1e-9);
        assertEquals(0, g.lat(0), 1e-9);
        assertEquals(Math.PI / 2, g.lat(-500), 1e-9);
        assertEquals(-Math.PI, g.lon(-1000), 1e-9);
        assertEquals(123, g.x(g.lon(123)), 1e-9);
        assertEquals(-77, g.z(g.lat(-77)), 1e-9);
    }

    @Test
    void bodiesOrbitAndMoonsFollowTheirPlanet() {
        String json = """
                {"name": "Test", "stars": [{"radius": 10}], "bodies": [
                  {"id": "home", "dimension": "minecraft:overworld", "x": 100, "orbit_days": 40},
                  {"id": "moon", "around": "home", "x": 10, "orbit_days": 4},
                  {"id": "rock", "x": 0, "z": -50}
                ]}""";
        MapSystem s = MapSystem.FILE.parse(JsonOps.INSTANCE, JsonParser.parseString(json)).getOrThrow()
                .withId(ResourceLocation.fromNamespaceAndPath("test", "test"));
        MapSystem.Body home = s.bodies().get(0);
        MapSystem.Body moon = s.bodies().get(1);
        MapSystem.Body rock = s.bodies().get(2);
        double[] h0 = s.position(home, 0);
        assertEquals(100, h0[0], 1e-9);
        assertEquals(0, h0[1], 1e-9);
        double[] h10 = s.position(home, 10); // a quarter round
        assertEquals(100, Math.hypot(h10[0], h10[1]), 1e-9);
        assertEquals(0, h10[0], 1e-9);
        double[] m10 = s.position(moon, 10);
        assertEquals(10, Math.hypot(m10[0] - h10[0], m10[1] - h10[1]), 1e-9);
        assertEquals(h10[0], s.orbitCenter(moon, 10)[0], 1e-9);
        assertEquals(-50, s.position(rock, 123)[1], 1e-9, "no orbit_days: it stays put");
        assertTrue(s.bodyOf(net.minecraft.world.level.Level.OVERWORLD).isPresent());
    }

    @Test
    void stationsAndHeightsFollowTheirPlanet() {
        String json = """
                {"bodies": [
                  {"id": "home", "x": 100, "y": 20},
                  {"id": "dock", "kind": "station", "around": "home", "x": 5, "y": 7}
                ]}""";
        MapSystem s = MapSystem.FILE.parse(JsonOps.INSTANCE, JsonParser.parseString(json)).getOrThrow()
                .withId(ResourceLocation.fromNamespaceAndPath("test", "dock"));
        MapSystem.Body dock = s.bodies().get(1);
        assertTrue(dock.station());
        assertTrue(!s.bodies().get(0).station(), "planet is the default kind");
        double[] p = s.position(dock, 0);
        assertEquals(105, p[0], 1e-9);
        assertEquals(27, p[2], 1e-9, "height adds up from the planet");
    }

    @Test
    void aGalaxyFindsTheStarOfASystem() {
        String json = """
                {"name": "Test", "stars": [
                  {"id": "a", "x": 0, "y": 0, "system": "test:alpha"},
                  {"id": "b", "name": "Bee", "x": 10, "y": 5, "size": 2}
                ], "lanes": [{"from": "a", "to": "b", "kind": "hyperlane"}],
                "regions": [{"name": "Rim", "x": 5, "y": 5}]}""";
        MapGalaxy g = MapGalaxy.FILE.parse(JsonOps.INSTANCE, JsonParser.parseString(json)).getOrThrow()
                .withId(ResourceLocation.fromNamespaceAndPath("test", "g"));
        assertEquals("a", g.starOf(ResourceLocation.fromNamespaceAndPath("test", "alpha")).orElseThrow().id());
        assertTrue(g.starOf(ResourceLocation.fromNamespaceAndPath("test", "beta")).isEmpty());
        assertEquals(2, g.star("b").orElseThrow().size(), 1e-9);
        assertEquals("hyperlane", g.lanes().get(0).kind());
        assertEquals(2, g.regions().get(0).scale(), 1e-9, "regions default to twice ordinary text");
    }

    @Test
    void autoLanesJoinEachStarToItsNearestOnce() {
        String json = """
                {"auto_lanes": 1, "stars": [
                  {"id": "a", "x": 0, "y": 0}, {"id": "b", "x": 1, "y": 0}, {"id": "c", "x": 10, "y": 0}
                ], "lanes": [{"from": "c", "to": "a"}]}""";
        MapGalaxy g = MapGalaxy.FILE.parse(JsonOps.INSTANCE, JsonParser.parseString(json)).getOrThrow()
                .withId(ResourceLocation.fromNamespaceAndPath("test", "auto"));
        // listed c-a; a's nearest b (new); b's nearest a (same pair); c's nearest b (new)
        assertEquals(3, g.allLanes().size(), g.allLanes().toString());
        assertEquals("c", g.allLanes().get(0).from(), "listed lanes come first");
    }

    @Test
    void autoLanesLeaveNoClusterApart() {
        String json = """
                {"auto_lanes": 1, "stars": [
                  {"id": "a", "x": 0, "y": 0}, {"id": "b", "x": 1, "y": 0},
                  {"id": "c", "x": 50, "y": 0}, {"id": "d", "x": 51, "y": 0}
                ]}""";
        MapGalaxy g = MapGalaxy.FILE.parse(JsonOps.INSTANCE, JsonParser.parseString(json)).getOrThrow()
                .withId(ResourceLocation.fromNamespaceAndPath("test", "apart"));
        // a-b and c-d from nearest neighbours, then b-c (the shortest bridge) joins the two
        assertEquals(3, g.allLanes().size(), g.allLanes().toString());
        assertTrue(g.allLanes().stream().anyMatch(l -> l.from().equals("b") && l.to().equals("c")));
    }

    @Test
    void aProjectedGlobeGoesThroughItsProjection() {
        MapGlobe.Projection swap = new MapGlobe.Projection() {
            @Override
            public double[] lonLat(double x, double z) {
                return new double[] {z / 1000, x / 1000}; // any layout: here x and z swapped
            }

            @Override
            public double[] block(double lon, double lat) {
                return new double[] {lat * 1000, lon * 1000};
            }
        };
        MapGlobe g = MapGlobe.of(swap, Optional.empty());
        assertEquals(0.3, g.lonLat(200, 300)[0], 1e-9);
        assertEquals(200, g.block(0.3, 0.2)[0], 1e-9);
        assertTrue(g.withTexture(null).projection().isPresent(), "a copy keeps its projection");
        MapGlobe rect = new MapGlobe(-1000, -500, 2000, 1000, Optional.empty());
        assertEquals(rect.lon(250), rect.lonLat(250, 0)[0], 1e-9);
        assertEquals(rect.z(0.4), rect.block(0, 0.4)[1], 1e-9);
    }
}
