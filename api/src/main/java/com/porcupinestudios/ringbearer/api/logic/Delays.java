package com.porcupinestudios.ringbearer.api.logic;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.IntFunction;

/**
 * How long a change at a circuit's inputs takes to get through, in ticks: one per part on the way, those in custom nodes
 * included. When the ways to one place are of different lengths, what depends on both is wrong for a moment in between,
 * which {@link Span#even} tells. Timers and clocks wait longer than that; this counts only the way itself.
 */
public final class Delays {
    /** The shortest and the longest way, and whether a loop on the way can keep it changing. */
    public record Span(int first, int last, boolean loop) {
        public static final Span NOW = new Span(0, 0, false);

        public boolean even() {
            return first == last && !loop;
        }

        private Span and(Span o) {
            return new Span(Math.min(first, o.first), Math.max(last, o.last), loop || o.loop);
        }
    }

    private final Circuit circuit;
    /** When a change shows at an input terminal, or null when nothing comes in there. */
    private final IntFunction<Span> inputs;
    private final Map<Long, Span> known = new HashMap<>();
    private final Set<Long> open = new HashSet<>();
    private final Map<Integer, Delays> insides = new HashMap<>();

    public Delays(Circuit circuit) {
        this(circuit, i -> Span.NOW);
    }

    private Delays(Circuit circuit, IntFunction<Span> inputs) {
        this.circuit = circuit;
        this.inputs = inputs;
    }

    public Circuit of() {
        return circuit;
    }

    /** When a change shows at an output of a part, or at an input terminal ({@code -1 - i}): at once. */
    public Span at(int node, int out) {
        if (node < 0) {
            return inputs.apply(-1 - node);
        }
        Customs.Custom custom = circuit.part(node).orElseThrow().type().custom();
        // all outputs of a plain part come at once; those of a custom node each have their own way
        long key = (long) node << 8 | (custom == null ? 0 : out);
        if (known.containsKey(key)) {
            return known.get(key);
        }
        if (!open.add(key)) {
            return new Span(0, 0, true); // round again: the way in from outside is what counts
        }
        Span s;
        if (custom != null) {
            s = insides.computeIfAbsent(node, n -> new Delays(custom.inside(), i -> circuit.into(n, i)
                    .map(w -> at(w.from(), w.out())).orElse(null))).output(out);
        } else {
            Span in = null;
            for (Circuit.Wire w : circuit.wires()) {
                Span from = w.to() == node ? at(w.from(), w.out()) : null;
                in = in == null ? from : from == null ? in : in.and(from);
            }
            in = in == null ? Span.NOW : in;
            s = new Span(in.first + 1, in.last + 1, in.loop);
        }
        open.remove(key);
        if (open.isEmpty() || s == null || !s.loop) {
            known.put(key, s); // inside a loop the answer depends on where one came in
        }
        return s;
    }

    /** When a change shows at an output terminal, or null when nothing is wired to it. */
    public Span output(int terminal) {
        return circuit.into(-1 - terminal, 0).map(w -> at(w.from(), w.out())).orElse(null);
    }
}
