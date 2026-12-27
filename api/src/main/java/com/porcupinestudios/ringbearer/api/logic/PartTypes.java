package com.porcupinestudios.ringbearer.api.logic;

import static com.porcupinestudios.ringbearer.api.logic.Signal.ANY;
import static com.porcupinestudios.ringbearer.api.logic.Signal.NONE;
import static com.porcupinestudios.ringbearer.api.logic.Signal.NUMBER;
import static com.porcupinestudios.ringbearer.api.logic.Signal.SWITCH;

import com.porcupinestudios.ringbearer.api.RingBearerApi;
import com.porcupinestudios.ringbearer.api.logic.PartType.Builder;
import com.porcupinestudios.ringbearer.api.logic.PartType.Group;
import com.porcupinestudios.ringbearer.api.logic.PartType.Setting;
import com.porcupinestudios.ringbearer.api.logic.PartType.Socket;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.DoubleBinaryOperator;
import java.util.function.Function;
import java.util.function.UnaryOperator;
import net.minecraft.resources.ResourceLocation;

/**
 * Every breadboard part there is. Another mod adds its own with {@link #register} in its constructor; which parts are
 * offered and what they cost is data ({@link LogicTuning}).
 */
public final class PartTypes {
    private static final Map<ResourceLocation, PartType> ALL = new LinkedHashMap<>();
    /** The most values one step may shift through (delays), so a board never grows without limit. */
    private static final int DELAY_MAX = 200;

    private static final Setting WRITES = Setting.choice("write_when", 0, "each_press", "while_on");

    static {
        gates();
        compare();
        route();
        math();
        time();
        memory();
    }

    private PartTypes() {}

    public static PartType register(PartType t) {
        if (ALL.putIfAbsent(t.id(), t) != null) {
            throw new IllegalArgumentException("Two breadboard parts are called " + t.id());
        }
        return t;
    }

    public static PartType get(ResourceLocation id) {
        return ALL.get(id);
    }

    public static Collection<PartType> all() {
        return Collections.unmodifiableCollection(ALL.values());
    }

    // ------------------------------------------------------------------ building blocks

    private static void add(String id, Group g, UnaryOperator<Builder> b) {
        register(b.apply(PartType.builder(RingBearerApi.id(id), g)).build());
    }

    private static Socket s(String key, Signal kind, double rest) {
        return Socket.of(key, kind, rest);
    }

    private static Socket out(Signal kind) {
        return s("out", kind, 0);
    }

    /** {@code n} sockets named A, B, C ... (letters), where {@code n} is the first setting. */
    private static Function<double[], List<Socket>> letters(Signal kind, double rest) {
        return set -> {
            List<Socket> l = new ArrayList<>();
            for (int i = 0; i < (int) set[0]; i++) {
                l.add(s(String.valueOf((char) ('a' + i)), kind, rest));
            }
            return l;
        };
    }

    /** {@code n} sockets named key 1, key 2 ..., with other sockets before them. */
    private static Function<double[], List<Socket>> numbered(String key, int first, Signal kind, double rest,
            Socket... before) {
        return set -> {
            List<Socket> l = new ArrayList<>(List.of(before));
            for (int i = 0; i < (int) set[0]; i++) {
                l.add(new Socket(key, first + i, kind, rest));
            }
            return l;
        };
    }

    // ------------------------------------------------------------------ the parts

    /** A gate over all its on/off inputs; {@code rest} is what an unwired socket counts as. */
    private static void gate(String id, boolean rest, java.util.function.BiPredicate<Integer, Integer> on) {
        add(id, Group.LOGIC, b -> b.settings(Setting.grows("inputs", 2)).in(letters(SWITCH, rest ? 1 : 0))
                .out(out(SWITCH)).step(c -> {
                    int n = 0;
                    for (int i = 0; i < c.inputs(); i++) {
                        n += c.on(i) ? 1 : 0;
                    }
                    c.out(0, on.test(n, c.inputs()));
                    return false;
                }));
    }

