package com.porcupinestudios.tardisengine.sim;

import java.util.List;

/**
 * A fluid is only numbers: every tank and pipe runs the same rules on them ({@code data/<ns>/engine/fluid/*.json}).
 *
 * @param density decides the order of the layers in a tank, and how hard it runs downhill (water is 1)
 * @param heatCapacity heat to warm one bucket by one degree
 * @param boilingPoint degrees C at low pressure; above {@link #NEVER} it never boils
 * @param latent heat one bucket takes to boil (and gives back when it turns liquid)
 * @param volatility how steeply its vapour pressure climbs with heat
 * @param gasPressure bar that one bucket of it makes as vapour in one bucket of space at 0 degrees
 * @param solid does not flow (ice)
 * @param power energy one bucket gives at grade 1; 0 = nothing for a tap to draw
 * @param spoil how it goes bad when warm, or null
 * @param changes what it turns into
 */
public record Fluid(String id, double density, double heatCapacity, double boilingPoint, double latent, double volatility,
                    double gasPressure, boolean solid, double power, Spoil spoil, List<Change> changes) {
    public static final double NEVER = 1.0e6;

    /**
     * @param to the fluid it becomes
     * @param above it changes above this temperature (NaN: no such rule)
     * @param below it changes below this temperature (NaN: no such rule)
     * @param minPressure only at this pressure or more
     * @param latent heat one bucket takes to change (negative: gives off)
     * @param gunk gunk one changed bucket leaves behind
     * @param quenchTime above 0: this change sets the grade, half grade when the fluid took this many seconds to get here
     */
    public record Change(String to, double above, double below, double minPressure, double latent, double gunk,
                         double quenchTime) {
    }

    /** Spoils above {@code limit - perGrade x grade} degrees, {@code rate} of it a second for each degree too warm. */
    public record Spoil(String to, double limit, double perGrade, double rate) {
        public double temperature(double grade) {
            return limit - perGrade * grade;
        }
    }

    /** The pressure at which its vapour and liquid balance at a temperature. */
    public double vapourPressure(double t) {
        if (boilingPoint >= NEVER) {
            return 0;
        }
        // well below boiling it gives off nothing, or a little cold water would freeze itself
        return Math.max(0, Math.exp(Math.min(20, volatility * (1 / (boilingPoint + 273) - 1 / (Math.max(t, -200) + 273)))) - 0.05);
    }
}
