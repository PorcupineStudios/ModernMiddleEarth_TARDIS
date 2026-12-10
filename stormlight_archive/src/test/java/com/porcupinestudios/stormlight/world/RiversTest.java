package com.porcupinestudios.stormlight.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.minecraft.util.Mth;
import org.junit.jupiter.api.Test;

/**
 * Roshar's rivers are navigable: every reach is level and deep enough down its middle, tributaries meet their river at
 * its water level, weirs only ever lift the water going upstream, and no water stands against open air anywhere
 * near a river but in the weirs' spillways (built as the game builds it: {@link RosharRock} at cell corners every 4 blocks, interpolated, water
 * from {@link RiverFluidPicker}'s rule).
 */
final class RiversTest {
    private static final int W = 48; // window size, a multiple of 4

    @Test
    void reachesAreLevelAndDeep() {
        RosharMap map = RosharMap.get();
        RosharRivers rivers = RosharRivers.get();
        assertTrue(rivers.count() > 40, "rivers: " + rivers.count());
        double navigable = 0, firstReach = 0, total = 0;
        int weirs = 0, shallow = 0, checked = 0;
        for (int r = 0; r < rivers.count(); r++) {
            double[] steps = rivers.weirs(r);
            int[] reach = rivers.reaches(r);
            weirs += steps.length;
            for (int k = 0; k + 1 < reach.length; k++) {
                assertTrue(reach[k] > reach[k + 1], "river " + r + ": a weir that doesn't lift the water upstream");
            }
            double len = rivers.length(r);
            total += len;
            double lastWeir = steps.length == 0 ? 0 : steps[steps.length - 1] + 16;
            firstReach += len - lastWeir;
            if (reach[reach.length - 1] == map.seaLevel()) {
                navigable += len - lastWeir;
            }
            for (double s = 0; s < len; s += 8) {
                RosharRivers.Level level = rivers.level(r, s);
                if (level.weir()) {
                    continue;
                }
                double[] p = rivers.at(r, s);
                double ground = map.landSurfaceAt(p[0], p[1]);
                int fluid = Math.max(rivers.fluidLevel(p[0], p[1]), map.seaLevel());
                checked++;
                if (fluid - ground < 3) {
                    shallow++;
                }
            }
            int into = rivers.into(r);
            if (into >= 0) {
                double[] end = rivers.at(r, len);
                int mine = rivers.level(r, len).fluid();
                RosharRivers.Near parent = rivers.near(end[0], end[1]).stream().filter(n -> n.river() == into)
                        .findFirst().orElseThrow();
                assertTrue(parent.distance() < 2, "river " + r + " ends " + parent.distance() + " from its river");
                assertEquals(rivers.level(into, parent.s()).fluid(), mine, "river " + r + " meets its river at another level");
            }
        }
        System.out.printf("Rivers: %d, %.0f blocks, %d weirs; %.0f blocks of the lowest reaches, %.0f of them at sea "
                + "level; %d of %d channel samples shallower than 3%n", rivers.count(), total, weirs, firstReach,
                navigable, shallow, checked);
        assertTrue(shallow < checked / 100, "shallow channel: " + shallow + " of " + checked);
    }

