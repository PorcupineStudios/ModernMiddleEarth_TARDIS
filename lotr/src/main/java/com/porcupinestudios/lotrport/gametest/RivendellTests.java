package com.porcupinestudios.lotrport.gametest;

import com.porcupinestudios.lotrport.LotrPort;
import com.porcupinestudios.lotrport.world.map.Landmarks;
import com.porcupinestudios.lotrport.world.map.MiddleEarthMap;
import com.porcupinestudios.lotrport.world.structure.LandmarkSite;
import java.util.List;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Done-when for Rivendell as a hidden valley (docs/plans/rivendell.md), read from the map (no chunks made; the world
 * check builds the Last Homely House and a fall in real chunks): the old lowland is upland; the valley is deep with
 * sheer walls, a flat floor and its stream at sea level; the terrace is a high flat shelf; the paths run unbroken from
 * the rim; the falls pour off real drops; the inner ridges break the views along the floor into rooms; LOTR's
 * structures keep to the floor.
 */
@GameTestHolder(LotrPort.MOD_ID)
@PrefixGameTestTemplate(false)
public final class RivendellTests {
    private static final String EMPTY = "empty";

    private RivendellTests() {}

    private static Landmarks.Landmark rivendell() {
        Landmarks.Landmark l = MiddleEarthMap.get().landmarks().named("rivendell");
        if (l == null) {
            throw new IllegalStateException("no landmark rivendell in map.json");
        }
        return l;
    }

    private static int biome(MiddleEarthMap map, String path) {
        for (int i = 0; i < map.biomes().size(); i++) {
            if (map.biomes().get(i).id().equals(LotrPort.MOD_ID + ":" + path)) {
                return i;
            }
        }
        throw new IllegalArgumentException(path);
    }

    private static double h(MiddleEarthMap map, double[] at) {
        return map.heightAt((int) Math.floor(at[0]), (int) Math.floor(at[1]));
    }

    /** LOTR's flat lowland is gone: its pixels are upland now, high and pine-clad, and no Rivendell pixel is left. */
    @GameTest(template = EMPTY, timeoutTicks = 2400)
    public static void oldLowlandIsUpland(GameTestHelper helper) {
        MiddleEarthMap map = MiddleEarthMap.get();
        int rivendell = biome(map, "rivendell");
        int hills = biome(map, "rivendell_hills");
        for (int pz = 700; pz <= 730; pz++) {
            for (int px = 1150; px <= 1205; px++) {
                helper.assertTrue(map.pixelIndex(px, pz) != rivendell, "a Rivendell pixel is left at " + px + "," + pz);
            }
        }
        int[][] old = { { 1178, 716 }, { 1170, 717 }, { 1185, 718 } }; // the middle of LOTR's lowland
        for (int[] p : old) {
            var b = map.blockOfPixel(p[0], p[1]);
            int x = b.getX() + 64;
            int z = b.getZ() + 64;
            helper.assertTrue(map.biomeIndexAt(x, z) == hills, "not upland at pixel " + p[0] + "," + p[1] + ": "
                    + map.biomes().get(map.biomeIndexAt(x, z)).id());
            helper.assertTrue(map.heightAt(x, z) >= 115, "the upland at pixel " + p[0] + "," + p[1] + " is only "
                    + (int) map.heightAt(x, z) + " high");
        }
        helper.succeed();
    }

