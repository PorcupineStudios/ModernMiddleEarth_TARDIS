package com.porcupinestudios.ringbearer.api.logic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import com.porcupinestudios.ringbearer.api.RingBearerApi;
import com.porcupinestudios.ringbearer.api.logic.Circuit.Part;
import com.porcupinestudios.ringbearer.api.logic.Circuit.Terminal;
import com.porcupinestudios.ringbearer.api.logic.Circuit.Wire;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.util.RandomSource;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Every breadboard part does what its card says, and circuits stay sound whatever is done to them. */
class LogicTest {
    private static final double NONE = Signal.NONE;

    @BeforeAll
    static void tuning() throws Exception {
        try (var in = LogicTest.class.getResourceAsStream("/data/ringbearer_api/ringbearer/logic/logic.json")) {
            LogicTuning.read(JsonParser.parseReader(new InputStreamReader(in)).getAsJsonObject());
        }
        assertEquals(64, LogicTuning.get().slots(RingBearerApi.id("memory_vault")), "the tuning file wasn't read");
    }

    private static PartType type(String id) {
        PartType t = PartTypes.get(RingBearerApi.id(id));
        assertNotNull(t, id);
        return t;
    }

    /** One part on a board of its own, with an input terminal on each socket. */
    private static final class Bench {
        Part part;
        final Board board;

        Bench(String id, double... settings) {
            part = Part.fresh(1, type(id), 5, 2);
            for (int i = 0; i < settings.length; i++) {
                part = part.set(i, settings[i]);
            }
            List<Terminal> in = new ArrayList<>();
            List<Wire> wires = new ArrayList<>();
            for (int i = 0; i < part.ins().size(); i++) {
                Signal k = part.ins().get(i).kind();
                in.add(new Terminal("", k == Signal.ANY ? Signal.NUMBER : k, 0));
                wires.add(new Wire(-1 - i, 0, 1, i, 0));
            }
            Circuit c = new Circuit(List.of(part), wires, in, List.of()).sound();
            assertEquals(wires.size(), c.wires().size(), id + ": wires dropped");
            board = new Board(c);
            board.random(RandomSource.create(5));
        }

        Bench in(double... v) {
            for (int i = 0; i < v.length; i++) {
                board.input(i, v[i]);
            }
            return this;
        }

        Bench ticks(int n) {
            for (int i = 0; i < n; i++) {
                board.tick();
            }
            return this;
        }

        double out(int i) {
            return board.value(1, i);
        }
    }

    private static void gives(String id, double[] settings, double want, double... in) {
        assertEquals(want, new Bench(id, settings).in(in).ticks(1).out(0), 1e-9, id + java.util.Arrays.toString(in));
    }

    private static final double[] NO = {};

    @Test
    void gatesFollowTheirTruthTables() {
        for (int a = 0; a < 2; a++) {
            for (int b = 0; b < 2; b++) {
                gives("and", NO, a & b, a, b);
                gives("or", NO, a | b, a, b);
                gives("xor", NO, a ^ b, a, b);
                gives("nand", NO, 1 - (a & b), a, b);
                gives("nor", NO, 1 - (a | b), a, b);
                gives("xnor", NO, 1 - (a ^ b), a, b);
            }
            gives("not", NO, 1 - a, a);
        }
        for (int bits = 0; bits < 256; bits++) {
            double[] in = new double[8];
            for (int i = 0; i < 8; i++) {
                in[i] = bits >> i & 1;
            }
            int n = Integer.bitCount(bits);
            double[] eight = {8};
            gives("and", eight, n == 8 ? 1 : 0, in);
            gives("or", eight, n > 0 ? 1 : 0, in);
            gives("xor", eight, n == 1 ? 1 : 0, in);
            gives("nand", eight, n == 8 ? 0 : 1, in);
            gives("nor", eight, n == 0 ? 1 : 0, in);
            gives("xnor", eight, n == 1 ? 0 : 1, in);
            gives("at_least", new double[] {8, 3}, n >= 3 ? 1 : 0, in);
        }
        // an unwired (or dead) socket leaves the gate to the others
        gives("and", NO, 1, 1, NONE);
        gives("or", NO, 0, 0, NONE);
    }

