package com.porcupinestudios.tardisengine.sim;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import java.io.File;
import java.io.FileReader;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** One batch of Artron through a whole small engine, and the rules that hold for every engine. */
class BatchTest {
    static final double DT = 0.05;

    static Map<String, Fluid> fluids() throws IOException {
        Map<String, Fluid> m = new HashMap<>();
        for (File f : new File("src/main/resources/data/tardis_engine/engine/fluid").listFiles()) {
            String id = f.getName().replace(".json", "");
            try (FileReader r = new FileReader(f)) {
                m.put(id, FluidJson.read(id, JsonParser.parseReader(r).getAsJsonObject()));
            }
        }
        return m;
    }

    /** A hot tank, a valve, a coil through an ice bath, and a cold store. */
    static final class Rig {
        final Sim sim;
        final Node hot = tank(4, 26, 1, 0, 30);
        final Node bath = tank(27 * 4, 98, 3, 0, 16);
        final Node store = tank(4, 26, 1, -2, 16);
        final List<Node> coil = new ArrayList<>();
        final Sim.Flow valve;
        final List<Node> burst = new ArrayList<>();

        Rig(double raw, int length, double conduct, double ice, double iceTemperature) throws IOException {
            sim = new Sim(fluids());
            sim.onBurst = n -> {
                burst.add(n);
                n.leak = 2;
            };
            sim.nodes.addAll(List.of(hot, bath, store));
            Node last = hot;
            Sim.Flow first = null;
            for (int i = 0; i < length; i++) {
                Node p = new Node();
                p.bottom = 1;
                p.temperature = 0;
                coil.add(p);
                sim.nodes.add(p);
                Sim.Flow f = new Sim.Flow(last, p, i == 0 ? 0.5 : 1);
                sim.flows.add(f);
                first = first == null ? f : first;
                Sim.Heat h = new Sim.Heat(p, bath, conduct * 3);
                h.wetY = 1;
                sim.heats.add(h);
                last = p;
            }
            sim.flows.add(new Sim.Flow(last, store, -0.5));
            valve = first;
            valve.open = 0;
            sim.heats.add(new Sim.Heat(hot, 1300, 1.2));
            sim.add(hot, "raw_artron", raw, 0, 20, 0);
            sim.add(bath, "water", 60, 0, 5, 0);
            sim.add(bath, "ice", ice, 0, iceTemperature, 0);
            sim.add(store, "ice", 2, 0, iceTemperature, 0);
        }

        static Node tank(double volume, int walls, int tall, double bottom, double strength) {
            Node n = new Node();
            n.volume = volume;
            n.metal = walls * 0.15;
            n.height = tall;
            n.bottom = bottom;
            n.strength = strength;
            n.area = walls;
            return n;
        }

        double run(double seconds) {
            for (int i = 0; i < seconds / DT; i++) {
                sim.step(DT);
            }
            return seconds;
        }

        void print(String s) {
            System.out.printf("%-10s hot %.0f C %.1f bar %s | bath %.1f C ice %.1f | store %.1f C %.1f bar %s%n", s, hot.temperature, hot.pressure,
                    show(hot), bath.temperature, bath.amount("ice").liquid, store.temperature, store.pressure, show(store));
        }

        static String show(Node n) {
            StringBuilder b = new StringBuilder("{");
            n.fluids.forEach((k, a) -> b.append(String.format("%s %.2f/%.2f@%.2f ", k, a.liquid, a.gas, a.mark)));
            return b + "}";
        }
    }

    /** Every bucket is somewhere, and a faster freeze gives a better grade. */
    @Test
    void aBatch() throws IOException {
        double[] grades = new double[2];
        for (int k = 0; k < 2; k++) {
            Rig r = new Rig(1.0, 12, k == 0 ? 0.03 : 0.12, 20, -5);
            r.run(60);
            r.print("hot");
            assertTrue(r.hot.fluids.containsKey("artron_plasma"), "heat and pressure make plasma");
            r.valve.open = 1;
            r.run(77);
            r.print("frozen");
            assertEquals(List.of(), r.burst, "nothing bursts");
            double artron = 0;
            double water = 0;
            for (Node n : r.sim.nodes) {
                for (var e : n.fluids.entrySet()) {
                    if (e.getKey().equals("water") || e.getKey().equals("ice")) {
                        water += e.getValue().total();
                    } else {
                        artron += e.getValue().total();
                    }
                }
            }
            assertEquals(1, artron, 1.0e-3, "no Artron is lost or made");
            assertEquals(82, water, 1.0e-3, "no water is lost or made");
            assertTrue(r.store.amount("artron").total() > 0.6, "most of it is in the store");
            grades[k] = r.store.amount("artron").mark;
        }
        assertTrue(grades[1] > grades[0] + 0.1, "thermal reactive pipe beats standard pipe: " + grades[1] + " and " + grades[0]);
    }

    /** Heat is only moved: two tanks that touch end at the temperature their contents say. */
    @Test
    void heatIsOnlyMoved() throws IOException {
        Sim sim = new Sim(fluids());
        Node a = Rig.tank(4, 26, 1, 0, 30);
        Node b = Rig.tank(4, 26, 1, 0, 30);
        sim.nodes.addAll(List.of(a, b));
        sim.add(a, "water", 3, 0, 80, 0);
        sim.add(b, "water", 1, 0, 10, 0);
        double before = a.temperature * sim.capacity(a) + b.temperature * sim.capacity(b);
        sim.heats.add(new Sim.Heat(a, b, 1));
        for (int i = 0; i < 4000; i++) {
            sim.step(DT);
        }
        assertEquals(a.temperature, b.temperature, 0.5);
        double latent = 0;
        for (Node n : sim.nodes) {
            latent += n.amount("water").gas * sim.fluid("water").latent();
        }
        assertEquals(before, a.temperature * sim.capacity(a) + b.temperature * sim.capacity(b) + latent, before * 0.01);
    }

    /** Good Artron must be kept colder than poor Artron, and what spoils never comes back. */
    @Test
    void goodArtronSpoilsFirst() throws IOException {
        double[] kept = new double[2];
        for (int k = 0; k < 2; k++) {
            Sim sim = new Sim(fluids());
            Node n = Rig.tank(4, 26, 1, 0, 30);
            sim.nodes.add(n);
            n.temperature = 12;
            sim.add(n, "artron", 2, 0, 12, k == 0 ? 0.3 : 0.9);
            for (int i = 0; i < 2000; i++) {
                sim.step(DT);
            }
            kept[k] = n.amount("artron").total();
            n.temperature = -20;
            sim.step(DT);
            assertEquals(kept[k], n.amount("artron").total(), 1.0e-6);
        }
        assertEquals(2, kept[0], 1.0e-6, "a poor grade holds at 12 degrees");
        assertTrue(kept[1] < 1.7, "a high grade spoils at 12 degrees");
    }
}
