package com.porcupinestudios.stormlight.gametest;

import com.porcupinestudios.stormlight.SAContent;
import com.porcupinestudios.stormlight.StormlightArchive;
import com.porcupinestudios.stormlight.world.HeightMapping;
import com.porcupinestudios.stormlight.world.Realms;
import com.porcupinestudios.stormlight.world.RosharMap;
import com.porcupinestudios.stormlight.world.ShadesmarMap;
import com.porcupinestudios.stormlight.world.ShatteredPlains;
import net.minecraft.resources.ResourceLocation;
import com.porcupinestudios.stormlight.world.WorldWrap;
import net.minecraft.core.BlockPos;
import com.porcupinestudios.stormlight.world.MapBiomes;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.NoiseSettings;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Phase 1's done-when (docs/plans/stormlight-archive.md): the map loads and every biome in it is registered; Kholinar
 * is at world 0, 0 in Alethkar; Roshar repeats exactly once round east to west, players crossing the seam are moved
 * round, and walking over a pole brings you out on its far side; Shadesmar is flat (no repeat), with the Expanses and the plain between worlds
 * past its edges; heights and positions cross between the realms and back; Shadesmar shrinks the empty lands more than
 * the settled ones; both dimensions' terrain generates from the maps; the Shattered Plains are deep chasms between
 * plateaus of every kind, with the Stormseat at Narak; crem layers stack, rockbuds need rock.
 */
@GameTestHolder(StormlightArchive.MOD_ID)
@PrefixGameTestTemplate(false)
public final class WorldTests {
    private WorldTests() {
    }

