package com.porcupinestudios.lotrport.gametest;

import com.porcupinestudios.lotrport.LotrPort;
import com.porcupinestudios.lotrport.world.map.MiddleEarthMap;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Done-when for the coasts and walls (2026-11-30 worldgen audit and Nora's references): LOTR's nine layer-placed
 * biomes are placed (beaches and rocky coasts, Forodwaith's glaciers, Near Harad's oases and riverbanks, the
 * Taurethrim clearings); sea cliffs are occasional and sheer; Rivendell lies between walls; the Anduin runs through a
 * gorge at the Argonath; small rivers in rocky hills run in canyons in places. Read from the map (no chunks made).
 */
@GameTestHolder(LotrPort.MOD_ID)
@PrefixGameTestTemplate(false)
public final class CoastTests {
    private static final String EMPTY = "empty";

    private CoastTests() {}

    private static int biome(MiddleEarthMap map, String path) {
        for (int i = 0; i < map.biomes().size(); i++) {
            if (map.biomes().get(i).id().equals(LotrPort.MOD_ID + ":" + path)) {
                return i;
            }
        }
        throw new IllegalArgumentException(path);
    }

    /** Walks from pixel centres of {@code land} that touch {@code toward} pixels towards them; true once any column
     * on the way is {@code want}. */
    private static boolean walkFinds(MiddleEarthMap map, int land, int toward, int want, int pixels) {
        int ocean = map.oceanIndex();
        int tries = 0;
        for (int[] c : map.pixelCentres(land, 200000)) {
            BlockPos p = map.blockOfPixel(0, 0);
            int px = Math.floorDiv(c[0] - p.getX(), 128);
            int pz = Math.floorDiv(c[1] - p.getZ(), 128);
            for (int[] d : new int[][] { { 1, 0 }, { -1, 0 }, { 0, 1 }, { 0, -1 } }) {
                int n = map.pixelIndex(px + d[0], pz + d[1]);
                if (toward == ocean ? n != ocean : n != toward) {
                    continue;
                }
                if (++tries > pixels) {
                    return false;
                }
                for (int s = 0; s <= 160; s += 2) {
                    if (map.biomeIndexAt(c[0] + d[0] * s, c[1] + d[1] * s) == want) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /** Every one of LOTR's nine biomes LOTR placed by its layers rather than its map is placed somewhere. */
    @GameTest(template = EMPTY, timeoutTicks = 2400)
    public static void edgeBiomesArePlaced(GameTestHelper helper) {
        MiddleEarthMap map = MiddleEarthMap.get();
        List<String> missing = new ArrayList<>();
        int ocean = map.oceanIndex();
        // the beaches and coasts: from land that gets each, towards the sea
        String[][] coasts = { { "beach", "gondor" }, { "beach_white", "dor_en_ernil" }, { "beach_gravel", "taiga" },
                { "lindon_coast", "lindon" }, { "forodwaith_coast", "forodwaith" } };
        for (String[] c : coasts) {
            int want = biome(map, c[0]);
            int land = biome(map, c[1]);
            helper.assertTrue(map.beachOf(land) == want, c[1] + "'s beach is not " + c[0]);
            if (!walkFinds(map, land, ocean, want, 400)) {
                missing.add(c[0]);
            }
        }
        // riverbanks: from the semi-desert towards the rivers painted on the map
        if (!walkFinds(map, biome(map, "near_harad_semi_desert"), biome(map, "river"),
                biome(map, "near_harad_riverbank"), 400)) {
            missing.add("near_harad_riverbank");
        }
        // glaciers: painted over Forodwaith
        List<int[]> glacier = map.pixelCentres(biome(map, "forodwaith_glacier"), 50);
        if (glacier.size() < 50 || map.biomeIndexAt(glacier.get(25)[0], glacier.get(25)[1])
                != biome(map, "forodwaith_glacier")) {
            missing.add("forodwaith_glacier");
        }
        // oases and clearings: planned in cells of the land they lie on
        int[][] from = { { 91648, 138624 }, { 92544, 311552 } };
        for (var kind : map.patchKinds()) {
            boolean found = false;
            for (int[] f : from) {
                for (int dx = -40; dx <= 40 && !found; dx++) {
                    for (int dz = -40; dz <= 40 && !found; dz++) {
                        var p = map.patchInCellOf(kind, f[0] + dx * kind.cell(), f[1] + dz * kind.cell());
                        found = p != null && map.biomeIndexAt(p.x(), p.z()) == kind.biome();
                    }
                }
            }
            if (!found) {
                missing.add(map.biomes().get(kind.biome()).id());
            }
        }
        helper.assertTrue(map.patchKinds().size() >= 2, "oases and clearings aren't configured");
        helper.assertTrue(missing.isEmpty(), "never placed: " + missing);
        helper.succeed();
    }

    /** The shore columns met walking seawards from land pixels of these biomes: {x, z, dx, dz}. */
    private static List<int[]> shores(MiddleEarthMap map, String[] lands, int perLand) {
        List<int[]> out = new ArrayList<>();
        BlockPos origin = map.blockOfPixel(0, 0);
        double sea = map.seaLevel();
        for (String l : lands) {
            int land = biome(map, l);
            int n = 0;
            for (int[] c : map.pixelCentres(land, 400000)) {
                int px = Math.floorDiv(c[0] - origin.getX(), 128);
                int pz = Math.floorDiv(c[1] - origin.getZ(), 128);
                for (int[] d : new int[][] { { 1, 0 }, { -1, 0 }, { 0, 1 }, { 0, -1 } }) {
                    if (map.pixelIndex(px + d[0], pz + d[1]) != map.oceanIndex() || (px * 31 + pz * 17) % 5 != 0) {
                        continue;
                    }
                    for (int s = 0; s <= 200; s += 4) {
                        int x = c[0] + d[0] * s;
                        int z = c[1] + d[1] * s;
                        if (map.heightAt(x, z) < sea) {
                            out.add(new int[] { x - d[0] * 4, z - d[1] * 4, d[0], d[1] });
                            break;
                        }
                    }
                    if (++n >= perLand) {
                        break;
                    }
                }
                if (n >= perLand) {
                    break;
                }
            }
        }
        return out;
    }

    /** Sea cliffs stand on a share of the coast (not all of it, not none), and where they stand they are sheer. */
    @GameTest(template = EMPTY, timeoutTicks = 2400)
    public static void seaCliffsAreOccasionalAndSheer(GameTestHelper helper) {
        MiddleEarthMap map = MiddleEarthMap.get();
        List<int[]> shore = shores(map, new String[] { "gondor", "dor_en_ernil", "lindon", "far_harad",
                "far_harad_bushland", "rhun", "forodwaith", "enedwaith", "minhiriath", "umbar", "gulf_harad" }, 120);
        int cliffs = 0;
        int sheer = 0;
        for (int[] s : shore) {
            if (map.seaCliffAt(s[0], s[1]) < 0.9) {
                continue;
            }
            cliffs++;
            double top = -1e9;
            for (int k = -2; k <= 10; k++) { // the land side, up to 10 blocks back from the water's edge
                top = Math.max(top, map.heightAt(s[0] - s[2] * k, s[1] - s[3] * k));
            }
            double bottom = 1e9;
            for (int k = 4; k <= 14; k++) { // seawards
                bottom = Math.min(bottom, map.heightAt(s[0] + s[2] * k, s[1] + s[3] * k));
            }
            if (top - bottom >= 10) {
                sheer++;
            }
        }
        double share = shore.isEmpty() ? 0 : (double) cliffs / shore.size();
        LotrPort.LOG.info("[coasts] {} shore points, {} on strong sea cliffs ({}%), {} of them sheer", shore.size(),
                cliffs, Math.round(share * 100), sheer);
        helper.assertTrue(shore.size() > 300, "only " + shore.size() + " shore points found");
        helper.assertTrue(share >= 0.04 && share <= 0.4, "sea cliffs on " + Math.round(share * 100)
                + "% of the coast, want occasional (4-40%)");
        helper.assertTrue(sheer >= cliffs * 0.6, "only " + sheer + " of " + cliffs + " cliffs drop 10+ blocks");
        helper.succeed();
    }

    /**
     * The lands LOTR left empty have people or monsters (converter/peoples.py): Rhun's Easterlings, Far Harad's
     * bushland, the Last Desert's nomads, the Dead Marshes' marsh-wraiths, the eastern ranges; and the Harad pyramids'
     * tombs hold their wraiths.
     */
    @GameTest(template = EMPTY)
    public static void emptyLandsArePeopled(GameTestHelper helper) {
        String[][] lands = { { "rhun", "easterling" }, { "far_harad_bushland", "moredain" },
                { "last_desert", "nomad" }, { "dead_marshes", "marsh_wraith" }, { "red_mountains", "wicked_dwarf" },
                { "brown_lands", "mordor_orc" }, { "far_harad_cloud_forest", "tauredain" } };
        for (String[] l : lands) {
            var table = com.porcupinestudios.lotrport.npc.NpcSpawns.forBiome(LotrPort.id(l[0]));
            helper.assertTrue(table.isPresent() && !table.get().entries().isEmpty(), l[0] + " has no spawn table");
            helper.assertTrue(table.get().entries().stream().anyMatch(e -> e.npc().equals(LotrPort.id(l[1]))),
                    l[0] + " has no " + l[1]);
        }
        var manager = helper.getLevel().getStructureManager();
        for (int n = 0; n < 3; n++) {
            var template = manager.get(LotrPort.id("harad_pyramid/" + n));
            helper.assertTrue(template.isPresent(), "harad_pyramid/" + n + " missing");
            net.minecraft.nbt.CompoundTag tag = template.get().save(new net.minecraft.nbt.CompoundTag());
            var entities = tag.getList("entities", net.minecraft.nbt.Tag.TAG_COMPOUND);
            long wraiths = java.util.stream.IntStream.range(0, entities.size())
                    .filter(i -> entities.getCompound(i).getCompound("nbt").getString("NpcType")
                            .equals(LotrPort.MOD_ID + ":harad_pyramid_wraith")).count();
            helper.assertTrue(wraiths >= 2, "harad_pyramid/" + n + " holds " + wraiths + " tomb wraiths");
        }
        helper.succeed();
    }

    /**
     * LOTR's remaining world details are in their lands (converter/details.py, biome modifiers): streams in the
     * mountains, lava falls in Mordor, skull piles, Gorgoroth's obsidian gravel, troll hoards, Ent jars, cave cobwebs,
     * the cliff faces' dressing; and Mordor's air carries ash.
     */
    @GameTest(template = EMPTY)
    public static void worldDetailsAreInTheirLands(GameTestHelper helper) {
        var biomes = helper.getLevel().registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.BIOME);
        var placed = helper.getLevel().registryAccess()
                .registryOrThrow(net.minecraft.core.registries.Registries.PLACED_FEATURE);
        String[][] want = { { "misty_mountains", "details/mountain_springs" }, { "gorgoroth", "details/lava_falls" },
                { "dagorlad", "details/skull_pile" }, { "gorgoroth", "details/obsidian_gravel" },
                { "trollshaws", "details/troll_hoard" }, { "fangorn", "details/ent_jar" },
                { "shire", "details/cave_cobwebs" }, { "dor_en_ernil", "cliff_face" }, { "rivendell", "cliff_face" } };
        for (String[] w : want) {
            var biome = biomes.getHolderOrThrow(net.minecraft.resources.ResourceKey.create(
                    net.minecraft.core.registries.Registries.BIOME, LotrPort.id(w[0])));
            var feature = placed.getHolderOrThrow(net.minecraft.resources.ResourceKey.create(
                    net.minecraft.core.registries.Registries.PLACED_FEATURE, LotrPort.id(w[1])));
            helper.assertTrue(biome.value().getGenerationSettings().hasFeature(feature.value()),
                    w[0] + " lacks " + w[1]);
        }
        var gorgoroth = biomes.getOrThrow(net.minecraft.resources.ResourceKey.create(
                net.minecraft.core.registries.Registries.BIOME, LotrPort.id("gorgoroth")));
        helper.assertTrue(gorgoroth.getSpecialEffects().getAmbientParticleSettings().isPresent(),
                "Gorgoroth's air carries no ash");
        helper.succeed();
    }

    /** Points within 2 blocks of a wall's line round a place, and how many of them stand by a sheer drop. */
    private static int[] wallPoints(MiddleEarthMap map, String wall, int x0, int z0, int radius, double drop) {
        int found = 0;
        int sheer = 0;
        for (int dx = -radius; dx <= radius; dx += 8) {
            for (int dz = -radius; dz <= radius; dz += 8) {
                int x = x0 + dx;
                int z = z0 + dz;
                if (!wall.equals(map.wallNear(x, z, 2))) {
                    continue;
                }
                found++;
                double hi = -1e9;
                double lo = 1e9;
                for (int a = 0; a < 8; a++) {
                    double h = map.heightAt(x + (int) Math.round(Math.cos(a * Math.PI / 4) * 5),
                            z + (int) Math.round(Math.sin(a * Math.PI / 4) * 5));
                    hi = Math.max(hi, h);
                    lo = Math.min(lo, h);
                }
                if (hi - lo >= drop) {
                    sheer++;
                }
            }
        }
        return new int[] { found, sheer };
    }

    /** Rivendell lies between walls: where its floor meets its hills the ground steps up 20 blocks or more. */
    @GameTest(template = EMPTY, timeoutTicks = 2400)
    public static void rivendellIsWalled(GameTestHelper helper) {
        MiddleEarthMap map = MiddleEarthMap.get();
        int[] r = wallPoints(map, "rivendell", 46528, -1088, 1600, 20);
        LotrPort.LOG.info("[walls] rivendell: {} points on the wall, {} sheer", r[0], r[1]);
        helper.assertTrue(r[0] >= 20, "only " + r[0] + " points on Rivendell's walls");
        helper.assertTrue(r[1] >= r[0] * 0.6, "only " + r[1] + " of " + r[0] + " wall points by a 20-block drop");
        helper.succeed();
    }

    /** The Anduin runs between walls through the Emyn Muil to the Argonath, and small rivers have canyons. */
    @GameTest(template = EMPTY, timeoutTicks = 2400)
    public static void riversRunInGorges(GameTestHelper helper) {
        MiddleEarthMap map = MiddleEarthMap.get();
        int[] a = wallPoints(map, "anduin_gorge", 68800, 48960, 2400, 15);
        LotrPort.LOG.info("[walls] anduin_gorge: {} points on the walls, {} sheer", a[0], a[1]);
        helper.assertTrue(a[0] >= 20, "only " + a[0] + " points on the Anduin's gorge walls");
        helper.assertTrue(a[1] >= a[0] * 0.6, "only " + a[1] + " of " + a[0] + " gorge points by a 15-block drop");
        int canyons = 0;
        int walled = 0;
        double sea = map.seaLevel();
        for (int x = 40000; x <= 60000 && canyons < 40; x += 24) {
            for (int z = -14000; z <= -4000 && canyons < 40; z += 24) {
                if (map.canyonStrengthAt(x, z) < 0.9 || map.heightAt(x, z) >= sea) {
                    continue;
                }
                canyons++;
                double hi = -1e9;
                for (int k = 0; k < 16; k++) {
                    hi = Math.max(hi, map.heightAt(x + (int) Math.round(Math.cos(k * Math.PI / 8) * 12),
                            z + (int) Math.round(Math.sin(k * Math.PI / 8) * 12)));
                }
                if (hi - sea >= 10) {
                    walled++;
                }
            }
        }
        LotrPort.LOG.info("[walls] canyon rivers: {} river points in canyon country, {} with walls 10+ high", canyons,
                walled);
        helper.assertTrue(canyons >= 10, "only " + canyons + " canyon river points between the Trollshaws and Rhudaur");
        helper.assertTrue(walled >= canyons * 0.6, "only " + walled + " of " + canyons + " canyon points walled");
        helper.succeed();
    }
}