    @Test
    void comparing() {
        double[][] want = {{0, 0, 1}, {0, 1, 1}, {0, 1, 0}, {1, 0, 1}, {1, 1, 0}, {1, 0, 0}};
        for (int test = 0; test < 6; test++) {
            for (int i = 0; i < 3; i++) {
                gives("compare", new double[] {test}, want[test][i], 4 + i, 5);
            }
        }
        gives("between", NO, 1, 5, 5, 10);
        gives("between", NO, 1, 10, 5, 10);
        gives("between", NO, 0, 10.5, 5, 10);
        Bench b = new Bench("above").in(11, 12, 9).ticks(2);
        assertEquals(0, b.out(0));
        assertEquals(1, b.in(12).ticks(2).out(0));
        assertEquals(1, b.in(10).ticks(2).out(0), "stays on between the two points");
        assertEquals(0, b.in(9).ticks(2).out(0));
        assertEquals(0, b.in(11).ticks(2).out(0), "stays off between the two points");
    }

    @Test
    void maths() {
        gives("add", NO, 7, 3, 4);
        gives("add", new double[] {4}, 3, 3, NONE, NONE, NONE);
        gives("subtract", NO, -1, 3, 4);
        gives("scale", NO, 420, 6, 70);
        gives("divide", NO, 2.5, 5, 2);
        gives("divide", NO, NONE, 5, 0);
        gives("remainder", NO, 7, -1, 8);
        gives("smaller", new double[] {3}, -2, 4, -2, 9);
        gives("larger", new double[] {3}, 9, 4, -2, 9);
        gives("limit", NO, 15, 40, 0, 15);
        gives("remap", NO, 60, 9, 0, 15, 0, 100);
        gives("round", NO, 3, 2.5);
        gives("round", new double[] {1}, -3, -2.5);
        gives("round", new double[] {2}, -2, -2.5);
        gives("absolute", NO, 4, -4);
        assertEquals(1, new Bench("absolute").in(-4).ticks(1).out(1));
        gives("distance", NO, 5, 3, -4);
        gives("heading", NO, 0, 0, -10);
        gives("heading", NO, 90, 10, 0);
        gives("heading", NO, 180, 0, 10);
        gives("heading", NO, 270, -10, 0);
        gives("constant", new double[] {-1180.25}, -1180.25);
        Bench speed = new Bench("change").in(100).ticks(30);
        assertEquals(0, speed.out(0));
        for (int i = 1; i <= 40; i++) {
            speed.in(100 + i * 0.5).ticks(1);
        }
        assertEquals(10, speed.out(0), 1e-9, "half a block a tick is ten a second");
        assertEquals(0, speed.ticks(25).out(0));
        assertEquals(6, speed.in(126).ticks(5).out(0));
        assertEquals(0, speed.ticks(25).out(0), "one jump is forgotten after a second");
        assertFalse(speed.board.awake(), "a steady reading lets the board sleep");
        Bench dice = new Bench("dice");
        Set<Double> seen = new HashSet<>();
        for (int i = 0; i < 300; i++) {
            seen.add(dice.in(1, 1, 6).ticks(1).out(0));
            dice.in(0).ticks(1);
        }
        assertEquals(Set.of(1.0, 2.0, 3.0, 4.0, 5.0, 6.0), seen);
    }

