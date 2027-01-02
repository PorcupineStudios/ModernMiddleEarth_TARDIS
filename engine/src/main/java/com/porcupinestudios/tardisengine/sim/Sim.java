package com.porcupinestudios.tardisengine.sim;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * The engine's physics, without Minecraft: spaces ({@link Node}) joined by openings ({@link Flow}) and touching faces
 * ({@link Heat}). Heat is only ever moved, never deleted: it leaves with fluid that escapes, or slowly into the room.
 */
public final class Sim {
    public static final double ROOM = 20;
    private static final double HEAD = 0.12;
    /** Bar for every whole volume squeezed in over full. Real water is far stiffer, but then a pump could only creep. */
    private static final double SQUEEZE = 10;

    /** An opening between two spaces at a height. {@code push}: bar a pump adds from a to b; it also blocks the way back. */
    public static final class Flow {
        public final Node a;
        public final Node b;
        public final double y;
        public double open = 1;
        public double push;
        public boolean oneWay;
        /** Buckets that went from a to b in the last step. */
        public double moved;

        public Flow(Node a, Node b, double y) {
            this.a = a;
            this.b = b;
            this.y = y;
        }
    }

    /** Touching faces. {@code b} null: {@code b} is something that always has one temperature (the room, a hot block). */
    public static final class Heat {
        public final Node a;
        public final Node b;
        public double fixed = ROOM;
        public double conduct;
        /** Faces inside tank {@code b} between these heights: only the part under the liquid passes heat well. */
        public double wetY = Double.NaN;

        public Heat(Node a, Node b, double conduct) {
            this.a = a;
            this.b = b;
            this.conduct = conduct;
        }

        public Heat(Node a, double fixed, double conduct) {
            this(a, null, conduct);
            this.fixed = fixed;
        }
    }

    public final List<Node> nodes = new ArrayList<>();
    public final List<Flow> flows = new ArrayList<>();
    public final List<Heat> heats = new ArrayList<>();
    private final Map<String, Fluid> fluids;
    /** Called for a space that holds more pressure than it can. */
    public Consumer<Node> onBurst = n -> {
    };

    public Sim(Map<String, Fluid> fluids) {
        this.fluids = fluids;
    }

    public void step(double dt) {
        for (Node n : nodes) {
            if (!n.frozen) {
                n.pressure = pressure(n);
            }
        }
        for (Flow f : flows) {
            f.moved = 0;
            if (!f.a.frozen && !f.b.frozen && f.open > 0) {
                flow(f, dt);
            }
        }
        for (Heat h : heats) {
            if (!h.a.frozen && (h.b == null || !h.b.frozen)) {
                heat(h, dt);
            }
        }
        for (Node n : nodes) {
            if (!n.frozen) {
                change(n, dt);
                leak(n, dt);
                settle(n, dt);
                n.pressure = pressure(n);
                n.peak = Math.max(n.peak, n.pressure);
                if (n.leak <= 0 && n.pressure > n.limit()) {
                    onBurst.accept(n);
                }
            }
        }
    }

    public double capacity(Node n) {
        double c = n.metal;
        for (var e : n.fluids.entrySet()) {
            c += e.getValue().total() * fluid(e.getKey()).heatCapacity();
        }
        return c;
    }

    public Fluid fluid(String id) {
        Fluid f = fluids.get(id);
        if (f == null) {
            throw new IllegalStateException("Unknown engine fluid " + id);
        }
        return f;
    }

    public boolean knows(String id) {
        return fluids.containsKey(id);
    }

    public double pressure(Node n) {
        double free = n.free();
        double p = 0;
        for (var e : n.fluids.entrySet()) {
            if (e.getValue().gas > 0) {
                p += partial(fluid(e.getKey()), e.getValue().gas, n.temperature, free);
            }
        }
        // liquid hardly squeezes: an overfull space pushes back hard
        return p + Math.max(0, n.liquid() / n.volume - 0.98) * SQUEEZE;
    }

    private static double partial(Fluid f, double gas, double t, double free) {
        return gas * f.gasPressure() * (Math.max(t, -200) + 273) / 273 / free;
    }

    /** Puts fluid in, with the heat it brings. */
    public void add(Node n, String id, double liquid, double gas, double t, double mark) {
        double in = liquid + gas;
        if (in <= 0) {
            return;
        }
        double c = capacity(n);
        double ci = in * fluid(id).heatCapacity();
        n.temperature = (n.temperature * c + t * ci) / (c + ci);
        Node.Amount a = n.amount(id);
        a.mark = (a.mark * a.total() + mark * in) / (a.total() + in);
        a.liquid += liquid;
        a.gas += gas;
    }

