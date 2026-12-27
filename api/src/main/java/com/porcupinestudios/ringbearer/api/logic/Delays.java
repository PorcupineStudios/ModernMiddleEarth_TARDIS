package com.porcupinestudios.ringbearer.api.logic;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * How long a change at a circuit's inputs takes to get through, in ticks: one per part on the way. When the ways to one
 * place are of different lengths, what depends on both is wrong for a moment in between, which {@link Span#even} tells.
 * Timers and clocks wait longer than that; this counts only the way itself.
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
    private final Map<Integer, Span> known = new HashMap<>();
    private final Set<Integer> open = new HashSet<>();

    public Delays(Circuit circuit) {
        this.circuit = circuit;
    }

    public Circuit of() {
        return circuit;
    }

    /** When a change shows at a part's outputs, or at an input terminal ({@code -1 - i}): at once. */
    public Span at(int node) {
        if (node < 0) {
            return Span.NOW;
        }
        Span s = known.get(node);
        if (s != null) {
            return s;
        }
        if (!open.add(node)) {
            return new Span(0, 0, true); // round again: the way in from outside is what counts
        }
        Span in = null;
        for (Circuit.Wire w : circuit.wires()) {
            if (w.to() == node) {
                Span from = at(w.from());
                in = in == null ? from : in.and(from);
            }
        }
        open.remove(node);
        in = in == null ? Span.NOW : in;
        Span out = new Span(in.first + 1, in.last + 1, in.loop);
        if (open.isEmpty() || !in.loop) {
            known.put(node, out); // inside a loop the answer depends on where one came in
        }
        return out;
    }

    /** When a change shows at an output terminal, or null when nothing is wired to it. */
    public Span output(int terminal) {
        return circuit.into(-1 - terminal, 0).map(w -> at(w.from())).orElse(null);
    }
}
