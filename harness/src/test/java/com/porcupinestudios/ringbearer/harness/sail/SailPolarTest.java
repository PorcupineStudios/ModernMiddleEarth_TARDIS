package com.porcupinestudios.ringbearer.harness.sail;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * The sail's faked polar and a little 2D boat sailed with it and a keel's grip (no game, no Sable): close-hauled the
 * boat makes way to windward (it can tack), in irons it can't, on a run it goes downwind; the wind's angle and side.
 */
class SailPolarTest {
    private static List<List<Double>> table(JsonObject o, String key) {
        List<List<Double>> out = new ArrayList<>();
        for (JsonElement e : o.getAsJsonArray(key)) {
            JsonArray a = e.getAsJsonArray();
            out.add(List.of(a.get(0).getAsDouble(), a.get(1).getAsDouble()));
        }
        return out;
    }

    private static SailRig rig(String name) {
        var in = SailPolarTest.class.getResourceAsStream("/data/ringbearer_harness/sail_rig/" + name + ".json");
        JsonObject o = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        return new SailRig(List.of(), table(o, "drive"), table(o, "side"), o.get("no_go").getAsDouble(),
                o.get("area").getAsDouble(), o.get("force").getAsDouble(), o.get("max_trim").getAsDouble(),
                o.get("jibe_kick").getAsDouble(), o.get("heel").getAsDouble());
    }

    @Test
    void windAngleAndSide() {
        // heading north (-z); the wind blowing west comes from the east: over the starboard beam
        double[] a = SailPolar.angle(0, -1, -10, 0);
        assertEquals(90, a[0], 1e-6);
        assertEquals(1, a[1]);
        // blowing south (from the north): dead ahead
        assertEquals(0, SailPolar.angle(0, -1, 0, 10)[0], 1e-6);
        // blowing north (from the south): dead astern
        assertEquals(180, SailPolar.angle(0, -1, 0, -10)[0], 1e-6);
    }

    @Test
    void polarHasItsNoGoZone() {
        SailRig f = rig("fore_and_aft");
        SailRig s = rig("square");
        assertTrue(SailPolar.table(f.drive(), 20) < 0, "in irons");
        assertTrue(SailPolar.table(f.drive(), 50) > 0.5, "close-hauled");
        assertTrue(SailPolar.table(f.drive(), 95) > SailPolar.table(f.drive(), 50), "beam reach best");
        assertTrue(SailPolar.table(s.drive(), 50) < 0, "a square rig can't point as high");
        assertTrue(SailPolar.table(s.drive(), 160) > SailPolar.table(f.drive(), 160), "a square rig runs better");
    }

    /**
     * A boat of mass m heading at {@code headingDeg} off the true wind, sailed with the rig's polar and a keel taking
     * share k of its sideways speed each step: its speed made good toward the wind (+ upwind) after a minute.
     */
    private static double vmg(SailRig rig, double headingDeg) {
        double m = 2000;
        double wind = 8; // m/s, blowing toward -x (from +x)
        double h = 0.025;
        double hx = Math.cos(Math.toRadians(headingDeg)); // heading measured from the wind's source (+x)
        double hz = Math.sin(Math.toRadians(headingDeg));
        double vx = 0;
        double vz = 0;
        for (int i = 0; i < 2400; i++) {
            double ax = -wind - vx;
            double az = -vz;
            double[] ang = SailPolar.angle(hx, hz, ax, az);
            double app = Math.hypot(ax, az);
            double f = 0.5 * 1.2 * app * app * 12 * rig.force(); // 12 m2 of sail
            double drive = SailPolar.table(rig.drive(), ang[0]);
            double side = SailPolar.table(rig.side(), ang[0]);
            double lx = -ang[1] * -hz;
            double lz = -ang[1] * hx;
            vx += (hx * f * drive + lx * f * side) / m * h;
            vz += (hz * f * drive + lz * f * side) / m * h;
            // the keel: most sideways speed out; the hull's drag along
            double across = -hz * vx + hx * vz;
            vx -= -hz * across * 0.12;
            vz -= hx * across * 0.12;
            double along = hx * vx + hz * vz;
            vx -= hx * along * 0.004;
            vz -= hz * along * 0.004;
        }
        return vx; // toward +x: upwind
    }

    @Test
    void closeHauledMakesWayToWindward() {
        SailRig f = rig("fore_and_aft");
        double up = vmg(f, 50);
        double irons = vmg(f, 20);
        double run = vmg(f, 180);
        assertTrue(up > 0.3, "no way to windward close-hauled: " + up);
        assertTrue(irons <= 0.05, "in irons it still sails upwind: " + irons);
        assertTrue(run < -up, "on a run it goes downwind slower than it works upwind: " + run);
    }
}