    private static void gates() {
        gate("and", true, (n, of) -> n.equals(of));
        gate("or", false, (n, of) -> n > 0);
        add("not", Group.LOGIC, b -> b.in(s("a", SWITCH, 0)).out(out(SWITCH)).step(c -> {
            c.out(0, !c.on(0));
            return false;
        }));
        gate("xor", false, (n, of) -> n == 1);
        gate("nand", true, (n, of) -> !n.equals(of));
        gate("nor", false, (n, of) -> n == 0);
        gate("xnor", false, (n, of) -> n != 1);
        add("at_least", Group.LOGIC, b -> b.settings(Setting.grows("inputs", 2), Setting.number("needed", 1, PartType.MOST, 1, 2))
                .in(letters(SWITCH, 0)).out(out(SWITCH)).step(c -> {
                    int n = 0;
                    for (int i = 0; i < c.inputs(); i++) {
                        n += c.on(i) ? 1 : 0;
                    }
                    c.out(0, n >= c.setting(1));
                    return false;
                }));
    }

    private static void compare() {
        // on and off at different points, so a reading that sits on the line doesn't flicker
        add("above", Group.COMPARE, b -> b.in(s("a", NUMBER, 0), s("on_at", NUMBER, 12), s("off_at", NUMBER, 9))
                .out(out(SWITCH)).memory(1).step(c -> {
                    if (c.in(0) >= c.in(1)) {
                        c.mem(0, 1);
                    } else if (c.in(0) <= c.in(2) || c.in(2) >= c.in(1)) {
                        c.mem(0, 0);
                    }
                    c.out(0, c.mem(0) == 1);
                    return false;
                }));
        add("compare", Group.COMPARE, b -> b.settings(Setting.choice("test", 0, "gt", "ge", "eq", "ne", "le", "lt"))
                .in(s("a", NUMBER, 0), s("b", NUMBER, 0)).out(out(SWITCH)).step(c -> {
                    double x = c.in(0);
                    double y = c.in(1);
                    boolean same = Math.abs(x - y) < 1e-9;
                    c.out(0, switch (c.choice(0)) {
                        case 0 -> x > y && !same;
                        case 1 -> x > y || same;
                        case 2 -> same;
                        case 3 -> !same;
                        case 4 -> x < y || same;
                        default -> x < y && !same;
                    });
                    return false;
                }));
        add("between", Group.COMPARE, b -> b.in(s("a", NUMBER, 0), s("low", NUMBER, 5), s("high", NUMBER, 10))
                .out(out(SWITCH)).step(c -> {
                    c.out(0, c.in(0) >= c.in(1) && c.in(0) <= c.in(2));
                    return false;
                }));
    }