    private void flow(Flow f, double dt) {
        double dp = f.a.pressure + f.push - f.b.pressure;
        gas(f, dp, dt);
        // liquid also runs downhill: pressure plus the height of its surface
        double ab = f.a.pressure + f.push + HEAD * f.a.surface() - f.b.pressure - HEAD * Math.max(f.b.surface(), f.y);
        double ba = f.b.pressure + HEAD * f.b.surface() - f.a.pressure - f.push - HEAD * Math.max(f.a.surface(), f.y);
        if (ab > 0) {
            f.moved += liquid(f.a, f.b, f, ab, dt);
        } else if (ba > 0 && !f.oneWay) {
            f.moved -= liquid(f.b, f.a, f, ba, dt);
        }
    }

    private void gas(Flow f, double dp, double dt) {
        Node from = dp > 0 ? f.a : f.b;
        Node to = dp > 0 ? f.b : f.a;
        if (dp < 0 && f.oneWay || from.surface() > f.y + 0.5 && from.liquid() > 0.02 * from.volume) {
            return; // the opening is under the liquid
        }
        double n = 0;
        for (Node.Amount a : from.fluids.values()) {
            n += a.gas;
        }
        if (n <= 1.0e-9 || from.pressure <= 0) {
            return;
        }
        double perA = from.pressure / n;
        double perB = perA * from.free() / to.free();
        double want = Math.min(Math.abs(dp) * f.open * 0.25 * dt, 0.35 * Math.abs(dp) / (perA + perB));
        double part = Math.min(want / n, 0.5);
        double t = from.temperature;
        for (var e : List.copyOf(from.fluids.entrySet())) {
            double m = e.getValue().gas * part;
            if (m > 0) {
                e.getValue().gas -= m;
                add(to, e.getKey(), 0, m, t, e.getValue().mark);
                f.moved += dp > 0 ? m : -m;
            }
        }
    }

    private double liquid(Node from, Node to, Flow f, double drive, double dt) {
        // liquid below the opening stays, unless the space is full: then pressure drives it up
        boolean full = from.liquid() > 0.95 * from.volume;
        if (from.surface() < f.y - 1.0e-6 && !full || from.liquid() <= 1.0e-9) {
            return 0;
        }
        // the heaviest lies at the bottom: take the layer at the opening's height
        List<Map.Entry<String, Node.Amount>> layers = new ArrayList<>();
        for (var e : from.fluids.entrySet()) {
            if (e.getValue().liquid > 1.0e-9 && !fluid(e.getKey()).solid()) {
                layers.add(e);
            }
        }
        layers.sort((x, y) -> Double.compare(fluid(y.getKey()).density(), fluid(x.getKey()).density()));
        double sum = 0;
        Map.Entry<String, Node.Amount> pick = null;
        int first = -1;
        for (var e : layers) {
            pick = e;
            first++;
            sum += e.getValue().liquid;
            if (from.bottom + sum / from.volume * from.height > f.y) {
                break;
            }
        }
        if (pick == null) {
            return 0;
        }
        double density = Math.max(0.1, fluid(pick.getKey()).density());
        double steep = HEAD * (from.height / from.volume + to.height / to.volume) * density;
        double m = Math.min(drive * f.open * 8 * dt, 0.3 * drive / steep);
        double above = 0;
        for (var e : layers.subList(first, layers.size())) {
            above += e.getValue().liquid;
        }
        m = Math.min(m, above * 0.5);
        // a full space can still be squeezed until it pushes back as hard
        m = Math.min(m, 0.4 * (Math.max(0, to.volume * 0.98 - to.liquid()) + to.volume * drive / SQUEEZE));
        double all = from.liquid();
        double carried = from.loose * Math.min(1, m / all);
        double kept = carried * to.catchesGunk;
        from.loose -= carried;
        to.loose += carried - kept;
        to.crust += kept;
        // a good flow of liquid carries some of the crust along
        double lifted = Math.min(from.crust, from.crust * 0.02 * m);
        from.crust -= lifted;
        to.loose += lifted;
        // a thin heavy layer goes first, and the one above follows through the same opening
        double left = m;
        for (var e : layers.subList(first, layers.size())) {
            double part = Math.min(left, e.getValue().liquid);
            e.getValue().liquid -= part;
            add(to, e.getKey(), part, 0, from.temperature, e.getValue().mark);
            left -= part;
        }
        return m;
    }

