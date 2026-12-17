package com.porcupinestudios.stormlight.world;

import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Kharbranth's plan, measured (docs/plans/roshar-regions/kharbranth-redesign.md, section 4): on the shipped layout's
 * numbers, from the pure functions that decide each column.
 */
final class KharbranthLayoutTest {
    /** The layout from tools/export_mod_data.py (a base given, so the frame needs no map). */
    static final KharbranthPlan.Layout L = new KharbranthPlan.Layout(0, 0, 64, 70, 150, 11, 4, 105, 12, 30, 2, 2, 18, 26, 12,
            new KharbranthPlan.Port(new KharbranthPlan.Range(10, 16), new KharbranthPlan.Range(6, 8), new KharbranthPlan.Range(8, 14), new KharbranthPlan.Range(25, 35), new KharbranthPlan.Range(20, 30), new KharbranthPlan.Range(3, 5), new KharbranthPlan.Range(12, 30), new KharbranthPlan.Range(10, 20), new KharbranthPlan.Range(4, 6), new KharbranthPlan.Range(60, 90), new KharbranthPlan.Range(8, 10), 4, 1 / 15f));

    @Test
    void housesCoverMostOfTheCity() {
        int city = 0, house = 0, road = 0, stair = 0;
        for (int u = 0; u < KharbranthPlan.front(L) - KharbranthPlan.GARDEN; u++) {
            for (int v = -L.width(); v <= L.width(); v++) {
                if (KharbranthPlan.kind(L, u, v) != KharbranthPlan.Kind.CITY || KharbranthPlan.hospital(u, v)) {
                    continue;
                }
                city++;
                if (KharbranthPlan.road(L, u, v) >= 0) {
                    road++;
                } else if (KharbranthPlan.stair(L, u, v)) {
                    stair++;
                } else if (KharbranthPlan.houseAt(L, u, v)) {
                    house++;
                }
            }
        }
        double share = house / (double) city;
        System.out.println("Kharbranth hall floor " + KharbranthPlan.hallFloor(L) + " front " + KharbranthPlan.front(L));
        System.out.printf("Kharbranth: city %d columns, houses %.2f, Ralinsa %.2f, stairs %.2f%n", city, share,
                road / (double) city, stair / (double) city);
        assertTrue(share >= 0.3, "houses cover " + share + " of the city");
    }
}