    private static void route() {
        add("splitter", Group.ROUTE, b -> b.settings(Setting.grows("outputs", 2)).in(s("a", ANY, NONE))
                .out(numbered("out", 1, ANY, 0)).step(c -> {
                    for (int i = 0; i < c.outputs(); i++) {
                        c.out(i, c.in(0));
                    }
                    return false;
                }));
        add("split_bits", Group.ROUTE, b -> b.settings(Setting.grows("outputs", 2)).in(s("a", NUMBER, 0))
                .out(set -> {
                    List<Socket> l = new ArrayList<>();
                    for (int i = 0; i < (int) set[0]; i++) {
                        l.add(new Socket("bit", 1 << i, SWITCH, 0));
                    }
                    return l;
                }).step(c -> {
                    long v = (long) Math.floor(Math.max(0, c.in(0)));
                    for (int i = 0; i < c.outputs(); i++) {
                        c.out(i, (v >> i & 1) == 1);
                    }
                    return false;
                }));
        add("join_bits", Group.ROUTE, b -> b.settings(Setting.grows("inputs", 2)).in(set -> {
            List<Socket> l = new ArrayList<>();
            for (int i = 0; i < (int) set[0]; i++) {
                l.add(new Socket("bit", 1 << i, SWITCH, 0));
            }
            return l;
        }).out(out(NUMBER)).step(c -> {
            int v = 0;
            for (int i = 0; i < c.inputs(); i++) {
                v |= c.on(i) ? 1 << i : 0;
            }
            c.out(0, v);
            return false;
        }));
        add("split_digits", Group.ROUTE, b -> b.settings(Setting.grows("outputs", 2)).in(s("a", NUMBER, 0))
                .out(numbered("digit", 1, NUMBER, 0)).step(c -> {
                    double v = Math.floor(Math.abs(c.in(0)));
                    for (int i = 0; i < c.outputs(); i++) {
                        c.out(i, v % 10);
                        v = Math.floor(v / 10);
                    }
                    return false;
                }));
        add("join_digits", Group.ROUTE, b -> b.settings(Setting.grows("inputs", 2))
                .in(numbered("digit", 1, NUMBER, 0, s("minus", SWITCH, 0))).out(out(NUMBER)).step(c -> {
                    double v = 0;
                    double place = 1;
                    for (int i = 1; i < c.inputs(); i++) {
                        v += Math.rint(c.in(i)) * place;
                        place *= 10;
                    }
                    c.out(0, c.on(0) ? -v : v);
                    return false;
                }));
        add("switch", Group.ROUTE, b -> b.in(s("a", ANY, 0), s("b", ANY, 0), s("pick", SWITCH, 0)).out(out(ANY))
                .step(c -> {
                    c.out(0, c.on(2) ? c.in(1) : c.in(0));
                    return false;
                }));
        add("selector", Group.ROUTE, b -> b.settings(Setting.grows("inputs", 2))
                .in(numbered("in", 1, ANY, 0, s("which", NUMBER, 1))).out(out(ANY)).step(c -> {
                    int i = (int) Math.rint(c.in(0));
                    c.out(0, i >= 1 && i < c.inputs() ? c.in(i) : NONE);
                    return false;
                }));
        add("router", Group.ROUTE, b -> b.settings(Setting.grows("outputs", 2), Setting.choice("others", 0, "zero", "none"))
                .in(s("a", ANY, NONE), s("which", NUMBER, 1)).out(numbered("out", 1, ANY, 0)).step(c -> {
                    int which = (int) Math.rint(c.in(1));
                    for (int i = 0; i < c.outputs(); i++) {
                        c.out(i, i + 1 == which ? c.in(0) : c.choice(1) == 0 ? 0 : NONE);
                    }
                    return false;
                }));
        add("valve", Group.ROUTE, b -> b.in(s("a", ANY, NONE), s("open", SWITCH, 0)).out(out(ANY)).step(c -> {
            c.out(0, c.on(1) ? c.in(0) : NONE);
            return false;
        }));
    }

    private static void binary(String id, double restB, DoubleBinaryOperator f) {
        add(id, Group.MATH, b -> b.in(s("a", NUMBER, 0), s("b", NUMBER, restB)).out(out(NUMBER)).step(c -> {
            c.out(0, f.applyAsDouble(c.in(0), c.in(1)));
            return false;
        }));
    }

    /** Folds all its inputs together; unwired sockets are left out, unless the player gave them a value. */
    private static void fold(String id, DoubleBinaryOperator f) {
        fold(id, f, (v, n) -> v);
    }

    /** {@code end} makes the result from the folded value and how many inputs had one. */
    private static void fold(String id, DoubleBinaryOperator f, DoubleBinaryOperator end) {
        add(id, Group.MATH, b -> b.settings(Setting.grows("inputs", 2)).in(letters(NUMBER, NONE)).out(out(NUMBER))
                .step(c -> {
                    double v = NONE;
                    int n = 0;
                    for (int i = 0; i < c.inputs(); i++) {
                        double x = c.in(i);
                        n += Signal.none(x) ? 0 : 1;
                        v = Signal.none(v) ? x : Signal.none(x) ? v : f.applyAsDouble(v, x);
                    }
                    c.out(0, Signal.none(v) ? v : end.applyAsDouble(v, n));
                    return false;
                }));
    }