    /**
     * Roshar is its own dimension and a start world of lower priority than Middle-earth (docs/plans/world-structure.md);
     * the Overworld is never Roshar.
     */
    @GameTest(template = "empty")
    public static void rosharIsItsOwnDimensionAndAStartWorld(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        helper.assertTrue(!Realms.isRoshar(server.overworld()) && !Realms.isShadesmar(server.overworld()),
                "the Overworld counts as Roshar or Shadesmar");
        var roshar = com.porcupinestudios.ringbearer.api.provider.Providers.startWorlds().stream()
                .filter(w -> w.dimension() == Realms.ROSHAR).findFirst();
        helper.assertTrue(roshar.isPresent(), "Roshar isn't registered as a start world");
        helper.assertTrue(roshar.get().priority() == 0, "Roshar's start priority is " + roshar.get().priority());
        helper.assertTrue(com.porcupinestudios.ringbearer.api.provider.Providers.startWorlds().stream()
                .noneMatch(w -> w.dimension() == Realms.SHADESMAR), "Shadesmar is a start world");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void everyMapBiomeIsRegistered(GameTestHelper helper) {
        var biomes = helper.getLevel().registryAccess().registryOrThrow(Registries.BIOME);
        for (RosharMap.Entry e : RosharMap.get().entries()) {
            helper.assertTrue(biomes.containsKey(e.biome()), "Roshar biome not registered: " + e.biome());
        }
        for (ShadesmarMap.Entry e : ShadesmarMap.get().entries()) {
            helper.assertTrue(biomes.containsKey(e.biome()), "Shadesmar biome not registered: " + e.biome());
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void kholinarIsAtTheOriginInAlethkar(GameTestHelper helper) {
        RosharMap map = RosharMap.get();
        helper.assertTrue(map.biomeAt(0, 0).getPath().equals("alethkar"), "world 0, 0 is " + map.biomeAt(0, 0));
        helper.assertTrue(map.groundAt(0, 0) > map.seaLevel(), "Kholinar is under the sea: " + map.groundAt(0, 0));
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void theWorldRepeatsOnceRound(GameTestHelper helper) {
        RosharMap map = RosharMap.get();
        int c = map.circumference();
        for (int i = 0; i < 400; i++) {
            int x = (int) (map.seamX() + (long) i * 977 % c);
            int z = (i * 613 % 2000 - 1000) * map.blocksPerPixel() / 4;
            helper.assertTrue(map.biomeIndexAt(x, z) == map.biomeIndexAt(x + c, z), "biome differs a circumference on");
            helper.assertTrue(Math.abs(map.surfaceAt(x, z) - map.surfaceAt(x + c, z)) < 1e-3,
                    "Roshar's ground differs a circumference on at " + x + ", " + z);
        }
        // the seam itself joins: the last column before it and the first after are close in height
        double before = map.surfaceAt(map.seamX() + c - 1, 0);
        double after = map.surfaceAt(map.seamX(), 0);
        helper.assertTrue(Math.abs(before - after) < 2, "a step at the seam: " + before + " / " + after);
        helper.assertTrue(WorldWrap.wrapShift(map.seamX() - 5, map.seamX(), c) == c, "crossing west is not moved east");
        helper.assertTrue(WorldWrap.wrapShift(map.seamX() + c + 5, map.seamX(), c) == -c, "crossing east is not moved west");
        helper.assertTrue(WorldWrap.wrapShift(0, map.seamX(), c) == 0, "the middle of the world is moved");
        // checked here rather than as tests of their own: more tests shift the test grid, and ShelterTests' plots
        // then land in the lee of other tests' leftover builds (the server never clears earlier batches)
        rosharsPolesCanBeWalkedOver(helper);
        shadesmarIsFlatWithExpansesPastItsEdges(helper);
        helper.succeed();
    }

    /** Over a pole, as on a globe: half a world round, as far back from the pole as you went past it. */
    private static void rosharsPolesCanBeWalkedOver(GameTestHelper helper) {
        RosharMap map = RosharMap.get();
        double north = map.northPoleZ();
        double south = map.southPoleZ();
        int c = map.circumference();
        helper.assertTrue(north < 0 && south > 0 && south - north > map.height() * map.blocksPerPixel() * 0.98,
                "the poles are not at the map's edges: " + north + " / " + south);
        helper.assertTrue(WorldWrap.overPole(100, 0, north, south, c) == null, "the middle of the world is sent over a pole");
        double[] n = WorldWrap.overPole(100, north - 40, north, south, c);
        helper.assertTrue(n != null && Math.abs(n[1] - (north + 40)) < 1e-6 && Math.abs(n[0] - (100 + c / 2.0)) < 1e-6,
                "40 blocks past the north pole doesn't come out 40 back, half a world round: " + java.util.Arrays.toString(n));
        double[] s = WorldWrap.overPole(100, south + 40, north, south, c);
        helper.assertTrue(s != null && Math.abs(s[1] - (south - 40)) < 1e-6, "the south pole doesn't send you back over it");
        // the ground on either side of the pole line is the same place: same biome at the pole's two meeting columns
        int z = (int) Math.ceil(north) + 1;
        int same = 0;
        for (int i = 0; i < 50; i++) {
            int x = (int) (map.seamX() + (long) i * 4057 % c);
            if (map.biomeIndexAt(x, z) == map.biomeIndexAt(x + c / 2, z)) {
                same++;
            }
        }
        helper.assertTrue(same >= 40, "the two sides of the north pole differ (" + same + " of 50 alike)");
    }

    /**
     * Shadesmar is flat (Aaron 2026-12-19): it doesn't repeat; past its edges the Expanses' band carries the edge's land
     * on without beads, then the dark plain between worlds goes on; nothing there crosses to Roshar.
     */
    private static void shadesmarIsFlatWithExpansesPastItsEdges(GameTestHelper helper) {
        ShadesmarMap sm = ShadesmarMap.get();
        int span = sm.span();
        double west = sm.westEdgeX();
        int differ = 0;
        for (int i = 0; i < 400; i++) {
            int x = (int) (west + (long) i * 331 % span);
            int z = (int) sm.blockZ(sm.height() * (0.05 + 0.9 * ((i * 0.618) % 1)));
            helper.assertTrue(sm.onPatch(x, z), "a column on the patch is off it: " + x + ", " + z);
            helper.assertTrue(!sm.onPatch(x + span, z) && !sm.onPatch(x - span, z), "Shadesmar repeats east or west");
            if (sm.biomeIndexAt(x, z) != sm.biomeIndexAt(x + span, z)) {
                differ++;
            }
        }
        helper.assertTrue(differ > 200, "Shadesmar's land repeats a span on (" + differ + " of 400 differ)");
        int bpp = RosharMap.get().blocksPerPixel();
        double z0 = sm.blockZ(sm.height() / 2.0);
        double zn = sm.blockZ(0);
        double zs = sm.blockZ(sm.height());
        int[][] beyond = {{(int) west - 200 * bpp, (int) z0}, {(int) (west + span) + 200 * bpp, (int) z0},
                {(int) (west + span / 2.0), (int) zn - 200 * bpp}, {(int) (west + span / 2.0), (int) zs + 200 * bpp}};
        for (int[] p : beyond) {
            ResourceLocation b = sm.entries().get(sm.biomeIndexAt(p[0], p[1])).biome();
            helper.assertTrue(b.equals(sm.beyondBiome()), "not the plain between worlds far past an edge: " + b);
            helper.assertTrue(sm.groundAt(p[0], p[1]) > RosharMap.get().seaLevel(), "the plain between worlds is under the beads");
            helper.assertTrue(sm.toRoshar(p[0], 70, p[1]) == null, "a place between worlds crosses to Roshar");
        }
        // just past the edges, the band: never beads
        for (int i = 0; i < 200; i++) {
            int z = (int) (zn + (zs - zn) * i / 200.0);
            for (int x : new int[] {(int) west - bpp, (int) (west + span) + bpp}) {
                helper.assertTrue(!sm.entries().get(sm.biomeIndexAt(x, z)).beads(), "beads past Shadesmar's edge at " + x + ", " + z);
            }
        }
    }

    @GameTest(template = "empty")
    public static void heightsCrossAndComeBack(GameTestHelper helper) {
        double sea = 63;
        double hv = ShadesmarMap.get().hv();
        for (double y = -20; y <= 440; y += 7) {
            double back = HeightMapping.toPhysical(HeightMapping.toShadesmar(y, sea, hv), sea, hv);
            helper.assertTrue(Math.abs(back - y) < 1e-6, "height " + y + " came back as " + back);
        }
        helper.assertTrue(HeightMapping.toShadesmar(sea + 10, sea, hv) - sea > 8, "low ground is squashed too much");
        helper.assertTrue(HeightMapping.toShadesmar(sea + 570, sea, hv) - sea < 85, "the highest peaks are not squashed");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void placesCrossTheRealmsAndComeBack(GameTestHelper helper) {
        RosharMap map = RosharMap.get();
        ShadesmarMap sm = ShadesmarMap.get();
        double worst = 0;
        int c = map.circumference();
        for (int i = 0; i < 200; i++) {
            // any copy of the looping world crosses to the same place
            double x = map.blockX((i * 37.7) % map.width()) + (i % 3 - 1) * (double) c;
            double z = map.blockZ(map.height() * (0.25 + 0.5 * ((i * 0.618) % 1)));
            double y = 40 + i % 200;
            var s = sm.toShadesmar(x, y, z);
            helper.assertTrue(sm.onPatch(s.x, s.z), "a Roshar place crossed off Shadesmar's patch: " + s);
            var p = sm.toRoshar(s.x, s.y, s.z);
            helper.assertTrue(p != null, "a Shadesmar place from Roshar doesn't cross back: " + s);
            double dx = Math.abs(p.x - x) % c;
            dx = Math.min(dx, c - dx);
            worst = Math.max(worst, Math.hypot(dx, p.z - z));
            helper.assertTrue(Math.abs(p.y - y) < 1e-6, "height " + y + " came back as " + p.y);
        }
        // there and back: within a tenth of a map pixel (a few blocks)
        helper.assertTrue(worst < 0.1 * map.blocksPerPixel(), "a place came back " + worst + " blocks away");
        helper.assertTrue(sm.span() < map.circumference() * 0.45,
                "Shadesmar is not much smaller across: " + sm.span() + " vs " + map.circumference());
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void emptyLandsShrinkMoreThanSettledOnes(GameTestHelper helper) {
        RosharMap map = RosharMap.get();
        ShadesmarMap sm = ShadesmarMap.get();
        // ten map pixels east from Kholinar, and ten east across the far ocean, measured in Shadesmar
        double kx = map.mapX(0), kz = map.mapZ(0);
        double settled = spanInShadesmar(sm, map, kx, kz);
        double ocean = spanInShadesmar(sm, map, (kx + map.width() / 2.0) % map.width(), kz);
        helper.assertTrue(settled > ocean * 3, "settled " + settled + " vs far ocean " + ocean);
        helper.succeed();
    }

    /** Blocks in Shadesmar across ten Roshar map pixels east from a map position (never across the cut there). */
    private static double spanInShadesmar(ShadesmarMap sm, RosharMap map, double mx, double mz) {
        var a = sm.toShadesmar(map.blockX(mx), 63, map.blockZ(mz));
        var b = sm.toShadesmar(map.blockX(mx) + 10 * map.blocksPerPixel(), 63, map.blockZ(mz));
        return Math.hypot(b.x - a.x, b.z - a.z);
    }

    /**
     * A realm's chunk generator: its level's when the level exists; the GameTest server skips datapack dimensions, so
     * otherwise the same generator is built from the loaded biomes and noise settings (as lotr's MiddleEarthTests).
     */
    private record Gen(ChunkGenerator generator, RandomState random, LevelHeightAccessor height) {
        int surface(int x, int z) {
            return generator.getBaseHeight(x, z, Heightmap.Types.WORLD_SURFACE_WG, height, random);
        }

        /** The open ground of a column: under an overhanging lip or a rock bridge, the floor below the air. */
        int floor(int x, int z) {
            int top = surface(x, z);
            net.minecraft.world.level.NoiseColumn col = generator.getBaseColumn(x, z, height, random);
            int y = top - 1;
            while (y > height.getMinBuildHeight() && !col.getBlock(y).isAir()) {
                y--;
            }
            if (y <= height.getMinBuildHeight()) {
                return top;
            }
            while (y > height.getMinBuildHeight() && col.getBlock(y).isAir()) {
                y--;
            }
            return y + 1;
        }

        BlockState at(int x, int y, int z) {
            return generator.getBaseColumn(x, z, height, random).getBlock(y);
        }
    }

    private static Gen gen(GameTestHelper helper, String realm) {
        MinecraftServer server = helper.getLevel().getServer();
        ServerLevel level = realm.equals("roshar") ? Realms.roshar(server) : Realms.shadesmar(server);
        if (level != null) {
            return new Gen(level.getChunkSource().getGenerator(), level.getChunkSource().randomState(), level);
        }
        RegistryAccess registries = server.registryAccess();
        Holder<NoiseGeneratorSettings> settings = registries.registryOrThrow(Registries.NOISE_SETTINGS)
                .getHolderOrThrow(ResourceKey.create(Registries.NOISE_SETTINGS, StormlightArchive.id(realm)));
        var biomes = registries.lookupOrThrow(Registries.BIOME);
        ChunkGenerator generator = new NoiseBasedChunkGenerator(realm.equals("roshar")
                ? new MapBiomes.Roshar(biomes) : new MapBiomes.Shadesmar(biomes), settings);
        RandomState random = RandomState.create(settings.value(), registries.lookupOrThrow(Registries.NOISE), 1173L);
        NoiseSettings noise = settings.value().noiseSettings();
        return new Gen(generator, random, LevelHeightAccessor.create(noise.minY(), noise.height()));
    }

    @GameTest(template = "empty", timeoutTicks = 1200)
    public static void rosharTerrainFollowsTheMap(GameTestHelper helper) {
        Gen roshar = gen(helper, "roshar");
        RosharMap map = RosharMap.get();
        int checked = 0;
        for (int i = 0; i < 40; i++) {
            int x = (int) (map.seamX() + (long) i * 6551 % map.circumference());
            int z = (i * 97 % 400 - 200) * map.blocksPerPixel();
            double expected = Math.max(Math.max(map.surfaceAt(x, z), map.seaLevel()),
                    com.porcupinestudios.stormlight.world.RosharRivers.get().fluidLevel(x, z));
            int top = roshar.surface(x, z);
            helper.assertTrue(Math.abs(top - expected) < 3, "ground at " + x + ", " + z + " is y " + top
                    + ", the map says " + expected);
            checked++;
        }
        helper.assertTrue(roshar.at(0, (int) map.surfaceAt(0, 0) - 2, 0).is(Blocks.STONE), "Kholinar is not rock");
        helper.assertTrue(checked == 40, "columns checked: " + checked);
        helper.succeed();
    }

    /**
     * Phase 2, rivers: in the real generator a river's reaches above sea level are still water at their level, at
     * least 3 deep, with air above, and a weir is rock to a block under the water above it (which pours over).
     */
    @GameTest(template = "empty", timeoutTicks = 1200)
    public static void riversAreStillDeepWater(GameTestHelper helper) {
        Gen roshar = gen(helper, "roshar");
        com.porcupinestudios.stormlight.world.RosharRivers rivers =
                com.porcupinestudios.stormlight.world.RosharRivers.get();
        int reaches = 0, weirs = 0;
        for (int r = 0; r < rivers.count() && (reaches < 12 || weirs < 6); r += 3) {
            double[] steps = rivers.weirs(r);
            int[] levels = rivers.reaches(r);
            for (int k = 0; k < steps.length; k++) {
                // the middle of the reach below weir k, and the middle of the weir
                double end = k + 1 < steps.length ? steps[k + 1] : rivers.length(r);
                double[] mid = rivers.at(r, (steps[k] + 16 + end) / 2);
                int level = levels[k + 1];
                int x = (int) Math.floor(mid[0]), z = (int) Math.floor(mid[1]);
                if (level > 63 && rivers.fluidLevel(x, z) == level) {
                    helper.assertTrue(roshar.at(x, level - 1, z).is(Blocks.WATER), "no water at the top of the reach at "
                            + x + ", " + (level - 1) + ", " + z);
                    helper.assertTrue(roshar.at(x, level - 3, z).is(Blocks.WATER), "reach under 3 deep at " + x + ", " + z);
                    helper.assertTrue(roshar.at(x, level, z).isAir(), "no air over the reach at " + x + ", " + level + ", " + z);
                    reaches++;
                }
                // the crest, under the water that pours over it
                double[] weir = rivers.at(r, steps[k] + 8);
                int wx = (int) Math.floor(weir[0]), wz = (int) Math.floor(weir[1]);
                BlockState crest = roshar.at(wx, levels[k] - 2, wz);
                helper.assertTrue(!crest.isAir() && !crest.is(Blocks.WATER),
                        "weir at " + wx + ", " + wz + " is not rock up to " + (levels[k] - 1) + ": " + crest);
                weirs++;
            }
        }
        helper.assertTrue(reaches >= 12 && weirs >= 6, "checked " + reaches + " reaches, " + weirs + " weirs");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 1200)
    public static void shadesmarHasBeadSeasOverRoshar(GameTestHelper helper) {
        Gen shadesmar = gen(helper, "shadesmar");
        ShadesmarMap sm = ShadesmarMap.get();
        // over the land round Kholinar (Kholinar itself is on a river, and rivers are obsidian causeways there)
        int x = 0, z = 0;
        search:
        for (int d = 1024; d <= 4096; d += 512) {
            for (int k = 0; k < 8; k++) {
                var s = sm.toShadesmar(Math.cos(k * Math.PI / 4) * d, 63, Math.sin(k * Math.PI / 4) * d);
                x = (int) s.x;
                z = (int) s.z;
                if (sm.entries().get(sm.biomeIndexAt(x, z)).beads()) {
                    break search;
                }
            }
        }
        helper.assertTrue(shadesmar.at(x, 62, z).is(SAContent.BEADS.get()),
                "no beads over the land round Kholinar: " + shadesmar.at(x, 62, z));
        helper.assertTrue(shadesmar.surface(x, z) <= 64, "the beads over Kholinar's land are not at the bead line");
        // over the far ocean: obsidian ground above the bead line
        var o = sm.toShadesmar(RosharMap.get().circumference() / 2.0, 63, 0);
        int ox = (int) o.x;
        int oz = (int) o.z;
        helper.assertTrue(shadesmar.at(ox, 64, oz).is(Blocks.OBSIDIAN), "no obsidian over the far ocean: "
                + shadesmar.at(ox, 64, oz));
        BeadTests.check(helper); // here, not tests of their own: see theWorldRepeatsOnceRound
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 1200)
    public static void shatteredPlainsAreChasmsBetweenPlateaus(GameTestHelper helper) {
        Gen roshar = gen(helper, "roshar");
        RosharMap map = RosharMap.get();
        ShatteredPlains plains = ShatteredPlains.current();
        int found = 0;
        java.util.Set<ResourceLocation> plateauBiomes = new java.util.HashSet<>();
        for (int ray = 0; ray < 24 && found < 6; ray++) {
            double a = ray * 2 * Math.PI / 24 + 0.13;
            Double chasmX = null, chasmZ = null;
            for (double r = plains.radius() * 0.2; r < plains.radius() * 0.75; r += 2) {
                double x = plains.centerX() + Math.cos(a) * r;
                double z = plains.centerZ() + Math.sin(a) * r;
                ShatteredPlains.Sample s = plains.sample(x, z);
                if (chasmX == null && s.inChasm() && s.t() < 0.4) {
                    chasmX = x;
                    chasmZ = z;
                } else if (chasmX != null && s.t() > 2.5) {
                    int floor = roshar.floor((int) Math.floor(chasmX), (int) Math.floor(chasmZ));
                    int top = roshar.surface((int) Math.floor(x), (int) Math.floor(z));
                    helper.assertTrue(top - floor > 25, "a chasm only " + (top - floor) + " deep at " + chasmX + ", "
                            + chasmZ);
                    ResourceLocation chasmBiome = map.biomeAt((int) Math.floor(chasmX), (int) Math.floor(chasmZ));
                    helper.assertTrue(chasmBiome.equals(plains.chasmBiome()), "chasm floor is " + chasmBiome);
                    plateauBiomes.add(map.biomeAt((int) Math.floor(x), (int) Math.floor(z)));
                    found++;
                    break;
                }
            }
        }
        helper.assertTrue(found >= 6, "chasms found along the rays: " + found);
        // and across the plains every plateau kind turns up
        for (int i = 0; i < 4000; i++) {
            double a = i * 2.399963;
            double r = plains.radius() * 0.75 * Math.sqrt((i + 0.5) / 4000.0);
            plateauBiomes.add(map.biomeAt((int) (plains.centerX() + Math.cos(a) * r),
                    (int) (plains.centerZ() + Math.sin(a) * r)));
        }
        for (ResourceLocation kind : plains.kinds()) {
            helper.assertTrue(plateauBiomes.contains(kind), "no plateau of kind " + kind);
        }
        helper.assertTrue(map.biomeAt((int) plains.centerX(), (int) plains.centerZ()).equals(plains.coreBiome()),
                "Narak's plateau is not the Stormseat");
        helper.succeed();
    }

    /**
     * Aaron, 2026-12-08: no floating islands on the Shattered Plains. In a real generator's rock round slot canyons
     * (with their bridges, sway and strata), every solid block joins the ground through block faces; rock that reaches
     * the side of the window counts as held, since it may be held outside it.
     */
    @GameTest(template = "empty", timeoutTicks = 2400)
    public static void noRockFloatsOnTheShatteredPlains(GameTestHelper helper) {
        Gen roshar = gen(helper, "roshar");
        RosharMap map = RosharMap.get();
        ShatteredPlains plains = ShatteredPlains.current();
        int size = 40, windows = 0, solid = 0;
        for (int ray = 0; ray < 64 && windows < 4; ray++) {
            double a = ray * 2.399963;
            double r = plains.radius() * (0.3 + 0.4 * ((ray * 0.618) % 1));
            double x = plains.centerX() + Math.cos(a) * r, z = plains.centerZ() + Math.sin(a) * r;
            ShatteredPlains.Sample s = plains.sample(x, z);
            if (!s.slot() || s.t() > 0.3) {
                continue;
            }
            windows++;
            int ox = (int) Math.floor(x) - size / 2, oz = (int) Math.floor(z) - size / 2;
            double base = map.baseSurfaceAt(x, z);
            int y0 = (int) (base - plains.maxDepth()) - 10, y1 = (int) (base + plains.maxRise()) + 10;
            int height = y1 - y0;
            boolean[] rock = new boolean[size * size * height];
            for (int k = 0; k < size; k++) {
                for (int i = 0; i < size; i++) {
                    net.minecraft.world.level.NoiseColumn col = roshar.generator().getBaseColumn(ox + i, oz + k,
                            roshar.height(), roshar.random());
                    for (int j = 0; j < height; j++) {
                        BlockState b = col.getBlock(y0 + j);
                        boolean r0 = !b.isAir() && b.getFluidState().isEmpty();
                        rock[(j * size + k) * size + i] = r0;
                        solid += r0 ? 1 : 0;
                    }
                }
            }
            boolean[] held = com.porcupinestudios.stormlight.world.LooseRock.holdUp(rock, size, height);
            for (int idx = 0; idx < rock.length; idx++) {
                if (rock[idx] && !held[idx]) {
                    int i = idx % size, k = (idx / size) % size, j = idx / (size * size);
                    helper.fail("rock floats at " + (ox + i) + " " + (y0 + j) + " " + (oz + k));
                    return;
                }
            }
        }
        helper.assertTrue(windows >= 4, "slot canyons found: " + windows);
        helper.assertTrue(solid > 0, "no rock read");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void cremStacksAndRockbudsNeedRock(GameTestHelper helper) {
        BlockPos floor = new BlockPos(1, 1, 1);
        helper.setBlock(floor, Blocks.STONE);
        helper.setBlock(floor.above(), SAContent.ROCKBUD.get());
        helper.setBlock(new BlockPos(3, 1, 1), Blocks.STONE);
        helper.setBlock(new BlockPos(3, 2, 1), SAContent.CREM_LAYER.get().defaultBlockState().setValue(SnowLayerBlock.LAYERS, 8));
        helper.assertBlockPresent(SAContent.ROCKBUD.get(), floor.above());
        helper.destroyBlock(floor);
        helper.runAfterDelay(2, () -> {
            helper.assertBlockNotPresent(SAContent.ROCKBUD.get(), floor.above());
            helper.assertBlockProperty(new BlockPos(3, 2, 1), SnowLayerBlock.LAYERS, 8);
            helper.succeed();
        });
    }

    /** Stonegrass and vinebuds root on crem as on rock, and a vinebud stands two blocks tall. */
    @GameTest(template = "empty")
    public static void stonegrassAndVinebudsGrowOnCrem(GameTestHelper helper) {
        BlockPos crem = new BlockPos(1, 1, 1), rock = new BlockPos(3, 1, 1);
        helper.setBlock(crem, SAContent.HARDENED_CREM.get());
        helper.setBlock(rock, Blocks.STONE);
        helper.assertTrue(SAContent.STONEGRASS.get().defaultBlockState().canSurvive(helper.getLevel(),
                helper.absolutePos(crem.above())), "stonegrass should grow on hardened crem");
        net.minecraft.world.level.block.state.BlockState vine = SAContent.VINEBUD.get().defaultBlockState();
        helper.assertTrue(vine.canSurvive(helper.getLevel(), helper.absolutePos(rock.above())), "vinebuds should grow on rock");
        net.minecraft.world.level.block.DoublePlantBlock.placeAt(helper.getLevel(), vine, helper.absolutePos(crem.above()), 3);
        helper.assertBlockPresent(SAContent.VINEBUD.get(), crem.above());
        helper.assertBlockPresent(SAContent.VINEBUD.get(), crem.above(2));
        helper.assertFalse(SAContent.STONEGRASS.get().defaultBlockState().canSurvive(helper.getLevel(),
                helper.absolutePos(new BlockPos(5, 2, 1))), "stonegrass needs ground below it");
        helper.succeed();
    }

    /**
     * Shalebark places like a sea pickle (Aaron 2026-12-09): clicking a rock side hangs a shelf pointing out of it,
     * clicking the top sets a low clump, clicking the same shalebark again adds shelves up to four, never under a
     * ceiling; shelves side by side on one wall join; it drops when its rock goes, and drops one item per shelf.
     */
    @GameTest(template = "empty")
    public static void shalebarkStacksLikeSeaPickles(GameTestHelper helper) {
        var block = SAContent.SHALEBARK_CRUSTS.get(0).get();
        var item = new net.minecraft.world.item.ItemStack(block.asItem(), 8);
        var player = helper.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        BlockPos rock = new BlockPos(2, 2, 2);
        helper.setBlock(rock, Blocks.STONE);
        java.util.function.BiFunction<BlockPos, net.minecraft.core.Direction, net.minecraft.world.InteractionResult> click =
                (on, face) -> {
                    BlockPos abs = helper.absolutePos(on);
                    var hit = new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(abs)
                            .relative(face, 0.5), face, abs, false);
                    player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, item);
                    return item.useOn(new net.minecraft.world.item.context.UseOnContext(player,
                            net.minecraft.world.InteractionHand.MAIN_HAND, hit));
                };
        var F = com.porcupinestudios.stormlight.block.ShalebarkCrustBlock.FACING;
        var N = com.porcupinestudios.stormlight.block.ShalebarkCrustBlock.SHELVES;
        // on the north side of the rock: a shelf pointing north
        click.apply(rock, net.minecraft.core.Direction.NORTH);
        BlockPos wall = rock.north();
        helper.assertBlockProperty(wall, F, net.minecraft.core.Direction.NORTH);
        helper.assertBlockProperty(wall, N, 1);
        // clicking it again adds shelves, up to four
        for (int i = 0; i < 4; i++) {
            click.apply(wall, net.minecraft.core.Direction.NORTH);
        }
        helper.assertBlockProperty(wall, N, 4);
        helper.assertBlockProperty(wall, F, net.minecraft.core.Direction.NORTH);
        // a second shelf beside it on the same wall joins it: left is east of a north-facing shelf
        BlockPos rock2 = rock.east();
        helper.setBlock(rock2, Blocks.STONE);
        click.apply(rock2, net.minecraft.core.Direction.NORTH);
        // ... counting shelves, as with sea pickles: the four-shelf block sees one to join, the new one sees four
        helper.assertBlockProperty(wall, com.porcupinestudios.stormlight.block.ShalebarkCrustBlock.LEFT, 1);
        helper.assertBlockProperty(rock2.north(), com.porcupinestudios.stormlight.block.ShalebarkCrustBlock.RIGHT, 4);
        helper.assertBlockProperty(rock2.north(), com.porcupinestudios.stormlight.block.ShalebarkCrustBlock.LEFT, 0);
        click.apply(rock2.north(), net.minecraft.core.Direction.NORTH);
        helper.assertBlockProperty(wall, com.porcupinestudios.stormlight.block.ShalebarkCrustBlock.LEFT, 2);
        // on top: a low clump
        click.apply(rock, net.minecraft.core.Direction.UP);
        helper.assertBlockProperty(rock.above(), F, net.minecraft.core.Direction.UP);
        // under the rock: nothing
        click.apply(rock, net.minecraft.core.Direction.DOWN);
        helper.assertBlockNotPresent(block, rock.below());
        // four shelves drop four
        var drops = net.minecraft.world.level.block.Block.getDrops(helper.getBlockState(wall), helper.getLevel(),
                helper.absolutePos(wall), null);
        helper.assertTrue(drops.size() == 1 && drops.get(0).getCount() == 4, "four shelves dropped " + drops);
        // the rock goes, and so does all the shalebark on it
        helper.setBlock(rock, Blocks.AIR);
        helper.assertBlockNotPresent(block, wall);
        helper.assertBlockProperty(rock2.north(), com.porcupinestudios.stormlight.block.ShalebarkCrustBlock.RIGHT, 0);
        helper.assertBlockNotPresent(block, rock.above());
        helper.succeed();
    }

    /**
     * The map: what the server sends goes over the wire and back unchanged (the Shattered Plains overlay too, and only
     * once per world), and the map's teleport refuses a player who isn't on Roshar or in Shadesmar.
     */
    private static com.porcupinestudios.ringbearer.api.provider.MapProvider fakeMap(String name,
            com.porcupinestudios.ringbearer.api.provider.MapProvider.Fit fit) {
        return new com.porcupinestudios.ringbearer.api.provider.MapProvider() {
            @Override
            public ResourceLocation id() {
                return StormlightArchive.id("test_" + name);
            }

            @Override
            public Fit fit(net.minecraft.server.level.ServerPlayer player) {
                return fit;
            }

            @Override
            public void open(net.minecraft.server.level.ServerPlayer player) {
            }
        };
    }

    /**
     * The ink map's server rules (API map/MapRules): the configured fog, operators' full view, and a gated layer
     * hidden from one player only (the hook for a map earned later, a stormwarden's forecasts), sent intact.
     */
    @GameTest(template = "empty")
    public static void inkMapRulesFollowTheConfigAndGates(GameTestHelper helper) {
        net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
        ResourceLocation forecast = StormlightArchive.id("test_forecast");
        ResourceLocation open = StormlightArchive.id("test_open_layer");
        java.util.UUID who = player.getUUID();
        com.porcupinestudios.ringbearer.api.map.MapAccess.gate(forecast);
        com.porcupinestudios.ringbearer.api.map.MapAccess.rule((p, layer) -> layer.equals(forecast)
                ? java.util.Optional.of(!p.getUUID().equals(who)) : java.util.Optional.empty());
        com.porcupinestudios.ringbearer.api.map.MapRules rules = com.porcupinestudios.ringbearer.api.map.MapRules.of(player);
        helper.assertTrue(rules.fog() == com.porcupinestudios.ringbearer.api.ApiConfig.MAP_FOG.get(), "fog " + rules.fog());
        helper.assertTrue(rules.seeAll() == (player.hasPermissions(2)
                && com.porcupinestudios.ringbearer.api.ApiConfig.MAP_OP_FULL.get()), "see all " + rules.seeAll());
        helper.assertFalse(rules.shows(forecast), "the gated layer is hidden from this player");
        helper.assertTrue(rules.shows(open), "a layer nobody gates shows");
        helper.assertTrue(rules.shows(com.porcupinestudios.ringbearer.api.map.MapAccess.MAP), "the map itself shows");
        io.netty.buffer.ByteBuf buf = io.netty.buffer.Unpooled.buffer();
        com.porcupinestudios.ringbearer.api.map.MapRules.CODEC.encode(buf, rules);
        helper.assertTrue(com.porcupinestudios.ringbearer.api.map.MapRules.CODEC.decode(buf).equals(rules),
                "rules survive the trip to the client");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void mapDataTravelsAndTeleportNeedsRoshar(GameTestHelper helper) {
        net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
        helper.succeedWhen(() -> {
            com.porcupinestudios.stormlight.world.PlainsOverlay overlay =
                    com.porcupinestudios.stormlight.world.PlainsOverlay.current();
            helper.assertTrue(overlay != null, "the plains overlay is still being worked out");
            com.porcupinestudios.stormlight.net.MapNet.MapData data =
                    com.porcupinestudios.stormlight.net.MapNet.data(player, 0);
            helper.assertTrue(data.plains().codes().length == overlay.codes().length, "overlay not sent: " + data.plains().codes().length + " of " + overlay.codes().length + ", hash " + overlay.seedHash() + "/" + data.plains().seedHash());
            io.netty.buffer.ByteBuf buf = io.netty.buffer.Unpooled.buffer();
            com.porcupinestudios.stormlight.net.MapNet.MapData.CODEC.encode(buf, data);
            helper.assertTrue(buf.readableBytes() < 1 << 20, "map packet is " + buf.readableBytes() + " bytes");
            com.porcupinestudios.stormlight.net.MapNet.MapData back =
                    com.porcupinestudios.stormlight.net.MapNet.MapData.CODEC.decode(buf);
            helper.assertTrue(java.util.Arrays.equals(back.plains().codes(), data.plains().codes())
                    && back.plains().kinds().equals(data.plains().kinds())
                    && back.plains().originX() == data.plains().originX() && back.realm() == data.realm(),
                    "map data changed on the way");
            com.porcupinestudios.stormlight.net.MapNet.MapData again =
                    com.porcupinestudios.stormlight.net.MapNet.data(player, overlay.seedHash());
            helper.assertTrue(!again.plains().hasCodes(), "overlay sent again to a client that has it");
            helper.assertTrue(data.realm() == com.porcupinestudios.stormlight.net.MapNet.REALM_NONE,
                    "the test level is not Roshar");
            // the shared map key: this mod's map is registered, and it doesn't claim a level that isn't Roshar
            helper.assertTrue(com.porcupinestudios.ringbearer.api.provider.Providers.maps()
                    .contains(com.porcupinestudios.stormlight.net.MapNet.PROVIDER), "Roshar's map not registered");
            helper.assertTrue(com.porcupinestudios.ringbearer.api.provider.Providers.mapFor(player)
                    .filter(m -> m == com.porcupinestudios.stormlight.net.MapNet.PROVIDER).isEmpty(),
                    "Roshar's map opens outside Roshar");
            // the choice: a map that fits here beats one that opens anywhere, whatever the order; none fits, none opens
            var anywhere = fakeMap("anywhere", com.porcupinestudios.ringbearer.api.provider.MapProvider.Fit.ANYWHERE);
            var here = fakeMap("here", com.porcupinestudios.ringbearer.api.provider.MapProvider.Fit.HERE);
            var none = fakeMap("none", com.porcupinestudios.ringbearer.api.provider.MapProvider.Fit.NONE);
            helper.assertTrue(com.porcupinestudios.ringbearer.api.provider.Providers.mapFor(
                    java.util.List.of(anywhere, none, here), player).orElse(null) == here, "HERE should win");
            helper.assertTrue(com.porcupinestudios.ringbearer.api.provider.Providers.mapFor(
                    java.util.List.of(none, anywhere), player).orElse(null) == anywhere, "ANYWHERE is the fallback");
            helper.assertTrue(com.porcupinestudios.ringbearer.api.provider.Providers.mapFor(
                    java.util.List.of(none), player).isEmpty(), "no map should open");
            BlockPos before = player.blockPosition();
            helper.assertTrue(!com.porcupinestudios.stormlight.net.MapNet.teleport(player, 1000, 1000)
                    && player.blockPosition().equals(before), "teleported from outside Roshar");
        });
    }

    /**
     * The chull: it spawns with its stats (from {@code creature/chull.json}), eats and breeds on its food tag
     * (rockbuds), makes a calf, and clacks without trouble; it may spawn on bare rock in daylight.
     */
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void chullSpawnsWithItsStatsAndBreedsOnRockbuds(GameTestHelper helper) {
        com.porcupinestudios.stormlight.entity.Chull chull =
                helper.spawn(com.porcupinestudios.stormlight.entity.SAEntities.CHULL.get(), new BlockPos(1, 2, 1));
        helper.assertTrue(chull.getMaxHealth() == 40f, "chull health " + chull.getMaxHealth());
        helper.assertTrue(chull.getArmorValue() == 8, "chull armour " + chull.getArmorValue());
        helper.assertTrue(chull.isFood(new net.minecraft.world.item.ItemStack(SAContent.ROCKBUD.get())),
                "chulls should eat rockbuds");
        helper.assertTrue(!chull.isFood(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.WHEAT)),
                "chulls don't eat wheat");
        helper.assertTrue(chull.getBreedOffspring(helper.getLevel(), chull) != null, "no calf");
        chull.clack();
        helper.succeedWhen(() -> helper.assertTrue(chull.isAlive(), "the chull died"));
    }

    /**
     * Cremlings: small and frail, ambient (their own cap), climb what they walk into, and spawn by Purelake's water but
     * not in Shinovar, where no crem falls.
     */
    @GameTest(template = "empty", timeoutTicks = 60)
    public static void cremlingsAreSmallAmbientClimbers(GameTestHelper helper) {
        var cremling = helper.spawn(com.porcupinestudios.stormlight.entity.SAEntities.CREMLING.get(), new BlockPos(2, 2, 2));
        helper.assertTrue(cremling.getMaxHealth() == 2f, "cremling health " + cremling.getMaxHealth());
        helper.assertTrue(cremling.getType().getCategory() == net.minecraft.world.entity.MobCategory.AMBIENT,
                "cremlings should be ambient");
        cremling.horizontalCollision = true;
        helper.assertTrue(cremling.onClimbable(), "a cremling against a wall should climb it");
        var biomes = helper.getLevel().registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.BIOME);
        java.util.function.Function<String, Boolean> spawnsIn = b -> biomes.get(StormlightArchive.id(b)).getMobSettings()
                .getMobs(net.minecraft.world.entity.MobCategory.AMBIENT).unwrap().stream()
                .anyMatch(d -> d.type == com.porcupinestudios.stormlight.entity.SAEntities.CREMLING.get());
        helper.assertTrue(spawnsIn.apply("purelake"), "cremlings should spawn in the Purelake");
        helper.assertTrue(!spawnsIn.apply("shinovar"), "no cremlings in Shinovar");
        helper.succeed();
    }

    /**
     * Lurgs: rain dissolves a cocoon and the lurg comes out; a lurg spins a new cocoon on the rock beside it (its west,
     * lee, face first) and goes into it.
     */
    @GameTest(template = "empty", timeoutTicks = 40)
    public static void lurgsLeaveAndSpinCocoons(GameTestHelper helper) {
        BlockPos rock = new BlockPos(6, 2, 6), at = rock.west();
        helper.setBlock(rock, net.minecraft.world.level.block.Blocks.STONE);
        helper.setBlock(at, SAContent.LURG_COCOON.get().defaultBlockState()
                .setValue(net.minecraft.world.level.block.MultifaceBlock.getFaceProperty(net.minecraft.core.Direction.EAST), true));
        com.porcupinestudios.stormlight.block.LurgCocoonBlock.dissolve(helper.getLevel(), helper.absolutePos(at));
        helper.assertBlockNotPresent(SAContent.LURG_COCOON.get(), at);
        var lurgs = helper.getEntities(com.porcupinestudios.stormlight.entity.SAEntities.LURG.get());
        helper.assertTrue(lurgs.size() == 1, "one lurg should come out, got " + lurgs.size());
        var lurg = lurgs.get(0);
        helper.assertTrue(lurg.trySpin(), "the lurg found no rock to spin on");
        helper.assertTrue(lurg.isRemoved(), "the lurg should be inside its cocoon");
        var state = helper.getBlockState(at);
        helper.assertTrue(state.is(SAContent.LURG_COCOON.get()) && state.getValue(
                net.minecraft.world.level.block.MultifaceBlock.getFaceProperty(net.minecraft.core.Direction.EAST)),
                "a new cocoon should cling to the rock's west face, got " + state);
        helper.succeed();
    }

    /**
     * Marat's grain cycle (canon): a disc creature walks to Marat grain and eats it, then leaves a polyp where it stands;
     * the polyp creeps west. The floor is walled round two blocks high: open, a wander could take the disc over the
     * edge onto the ground two blocks down, out of its search for the grain, and it can't climb back.
     */
    @GameTest(template = "empty", timeoutTicks = 600)
    public static void maratDiscsEatGrainAndPolypsCreepWest(GameTestHelper helper) {
        for (int x = 0; x < 8; x++) {
            for (int z = 0; z < 8; z++) {
                helper.setBlock(new BlockPos(x, 1, z), net.minecraft.world.level.block.Blocks.STONE);
                if (x == 0 || x == 7 || z == 0 || z == 7) {
                    helper.setBlock(new BlockPos(x, 2, z), net.minecraft.world.level.block.Blocks.STONE);
                    helper.setBlock(new BlockPos(x, 3, z), net.minecraft.world.level.block.Blocks.STONE);
                }
            }
        }
        BlockPos grain = new BlockPos(5, 2, 4);
        helper.setBlock(grain, SAContent.MARAT_GRAIN.get());
        var disc = helper.spawn(com.porcupinestudios.stormlight.entity.SAEntities.MARAT_DISC.get(), new BlockPos(2, 2, 4));
        helper.succeedWhen(() -> {
            helper.assertBlockNotPresent(SAContent.MARAT_GRAIN.get(), grain);
            helper.assertTrue(disc.digesting(), "the disc should be digesting the grain it ate");
            helper.assertTrue(disc.leaveSeed(), "the disc found no room to leave a seed");
            BlockPos at = disc.blockPosition();
            var level = helper.getLevel();
            BlockPos polyp = null;
            for (BlockPos p : BlockPos.betweenClosed(at.offset(-1, 0, -1), at.offset(1, 0, 1))) {
                if (level.getBlockState(p).is(SAContent.MARAT_POLYP.get())) {
                    polyp = p.immutable();
                }
            }
            helper.assertTrue(polyp != null, "a polyp should be left by the disc");
            disc.discard();
            boolean moved = com.porcupinestudios.stormlight.block.MaratPolypBlock.creep(level.getBlockState(polyp), level,
                    polyp, net.minecraft.util.RandomSource.create(3), net.minecraft.core.Direction.WEST);
            helper.assertTrue(moved, "the polyp should creep");
            helper.assertTrue(!level.getBlockState(polyp).is(SAContent.MARAT_POLYP.get()), "the polyp should have left its place");
            boolean west = false;
            for (BlockPos p : BlockPos.betweenClosed(polyp.offset(-2, -1, -1), polyp.offset(-1, 1, 1))) {
                west |= level.getBlockState(p).is(SAContent.MARAT_POLYP.get());
            }
            helper.assertTrue(west, "the polyp should be west of where it was");
        });
    }

    /**
     * Growth: a chull at the end of its first stage molts into a juvenile (bigger, a shed shell left behind, soft for a
     * while); one at its potential never grows; no help makes growth faster than the cap; wild stages never exceed the
     * potential and elders are rare; an elder drops a small gemheart (chulls never carry bigger)s and the young drop none.
     */
    @GameTest(template = "empty", timeoutTicks = 400)
    public static void chullsMoltThroughStagesUpToTheirPotential(GameTestHelper helper) {
        var g = com.porcupinestudios.stormlight.entity.Chull.growth();
        helper.assertTrue(g.stages.size() == 6, "six stages, not " + g.stages.size());
        for (int s = 1; s < 5; s++) {
            helper.assertTrue(g.stage(s + 1).ticks() == 0 || g.stage(s + 1).ticks() >= 2 * g.stage(s).ticks(),
                    "each stage should take at least twice the last");
        }
        helper.assertTrue(g.speed(true, 0) <= g.cap && g.speed(true, 0) > 1, "food speeds growth, within the cap");
        helper.assertTrue(g.speed(false, g.crowdCount) < 1, "crowding slows growth");
        var random = net.minecraft.util.RandomSource.create(7);
        int elders = 0;
        for (int i = 0; i < 20000; i++) {
            int pot = g.rollPotential(false, random);
            int stage = g.rollWildStage(pot, false, random);
            helper.assertTrue(stage <= pot, "wild stage " + stage + " over potential " + pot);
            elders += stage == g.maxStage() ? 1 : 0;
        }
        helper.assertTrue(elders < 40, "wild elders should be rare: " + elders + " in 20000");

        var larva = bigChull(helper, 1, new BlockPos(3, 2, 3));
        larva.setGrowth(1, 6, 0.995);
        var adult = helper.spawn(com.porcupinestudios.stormlight.entity.SAEntities.CHULL.get(), new BlockPos(11, 2, 3));
        adult.setGrowth(4, 4, 0.999);
        var calf = adult.getBreedOffspring(helper.getLevel(), adult);
        helper.assertTrue(calf != null && ((com.porcupinestudios.stormlight.entity.Chull) calf).stage() == 1
                && !calf.isBaby(), "a calf hatches at stage 1");
        helper.assertTrue(!larva.canFallInLove(), "larvae don't breed");
        var elder = helper.spawn(com.porcupinestudios.stormlight.entity.SAEntities.CHULL.get(), new BlockPos(5, 2, 11));
        elder.setGrowth(6, 6, 0);
        helper.assertTrue(elder.large() && !larva.large(), "elders use the rig, larvae don't");
        helper.runAfterDelay(20, elder::kill);
        helper.succeedWhen(() -> {
            helper.assertTrue(larva.stage() == 2, "the larva hasn't molted: stage " + larva.stage()
                    + (larva.molting() ? " (molting)" : ""));
            helper.assertTrue(Math.abs(larva.getBbHeight() - g.stage(2).height()) < 0.05,
                    "juvenile height " + larva.getBbHeight());
            helper.assertTrue(larva.softShelled(), "freshly molted chulls are soft");
            helper.assertItemEntityPresent(com.porcupinestudios.stormlight.entity.SAEntities.CHULL_MOLT.get(),
                    new BlockPos(3, 2, 3), 4);
            helper.assertItemEntityPresent(com.porcupinestudios.stormlight.entity.SAEntities.SMALL_GEMHEART.get(),
                    new BlockPos(5, 2, 11), 5);
            helper.assertTrue(adult.stage() == 4 && !adult.molting(), "the adult grew past its potential");
        });
    }

    /** A chull of the given size standing on a stone floor across the test area, at a relative position. */
    private static com.porcupinestudios.stormlight.entity.Chull bigChull(GameTestHelper helper, double scale, BlockPos at) {
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                helper.setBlock(new BlockPos(x, 1, z), net.minecraft.world.level.block.Blocks.STONE);
            }
        }
        com.porcupinestudios.stormlight.entity.Chull chull =
                helper.spawn(com.porcupinestudios.stormlight.entity.SAEntities.CHULL.get(), at);
        chull.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.SCALE).setBaseValue(scale);
        chull.refreshDimensions();
        return chull;
    }

    /**
     * A big chull (2.1 blocks tall, so on the rig and the large navigation) crosses a field of boulders and a hedge of
     * leaves to a spot on the far side: it steps over the boulders (its step grows with it) and crushes the leaves on
     * its way (mobGriefing), and its rig is in use. A small chull stays on vanilla's navigation.
     */
    @GameTest(template = "empty", timeoutTicks = 900)
    public static void bigChullCrossesBouldersAndCrushesAHedge(GameTestHelper helper) {
        com.porcupinestudios.stormlight.entity.Chull chull = bigChull(helper, 1.3, new BlockPos(3, 2, 2));
        for (int[] b : new int[][] {{6, 4}, {9, 5}, {4, 6}, {11, 3}, {7, 11}, {12, 12}, {3, 12}}) {
            helper.setBlock(new BlockPos(b[0], 2, b[1]), net.minecraft.world.level.block.Blocks.COBBLESTONE);
        }
        for (int x = 0; x < 16; x++) {
            for (int y = 2; y <= 3; y++) {
                helper.setBlock(new BlockPos(x, y, 8), net.minecraft.world.level.block.Blocks.OAK_LEAVES
                        .defaultBlockState().setValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT, true));
            }
        }
        BlockPos target = helper.absolutePos(new BlockPos(12, 2, 13));
        helper.assertTrue(chull.large(), "a 2.1-block chull should count as large: " + chull.standingHeight());
        com.porcupinestudios.stormlight.entity.Chull small = helper.spawn(
                com.porcupinestudios.stormlight.entity.SAEntities.CHULL.get(), new BlockPos(13, 2, 2));
        helper.assertTrue(!small.large(), "a small chull shouldn't be on the rig");
        helper.onEachTick(() -> {
            if (chull.getNavigation().isDone()) {
                chull.getNavigation().moveTo(target.getX() + 0.5, target.getY(), target.getZ() + 0.5, 1.2);
            }
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(chull.rig().skeleton() != null, "the big chull has no rig");
            int leaves = 0;
            for (int x = 0; x < 16; x++) {
                leaves += helper.getBlockState(new BlockPos(x, 2, 8)).is(net.minecraft.tags.BlockTags.LEAVES) ? 1 : 0;
            }
            helper.assertTrue(leaves < 16, "it hasn't crushed any of the hedge");
            double d = chull.position().distanceTo(net.minecraft.world.phys.Vec3.atBottomCenterOf(target));
            helper.assertTrue(d < 2.5, "still " + String.format("%.1f", d) + " blocks from the far side");
        });
    }

    /** Paths for a big chull across the test area stay cheap: 100 of them within 2 seconds. */
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void bigChullPathsStayCheap(GameTestHelper helper) {
        com.porcupinestudios.stormlight.entity.Chull chull = bigChull(helper, 1.6, new BlockPos(2, 2, 2));
        for (int x = 3; x < 14; x += 3) {
            for (int z = 3; z < 14; z += 4) {
                helper.setBlock(new BlockPos(x, 2, z), net.minecraft.world.level.block.Blocks.COBBLESTONE);
            }
        }
        BlockPos target = helper.absolutePos(new BlockPos(13, 2, 13));
        helper.runAfterDelay(10, () -> { // once it stands on the floor (a mob in the air can't path)
            long start = System.nanoTime();
            int found = 0;
            for (int i = 0; i < 100; i++) {
                found += chull.getNavigation().createPath(target, 0) != null ? 1 : 0;
            }
            long ms = (System.nanoTime() - start) / 1_000_000;
            helper.assertTrue(found == 100, "only " + found + " of 100 paths found");
            helper.assertTrue(ms < 2000, "100 paths took " + ms + " ms");
            helper.succeed();
        });
    }
}