    @Test
    void routing() {
        for (int way = 2; way <= 8; way++) {
            Bench s = new Bench("splitter", way).in(7).ticks(1);
            for (int i = 0; i < way; i++) {
                assertEquals(7, s.out(i));
            }
            Bench r = new Bench("router", way).in(7, way).ticks(1);
            for (int i = 0; i < way; i++) {
                assertEquals(i == way - 1 ? 7 : 0, r.out(i));
            }
        }
        gives("switch", NO, 3, 3, 9, 0);
        gives("switch", NO, 9, 3, 9, 1);
        gives("selector", NO, 30, 3, 10, 20, 30, 40);
        gives("selector", NO, NONE, 5, 10, 20, 30, 40);
        gives("valve", NO, NONE, 8, 0);
        gives("valve", NO, 8, 8, 1);
        for (int v = 0; v < 16; v++) {
            Bench b = new Bench("split_bits").in(v).ticks(1);
            gives("join_bits", NO, v, b.out(0), b.out(1), b.out(2), b.out(3));
        }
        Bench d = new Bench("split_digits", 4).in(-1180).ticks(1);
        assertEquals(List.of(0.0, 8.0, 1.0, 1.0), List.of(d.out(0), d.out(1), d.out(2), d.out(3)));
        gives("join_digits", new double[] {4}, -1180, 1, 0, 8, 1, 1);
    }

    @Test
    void timing() {
        Bench hold = new Bench("hold").in(1, 0).ticks(1).in(0, 0).ticks(5);
        assertEquals(1, hold.out(0));
        assertEquals(0, hold.in(0, 1).ticks(1).out(0));
        assertEquals(0, hold.in(1, 1).ticks(1).out(0), "off wins");
        assertEquals(1, new Bench("hold", 1).in(1, 1).ticks(1).out(0), "on wins");
        Bench toggle = new Bench("toggle").in(1).ticks(9);
        assertEquals(1, toggle.out(0), "a held button counts once");
        assertEquals(0, toggle.in(0).ticks(1).in(1).ticks(1).out(0));
        for (int when = 0; when < 3; when++) {
            Bench pulse = new Bench("pulse", when).in(1).ticks(1);
            assertEquals(when == 1 ? 0 : 1, pulse.out(0));
            assertEquals(0, pulse.ticks(1).out(0));
            assertEquals(when == 0 ? 0 : 1, pulse.in(0).ticks(1).out(0));
        }
        Bench timer = new Bench("timer", 60).in(1).ticks(1).in(0);
        for (int i = 0; i < 60; i++) {
            assertEquals(1, timer.out(0), "tick " + i);
            timer.ticks(1);
        }
        assertEquals(0, timer.out(0), "three seconds are 60 ticks");
        assertFalse(timer.ticks(1).board.awake());
        Bench wait = new Bench("wait", 40).in(1).ticks(39);
        assertEquals(0, wait.out(0));
        assertEquals(1, wait.ticks(1).out(0));
        assertEquals(0, wait.in(0).ticks(1).out(0));
        for (int n : new int[] {1, 2, 20, 200}) {
            Bench delay = new Bench("delay", n).in(5).ticks(n + 5).in(8).ticks(n - 1);
            assertEquals(5, delay.out(0), "delay " + n);
            assertEquals(8, delay.ticks(1).out(0), "delay " + n);
        }
        Bench clock = new Bench("clock", 3, 5).in(1);
        StringBuilder s = new StringBuilder();
        for (int i = 0; i < 16; i++) {
            s.append((int) clock.ticks(1).out(0));
        }
        assertEquals("1110000011100000", s.toString());
        assertEquals(0, clock.in(0).ticks(1).out(0));
        Bench count = new Bench("counter");
        for (int i = 0; i < 4; i++) {
            count.in(1, 0, 0, 1, 3).ticks(1).in(0).ticks(1);
        }
        assertEquals(3, count.out(0), "stops at the end");
        assertEquals(1, count.out(1));
        assertEquals(2, count.in(0, 1).ticks(1).out(0));
        assertEquals(1, count.in(0, 0, 1).ticks(1).out(0));
        Bench round = new Bench("counter", 1).in(0, 0, 0, 1, 3).ticks(1);
        for (int i = 0; i < 3; i++) {
            round.in(1).ticks(1).in(0).ticks(1);
        }
        assertEquals(1, round.out(0), "starts again after the end");
        Bench watch = new Bench("stopwatch").in(1).ticks(50).in(0).ticks(10);
        assertEquals(2.5, watch.out(0));
    }