    private static void math() {
        add("constant", Group.MATH, b -> b.settings(Setting.number("value", -1e9, 1e9, 0.01, 1)).out(out(NUMBER))
                .step(c -> {
                    c.out(0, c.setting(0));
                    return false;
                }));
        fold("add", Double::sum);
        binary("subtract", 0, (x, y) -> x - y);
        fold("scale", (x, y) -> x * y);
        binary("divide", 1, (x, y) -> y == 0 ? NONE : x / y);
        binary("remainder", 8, (x, y) -> y == 0 ? NONE : x - y * Math.floor(x / y));
        fold("smaller", Math::min);
        fold("larger", Math::max);
        fold("average", Double::sum, (v, n) -> v / n);
        add("limit", Group.MATH, b -> b.in(s("a", NUMBER, 0), s("low", NUMBER, 0), s("high", NUMBER, 15))
                .out(out(NUMBER)).step(c -> {
                    c.out(0, Math.max(c.in(1), Math.min(c.in(2), c.in(0))));
                    return false;
                }));
        add("remap", Group.MATH, b -> b.in(s("a", NUMBER, 0), s("from_low", NUMBER, 0), s("from_high", NUMBER, 15),
                s("to_low", NUMBER, 0), s("to_high", NUMBER, 100)).out(out(NUMBER)).step(c -> {
                    double span = c.in(2) - c.in(1);
                    c.out(0, span == 0 ? c.in(3) : c.in(3) + (c.in(0) - c.in(1)) / span * (c.in(4) - c.in(3)));
                    return false;
                }));
        add("round", Group.MATH, b -> b.settings(Setting.choice("way", 0, "nearest", "down", "up")).in(s("a", NUMBER, 0))
                .out(out(NUMBER)).step(c -> {
                    double v = c.in(0);
                    c.out(0, c.choice(0) == 0 ? Math.floor(v + 0.5) : c.choice(0) == 1 ? Math.floor(v) : Math.ceil(v));
                    return false;
                }));
        add("absolute", Group.MATH, b -> b.in(s("a", NUMBER, 0)).out(out(NUMBER), s("minus", SWITCH, 0)).step(c -> {
            c.out(0, Math.abs(c.in(0)));
            c.out(1, c.in(0) < 0);
            return false;
        }));
        fold("distance", Math::hypot, (v, n) -> Math.abs(v));
        // compass degrees from X (east) and Z (south): 0 north, 90 east
        add("heading", Group.MATH, b -> b.in(s("x", NUMBER, 0), s("z", NUMBER, 0)).out(out(NUMBER)).step(c -> {
            double x = c.in(0);
            double z = c.in(1);
            c.out(0, x == 0 && z == 0 ? NONE : (Math.toDegrees(Math.atan2(x, -z)) + 360) % 360);
            return false;
        }));
        add("change", Group.MATH, b -> b.in(s("a", NUMBER, NONE)).out(s("per_second", NUMBER, 0)).memory(22).step(c -> {
            // one second of readings in a ring: mem 0 is where the oldest sits
            start(c, 21);
            int at = (int) c.mem(0) % 20;
            double old = c.mem(1 + at);
            c.mem(1 + at, c.in(0));
            c.mem(0, (at + 1) % 20);
            c.out(0, Signal.none(old) ? 0 : c.in(0) - old);
            return !Signal.same(old, c.in(0)) || !settled(c, 20);
        }));
        add("dice", Group.MATH, b -> b.in(s("roll", SWITCH, 0), s("low", NUMBER, 1), s("high", NUMBER, 6))
                .out(out(NUMBER)).step(c -> {
                    double lo = Math.ceil(Math.min(c.in(1), c.in(2)));
                    double hi = Math.floor(Math.max(c.in(1), c.in(2)));
                    c.out(0, !c.rises(0) ? c.shown(0) : hi < lo ? NONE : lo + Math.floor(c.random() * (hi - lo + 1)));
                    return false;
                }));
    }

