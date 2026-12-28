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
        gives("scale", new double[] {4}, 24, 2, 3, 4, NONE);
        gives("average", new double[] {4}, 4, 2, 6, NONE, NONE);
        gives("distance", new double[] {3}, 7, 2, -3, 6);
        gives("distance", NO, 3, -3, NONE);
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
        gives("selector", new double[] {4}, 30, 3, 10, 20, 30, 40);
        gives("selector", new double[] {4}, NONE, 5, 10, 20, 30, 40);
        gives("valve", NO, NONE, 8, 0);
        gives("valve", NO, 8, 8, 1);
        for (int v = 0; v < 16; v++) {
            Bench b = new Bench("split_bits", 4).in(v).ticks(1);
            gives("join_bits", new double[] {4}, v, b.out(0), b.out(1), b.out(2), b.out(3));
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
    void partsGrowOneFreeSocketAtATime() {
        Circuit c = Circuit.empty(4, 2).with(Part.fresh(1, type("add"), 9, 1)).with(Part.fresh(2, type("not"), 9, 6));
        assertEquals(2, ins(c.joined(-1, 0, 1, 0, 0).grown(48, 26)), "one is still free");
        c = c.joined(-1, 0, 1, 0, 0).joined(-2, 0, 1, 1, 0).grown(48, 26);
        assertEquals(3, ins(c));
        assertEquals(6, c.part(2).orElseThrow().y(), "it had room");
        c = c.joined(-3, 0, 1, 2, 0).grown(48, 26);
        assertEquals(4, ins(c));
        assertEquals(7, c.part(2).orElseThrow().y(), "what is under it moves down");
        assertEquals(c, c.grown(48, 26), "nothing left to do");
        Circuit gap = c.cut(c.into(1, 1).orElseThrow()).grown(48, 26);
        assertEquals(4, ins(gap), "a gap in the middle stays");
        assertEquals(-3, gap.into(1, 2).orElseThrow().from(), "and no wire changes sockets");
        assertEquals(2, ins(c.cut(c.into(1, 2).orElseThrow()).cut(c.into(1, 1).orElseThrow()).grown(48, 26)),
                "spare ones go again");
        assertEquals(3, ins(Circuit.empty(1, 1).with(Part.fresh(1, type("add"), 9, 1).rest(1, 5)).grown(48, 26)),
                "a value of its own counts as used");
        assertEquals(4, ins(c.grown(48, 8)));
        Circuit tight = Circuit.empty(4, 2).with(Part.fresh(1, type("add"), 9, 1)).with(Part.fresh(2, type("not"), 9, 4))
                .joined(-1, 0, 1, 0, 0).joined(-2, 0, 1, 1, 0);
        assertEquals(tight, tight.grown(48, 6), "no room: it waits");
        Circuit s = Circuit.empty(1, 2).with(Part.fresh(1, type("splitter"), 9, 1)).joined(-1, 0, 1, 0, 0)
                .joined(1, 0, -1, 0, 0).joined(1, 1, -2, 0, 0).grown(48, 26);
        assertEquals(3, s.part(1).orElseThrow().outs().size(), "outputs grow too");
        // up to the limit in the tuning file, and no further
        Circuit all = Circuit.empty(16, 1).with(Part.fresh(1, type("larger"), 9, 1));
        for (int i = 0; i < 16; i++) {
            all = all.joined(-1 - i, 0, 1, i, 0).grown(48, 26);
        }
        assertEquals(16, all.wires().size());
        assertEquals(16, ins(all));
        for (PartType t : PartTypes.all()) {
            if (t.grows() >= 0) {
                Part p = Part.fresh(1, t, 9, 1).set(t.grows(), PartType.MOST);
                assertEquals(PartType.MOST, (int) p.settings()[t.grows()], t.id().toString());
            }
        }
    }

    private static int ins(Circuit c) {
        return c.part(1).orElseThrow().ins().size();
    }

    @Test
    void insertingBypassingAndSwapping() {
        Circuit c = Circuit.empty(3, 1).terminal(true, 0, new Terminal("", Signal.NUMBER, 0))
                .with(Part.fresh(1, type("add"), 9, 1)).with(Part.fresh(2, type("round"), 25, 1))
                .joined(-1, 0, 1, 0, 3).joined(-2, 0, 1, 1, 4).joined(1, 0, -1, 0, 5);
        Circuit in = c.inserted(2, c.into(-1, 0).orElseThrow()).orElseThrow();
        assertEquals(new Wire(1, 0, 2, 0, 5), in.into(2, 0).orElseThrow());
        assertEquals(new Wire(2, 0, -1, 0, 5), in.into(-1, 0).orElseThrow());
        assertEquals(c.without(Set.of(2)), in.bypassed(Set.of(2)), "taken out again, the wire is back");
        assertTrue(c.with(Part.fresh(3, type("not"), 25, 9)).inserted(3, c.into(-1, 0).orElseThrow()).isEmpty(),
                "a number doesn't go through a Not");
        Circuit most = c.swapped(1, type("larger"));
        assertEquals(3, most.wires().size(), "the same shape keeps every wire");
        assertEquals(2, c.swapped(1, type("absolute")).wires().size(), "B has nowhere to go");
        assertEquals(-1, c.free(1, -3, 0, true), "both are taken");
        assertEquals(0, c.free(2, -3, 0, true));
        assertEquals(0, c.free(2, -1, 0, false));
        Part near = c.nearest(Part.fresh(9, type("not"), 9, 1), 48, 26).orElseThrow();
        assertTrue(c.parts().stream().noneMatch(near::overlaps));
    }

    @Test
    void framesStayThroughEveryEdit() {
        Circuit.Frame f = new Circuit.Frame(2, 1, 20, 9, "Safety", 3);
        Circuit c = Circuit.empty(2, 1).framed(List.of(f)).with(Part.fresh(1, type("not"), 5, 3))
                .joined(-1, 0, 1, 0, 0).terminal(false, 0, new Terminal("Hot", Signal.SWITCH, 1)).fit(4, 2).sound()
                .grown(48, 26);
        assertEquals(List.of(f), c.frames());
        assertEquals(List.of(f), c.without(Set.of(1)).frames());
        assertTrue(f.holds(c.part(1).orElseThrow()));
        assertFalse(f.at(9, 1).holds(c.part(1).orElseThrow()));
        var json = Circuit.CODEC.encodeStart(JsonOps.INSTANCE, c).getOrThrow();
        assertEquals(c, Circuit.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow());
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

    /** Every node says on its face what it does, and what it needs for that has a text. */
    @Test
    void everyNodeSaysWhatItDoes() throws java.io.IOException {
        com.google.gson.JsonObject texts;
        try (var in = new java.io.InputStreamReader(LogicTest.class.getResourceAsStream(
                "/assets/ringbearer_api/lang/en_us.json"), java.nio.charset.StandardCharsets.UTF_8)) {
            texts = JsonParser.parseReader(in).getAsJsonObject();
        }
        for (PartType t : PartTypes.all()) {
            assertTrue(texts.has(t.key() + ".does") && texts.get(t.key() + ".does").getAsString().length() < 22, t.key());
            for (var s : t.settings()) {
                s.choices().forEach(c -> assertTrue(texts.has("logic.does." + c), c));
            }
        }
        Circuit c = Circuit.empty(5, 0).with(Part.fresh(1, type("add"), 5, 5));
        assertEquals(2, lettersOf(c));
        for (int i = 0; i < 3; i++) {
            c = c.joined(-1 - i, 0, 1, i, 0).grown(64, 64);
        }
        assertEquals(3, lettersOf(c), "the spare socket isn't in it");
    }

    private static long lettersOf(Circuit c) {
        var does = (net.minecraft.network.chat.contents.TranslatableContents) c.does(c.parts().get(0)).getContents();
        return ((net.minecraft.network.chat.Component) does.getArgs()[0]).getSiblings().stream().filter(x ->
                x.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents k
                        && k.getKey().startsWith("logic.socket.")).count();
    }

    @Test
    void wiresMeetSocketsStraightAndCrossingsAreMarked() {
        // one output to two parts, and another wire across the way down
        Circuit c = Circuit.empty(1, 1).with(Part.fresh(1, type("not"), 5, 2)).with(Part.fresh(2, type("not"), 25, 2))
                .with(Part.fresh(3, type("not"), 25, 20)).with(Part.fresh(4, type("not"), 5, 11))
                .with(Part.fresh(5, type("not"), 25, 11)).joined(1, 0, 2, 0, 0).joined(1, 0, 3, 0, 0)
                .joined(4, 0, 5, 0, 1);
        Map<Wire, List<int[]>> r = BoardRoutes.lay(c, 48, 30);
        for (List<int[]> p : r.values()) {
            for (int i = 1; i + 1 < p.size(); i++) {
                assertTrue(p.get(i)[0] > 13 && p.get(i)[0] < 24, "a bend right at a socket");
            }
            assertEquals(p.get(0)[1], p.get(1)[1]);
        }
        BoardRoutes.Marks m = BoardRoutes.marks(r);
        assertEquals(1, m.knots().size());
        assertEquals(4, m.knots().get(0).y());
        assertEquals(1, m.hops().size());
        assertEquals(13, m.hops().get(0).y());
        assertEquals(m.knots().get(0).x(), m.hops().get(0).x());
    }

    /** A node of {@link #aPlayerCanWorkOutAHeading}: each input is a wire's origin (a node, or an input below 0) or a value. */
    private static Circuit put(Circuit c, int id, String type, double[] settings, Object... in) {
        Part p = Part.fresh(id, type(type), 2 + id % 11 * 10, 2 + id / 11 * 12);
        for (int i = 0; i < settings.length; i++) {
            p = p.set(i, settings[i]);
        }
        for (int i = 0; i < in.length; i++) {
            if (in[i] instanceof Double v) {
                p = p.rest(i, v);
            }
        }
        Circuit d = c.with(p);
        for (int i = 0; i < in.length; i++) {
            if (in[i] instanceof Integer from) {
                assertTrue(d.canJoin(from, 0, id, i), "into " + id);
                d = d.joined(from, 0, id, i, 0);
            }
        }
        return d;
    }

    /** There is no Heading node: from two places to compass degrees must stay possible with plain nodes, on one panel. */
    @Test
    void aPlayerCanWorkOutAHeading() {
        Circuit c = Circuit.empty(4, 1);
        for (int i = 0; i < 4; i++) {
            c = c.terminal(false, i, new Terminal("", Signal.NUMBER, 0));
        }
        c = c.terminal(true, 0, new Terminal("", Signal.NUMBER, 0));
        // inputs: from X, from Z, to X, to Z
        c = put(c, 1, "subtract", NO, -3, -1); // east
        c = put(c, 2, "subtract", NO, -2, -4); // north
        c = put(c, 3, "scale", NO, 1, 1);
        c = put(c, 4, "scale", new double[] {3}, 1, 2, 57.3);
        c = put(c, 5, "scale", NO, 2, 2);
        c = put(c, 6, "scale", NO, 3, 0.28);
        c = put(c, 7, "scale", NO, 5, 0.28);
        c = put(c, 8, "add", NO, 6, 5);
        c = put(c, 9, "add", NO, 7, 3);
        c = put(c, 10, "compare", new double[] {5}, 2, 0.0); // south?
        c = put(c, 11, "compare", new double[] {5}, 1, 0.0); // west?
        c = put(c, 12, "divide", NO, 4, 8);
        c = put(c, 13, "divide", NO, 4, 9);
        c = put(c, 14, "switch", NO, 0.0, 180.0, 10);
        c = put(c, 15, "switch", NO, 90.0, 270.0, 11);
        c = put(c, 16, "add", NO, 12, 14); // good near north and south
        c = put(c, 17, "compare", new double[] {0}, 3, 5);
        c = put(c, 18, "subtract", NO, 15, 13); // good near east and west
        c = put(c, 19, "switch", NO, 16, 18, 17);
        c = put(c, 20, "round", NO, 19);
        c = put(c, 21, "remainder", NO, 20, 360.0).joined(21, 0, -1, 0, 0);
        assertEquals(21, c.cost());
        Board b = new Board(c);
        Set<Integer> seen = new java.util.HashSet<>();
        for (int i = 0; i < 3600; i++) {
            double way = Math.toRadians(i / 10.0);
            double[] in = {10840, -6767, 10840 + Math.rint(20000 * Math.sin(way)), -6767 - Math.rint(20000 * Math.cos(way))};
            for (int k = 0; k < 4; k++) {
                b.input(k, in[k]);
            }
            for (int t = 0; t < 12; t++) {
                b.tick();
            }
            double got = b.output(0);
            assertTrue(got >= 0 && got < 360 && got == Math.rint(got), i + ": " + got);
            assertEquals(0, (got - i / 10.0 + 540) % 360 - 180, 0.85, "course " + i / 10.0);
            seen.add((int) got);
        }
        assertEquals(360, seen.size());
    }

    @Test
    void aSavedGroupWorksOnAnotherBoard() {
        // a counter in a group: memory, add 1 and a clock; and a memory outside it that one recall reads
        Circuit c = Circuit.empty(1, 1).with(Part.fresh(1, type("memory"), 5, 3)).with(Part.fresh(2, type("add"), 15, 3)
                .rest(1, 1)).with(Part.fresh(3, type("clock"), 5, 10).set(0, 2).set(1, 8))
                .with(Part.fresh(4, type("memory"), 40, 3)).with(Part.fresh(5, type("recall"), 15, 10).set(0, 4))
                .joined(1, 0, 2, 0, 0).joined(2, 0, 1, 0, 0).joined(3, 0, 1, 1, 0).joined(1, 0, -1, 0, 0)
                .framed(List.of(new Circuit.Frame(4, 2, 22, 14, "Counter", 5)));
        Circuit g = c.group(0);
        assertEquals(4, g.parts().size());
        assertEquals(3, g.wires().size());
        assertEquals(new Circuit.Frame(0, 0, 22, 14, "Counter", 5), g.frames().get(0));
        assertEquals(0, g.part(5).orElseThrow().settings()[0], "it still points at a memory it hasn't got");
        g = Circuit.CODEC.parse(JsonOps.INSTANCE, Circuit.CODEC.encodeStart(JsonOps.INSTANCE, g).getOrThrow())
                .getOrThrow().sound();
        List<Integer> ids = new ArrayList<>();
        Circuit other = Circuit.empty(1, 1).terminal(true, 0, new Terminal("", Signal.NUMBER, 0))
                .with(Part.fresh(1, type("not"), 5, 2)).pasted(g.parts(), g.wires(), 20, 5, ids).joined(2, 0, -1, 0, 0);
        assertEquals(List.of(2, 3, 4, 5), ids);
        Board b = new Board(other);
        for (int i = 0; i < 100; i++) {
            b.tick();
        }
        assertEquals(10, b.output(0), 1);
    }

    @Test
    void delaysCountTheTicksOfEveryWay() {
        Circuit c = Circuit.empty(2, 3).with(Part.fresh(1, type("not"), 5, 1)).with(Part.fresh(2, type("not"), 15, 1))
                .with(Part.fresh(3, type("and"), 25, 1)).joined(-1, 0, 1, 0, 0).joined(1, 0, 2, 0, 0)
                .joined(2, 0, 3, 0, 0).joined(-2, 0, 3, 1, 0).joined(3, 0, -1, 0, 0).joined(2, 0, -2, 0, 0);
        Delays d = new Delays(c);
        assertEquals(new Delays.Span(1, 3, false), d.output(0));
        assertFalse(d.output(0).even());
        assertEquals(new Delays.Span(2, 2, false), d.output(1));
        assertEquals(null, d.output(2));
        // what it says is what happens: two ticks through two gates
        Board b = new Board(c);
        for (int i = 0; i < 10; i++) {
            b.tick();
        }
        double was = b.value(2, 0);
        b.input(0, Signal.on(was) ? 0 : 1);
        b.tick();
        assertEquals(was, b.value(2, 0));
        b.tick();
        assertFalse(Signal.same(was, b.value(2, 0)));
        Circuit loop = Circuit.empty(1, 1).with(Part.fresh(1, type("or"), 5, 1)).with(Part.fresh(2, type("not"), 15, 1))
                .joined(-1, 0, 1, 0, 0).joined(1, 0, 2, 0, 0).joined(2, 0, 1, 1, 0).joined(2, 0, -1, 0, 0);
        assertTrue(new Delays(loop).output(0).loop());
    }

    private static Circuit written(Circuit c) {
        return Circuit.CODEC.parse(JsonOps.INSTANCE, Circuit.CODEC.encodeStart(JsonOps.INSTANCE, c).getOrThrow())
                .getOrThrow().sound();
    }

    private static PartType kind(Circuit c, String name) {
        return c.customs().types().stream().filter(t -> t.custom().name().equals(name)).findFirst().orElseThrow();
    }

    /**
     * Packing any nodes of any board into one, and nodes with that one in them into another, changes nothing about what
     * the board does in any tick, nor what it costs; taking them apart gives the same again.
     */
    @Test
    void aCustomNodeDoesWhatItsNodesDid() {
        List<PartType> types = PartTypes.all().stream().filter(t -> !t.id().getPath().equals("dice")
                && !t.id().getPath().equals("recall")).toList();
        int nested = 0;
        for (int seed = 0; seed < 80; seed++) {
            java.util.Random r = new java.util.Random(seed);
            Circuit c = Circuit.empty(6, 4);
            for (int i = 0; i < 4; i++) {
                c = c.terminal(true, i, new Terminal("", Signal.NUMBER, 0));
            }
            for (int i = 0; i < 6; i++) {
                c = c.terminal(false, i, new Terminal("", Signal.values()[i % 3], 0));
            }
            int n = 6 + r.nextInt(14);
            for (int i = 1; i <= n; i++) {
                c = c.with(Part.fresh(i, types.get(r.nextInt(types.size())), 2 + (i - 1) % 6 * 10, (i - 1) / 6 * 12));
            }
            for (int i = 0; i < n * 6; i++) {
                int from = r.nextInt(n + 6) - 5;
                from = from <= 0 ? from - 1 : from;
                int to = r.nextInt(8) == 0 ? -1 - r.nextInt(4) : 1 + r.nextInt(n);
                int outs = from < 0 ? 1 : c.part(from).orElseThrow().outs().size();
                int ins = to < 0 ? 1 : c.part(to).orElseThrow().ins().size();
                if (outs > 0 && ins > 0) {
                    int out = r.nextInt(outs);
                    int in = r.nextInt(ins);
                    if (c.canJoin(from, out, to, in)) {
                        c = c.joined(from, out, to, in, 0);
                    }
                }
            }
            Set<Integer> some = new java.util.HashSet<>();
            for (int i = 1; i <= n; i++) {
                if (r.nextInt(3) == 0) {
                    some.add(i);
                }
            }
            some.add(1);
            Circuit.Packed one = c.packed(some, Customs.fresh(), "First", 2).orElseThrow();
            Set<Integer> more = new java.util.HashSet<>(Set.of(one.id()));
            one.circuit().parts().stream().filter(p -> r.nextInt(3) == 0).forEach(p -> more.add(p.id()));
            Circuit.Packed two = one.circuit().packed(more, Customs.fresh(), "Second", 3).orElseThrow();
            nested += two.circuit().customs().all().size();
            Circuit read = written(two.circuit());
            assertEquals(two.circuit(), read, "seed " + seed);
            assertEquals(c.cost(), one.circuit().cost() - (one.circuit().part(one.id()).orElseThrow().type().custom().inside()
                    .cost() == 0 ? 1 : 0), "packing changed the size");
            // taken apart again, both of them
            List<Integer> ids = new ArrayList<>();
            Circuit apart = read.unpacked(two.id(), 256, 256, ids).orElseThrow();
            int first = apart.parts().stream().filter(p -> Customs.custom(p.kind())).findFirst().orElseThrow().id();
            apart = apart.unpacked(first, 256, 256, new ArrayList<>()).orElseThrow();
            assertEquals(c.parts().size(), apart.parts().size());
            assertTrue(apart.customs().all().isEmpty(), "definitions left that nothing uses");
            List<Board> all = new ArrayList<>(List.of(new Board(c), new Board(one.circuit()), new Board(two.circuit()),
                    new Board(read), new Board(apart)));
            for (int t = 0; t < 60; t++) {
                for (int i = 0; i < 6; i++) {
                    if (r.nextInt(4) == 0) {
                        double v = r.nextInt(5) == 0 ? NONE : r.nextInt(16);
                        for (Board b : all) {
                            b.input(i, v);
                        }
                    }
                }
                if (t == 30) { // saved and loaded in the middle
                    Board b = new Board(read);
                    b.load(all.get(3).save());
                    all.set(3, b);
                }
                for (Board b : all) {
                    b.tick();
                }
                for (int k = 1; k < all.size(); k++) {
                    for (int i = 0; i < 4; i++) {
                        assertTrue(Signal.same(all.get(0).output(i), all.get(k).output(i)), "seed " + seed + ", tick " + t
                                + ", board " + k + ", output " + i + ": " + all.get(0).output(i) + " and " + all.get(k)
                                .output(i));
                    }
                }
            }
        }
        assertTrue(nested > 120, "hardly any were in each other: " + nested);
    }

    /** Copies share what they are, not what they hold; changing one changes all, wherever they are. */
    @Test
    void changingACustomNodeChangesEveryCopy() {
        // a counter: a memory that takes itself plus one at each press
        Circuit c = Circuit.empty(2, 2).terminal(true, 0, new Terminal("", Signal.NUMBER, 0))
                .terminal(true, 1, new Terminal("", Signal.NUMBER, 0)).terminal(false, 0, new Terminal("", Signal.SWITCH, 0))
                .terminal(false, 1, new Terminal("", Signal.SWITCH, 0))
                .with(Part.fresh(1, type("memory"), 5, 1)).with(Part.fresh(2, type("add"), 15, 1).rest(1, 1))
                .joined(1, 0, 2, 0, 0).joined(2, 0, 1, 0, 0).joined(-1, 0, 1, 1, 0).joined(1, 0, -1, 0, 0);
        Circuit.Packed p = c.packed(Set.of(1, 2), Customs.fresh(), "Counter", 4).orElseThrow();
        Circuit two = p.circuit().with(Part.fresh(9, kind(p.circuit(), "Counter"), 30, 1));
        assertEquals(1, two.customs().all().size());
        Circuit with = two.joined(-2, 0, 9, 0, 0).joined(9, 0, -2, 0, 0);
        Board b = new Board(with);
        for (int i = 0; i < 40; i++) {
            b.input(0, i / 2 % 2);
            b.input(1, i / 4 % 2);
            b.tick();
        }
        double first = b.output(0);
        double second = b.output(1);
        assertTrue(first > second && second > 0, "the copies are not apart: " + first + ", " + second);
        assertEquals(first, b.value(p.id() + "/", 1, 0));
        assertEquals(first, b.remembered(p.id() + "/1")[0]);
        // in and out of another node it keeps its count
        Circuit.Packed deep = with.packed(Set.of(p.id()), Customs.fresh(), "Outer", 1).orElseThrow();
        b.set(deep.circuit());
        assertEquals(first, b.remembered(deep.id() + "/" + p.id() + "/1")[0]);
        b.set(deep.circuit().unpacked(deep.id(), 128, 128, new ArrayList<>()).orElseThrow());
        assertEquals(first, b.remembered(p.id() + "/1")[0]);
        Circuit loose = with.unpacked(p.id(), 128, 128, new ArrayList<>()).orElseThrow();
        b.set(loose);
        assertEquals(first, b.remembered(1)[0]);
        b.set(with);
        assertEquals(first, b.output(0));
        assertEquals(second, b.output(1));
        // now by ten, in both, without losing the count
        Customs.Custom def = kind(with, "Counter").custom();
        Circuit ten = with.redefined(def.with(def.inside().change(2, q -> q.rest(1, 10))), -1, -1);
        assertEquals(with.wires(), ten.wires());
        assertTrue(ten.customs().all().iterator().next().rev() > def.rev());
        // the old one put back is newer still, so that it wins where the two meet
        Circuit back = with.over(ten);
        assertTrue(kind(back, "Counter").custom().same(def));
        assertEquals(1, ten.knowing(back.customs()).part(9).orElseThrow().type().custom().inside().part(2).orElseThrow()
                .rests()[1]);
        // bigger, it moves off what it would cover
        Circuit tight = with.with(Part.fresh(20, type("not"), 30, 4));
        Circuit wider = tight.redefined(def.with(def.inside().withTerminal(true, new Terminal("", Signal.LEVEL, 0))
                .withTerminal(true, new Terminal("", Signal.LEVEL, 0)).withTerminal(true, new Terminal("", Signal.LEVEL,
                0))), -1, -1);
        assertTrue(wider.part(9).orElseThrow().overlaps(wider.part(20).orElseThrow()));
        Circuit settled = wider.settled(64, 32);
        assertTrue(settled.parts().stream().noneMatch(q -> settled.parts().stream().anyMatch(o -> o != q && o.overlaps(q))));
        assertEquals(wider.wires(), settled.wires());
        b.set(ten);
        assertEquals(first, b.output(0));
        for (int i = 0; i < 4; i++) {
            b.input(0, i / 2);
            b.input(1, i / 2);
            b.tick();
        }
        assertTrue(b.output(0) >= first + 10 && b.output(1) >= second + 10, b.output(0) + " after " + first);
        // a socket goes: the others keep their wires
        Circuit three = with.redefined(def.with(def.inside().withTerminal(false, new Terminal("Add", Signal.NUMBER, 0))
                .joined(-2, 0, 2, 1, 0)), -1, -1).joined(-2, 0, 9, 1, 0);
        Customs.Custom wide = kind(three, "Counter").custom();
        Circuit less = three.redefined(wide.with(wide.inside().withoutTerminal(false, 0)), 0, -1);
        assertEquals(1, less.part(9).orElseThrow().ins().size());
        assertEquals(new Circuit.Wire(-2, 0, 9, 0, 0), less.into(9, 0).orElseThrow());
        // and its delay is that of what is in it
        assertEquals(1, new Delays(with).output(0).first());
        assertEquals(new Delays(c).output(0), new Delays(with).output(0));
    }

    @Test
    void aCustomNodeNeverHoldsItself() {
        Circuit c = Circuit.empty(1, 1).with(Part.fresh(1, type("not"), 5, 1));
        Circuit.Packed p = c.packed(Set.of(1), Customs.fresh(), "Loop", 0).orElseThrow();
        Customs.Custom def = kind(p.circuit(), "Loop").custom();
        Circuit self = p.circuit().redefined(def.with(def.inside().with(Part.fresh(5, kind(p.circuit(), "Loop"), 20, 1))), -1,
                -1);
        assertEquals(1, self.cost(), "it holds itself: " + self);
        new Board(self).tick();
        // two in each other, as only a changed file could have them
        Customs.Custom a = new Customs.Custom(Customs.fresh(), "A", 0, 1, c);
        Customs.Custom b = new Customs.Custom(Customs.fresh(), "B", 0, 1, new Circuit(List.of(new Part(1, a.kind(), 1, 1,
                new double[0], new double[0], "")), List.of(), List.of(), List.of()));
        a = a.with(new Circuit(List.of(new Part(1, b.kind(), 1, 1, new double[0], new double[0], "")), List.of(), List.of(),
                List.of()));
        Circuit bad = new Circuit(List.of(new Part(1, a.kind(), 1, 1, new double[0], new double[0], "")), List.of(),
                List.of(), List.of(), List.of(), Customs.of(List.of(a, b))).sound();
        new Board(bad).tick();
        // and one doubled over and over: refused by size, and harmless even so
        Circuit big = Circuit.empty(1, 1).with(Part.fresh(1, type("not"), 5, 1)).with(Part.fresh(2, type("not"), 15, 1));
        for (int i = 0; i < 12; i++) {
            var packed = big.packed(Set.copyOf(big.parts().stream().map(Part::id).toList()), Customs.fresh(), "x" + i, 0);
            assertEquals(i < Customs.DEPTH, packed.isPresent(), "depth " + i);
            if (packed.isEmpty()) {
                break;
            }
            big = packed.get().circuit();
            for (int k = 0; k < 20; k++) {
                big = big.with(Part.fresh(big.nextId(), big.parts().get(0).type(), 5, 5));
            }
        }
        assertEquals(Customs.DEPTH, big.customs().all().size());
        assertTrue(big.cost() > 512, "it counts as " + big.cost());
        new Board(big.sound()).tick();
    }

    /** One brought in from elsewhere: the newer counts for all, and two that grew apart stay two. */
    @Test
    void customNodesFromElsewhereMeet() {
        Circuit c = Circuit.empty(1, 1).with(Part.fresh(1, type("not"), 5, 1));
        Circuit here = c.packed(Set.of(1), Customs.fresh(), "Flip", 0).orElseThrow().circuit();
        Customs.Custom def = kind(here, "Flip").custom();
        Circuit file = Circuit.holding(here.customs(), def.kind());
        assertEquals(file, written(file));
        Circuit newer = file.redefined(def.with(def.inside().with(Part.fresh(2, type("not"), 20, 1))), -1, -1);
        List<Integer> ids = new ArrayList<>();
        Circuit both = here.pasted(newer, 20, 5, ids);
        assertEquals(1, both.customs().all().size());
        assertEquals(4, both.cost(), "the older copy stayed as it was");
        // the other way round, the newer one here stays
        assertEquals(4, newer.pasted(file, 20, 5, new ArrayList<>()).cost());
        Circuit other = file.redefined(def.with(def.inside().with(Part.fresh(2, type("and"), 20, 1)).with(Part.fresh(3,
                type("and"), 20, 9))), -1, -1);
        Circuit apart = newer.pasted(other, 20, 5, new ArrayList<>());
        assertEquals(2, apart.customs().all().size());
        assertEquals(5, apart.cost());
        assertEquals(apart, written(apart));
    }

    /** Whatever is on a board, the order its parts and wires are kept in changes nothing, nor does saving it mid-way. */
    @Test
    void randomBoardsRunTheSameInAnyOrderAndThroughSaving() {
        List<PartType> types = PartTypes.all().stream().filter(t -> !t.id().getPath().equals("dice")).toList();
        for (int seed = 0; seed < 60; seed++) {
            java.util.Random r = new java.util.Random(seed);
            Circuit c = Circuit.empty(6, 4);
            for (int i = 0; i < 4; i++) {
                c = c.terminal(true, i, new Terminal("", Signal.NUMBER, 0));
            }
            for (int i = 0; i < 6; i++) {
                c = c.terminal(false, i, new Terminal("", Signal.values()[i % 3], 0));
            }
            int n = 4 + r.nextInt(24);
            for (int i = 1; i <= n; i++) {
                c = c.with(Part.fresh(i, types.get(r.nextInt(types.size())), 5, 2));
            }
            for (int i = 0; i < n * 6; i++) {
                int from = r.nextInt(n + 6) - 5;
                from = from <= 0 ? from - 1 : from;
                int to = 1 + r.nextInt(n);
                int outs = from < 0 ? 1 : c.part(from).orElseThrow().outs().size();
                int ins = c.part(to).orElseThrow().ins().size();
                if (outs > 0 && ins > 0) {
                    c = c.joined(from, r.nextInt(outs), to, r.nextInt(ins), 0);
                }
            }
            for (int i = 0; i < 4; i++) {
                c = c.joined(1 + r.nextInt(n), 0, -1 - i, 0, 0);
            }
            c = c.sound();
            List<Part> parts = new ArrayList<>(c.parts());
            List<Wire> wires = new ArrayList<>(c.wires());
            java.util.Collections.shuffle(parts, r);
            java.util.Collections.shuffle(wires, r);
            Board a = new Board(c);
            Board b = new Board(new Circuit(parts, wires, c.inputs(), c.outputs()));
            a.random(RandomSource.create(1));
            b.random(RandomSource.create(1));
            for (int t = 0; t < 200; t++) {
                int i = r.nextInt(6);
                double v = r.nextInt(5) == 0 ? NONE : r.nextInt(20) - 4;
                a.input(i, v);
                b.input(i, v);
                a.tick();
                b.tick();
                for (int p = 1; p <= n; p++) {
                    for (int o = 0; o < c.part(p).orElseThrow().outs().size(); o++) {
                        assertEquals(a.value(p, o), b.value(p, o), "board " + seed + ", tick " + t + ", "
                                + c.part(p).orElseThrow().kind());
                    }
                }
                if (t % 37 == 36) {
                    Board again = new Board(b.circuit());
                    again.random(RandomSource.create(1));
                    again.load(b.save());
                    b = again;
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
            double[] most = t.freshSettings();
            if (t.grows() >= 0) {
                most[t.grows()] = PartType.MOST;
            }
            t.inputs(most).forEach(s -> keys.add("logic.socket." + s.key()));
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