    @Test
    void memoryWritesAndReads() {
        Bench m = new Bench("memory").in(42, 0, 0).ticks(3);
        assertEquals(NONE, m.out(0), "empty until written");
        assertEquals(42, m.in(42, 1).ticks(1).out(0));
        assertEquals(42, m.in(50, 1).ticks(3).out(0), "each press writes once");
        assertEquals(50, m.in(50, 0).ticks(1).in(50, 1).ticks(1).out(0));
        assertEquals(NONE, m.in(50, 0, 1).ticks(1).out(0));
        Bench follow = new Bench("memory", 1).in(1, 1).ticks(1).in(2, 1).ticks(1).in(3, 0).ticks(4);
        assertEquals(2, follow.out(0), "while on, it follows; then it keeps the last");
        for (String tier : List.of("memory_bank", "memory_vault")) {
            int slots = LogicTuning.get().slots(RingBearerApi.id(tier));
            Bench b = new Bench(tier);
            for (int i = 1; i <= slots; i++) {
                b.in(i * 100, 1, i, 1, 0).ticks(1).in(0, 0).ticks(1);
            }
            for (int i = 1; i <= slots; i++) {
                assertEquals(i * 100, b.in(0, 0, 1, i, 0).ticks(1).out(0));
            }
            assertEquals(slots, b.out(1));
            assertEquals(NONE, b.in(9, 1, slots + 1, slots + 1, 0).ticks(1).out(0), "no such slot");
            assertEquals(slots, b.out(1));
            Board copy = new Board(b.board.circuit());
            copy.load(b.board.save());
            copy.input(1, 0);
            copy.input(3, slots);
            copy.tick();
            assertEquals(slots * 100, copy.value(1, 0), "survives saving");
            assertEquals(0, b.in(0, 0, 1, 1, 1).ticks(1).out(1), "clear empties it");
        }
    }

    @Test
    void recallReadsAMemoryByItsPart() {
        Circuit c = Circuit.empty(2, 1).terminal(false, 1, new Terminal("", Signal.SWITCH, 0))
                .terminal(true, 0, new Terminal("", Signal.NUMBER, 0));
        c = c.with(Part.fresh(1, type("memory"), 5, 1).named("Home X"))
                .with(Part.fresh(2, type("recall"), 20, 1).set(0, 1));
        c = c.joined(-1, 0, 1, 0, 0).joined(-2, 0, 1, 1, 0).joined(2, 0, -1, 0, 0);
        assertEquals(3, c.sound().wires().size());
        assertEquals(Signal.LEVEL, c.kindOut(2, 0), "a recall carries what its memory was given");
        Board b = new Board(c);
        b.input(0, 9);
        b.input(1, 1);
        b.tick();
        b.tick();
        assertEquals(9, b.output(0));
        b.set(c.without(Set.of(1)));
        b.tick();
        assertEquals(NONE, b.output(0), "its memory is gone");
    }

    @Test
    void aLoopCountsWithoutFreezing() {
        // memory -> add 1 -> back into the memory, written by a clock: a variable that counts itself
        Circuit c = Circuit.empty(1, 1).terminal(true, 0, new Terminal("", Signal.NUMBER, 0))
                .with(Part.fresh(1, type("memory"), 5, 1)).with(Part.fresh(2, type("add"), 15, 1).rest(1, 1))
                .with(Part.fresh(3, type("clock"), 5, 9).set(0, 2).set(1, 8));
        c = c.joined(1, 0, 2, 0, 0).joined(2, 0, 1, 0, 0).joined(3, 0, 1, 1, 0).joined(1, 0, -1, 0, 0);
        assertEquals(4, c.sound().wires().size());
        Board b = new Board(c);
        for (int i = 0; i < 100; i++) {
            b.tick();
        }
        assertEquals(10, b.output(0), 1);
    }

