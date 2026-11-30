package com.porcupinestudios.lotrport.gametest;

import com.porcupinestudios.lotrport.LotrPort;
import com.porcupinestudios.lotrport.world.map.MiddleEarthMap;
import com.porcupinestudios.lotrport.world.map.Patches;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Done-when for the terrain rules without buildings (docs/plans/atmosphere-and-terrain.md): the treeline falls
 * northward and stops trees over it; the seeded shapes (Rohan's lone hills, Harad's mesas and buttes, Gorgoroth's pits,
 * Dagorlad's craters) stand on their lands, keep the land's biome and are as high or deep as written; barrows, stone
 * rings, cairns, vents, alpine flowers and scree are in their biomes. In their own batch: the map sampling stalls the
 * server for seconds, and tests run right after a stall (ThrownTests.npcsThrowSpears) saw their entities never tick.
 */
@GameTestHolder(LotrPort.MOD_ID)
@PrefixGameTestTemplate(false)
public final class TerrainRuleTests {
    private static final String EMPTY = "empty";

    private TerrainRuleTests() {}

    /** The treeline is lower in the north; over it plus the stunted band nothing grows, well under it trees do. */
    @GameTest(template = EMPTY, batch = "terrain_rules", timeoutTicks = 400)
    public static void treelineFallsNorthward(GameTestHelper helper) {
        var t = MiddleEarthMap.get().treeline();
        double north = t.at(0, -80000);
        double middle = t.at(0, 0);
        double south = t.at(0, 80000);
        LotrPort.LOG.info("[terrain] treeline: {} in the north, {} at Rivendell's latitude, {} in the south",
                (int) north, (int) middle, (int) south);
        helper.assertTrue(north < middle && middle < south, "the treeline doesn't fall northward: " + north + ", "
                + middle + ", " + south);
        helper.assertTrue(middle > 140 && middle < 190, "the treeline at Rivendell's latitude is " + middle);
        int high = (int) (middle + t.krummholz() + 12);
        helper.assertTrue(t.verdict(0, high, 0, 0.5) == 2, "a tree may grow " + (high - middle) + " over the line");
        int low = (int) (middle - t.fade() - 12);
        helper.assertTrue(t.verdict(0, low, 0, 0.99) == 0, "no tree " + (middle - low) + " under the line");
        helper.assertTrue(t.verdict(0, (int) middle + 5, 0, 0.5) == 1, "no shrub just over the line");
        helper.succeed();
    }

    /**
     * Each shape kind has patches on its land, which keep the land's biome: domes and mesas stand 60% or more of their
     * height over the land round them (mesas flat on top), pits sink 50% or more of their depth under it.
     */
    @GameTest(template = EMPTY, batch = "terrain_rules", timeoutTicks = 2400)
    public static void shapesStandOnTheirLands(GameTestHelper helper) {
        MiddleEarthMap map = MiddleEarthMap.get();
        int checked = 0;
        for (Patches.Kind kind : map.patchKinds()) {
            if (kind.shape() == Patches.Shape.NONE) {
                continue;
            }
            Patches.Patch patch = null;
            for (int land = 0; land < 256 && patch == null; land++) {
                if (!kind.on()[land]) {
                    continue;
                }
                for (int[] c : map.pixelCentres(land, 400)) {
                    patch = map.patchInCellOf(kind, c[0], c[1]);
                    if (patch != null) {
                        break;
                    }
                }
            }
            helper.assertTrue(patch != null, "no " + kind.name() + " found on its lands");
            int x = patch.x();
            int z = patch.z();
            double centre = map.heightAt(x, z);
            double round = 0;
            for (int k = 0; k < 8; k++) {
                double a = k * Math.PI / 4;
                round += map.heightAt(x + (int) (Math.cos(a) * kind.radius() * 1.6),
                        z + (int) (Math.sin(a) * kind.radius() * 1.6));
            }
            round /= 8;
            double rise = centre - round;
            LotrPort.LOG.info("[terrain] {} at {},{}: centre {} against {} round it", kind.name(), x, z, (int) centre,
                    (int) round);
            if (kind.shape() == Patches.Shape.PIT) {
                helper.assertTrue(-rise >= kind.height() * 0.5, kind.name() + " sinks only " + (-rise));
            } else {
                helper.assertTrue(rise >= kind.height() * 0.6, kind.name() + " rises only " + rise);
            }
            if (kind.shape() == Patches.Shape.MESA) {
                double half = map.heightAt(x + kind.radius() / 3, z);
                helper.assertTrue(Math.abs(half - centre) <= 3, kind.name() + "'s top isn't flat: " + centre + " and "
                        + half);
            }
            helper.assertTrue(kind.on()[map.pixelBiomeAt(x, z)], kind.name() + " stands off its lands");
            helper.assertTrue(map.biomeIndexAt(x, z) == map.landIndexAt(x, z), kind.name() + " changed the biome");
            checked++;
        }
        helper.assertTrue(checked >= 5, "only " + checked + " shape kinds");
        helper.succeed();
    }

    /**
     * The Emyn Muil are a labyrinth: across a 640-block square of its hills, 8-45% of the columns lie on a crack's
     * floor, and the cracks cut 12 or more under the hills on either side.
     */
    @GameTest(template = EMPTY, batch = "terrain_rules", timeoutTicks = 2400)
    public static void emynMuilIsALabyrinth(GameTestHelper helper) {
        MiddleEarthMap map = MiddleEarthMap.get();
        int emyn = -1;
        for (int i = 0; i < map.biomes().size(); i++) {
            if (map.biomes().get(i).id().equals(LotrPort.MOD_ID + ":emyn_muil")) {
                emyn = i;
            }
        }
        int[] c = map.pixelCentres(emyn, 400).get(0);
        int cols = 0;
        int floor = 0;
        int deep = 0;
        for (int dx = -320; dx < 320; dx += 4) {
            for (int dz = -320; dz < 320; dz += 4) {
                int x = c[0] + dx;
                int z = c[1] + dz;
                if (map.pixelBiomeAt(x, z) != emyn) {
                    continue;
                }
                cols++;
                if (map.mazeAt(x, z) > 0.95) {
                    floor++;
                    double here = map.heightAt(x, z);
                    double hi = 0;
                    for (int k = 0; k < 8; k++) {
                        hi = Math.max(hi, map.heightAt(x + (int) (Math.cos(k * Math.PI / 4) * 16),
                                z + (int) (Math.sin(k * Math.PI / 4) * 16)));
                    }
                    deep += hi - here >= 12 ? 1 : 0;
                }
            }
        }
        LotrPort.LOG.info("[terrain] Emyn Muil round {},{}: {} of {} columns on a crack's floor, {} cut 12+ deep",
                c[0], c[1], floor, cols, deep);
        helper.assertTrue(cols > 1000, "only " + cols + " Emyn Muil columns sampled");
        helper.assertTrue(floor >= cols * 0.08 && floor <= cols * 0.45, floor + " of " + cols + " on cracks");
        helper.assertTrue(deep >= floor * 0.6, "only " + deep + " of " + floor + " crack columns cut deep");
        helper.succeed();
    }

    /** The land forms, alpine flowers and scree are added to their biomes by the biome modifiers. */
    @GameTest(template = EMPTY, batch = "terrain_rules", timeoutTicks = 400)
    public static void landFormsAreInTheirBiomes(GameTestHelper helper) {
        String[][] want = { { "barrow_downs", "terrain/barrow_mound" }, { "barrow_downs", "terrain/stone_ring" },
                { "rohan", "terrain/cairn" }, { "gorgoroth", "terrain/gorgoroth_vent" },
                { "misty_mountains", "terrain/alpine_flowers" }, { "misty_mountains", "terrain/scree" } };
        var biomes = helper.getLevel().registryAccess().registryOrThrow(Registries.BIOME);
        for (String[] w : want) {
            var biome = biomes.getHolderOrThrow(ResourceKey.create(Registries.BIOME, LotrPort.id(w[0])));
            ResourceKey<PlacedFeature> feature = ResourceKey.create(Registries.PLACED_FEATURE, LotrPort.id(w[1]));
            boolean has = biome.value().getGenerationSettings().features().stream()
                    .anyMatch(set -> set.stream().anyMatch(f -> f.is(feature)));
            helper.assertTrue(has, w[0] + " has no " + w[1]);
        }
        helper.succeed();
    }
}
