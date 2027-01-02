package com.porcupinestudios.tardisengine.sim;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;

/** Reads a fluid's property sheet. */
public final class FluidJson {
    private FluidJson() {
    }

    public static Fluid read(String id, JsonObject o) {
        List<Fluid.Change> changes = new ArrayList<>();
        if (o.has("changes")) {
            for (JsonElement e : o.getAsJsonArray("changes")) {
                JsonObject c = e.getAsJsonObject();
                if (c.has("above") == c.has("below")) {
                    throw new IllegalArgumentException(id + ": a change needs either above or below");
                }
                changes.add(new Fluid.Change(c.get("to").getAsString(), num(c, "above", Double.NaN), num(c, "below", Double.NaN),
                        num(c, "min_pressure", -1), num(c, "latent_heat", 0), num(c, "gunk", 0), num(c, "quench_time", 0)));
            }
        }
        Fluid.Spoil spoil = null;
        if (o.has("spoils")) {
            JsonObject s = o.getAsJsonObject("spoils");
            spoil = new Fluid.Spoil(s.get("to").getAsString(), num(s, "limit", 20), num(s, "per_grade", 0), num(s, "rate", 0.001));
        }
        return new Fluid(id, num(o, "density", 1), num(o, "heat_capacity", 1), num(o, "boiling_point", Fluid.NEVER),
                num(o, "latent_heat", 0), num(o, "volatility", 5000), num(o, "gas_pressure", 12),
                o.has("solid") && o.get("solid").getAsBoolean(), num(o, "power", 0), spoil, List.copyOf(changes));
    }

    private static double num(JsonObject o, String key, double fallback) {
        return o.has(key) ? o.get(key).getAsDouble() : fallback;
    }
}