    @Test
    void strandsFitOnlyWhereTheyShould() {
        Circuit c = Circuit.empty(2, 1).terminal(false, 1, new Terminal("", Signal.SWITCH, 0))
                .with(Part.fresh(1, type("and"), 9, 1)).with(Part.fresh(2, type("switch"), 20, 1))
                .with(Part.fresh(3, type("not"), 30, 1));
        assertFalse(c.canJoin(-1, 0, 1, 0), "a level doesn't fit an on/off socket");
        assertTrue(c.canJoin(-2, 0, 1, 0));
        assertFalse(c.canJoin(-1, 0, 9, 0), "no such part");
        assertFalse(c.canJoin(-1, 0, 1, 7), "no such socket");
        c = c.joined(-2, 0, 2, 0, 0);
        assertTrue(c.canJoin(2, 0, 3, 0), "a Switch given on/off gives on/off");
        c = c.joined(2, 0, 3, 0, 0);
        assertFalse(c.canJoin(-1, 0, 2, 1), "a level into it would break the Not after it");
        assertEquals(1, c.terminal(false, 1, new Terminal("", Signal.LEVEL, 0)).wires().size(),
                "changing the terminal's kind drops the wire that stopped fitting, not the other");
        assertEquals(15, Signal.SWITCH.convert(1, Signal.LEVEL));
        assertEquals(1, Signal.SWITCH.convert(1, Signal.NUMBER));
        assertEquals(15, Signal.NUMBER.convert(400, Signal.LEVEL));
    }

    @Test
    void anInputTakesOneWireAndBadDataIsDropped() {
        Circuit c = Circuit.empty(4, 2).with(Part.fresh(1, type("add"), 9, 1)).joined(-1, 0, 1, 0, 0)
                .joined(-2, 0, 1, 0, 3);
        assertEquals(List.of(new Wire(-2, 0, 1, 0, 3)), c.wires());
        Circuit bad = new Circuit(List.of(c.parts().get(0), c.parts().get(0),
                new Part(7, RingBearerApi.id("no_such_part"), 0, 0, NO, NO, "")),
                List.of(new Wire(-1, 0, 1, 0, 0), new Wire(-2, 0, 1, 0, 0), new Wire(-99, 0, 1, 1, 0),
                        new Wire(7, 0, 1, 1, 0), new Wire(1, 5, -1, 0, 0)), c.inputs(), c.outputs()).sound();
        assertEquals(1, bad.parts().size());
        assertEquals(1, bad.wires().size());
        // taking inputs away drops their wires
        assertEquals(0, c.change(1, p -> p.set(0, 2)).fit(1, 2).wires().size());
    }

