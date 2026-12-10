package com.porcupinestudios.stormlight.world;

/**
 * Heights between the realms. Shadesmar is shaped by minds, and nobody cares how tall an empty peak is: the first
 * stretch above sea level stays close to 1:1 (towns, towers, the heights people use), higher ground flattens out
 * logarithmically. {@code hv} (blocks) sets where the bend is; data: {@code roshar_map.json}
 * {@code height_compression.hv}.
 */
public final class HeightMapping {
    private HeightMapping() {
    }

    /** Physical y to Shadesmar y. Below sea level heights are kept as they are. */
    public static double toShadesmar(double y, double sea, double hv) {
        if (y <= sea) {
            return y;
        }
        return sea + hv * Math.log1p((y - sea) / hv);
    }

    /** Shadesmar y to physical y (the inverse of {@link #toShadesmar}). */
    public static double toPhysical(double y, double sea, double hv) {
        if (y <= sea) {
            return y;
        }
        return sea + hv * Math.expm1((y - sea) / hv);
    }
}
