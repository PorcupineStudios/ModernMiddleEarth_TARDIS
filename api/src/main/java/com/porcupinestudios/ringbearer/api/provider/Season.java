package com.porcupinestudios.ringbearer.api.provider;

/**
 * The season at a place, read with {@link Providers#season}. {@code year} runs 0 to 1 from midwinter (0.25 the spring
 * equinox, 0.5 midsummer, 0.75 the autumn one); the four seasons are quarters centred on those (winter from 0.875 to
 * 0.125), each in three thirds (early, mid, late). In Middle-earth it is the Shire Reckoning's year (midwinter at
 * Yule); a world with no provider has no seasons ({@link #NONE}: always mid-summer, so nothing changes).
 *
 * @param year 0-1 from midwinter
 */
public record Season(double year) {
    public static final Season NONE = new Season(0.5);

    public enum Kind {
        WINTER, SPRING, SUMMER, AUTUMN
    }

    public Season {
        year = year - Math.floor(year);
    }

    /** Which season it is. */
    public Kind kind() {
        return Kind.values()[(int) Math.floor((year + 0.125) * 4) % 4];
    }

    /** 0, 1 or 2: early, mid or late in the season. */
    public int third() {
        double in = (year + 0.125) * 4;
        return Math.min(2, (int) Math.floor((in - Math.floor(in)) * 3));
    }

    /** How summery: -1 at midwinter, 1 at midsummer, smooth between. */
    public double summer() {
        return -Math.cos(2 * Math.PI * year);
    }

    /**
     * How far the year is into each season, as weights that add up to 1 and change smoothly (for blending colours):
     * {winter, spring, summer, autumn}, each 1 at its middle and fading to 0 at the next season's middle.
     */
    public double[] weights() {
        double[] w = new double[4];
        double p = year * 4; // 0 winter's middle, 1 spring's...
        int a = (int) Math.floor(p) % 4;
        double t = p - Math.floor(p);
        t = t * t * (3 - 2 * t);
        w[a] = 1 - t;
        w[(a + 1) % 4] += t;
        return w;
    }
}