    /** Water blocks with open air beside or below them, and water blocks in all, in one window. */
    private static int[] spills(RosharMap map, RosharRivers rivers, int ox, int oz) {
        int corners = W / 4 + 1;
        double low = Double.MAX_VALUE;
        for (int k = 0; k < corners; k++) {
            for (int i = 0; i < corners; i++) {
                low = Math.min(low, map.landSurfaceAt(ox + i * 4, oz + k * 4));
            }
        }
        int y0 = Math.floorDiv((int) low - 8, 4) * 4;
        int y1 = Math.floorDiv(rivers.maxLevel() + 8, 4) * 4;
        int ny = y1 - y0, layers = ny / 4 + 1;
        double[] d = new double[corners * corners * layers];
        for (int j = 0; j < layers; j++) {
            for (int k = 0; k < corners; k++) {
                for (int i = 0; i < corners; i++) {
                    d[(j * corners + k) * corners + i] = RosharRock.at(ox + i * 4, y0 + j * 4, oz + k * 4);
                }
            }
        }
        int[] level = new int[W * W];
        boolean[] weir = new boolean[W * W];
        for (int z = 0; z < W; z++) {
            for (int x = 0; x < W; x++) {
                level[z * W + x] = Math.max(map.seaLevel(), rivers.fluidLevel(map.unwrapX(ox + x), oz + z));
                weir[z * W + x] = rivers.weirAt(ox + x, oz + z);
            }
        }
        byte[] kind = new byte[W * W * ny]; // 0 air, 1 rock, 2 water
        for (int y = 0; y < ny; y++) {
            for (int z = 0; z < W; z++) {
                for (int x = 0; x < W; x++) {
                    int i = x / 4, j = y / 4, k = z / 4;
                    double v = Mth.lerp3((x % 4) / 4.0, (y % 4) / 4.0, (z % 4) / 4.0,
                            d[(j * corners + k) * corners + i], d[(j * corners + k) * corners + i + 1],
                            d[((j + 1) * corners + k) * corners + i], d[((j + 1) * corners + k) * corners + i + 1],
                            d[(j * corners + k + 1) * corners + i], d[(j * corners + k + 1) * corners + i + 1],
                            d[((j + 1) * corners + k + 1) * corners + i],
                            d[((j + 1) * corners + k + 1) * corners + i + 1]);
                    kind[(y * W + z) * W + x] = (byte) (v > 0 ? 1 : y0 + y < level[z * W + x] ? 2 : 0);
                }
            }
        }
        int spills = 0, water = 0, falls = 0;
        for (int y = 1; y < ny; y++) {
            for (int z = 1; z < W - 1; z++) {
                for (int x = 1; x < W - 1; x++) {
                    int p = (y * W + z) * W + x;
                    if (kind[p] != 2) {
                        continue;
                    }
                    water++;
                    if (kind[p - 1] == 0 || kind[p + 1] == 0 || kind[p - W] == 0 || kind[p + W] == 0
                            || kind[p - W * W] == 0) {
                        if (weir[z * W + x]) {
                            falls++; // a weir's spillway: RiverSpillFeature sets it running
                        } else {
                            spills++;
                        }
                    }
                }
            }
        }
        return new int[] {spills, water, falls};
    }

    @Test
    void noWaterStandsAgainstAir() {
        RosharMap map = RosharMap.get();
        RosharRivers rivers = RosharRivers.get();
        List<double[]> at = new ArrayList<>();
        Random random = new Random(1173);
        for (int r = 0; r < rivers.count(); r++) {
            for (double s : rivers.weirs(r)) { // across each weir, and where the water steps down in it
                at.add(rivers.at(r, s));
                at.add(rivers.at(r, s + 8));
                at.add(rivers.at(r, s + 16));
            }
            at.add(rivers.at(r, 0)); // the source
            at.add(rivers.at(r, rivers.length(r))); // the mouth or the meeting
            for (int i = 0; i < 4; i++) {
                double[] p = rivers.at(r, random.nextDouble() * rivers.length(r));
                double a = random.nextDouble() * Math.PI * 2, off = p[2] / 2 + random.nextDouble() * 6;
                at.add(new double[] {p[0] + Math.cos(a) * off, p[1] + Math.sin(a) * off}); // over a bank
            }
        }
        int spills = 0, water = 0, bad = 0, falls = 0, weirs = 0;
        for (int r = 0; r < rivers.count(); r++) {
            weirs += rivers.weirs(r).length;
        }
        StringBuilder where = new StringBuilder();
        for (double[] p : at) {
            int[] f = spills(map, rivers, Math.floorDiv((int) p[0] - W / 2, 4) * 4, Math.floorDiv((int) p[1] - W / 2, 4) * 4);
            spills += f[0];
            water += f[1];
            falls += f[2];
            if (f[0] > 0 && bad++ < 8) {
                where.append(String.format(" (%.0f, %.0f): %d", p[0], p[1], f[0]));
            }
        }
        System.out.println("Rivers, " + at.size() + " windows: " + water + " water blocks, " + spills
                + " against air in " + bad + " windows" + where + "; " + falls + " spilling over weirs");
        assertTrue(falls >= weirs, "weirs with no spillway: " + falls + " spilling blocks for " + weirs + " weirs");
        assertTrue(water > 100_000, "the check found little water, so it may not be looking: " + water);
        assertEquals(0, spills, "water against air in " + bad + " windows:" + where);
    }
}