    @Test
    void everyPartSurvivesSavingWithItsValues() {
        Circuit c = Circuit.empty(16, 8);
        int id = 1;
        for (PartType t : PartTypes.all()) {
            c = c.with(Part.fresh(id++, t, 5, 2).named("n" + id));
        }
        assertTrue(PartTypes.all().size() >= 40, "parts: " + PartTypes.all().size());
        var json = Circuit.CODEC.encodeStart(JsonOps.INSTANCE, c).getOrThrow();
        Circuit back = Circuit.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(json.toString())).getOrThrow();
        assertEquals(c, back.sound());
        Board b = new Board(c);
        b.random(RandomSource.create(1));
        for (int i = 0; i < 50; i++) {
            b.tick();
        }
        Board copy = new Board(back);
        copy.load(b.save());
        assertEquals(java.util.Arrays.toString(b.values()), java.util.Arrays.toString(copy.values()));
        for (int i = 0; i < 50; i++) {
            b.tick();
            copy.tick();
        }
        assertEquals(java.util.Arrays.toString(b.values()), java.util.Arrays.toString(copy.values()));
    }

    @Test
    void editingKeepsWhatPartsRemember() {
        Bench m = new Bench("memory").in(42, 1).ticks(1);
        m.board.set(m.board.circuit().with(Part.fresh(2, type("not"), 20, 2)));
        m.board.tick();
        assertEquals(42, m.out(0));
    }

    @Test
    void pastingRenumbersPartsWiresAndRecalls() {
        Circuit c = Circuit.empty(1, 1).with(Part.fresh(1, type("memory"), 5, 1))
                .with(Part.fresh(2, type("recall"), 5, 9).set(0, 1)).with(Part.fresh(3, type("add"), 20, 1))
                .joined(2, 0, 3, 0, 4);
        List<Integer> ids = new ArrayList<>();
        Circuit p = c.pasted(c.parts(), c.wires(), 1, 1, ids);
        assertEquals(List.of(4, 5, 6), ids);
        assertEquals(4, p.part(5).orElseThrow().settings()[0]);
        assertTrue(p.wires().contains(new Wire(5, 0, 6, 0, 4)));
    }

    @Test
    void wiresGoRoundPartsAndNeverLieTogether() {
        Circuit c = Circuit.empty(8, 4);
        int id = 1;
        for (int x = 0; x < 3; x++) {
            for (int y = 0; y < 3; y++) {
                c = c.with(Part.fresh(id++, type("add"), 6 + x * 14, 1 + y * 8));
            }
        }
        for (int i = 0; i < 9; i++) {
            c = c.joined(i < 3 ? -1 - i : i - 2, 0, i + 1, 0, 0).joined((i + 4) % 9 + 1, 0, i + 1, 1, 0);
        }
        long t = System.nanoTime();
        Map<Wire, List<int[]>> r = BoardRoutes.lay(c, 48, 26);
        long ms = (System.nanoTime() - t) / 1_000_000;
        assertTrue(ms < 1500, "took " + ms + " ms");
        assertEquals(18, r.size());
        Map<String, Integer> owners = new java.util.HashMap<>();
        for (var e : r.entrySet()) {
            Wire w = e.getKey();
            List<int[]> p = e.getValue();
            assertEquals(java.util.Arrays.toString(BoardRoutes.outHole(c, w.from(), 0, 48, 26)),
                    java.util.Arrays.toString(p.get(0)));
            assertEquals(java.util.Arrays.toString(BoardRoutes.inHole(c, w.to(), w.in(), 48, 26)),
                    java.util.Arrays.toString(p.get(p.size() - 1)));
            for (int i = 0; i + 1 < p.size(); i++) {
                int[] a = p.get(i);
                int[] b = p.get(i + 1);
                assertTrue(a[0] == b[0] || a[1] == b[1], "slanted");
                int steps = Math.abs(a[0] - b[0]) + Math.abs(a[1] - b[1]);
                for (int k = 0; k <= steps; k++) {
                    int x = a[0] + Integer.signum(b[0] - a[0]) * k;
                    int y = a[1] + Integer.signum(b[1] - a[1]) * k;
                    for (Part q : c.parts()) {
                        assertFalse(x >= q.x() && x < q.x() + BoardRoutes.PART_WIDTH && y >= q.y()
                                && y < q.y() + q.height(), "through part " + q.id());
                    }
                    Integer other = owners.put(x + "," + y + (a[0] == b[0] ? "|" : "-"), w.from());
                    assertTrue(other == null || other == w.from(), "two wires lie together at " + x + "," + y);
                }
            }
        }
    }

    @Test
    void everyTextExists() throws Exception {
        JsonObject lang;
        try (var in = LogicTest.class.getResourceAsStream("/assets/ringbearer_api/lang/en_us.json")) {
            lang = JsonParser.parseReader(new InputStreamReader(in)).getAsJsonObject();
        }
        Set<String> missing = new java.util.TreeSet<>();
        for (PartType t : PartTypes.all()) {
            List<String> keys = new ArrayList<>(List.of(t.key(), t.key() + ".desc",
                    "logic.group." + t.group().name().toLowerCase()));
            t.inputs(t.freshSettings()).forEach(s -> keys.add("logic.socket." + s.key()));
            t.outputs(t.freshSettings()).forEach(s -> keys.add("logic.socket." + s.key()));
            t.settings().forEach(s -> {
                keys.add("logic.setting." + s.key());
                s.choices().forEach(x -> keys.add("logic.choice." + x));
            });
            keys.stream().filter(k -> !lang.has(k)).forEach(missing::add);
        }
        assertEquals(Set.of(), missing);
    }
}