    /**
     * The valley is deep and sheer: along the wide part, floor to rim is 45 blocks or more on both sides, and the
     * walls rise at least 10 blocks within 4 somewhere on each (at least 80% of the cross-sections); the floor is flat
     * (within 4 of its planned height away from the ridges and stream) and the stream lies under sea level.
     */
    @GameTest(template = EMPTY, timeoutTicks = 2400)
    public static void valleyIsDeepAndSheer(GameTestHelper helper) {
        MiddleEarthMap map = MiddleEarthMap.get();
        Landmarks.Landmark l = rivendell();
        double sea = map.seaLevel();
        int sections = 0;
        int deep = 0;
        int sheer = 0;
        int flat = 0;
        int floorCols = 0;
        int wet = 0;
        for (double s = 400; s < l.length() - 400; s += 90) {
            double[] p = l.point(s);
            if (p[6] < 50) {
                continue;
            }
            for (int side : new int[] { 1, -1 }) {
                sections++;
                double floor = Math.min(h(map, l.at(s, side, -10)), Math.min(h(map, l.at(s, side, -25)),
                        h(map, l.at(s, side, -40))));
                double rim = h(map, l.at(s, side, l.rimU(s, side) + 14));
                if (rim - floor >= 45) {
                    deep++;
                }
                double steepest = 0;
                for (double u = 0; u < l.rimU(s, side); u += 1) {
                    steepest = Math.max(steepest, h(map, l.at(s, side, u + 4)) - h(map, l.at(s, side, u)));
                }
                if (steepest >= 10) {
                    sheer++;
                }
            }
            for (double y = -p[6] * 0.9; y <= p[6] * 0.9; y += 6) {
                int x = (int) Math.floor(p[0] + p[2] * y);
                int z = (int) Math.floor(p[1] + p[3] * y);
                Landmarks.Geo g = map.landmarks().at(x, z);
                if (g == null || g.u() > -12 || l.ridge(g) > 0.5) {
                    continue;
                }
                if (l.inStream(g)) {
                    wet += map.heightAt(x, z) < sea ? 1 : 0;
                    continue;
                }
                floorCols++;
                if (Math.abs(map.heightAt(x, z) - g.floor()) <= 4) {
                    flat++;
                }
            }
        }
        LotrPort.LOG.info("[rivendell] {} sections: {} deep, {} sheer; floor {} of {} flat; {} stream columns wet",
                sections, deep, sheer, flat, floorCols, wet);
        helper.assertTrue(sections >= 30, "only " + sections + " cross-sections");
        helper.assertTrue(deep >= sections * 0.8, "only " + deep + " of " + sections + " sections 45 deep");
        helper.assertTrue(sheer >= sections * 0.8, "only " + sheer + " of " + sections + " sections with a sheer wall");
        helper.assertTrue(flat >= floorCols * 0.9, "only " + flat + " of " + floorCols + " floor columns flat");
        helper.assertTrue(wet >= 20, "only " + wet + " stream columns under sea level");
        helper.succeed();
    }

    /**
     * The terrace is a flat shelf high over the floor for the house: across it (off its stream) the ground is within
     * 3 of one level, at least 20 over the floor, and its front drops 15 or more to the floor.
     */
    @GameTest(template = EMPTY, timeoutTicks = 2400)
    public static void terraceIsAShelf(GameTestHelper helper) {
        MiddleEarthMap map = MiddleEarthMap.get();
        Landmarks.Landmark l = rivendell();
        Landmarks.Site site = LandmarkSite.site("rivendell", "homely_house");
        helper.assertTrue(site != null, "no site homely_house");
        double lo = 1e9;
        double hi = -1e9;
        for (double along = -60; along <= 60; along += 6) {
            if (Math.abs(along) < 8) {
                continue; // the stream
            }
            for (double back = 6; back <= 54; back += 6) {
                double y = h(map, LandmarkSite.frame(l, site, along, back));
                lo = Math.min(lo, y);
                hi = Math.max(hi, y);
            }
        }
        double floor = h(map, l.at(site.s(), site.side(), -20));
        double front = h(map, LandmarkSite.frame(l, site, 20, 2));
        double below = h(map, LandmarkSite.frame(l, site, 20, -10));
        LotrPort.LOG.info("[rivendell] terrace {}..{} over a floor at {}; its front {} over {}", (int) lo, (int) hi,
                (int) floor, (int) front, (int) below);
        helper.assertTrue(hi - lo <= 3, "the shelf runs from " + lo + " to " + hi);
        helper.assertTrue(lo - floor >= 20, "the shelf is only " + (lo - floor) + " over the floor");
        helper.assertTrue(front - below >= 15, "the shelf's front drops only " + (front - below));
        helper.succeed();
    }