    /** Empties a ring of past values (from 1 up to the flag at {@code flag}) the first time its part runs. */
    private static void start(Cell c, int flag) {
        if (c.mem(flag) == 0) {
            for (int i = 1; i < flag; i++) {
                c.mem(i, NONE);
            }
            c.mem(flag, 1);
        }
    }

    /** Whether a ring of {@code n} past values holds nothing but the present one, so its part may sleep. */
    private static boolean settled(Cell c, int n) {
        for (int i = 1; i <= n; i++) {
            if (!Signal.same(c.mem(i), c.in(0))) {
                return false;
            }
        }
        return true;
    }

    private static void time() {
        add("hold", Group.TIME, b -> b.settings(Setting.choice("both_on", 0, "off_wins", "on_wins"))
                .in(s("set", SWITCH, 0), s("clear", SWITCH, 0)).out(out(SWITCH)).memory(1).step(c -> {
                    if (c.on(0) && (!c.on(1) || c.choice(0) == 1)) {
                        c.mem(0, 1);
                    } else if (c.on(1)) {
                        c.mem(0, 0);
                    }
                    c.out(0, c.mem(0) == 1);
                    return false;
                }));
        add("toggle", Group.TIME, b -> b.in(s("press", SWITCH, 0), s("clear", SWITCH, 0)).out(out(SWITCH)).memory(1)
                .step(c -> {
                    c.mem(0, c.on(1) ? 0 : c.rises(0) ? 1 - c.mem(0) : c.mem(0));
                    c.out(0, c.mem(0) == 1);
                    return false;
                }));
        add("pulse", Group.TIME, b -> b.settings(Setting.choice("when", 0, "turns_on", "turns_off", "either"))
                .in(s("a", SWITCH, 0)).out(out(SWITCH)).step(c -> {
                    c.out(0, c.choice(0) != 1 && c.rises(0) || c.choice(0) != 0 && c.falls(0));
                    return false;
                }));
        add("timer", Group.TIME, b -> b.settings(Setting.seconds("time", 3)).in(s("press", SWITCH, 0),
                s("clear", SWITCH, 0)).out(out(SWITCH), s("left", NUMBER, 0)).memory(1).step(c -> {
                    double left = c.on(1) ? 0 : c.rises(0) ? c.setting(0) : Math.max(0, c.mem(0) - 1);
                    c.mem(0, left);
                    c.out(0, left > 0);
                    c.out(1, Math.ceil(left / 20));
                    return left > 0;
                }));
        // on only after A has been on for the whole time
        add("wait", Group.TIME, b -> b.settings(Setting.seconds("time", 2)).in(s("a", SWITCH, 0)).out(out(SWITCH))
                .memory(1).step(c -> {
                    c.mem(0, c.on(0) ? Math.min(c.setting(0), c.mem(0) + 1) : 0);
                    c.out(0, c.mem(0) >= c.setting(0));
                    return c.on(0) && c.mem(0) < c.setting(0);
                }));
        add("delay", Group.TIME, b -> b.settings(new Setting("time", PartType.Style.SECONDS, 1, DELAY_MAX, 1, 20,
                List.of())).in(s("a", ANY, NONE)).out(out(ANY)).memory(DELAY_MAX + 2).step(c -> {
                    start(c, DELAY_MAX + 1);
                    int n = (int) c.setting(0);
                    if (n == 1) {
                        c.out(0, c.in(0));
                        return false;
                    }
                    int len = n - 1;
                    int at = (int) c.mem(0) % len;
                    double old = c.mem(1 + at);
                    c.out(0, old);
                    c.mem(1 + at, c.in(0));
                    c.mem(0, (at + 1) % len);
                    return !Signal.same(old, c.in(0)) || !settled(c, len);
                }));
        add("clock", Group.TIME, b -> b.settings(Setting.seconds("on_time", 0.5), Setting.seconds("off_time", 0.5))
                .in(s("run", SWITCH, 1)).out(out(SWITCH)).memory(1).step(c -> {
                    if (!c.on(0)) {
                        c.mem(0, 0);
                        c.out(0, false);
                        return false;
                    }
                    c.out(0, c.mem(0) < c.setting(0));
                    c.mem(0, (c.mem(0) + 1) % (c.setting(0) + c.setting(1)));
                    return true;
                }));
        add("counter", Group.TIME, b -> b.settings(Setting.choice("at_end", 0, "stop", "start_again"))
                .in(s("up", SWITCH, 0), s("down", SWITCH, 0), s("clear", SWITCH, 0), s("from", NUMBER, 0),
                        s("to", NUMBER, 15)).out(s("count", NUMBER, 0), s("full", SWITCH, 0)).memory(2).step(c -> {
                    double lo = Math.min(c.in(3), c.in(4));
                    double hi = Math.max(c.in(3), c.in(4));
                    boolean wrap = c.choice(0) == 1;
                    double v = c.mem(1) == 0 || c.on(2) ? lo : c.mem(0);
                    if (!c.on(2)) {
                        v += (c.rises(0) ? 1 : 0) - (c.rises(1) ? 1 : 0);
                    }
                    v = v > hi ? wrap ? lo : hi : v < lo ? wrap ? hi : lo : v;
                    c.mem(0, v);
                    c.mem(1, 1);
                    c.out(0, v);
                    c.out(1, v >= hi);
                    return false;
                }));
        add("stopwatch", Group.TIME, b -> b.in(s("run", SWITCH, 0), s("clear", SWITCH, 0))
                .out(s("seconds", NUMBER, 0)).memory(1).step(c -> {
                    c.mem(0, c.on(1) ? 0 : c.mem(0) + (c.on(0) ? 1 : 0));
                    c.out(0, Math.floor(c.mem(0) / 2) / 10);
                    return c.on(0) && !c.on(1);
                }));
    }

