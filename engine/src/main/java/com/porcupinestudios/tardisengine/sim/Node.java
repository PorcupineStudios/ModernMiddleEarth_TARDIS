package com.porcupinestudios.tardisengine.sim;

import java.util.LinkedHashMap;
import java.util.Map;

/** One space that holds fluids: a whole tank, or one pipe block. Everything in it, and its metal, share one heat. */
public final class Node {
    /** How much of one fluid is here. {@code mark}: seconds since it left the heat, or its grade once it is frozen. */
    public static final class Amount {
        public double liquid;
        public double gas;
        public double mark;

        public double total() {
            return liquid + gas;
        }
    }

    public final Map<String, Amount> fluids = new LinkedHashMap<>();
    public double temperature = 20;
    /** Gunk floating in the liquid, and gunk caked on the metal. */
    public double loose;
    public double crust;

    // Set by whoever builds the engine.
    public double volume = 1;
    /** Height of the bottom, and how tall the space is, in blocks. */
    public double bottom;
    public double height = 1;
    public double metal = 0.1;
    /** Bar it holds when cool. */
    public double strength = 16;
    /** Area the crust spreads over: more area, thinner crust. */
    public double area = 1;
    public double leak;
    public double catchesGunk;
    public boolean frozen;

    // Worked out every step.
    public double pressure;
    public double swell;
    public double peak;

    public double liquid() {
        double v = 0;
        for (Amount a : fluids.values()) {
            v += a.liquid;
        }
        return v;
    }

    public double total() {
        double v = 0;
        for (Amount a : fluids.values()) {
            v += a.total();
        }
        return v;
    }

    public double free() {
        return Math.max(volume - liquid(), volume * 0.02);
    }

    /** Where the top of the liquid stands. Hard boiling and gunk make it foam up. */
    public double surface() {
        double fill = liquid() / volume;
        return fill <= 0 ? bottom : bottom + Math.min(1, fill + Math.min(swell, 0.6)) * height;
    }

    public Amount amount(String id) {
        return fluids.computeIfAbsent(id, k -> new Amount());
    }

    /** What it holds right now: hot metal is weaker. */
    public double limit() {
        return strength * (1 - 0.45 * Math.clamp((temperature - 500) / 900, 0, 1));
    }

    /** How much of its heat flow the crust still lets through. */
    public double clean() {
        return 1 / (1 + 3 * crust / area);
    }

    public void clear() {
        fluids.clear();
        loose = 0;
        pressure = 0;
    }
}