    /**
     * The zig-zag paths run unbroken: along every leg the ledge is there at the leg's height (within 1.5), and from
     * one block to the next along it the ground changes by no more than 2.
     */
    @GameTest(template = EMPTY, timeoutTicks = 2400)
    public static void pathsRunUnbroken(GameTestHelper helper) {
        MiddleEarthMap map = MiddleEarthMap.get();
        Landmarks.Landmark l = rivendell();
        int legs = 0;
        for (Landmarks.Path path : l.paths()) {
            for (Landmarks.Leg leg : path.legs()) {
                legs++;
                double prev = Double.NaN;
                for (double s = Math.min(leg.fromS(), leg.toS()) + 2; s <= Math.max(leg.fromS(), leg.toS()) - 2;
                        s += 1) {
                    double want = leg.fromY() + (leg.toY() - leg.fromY()) * (s - leg.fromS()) / (leg.toS() - leg.fromS());
                    double found = Double.NaN;
                    for (double u = 0; u <= l.rimU(s, path.side()) + 2 && Double.isNaN(found); u += 0.5) {
                        double[] at = l.at(s, path.side(), u);
                        int x = (int) Math.floor(at[0]);
                        int z = (int) Math.floor(at[1]);
                        Landmarks.Geo g = map.landmarks().at(x, z);
                        if (g != null && l.ledgeAt(g, map.mapHeightAt(x, z)) == leg) {
                            found = map.heightAt(x, z);
                        }
                    }
                    helper.assertTrue(!Double.isNaN(found), "no ledge for a leg at s " + (int) s);
                    helper.assertTrue(Math.abs(found - want) <= 1.5, "the ledge at s " + (int) s + " is at " + found
                            + ", the leg at " + want);
                    if (!Double.isNaN(prev)) {
                        helper.assertTrue(Math.abs(found - prev) <= 2, "the path jumps " + (found - prev) + " at s "
                                + (int) s);
                    }
                    prev = found;
                }
            }
        }
        helper.assertTrue(legs >= 5, "only " + legs + " path legs");
        helper.succeed();
    }

    /**
     * Falls pour off both rims, off real drops: at least 25 off the rim, each with 35 or more between its lip and the
     * floor below it; one onto the terrace and three strands off its front.
     */
    @GameTest(template = EMPTY, timeoutTicks = 2400)
    public static void fallsPourOffRealDrops(GameTestHelper helper) {
        MiddleEarthMap map = MiddleEarthMap.get();
        Landmarks.Landmark l = rivendell();
        List<Landmarks.Fall> falls = l.falls((x, z) -> (int) Math.floor(map.mapHeightAt(x, z)));
        int rim = 0;
        int tall = 0;
        int north = 0;
        int strands = 0;
        int upper = 0;
        for (Landmarks.Fall f : falls) {
            switch (f.kind()) {
                case RIM -> {
                    rim++;
                    north += f.side() > 0 ? 1 : 0;
                    double top = h(map, l.at(f.s(), f.side(), l.rimU(f.s(), f.side()) + 3));
                    double foot = h(map, l.at(f.s(), f.side(), -6));
                    if (top - foot >= 35) {
                        tall++;
                    }
                }
                case STRAND -> strands++;
                case TERRACE_UPPER -> upper++;
            }
        }
        LotrPort.LOG.info("[rivendell] {} rim falls ({} north), {} over 35 blocks; {} strands, {} onto the terrace",
                rim, north, tall, strands, upper);
        helper.assertTrue(rim >= 25, "only " + rim + " falls off the rim");
        helper.assertTrue(north >= rim / 4 && rim - north >= rim / 4, "falls on one side only: " + north + " of "
                + rim + " north");
        helper.assertTrue(tall >= rim * 0.85, "only " + tall + " of " + rim + " falls off a 35-block drop");
        helper.assertTrue(strands == 3 && upper == 1, strands + " strands and " + upper + " falls onto the terrace");
        helper.succeed();
    }