    private static boolean writes(Cell c, int socket) {
        return c.choice(0) == 1 ? c.on(socket) : c.rises(socket);
    }

    private static void memory() {
        add("memory", Group.MEMORY, b -> b.settings(WRITES).in(s("value", ANY, NONE), s("write", SWITCH, 0),
                s("clear", SWITCH, 0)).out(s("read", ANY, 0)).remembers().step(c -> {
                    boolean change = c.on(2) || writes(c, 1);
                    if (change) {
                        c.mem(0, c.on(2) ? NONE : c.in(0));
                    }
                    c.out(0, c.mem(0));
                    return change;
                }));
        for (String tier : List.of("memory_bank", "memory_vault")) {
            add(tier, Group.MEMORY, b -> b.settings(WRITES).in(s("value", ANY, NONE), s("write", SWITCH, 0),
                    s("write_slot", NUMBER, 1), s("read_slot", NUMBER, 1), s("clear", SWITCH, 0))
                    .out(s("read", ANY, 0), s("used", NUMBER, 0)).remembers().step(c -> {
                        boolean change = c.on(4) || writes(c, 1);
                        if (c.on(4)) {
                            for (int i = 0; i < c.slots(); i++) {
                                c.mem(i, NONE);
                            }
                        } else if (change) {
                            int slot = (int) Math.rint(c.in(2)) - 1;
                            if (slot >= 0 && slot < c.slots()) {
                                c.mem(slot, c.in(0));
                            }
                        }
                        int read = (int) Math.rint(c.in(3)) - 1;
                        c.out(0, read >= 0 && read < c.slots() ? c.mem(read) : NONE);
                        int used = 0;
                        for (int i = 0; i < c.slots(); i++) {
                            used += Signal.none(c.mem(i)) ? 0 : 1;
                        }
                        c.out(1, used);
                        return change;
                    }));
        }
        // reads a memory anywhere on the board without a wire: a variable by its name
        add("recall", Group.MEMORY, b -> b.settings(new Setting("memory", PartType.Style.MEMORY, 0, 1e6, 1, 0, List.of()))
                .in(s("slot", NUMBER, 1)).out(s("read", ANY, 0)).step(c -> {
                    c.out(0, c.recall(c.choice(0), c.in(0)));
                    return false;
                }));
    }
}