    private void heat(Heat h, double dt) {
        double g = h.conduct * h.a.clean();
        double tb = h.fixed;
        double ca = capacity(h.a);
        double share = 1;
        if (h.b != null) {
            g *= h.b.clean();
            if (!Double.isNaN(h.wetY)) {
                g *= 0.08 + 0.92 * Math.clamp(h.b.surface() - h.wetY + 0.5, 0, 1);
            }
            tb = h.b.temperature;
            double cb = capacity(h.b);
            share = cb / (ca + cb);
        }
        double d = h.a.temperature - tb;
        // what would even the two out is the most that can move
        double q = d * ca * share * (1 - Math.exp(-g * dt / (ca * share)));
        h.a.temperature -= q / ca;
        if (h.b != null) {
            h.b.temperature += q / capacity(h.b);
        }
    }

    private void change(Node n, double dt) {
        double boiled = 0;
        for (var e : List.copyOf(n.fluids.entrySet())) {
            Fluid f = fluid(e.getKey());
            Node.Amount a = e.getValue();
            if (a.total() < 1.0e-7) {
                n.fluids.remove(e.getKey());
                continue;
            }
            boiled += boil(n, f, a, dt);
            boolean timed = false;
            for (Fluid.Change c : f.changes()) {
                timed |= c.quenchTime() > 0;
                turn(n, f, a, c);
            }
            if (timed) {
                a.mark += dt;
            }
            if (f.spoil() != null) {
                double warm = n.temperature - f.spoil().temperature(a.mark);
                if (warm > 0) {
                    double part = Math.min(0.5, warm * f.spoil().rate() * dt);
                    double l = a.liquid * part;
                    double g = a.gas * part;
                    a.liquid -= l;
                    a.gas -= g;
                    add(n, f.spoil().to(), l, g, n.temperature, 0);
                }
            }
        }
        n.swell += (Math.min(1, boiled / dt / n.volume * 12) * (1 + n.loose / n.volume * 10) - n.swell) * Math.min(1, dt);
    }

    private double boil(Node n, Fluid f, Node.Amount a, double dt) {
        if (f.solid() || f.boilingPoint() >= Fluid.NEVER) {
            a.liquid += a.gas;
            a.gas = 0;
            return 0;
        }
        double free = n.free();
        double per = partial(f, 1, n.temperature, free);
        double gap = f.vapourPressure(n.temperature) - per * a.gas;
        double m = gap / per * Math.min(0.5, 2 * dt);
        double c = capacity(n);
        double most = Math.min(0.1 * c * 20, 0.3 * c * Math.abs(n.temperature - f.boilingPoint()) + 0.02 * c) / Math.max(1, f.latent());
        m = Math.clamp(m, -Math.min(a.gas, most), Math.min(a.liquid, most));
        a.liquid -= m;
        a.gas += m;
        n.temperature -= m * f.latent() / c;
        if (m > 0) {
            n.loose += m * 0.002;
        }
        return Math.max(0, m);
    }

    private void turn(Node n, Fluid f, Node.Amount a, Fluid.Change c) {
        double over;
        if (!Double.isNaN(c.above())) {
            over = n.temperature - c.above();
        } else {
            over = c.below() - n.temperature;
        }
        if (over <= 0 || n.pressure < c.minPressure() || a.total() <= 0) {
            return;
        }
        double cap = capacity(n);
        double m = a.total();
        if (c.latent() != 0) {
            m = Math.min(m, 0.5 * over * cap / Math.abs(c.latent()));
        }
        double part = m / a.total();
        double l = a.liquid * part;
        double g = a.gas * part;
        a.liquid -= l;
        a.gas -= g;
        double mark = c.quenchTime() > 0 ? 1 / (1 + a.mark / c.quenchTime()) : 0;
        n.temperature -= m * c.latent() / cap;
        add(n, c.to(), l, g, n.temperature, mark);
        n.loose += m * c.gunk();
    }

    private void leak(Node n, double dt) {
        if (n.leak <= 0) {
            return;
        }
        double part = Math.min(0.5, n.leak * dt * Math.min(1, n.pressure + 0.05));
        for (var e : n.fluids.entrySet()) {
            Node.Amount a = e.getValue();
            a.gas -= a.gas * part;
            if (!fluid(e.getKey()).solid()) {
                a.liquid -= a.liquid * part;
            }
        }
        n.loose -= n.loose * part;
    }

    private void settle(Node n, double dt) {
        double m = n.loose * Math.min(1, 0.004 * dt);
        n.loose -= m;
        n.crust += m;
    }

    /** Takes up to {@code want} buckets out and returns how many. */
    public double take(Node n, String id, double want) {
        Node.Amount a = n.fluids.get(id);
        if (a == null) {
            return 0;
        }
        double m = Math.min(want, a.total());
        double part = a.total() <= 0 ? 0 : m / a.total();
        a.liquid -= a.liquid * part;
        a.gas -= a.gas * part;
        return m;
    }
}