    /**
     * The inner ridges make hidden nooks: spurs from both walls, knolls and coves are there, and most views along the
     * floor 500 blocks long at eye height are blocked by them (or the valley's bends).
     */
    @GameTest(template = EMPTY, timeoutTicks = 2400)
    public static void ridgesBreakTheViews(GameTestHelper helper) {
        MiddleEarthMap map = MiddleEarthMap.get();
        Landmarks.Landmark l = rivendell();
        Landmarks.Inner in = l.inner();
        long north = in.spurs().stream().filter(s -> s.side() > 0).count();
        helper.assertTrue(in.spurs().size() >= 6, "only " + in.spurs().size() + " spurs");
        helper.assertTrue(north >= 2 && in.spurs().size() - north >= 2, "spurs from one wall only");
        helper.assertTrue(in.knobs().size() >= 2, "only " + in.knobs().size() + " knolls");
        helper.assertTrue(in.coves().size() >= 3, "only " + in.coves().size() + " coves");
        int views = 0;
        int blocked = 0;
        for (double s = 300; s + 500 < l.length() - 300; s += 100) {
            for (double frac : new double[] { -0.5, 0, 0.5 }) {
                double[] a = l.point(s);
                double[] b = l.point(s + 500);
                double ax = a[0] + a[2] * a[6] * frac;
                double az = a[1] + a[3] * a[6] * frac;
                double bx = b[0] + b[2] * b[6] * frac;
                double bz = b[1] + b[3] * b[6] * frac;
                double ay = map.heightAt((int) ax, (int) az) + 2;
                double by = map.heightAt((int) bx, (int) bz) + 2;
                views++;
                for (int k = 1; k < 100; k++) {
                    double t = k / 100.0;
                    if (map.heightAt((int) (ax + (bx - ax) * t), (int) (az + (bz - az) * t)) > ay + (by - ay) * t) {
                        blocked++;
                        break;
                    }
                }
            }
        }
        LotrPort.LOG.info("[rivendell] {} spurs ({} north), {} knolls, {} coves; {} of {} long views blocked",
                in.spurs().size(), north, in.knobs().size(), in.coves().size(), blocked, views);
        helper.assertTrue(blocked >= views * 0.6, "only " + blocked + " of " + views + " long views blocked");
        helper.succeed();
    }

    /**
     * LOTR's structures keep to the floor: never on the terrace (the Last Homely House's), a spur, the walls or the
     * upland round the valley; on the open floor they may stand. The floor is Rivendell (or its autumn woods), the walls
     * Rivendell, the upland Rivendell's hills.
     */
    @GameTest(template = EMPTY, timeoutTicks = 2400)
    public static void structuresKeepToTheFloor(GameTestHelper helper) {
        MiddleEarthMap map = MiddleEarthMap.get();
        Landmarks.Landmark l = rivendell();
        Landmarks.Site site = LandmarkSite.site("rivendell", "homely_house");
        double[] shelf = LandmarkSite.frame(l, site, -30, 30);
        helper.assertTrue(!allows(map, shelf), "a LOTR structure could stand on the terrace");
        double[] upland = l.at(site.s() + 300, -1, l.rimU(site.s() + 300, -1) + 60);
        helper.assertTrue(!allows(map, upland), "a LOTR structure could stand on the upland");
        double[] wall = l.at(site.s() + 400, -1, l.talusWidth() + 3);
        helper.assertTrue(!allows(map, wall), "a LOTR structure could stand on a wall");
        Landmarks.Spur spur = l.inner().spurs().get(0);
        double[] onSpur = l.at(spur.s(), spur.side(), -l.point(spur.s())[6] * spur.reach() * 0.4);
        helper.assertTrue(!allows(map, onSpur), "a LOTR structure could stand on a spur");
        int open = 0;
        int floorBiome = 0;
        int samples = 0;
        int rivendell = biome(map, "rivendell");
        int woods = biome(map, "imladris_autumn_woods");
        for (double s = 600; s < l.length() - 600; s += 40) {
            double[] p = l.point(s);
            if (p[6] < 80) {
                continue;
            }
            double[] at = { p[0] + p[2] * p[6] * 0.55, p[1] + p[3] * p[6] * 0.55 };
            samples++;
            open += allows(map, at) ? 1 : 0;
            int b = map.biomeIndexAt((int) at[0], (int) at[1]);
            floorBiome += b == rivendell || b == woods ? 1 : 0;
        }
        helper.assertTrue(open >= samples / 3, "only " + open + " of " + samples + " floor spots open to structures");
        helper.assertTrue(floorBiome >= samples * 0.9, "only " + floorBiome + " of " + samples + " floor spots Rivendell");
        helper.assertTrue(map.biomeIndexAt((int) upland[0], (int) upland[1]) == biome(map, "rivendell_hills"),
                "the upland is not Rivendell's hills");
        helper.succeed();
    }

    private static boolean allows(MiddleEarthMap map, double[] at) {
        int x = (int) Math.floor(at[0]);
        int z = (int) Math.floor(at[1]);
        return map.landmarkAllows(x - 4, z - 4, x + 4, z + 4);
    }
}
