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
        System.out.printf("Kharbranth: city %d columns, houses %.2f, Ralinsa %.2f, stairs %.2f%n", city, share,
                road / (double) city, stair / (double) city);
        assertTrue(share >= 0.3, "houses cover " + share + " of the city");
    }

    /** The Ralinsa climbs gently: at most one block in every three along it, between its landings. */
    @Test
    void ralinsaClimbsGently() {
        double[][] p = KharbranthPlan.ralinsa(L);
        int worst = 0;
        for (int i = 0; i + 1 < p.length; i++) {
            double du = p[i + 1][0] - p[i][0], dv = p[i + 1][1] - p[i][1], len = Math.hypot(du, dv);
            for (double s = KharbranthPlan.HAIRPIN + 3; s + 3 <= len - KharbranthPlan.HAIRPIN - 3; s += 1) {   // off the landings
                int a = KharbranthPlan.road(L, (int) Math.round(p[i][0] + du * s / len), (int) Math.round(p[i][1] + dv * s / len));
                int b = KharbranthPlan.road(L, (int) Math.round(p[i][0] + du * (s + 3) / len), (int) Math.round(p[i][1] + dv * (s + 3) / len));
                if (a >= 0 && b >= 0) {
                    worst = Math.max(worst, Math.abs(b - a));
                }
            }
        }
        assertTrue(worst <= 1, "the Ralinsa rises " + worst + " in three blocks");
    }

    /** No terrace edge runs straight across the crack for more than nine blocks (the city is not split in rows). */
    @Test
    void terraceEdgesNeverRunStraightLong() {
        int longest = 0;
        String where = "";
        for (int u = 0; u < KharbranthPlan.front(L) - KharbranthPlan.GARDEN; u++) {
            int run = 0;
            long last = 0;
            for (int v = -L.width(); v <= L.width(); v++) {
                boolean edge = KharbranthPlan.kind(L, u, v) == KharbranthPlan.Kind.CITY && !KharbranthPlan.stair(L, u, v)
                        && KharbranthPlan.road(L, u, v) < 0 && !KharbranthPlan.stair(L, u + 1, v) && KharbranthPlan.road(L, u + 1, v) < 0
                        && KharbranthPlan.top(L, u, v) != KharbranthPlan.top(L, u + 1, v);
                long pair = ((long) KharbranthPlan.top(L, u, v) << 32) | (KharbranthPlan.top(L, u + 1, v) & 0xffffffffL);
                run = !edge ? 0 : run > 0 && pair == last ? run + 1 : 1;              // one edge: the same two heights
                last = pair;
                if (run > longest) {
                    where = u + "," + v;
                }
                longest = Math.max(longest, run);
            }
        }
        System.out.println("Kharbranth: longest straight terrace edge " + longest + " ending at " + where);
        assertTrue(longest <= 9, "a terrace edge runs straight for " + longest);
    }

    /** House colours follow canon's shares (red most, then orange, now and then blue or yellow), within ten points,
     *  and no house looks the same as any of its 30 nearest neighbours. */
    @Test
    void housesVaryAndFollowCanonColours() {
        java.util.List<Integer> weights = java.util.List.of(40, 35, 12, 13);
        java.util.List<int[]> houses = new java.util.ArrayList<>();
        java.util.List<String> looks = new java.util.ArrayList<>();
        int[] fam = new int[4];
        int[][] slots = KharbranthPlan.slots(L);
        for (int i = 0; i * KharbranthPlan.CU < KharbranthPlan.front(L); i++) {
            for (int j = 0; j < slots.length; j++) {
                int[] r = KharbranthPlan.plot(L, i, j);
                if (r.length == 0) {
                    continue;
                }
                int[] sh = KharbranthPlan.houseShape(L, r);
                int f = KharbranthPlan.familyIndex(i, j, weights);
                fam[f]++;
                houses.add(new int[] {r[0] + r[2] / 2, r[1] + r[3] / 2});
                looks.add(r[2] + "x" + r[3] + "/" + sh[1] + "/" + f + java.util.Arrays.toString(KharbranthPlan.look(i, j, sh[1])));
            }
        }
        int n = houses.size();
        for (int k = 0; k < 4; k++) {
            double share = fam[k] / (double) n;
            assertTrue(Math.abs(share - weights.get(k) / 100.0) <= 0.10, "colour " + k + " on " + share + " of " + n + " houses");
        }
        for (int a = 0; a < n; a++) {
            final int[] h = houses.get(a);
            Integer[] near = new Integer[n];
            for (int b = 0; b < n; b++) {
                near[b] = b;
            }
            java.util.Arrays.sort(near, java.util.Comparator.comparingDouble(b -> Math.hypot(houses.get(b)[0] - h[0], houses.get(b)[1] - h[1])));
            for (int q = 1; q < Math.min(31, n); q++) {
                assertTrue(!looks.get(a).equals(looks.get(near[q])), "two neighbouring houses alike: " + looks.get(a));
            }
        }
        System.out.println("Kharbranth: " + n + " houses, colours " + java.util.Arrays.toString(fam));
    }

    /** The Veil's colonnade: two rows of pillars, mirrored, clear of the walls, the doors and the lamps' chains. */
    @org.junit.jupiter.api.Test
    void veilHasTwoMirroredRowsOfPillars() {
        int shafts = 0;
        for (int du = 0; du <= KharbranthPlan.HALL_LEN; du++) {
            for (int v = -KharbranthPlan.HALL_HALF; v <= KharbranthPlan.HALL_HALF; v++) {
                int p = KharbranthPlan.veilPillar(du, v);
                org.junit.jupiter.api.Assertions.assertEquals(p, KharbranthPlan.veilPillar(du, -v), "mirrored at " + du + "," + v);
                if (p > 0) {
                    org.junit.jupiter.api.Assertions.assertTrue(Math.abs(v) < KharbranthPlan.HALL_HALF - 1 && Math.abs(v) > 3
                            && du > 1 && du < KharbranthPlan.HALL_LEN - 1, "clear of the walls and the middle at " + du + "," + v);
                    org.junit.jupiter.api.Assertions.assertFalse(Math.floorMod(du, 6) == 3 && Math.floorMod(v, 6) == 3,
                            "a lamp chain hangs at " + du + "," + v);
                }
                if (p == 2) shafts++;
            }
        }
        org.junit.jupiter.api.Assertions.assertTrue(shafts >= 8 * 4, "at least four pillars a side (" + shafts / 4 + " in all)");
    }
}
