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
 * is at world 0, 0 in Alethkar; Roshar and Shadesmar repeat exactly once round, and players crossing the seam are
 * moved round; heights and positions cross between the realms and back; Shadesmar shrinks the empty lands more than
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
        ResourceLocation origin = map.parentOf(map.biomeAt(0, 0));
        helper.assertTrue(origin.getPath().equals("alethkar"), "world 0, 0 is " + origin);
        helper.assertTrue(map.groundAt(0, 0) > map.seaLevel(), "Kholinar is under the sea: " + map.groundAt(0, 0));
        helper.succeed();
    }

    /** Variants only stand inside their painted parent, every one of Alethkar's shows round Kholinar, and they come in
     *  patches (neighbours 16 blocks apart mostly agree), not speckles. */
    @GameTest(template = "empty")
    public static void biomeVariantsMakePatchesInsideTheirParent(GameTestHelper helper) {
        RosharMap map = RosharMap.get();
        java.util.Set<String> seen = new java.util.HashSet<>();
        int same = 0, pairs = 0;
        for (int x = -12000; x <= 12000; x += 96) {
            for (int z = -12000; z <= 12000; z += 96) {
                ResourceLocation b = map.biomeAt(x, z);
                ResourceLocation painted = map.entries().get(map.mapBiomeIndexAt(x, z)).biome();
                if (!map.paintedPlains(x, z)) {
                    helper.assertTrue(map.parentOf(b).equals(painted), b + " at " + x + ", " + z + " inside " + painted);
                }
                if (painted.getPath().equals("alethkar")) {
                    seen.add(b.getPath());
                    pairs++;
                    if (map.biomeAt(x + 16, z).equals(b)) {
                        same++;
                    }
                }
            }
        }
        for (String v : new String[] {"alethkar", "alethkar_farmland", "alethkar_stonegrass_downs", "alethkar_markel_groves"}) {
            helper.assertTrue(seen.contains(v), v + " never shows within 12000 blocks of Kholinar: " + seen);
        }
        helper.assertTrue(same > pairs * 0.9, "variants speckle: " + same + " of " + pairs + " neighbours agree");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void theWorldRepeatsOnceRound(GameTestHelper helper) {
        RosharMap map = RosharMap.get();
        ShadesmarMap sm = ShadesmarMap.get();
        int c = map.circumference();
        int cs = sm.circumference();
        for (int i = 0; i < 400; i++) {
            int x = (int) (map.seamX() + (long) i * 977 % c);
            int z = (i * 613 % 2000 - 1000) * map.blocksPerPixel() / 4;
            helper.assertTrue(map.biomeIndexAt(x, z) == map.biomeIndexAt(x + c, z), "biome differs a circumference on");
            helper.assertTrue(Math.abs(map.surfaceAt(x, z) - map.surfaceAt(x + c, z)) < 1e-3,
                    "Roshar's ground differs a circumference on at " + x + ", " + z);
            int xs = (int) (sm.seamX() + (long) i * 331 % cs);
            helper.assertTrue(Math.abs(sm.groundAt(xs, z) - sm.groundAt(xs + cs, z)) < 1e-3,
                    "Shadesmar's ground differs a circumference on at " + xs + ", " + z);
        }
        // the seam itself joins: the last column before it and the first after are close in height
        double before = map.surfaceAt(map.seamX() + c - 1, 0);
        double after = map.surfaceAt(map.seamX(), 0);
        helper.assertTrue(Math.abs(before - after) < 2, "a step at the seam: " + before + " / " + after);
        helper.assertTrue(WorldWrap.wrapShift(map.seamX() - 5, map.seamX(), c) == c, "crossing west is not moved east");
        helper.assertTrue(WorldWrap.wrapShift(map.seamX() + c + 5, map.seamX(), c) == -c, "crossing east is not moved west");
        helper.assertTrue(WorldWrap.wrapShift(0, map.seamX(), c) == 0, "the middle of the world is moved");
        helper.succeed();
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
        for (int i = 0; i < 200; i++) {
            double mx = (i * 37.7) % map.width();
            double mz = map.height() * (0.25 + 0.5 * ((i * 0.618) % 1));
            double[] s = sm.toShadesmarMap(mx, mz);
            double[] p = sm.toPhysicalMap(s[0], s[1]);
            double dx = Math.abs(p[0] - mx);
            dx = Math.min(dx, map.width() - dx);
            worst = Math.max(worst, Math.hypot(dx, p[1] - mz));
        }
        // there and back: within a tenth of a map pixel (a few blocks)
        helper.assertTrue(worst < 0.1, "a place came back " + worst + " map pixels away");
        helper.assertTrue(sm.circumference() < map.circumference() * 0.45,
                "Shadesmar is not much smaller round: " + sm.circumference() + " vs " + map.circumference());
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

    private static double spanInShadesmar(ShadesmarMap sm, RosharMap map, double mx, double mz) {
        double[] a = sm.toShadesmarMap(mx, mz);
        double[] b = sm.toShadesmarMap((mx + 10) % map.width(), mz);
        double dx = Math.abs(b[0] - a[0]);
        return Math.hypot(Math.min(dx, sm.width() - dx), b[1] - a[1]);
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
            double expected = Math.max(map.surfaceAt(x, z), map.seaLevel());
            int top = roshar.surface(x, z);
            helper.assertTrue(Math.abs(top - expected) < 3, "ground at " + x + ", " + z + " is y " + top
                    + ", the map says " + expected);
            checked++;
        }
        helper.assertTrue(roshar.at(0, (int) map.surfaceAt(0, 0) - 2, 0).is(Blocks.STONE), "Kholinar is not rock");
        helper.assertTrue(checked == 40, "columns checked: " + checked);
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 1200)
    public static void shadesmarHasBeadSeasOverRoshar(GameTestHelper helper) {
        Gen shadesmar = gen(helper, "shadesmar");
        ShadesmarMap sm = ShadesmarMap.get();
        double[] s = sm.toShadesmarMap(RosharMap.get().mapX(0), RosharMap.get().mapZ(0)); // over Kholinar
        int x = (int) sm.blockX(s[0]);
        int z = (int) sm.blockZ(s[1]);
        helper.assertTrue(shadesmar.at(x, 62, z).is(SAContent.BEADS.get()),
                "no beads over Kholinar: " + shadesmar.at(x, 62, z));
        helper.assertTrue(shadesmar.surface(x, z) <= 64, "the beads over Kholinar are not at the bead line");
        // over the far ocean: obsidian ground above the bead line
        double[] o = sm.toShadesmarMap((RosharMap.get().mapX(0) + RosharMap.get().width() / 2.0)
                % RosharMap.get().width(), RosharMap.get().mapZ(0));
        int ox = (int) sm.blockX(o[0]);
        int oz = (int) sm.blockZ(o[1]);
        helper.assertTrue(shadesmar.at(ox, 64, oz).is(Blocks.OBSIDIAN), "no obsidian over the far ocean: "
                + shadesmar.at(ox, 64, oz));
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
     * Whitespines hunt by smell: one finds a mink behind a wall it can't see through; hunkered down for a storm, it
     * lets the prey go.
     */
    @GameTest(template = "empty", timeoutTicks = 120)
    public static void whitespinesHuntBySmell(GameTestHelper helper) {
        for (int x = 0; x < 12; x++) {
            for (int z = 0; z < 9; z++) {
                helper.setBlock(new BlockPos(x, 1, z), net.minecraft.world.level.block.Blocks.STONE);
            }
        }
        for (int z = 0; z < 9; z++) {
            for (int y = 2; y <= 4; y++) {
                helper.setBlock(new BlockPos(6, y, z), net.minecraft.world.level.block.Blocks.STONE);
            }
        }
        var ws = helper.spawn(com.porcupinestudios.stormlight.entity.SAEntities.WHITESPINE.get(), new BlockPos(2, 2, 4));
        var mink = helper.spawn(com.porcupinestudios.stormlight.entity.SAEntities.MINK.get(), new BlockPos(9, 2, 4));
        mink.setNoAi(true);
        helper.assertTrue(!ws.hasLineOfSight(mink), "the wall should hide the mink");
        helper.succeedWhen(() -> {
            helper.assertTrue(ws.getTarget() == mink, "the whitespine hasn't scented the mink");
            ws.setHunkered(true);
            helper.assertTrue(ws.getTarget() == null, "a hunkered whitespine should let its prey go");
            ws.setHunkered(false);
            mink.discard();
            ws.discard();
        });
    }

    /** Minks: one denned up for a storm is hidden and takes no harm; out again, it picks haspers off the rock. */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void minksDenForStormsAndEatHaspers(GameTestHelper helper) {
        for (int x = 0; x < 9; x++) {
            for (int z = 0; z < 9; z++) {
                helper.setBlock(new BlockPos(x, 1, z), net.minecraft.world.level.block.Blocks.STONE);
            }
        }
        var mink = helper.spawn(com.porcupinestudios.stormlight.entity.SAEntities.MINK.get(), new BlockPos(4, 2, 4));
        mink.setDenned(true);
        float before = mink.getHealth();
        mink.hurt(helper.getLevel().damageSources().generic(), 4);
        helper.assertTrue(mink.getHealth() == before && mink.isInvisible(), "a denned mink should be hidden and unharmed");
        mink.setDenned(false);
        helper.assertTrue(!mink.isInvisible(), "a mink out of its den should show");
        BlockPos at = new BlockPos(5, 2, 4);
        helper.setBlock(at, SAContent.HASPER_CLUSTER.get().defaultBlockState()
                .setValue(net.minecraft.world.level.block.MultifaceBlock.getFaceProperty(net.minecraft.core.Direction.DOWN), true));
        helper.assertTrue(mink.eat(helper.absolutePos(at)), "the mink found no haspers");
        helper.assertBlockNotPresent(SAContent.HASPER_CLUSTER.get(), at);
        helper.succeed();
    }

    /** Purelake fish: one startled by a wader alarms its school, which bolts away from the footsteps. */
    @GameTest(template = "empty", timeoutTicks = 60)
    public static void purelakeFishScatterAtFootsteps(GameTestHelper helper) {
        for (int x = 0; x < 11; x++) {
            for (int z = 0; z < 11; z++) {
                helper.setBlock(new BlockPos(x, 1, z), net.minecraft.world.level.block.Blocks.STONE);
                helper.setBlock(new BlockPos(x, 2, z), net.minecraft.world.level.block.Blocks.WATER);
                helper.setBlock(new BlockPos(x, 3, z), net.minecraft.world.level.block.Blocks.WATER);
            }
        }
        var type = com.porcupinestudios.stormlight.entity.SAEntities.PURELAKE_FISH.get();
        java.util.List<com.porcupinestudios.stormlight.entity.PurelakeFish> school = new java.util.ArrayList<>();
        for (int i = 0; i < 5; i++) {
            var f = helper.spawn(type, new net.minecraft.world.phys.Vec3(4.5 + (i % 2) * 0.6, 2.5, 4.5 + i * 0.4));
            f.setNoAi(false);
            school.add(f);
        }
        var from = helper.absoluteVec(new net.minecraft.world.phys.Vec3(1.5, 2.5, 5.5));
        double before = school.stream().mapToDouble(f -> f.getX()).average().orElseThrow();
        school.get(0).startle(from, true);
        helper.assertTrue(school.stream().allMatch(com.porcupinestudios.stormlight.entity.PurelakeFish::scattering),
                "the whole school should bolt when one is startled");
        helper.runAfterDelay(12, () -> {
            double after = school.stream().mapToDouble(f -> f.getX()).average().orElseThrow();
            helper.assertTrue(after > before + 1.0, "the school should flee away from the footsteps: " + before + " -> " + after);
            helper.succeed();
        });
    }

    /** The Purelake's named fish: a kolgril gives a kolgril, a stumpy cort a stumpy cort; both keep their kind in a bucket. */
    @GameTest(template = "empty", timeoutTicks = 40)
    public static void kolgrilAndStumpyCortGiveTheirCatch(GameTestHelper helper) {
        for (int x = 0; x < 7; x++) {
            for (int z = 0; z < 7; z++) {
                helper.setBlock(new BlockPos(x, 1, z), net.minecraft.world.level.block.Blocks.STONE);
                helper.setBlock(new BlockPos(x, 2, z), net.minecraft.world.level.block.Blocks.WATER);
            }
        }
        var type = com.porcupinestudios.stormlight.entity.SAEntities.PURELAKE_FISH.get();
        var kol = helper.spawn(type, new BlockPos(2, 2, 2));
        kol.setVariant(com.porcupinestudios.stormlight.entity.PurelakeFish.KOLGRIL);
        var cort = helper.spawn(type, new BlockPos(5, 2, 5));
        cort.setVariant(com.porcupinestudios.stormlight.entity.PurelakeFish.STUMPY_CORT);
        var bucket = new net.minecraft.world.item.ItemStack(com.porcupinestudios.stormlight.SAContent.PURELAKE_FISH_BUCKET.get());
        cort.saveToBucketTag(bucket);
        var back = helper.spawn(type, new BlockPos(3, 2, 5));
        back.loadFromBucketTag(bucket.get(net.minecraft.core.component.DataComponents.BUCKET_ENTITY_DATA).copyTag());
        helper.assertTrue(back.variant() == com.porcupinestudios.stormlight.entity.PurelakeFish.STUMPY_CORT,
                "a bucketed stumpy cort stays a stumpy cort");
        kol.kill();
        cort.kill();
        helper.succeedWhen(() -> {
            helper.assertItemEntityPresent(com.porcupinestudios.stormlight.SAContent.KOLGRIL.get(), new BlockPos(2, 2, 2), 3);
            helper.assertItemEntityPresent(com.porcupinestudios.stormlight.SAContent.STUMPY_CORT.get(), new BlockPos(5, 2, 5), 3);
        });
    }

    /** Sarpenthyn: anchored for a storm it is unmoved and hard to hurt; let go, it takes the full blow. */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void sarpenthynGripTheBedInStorms(GameTestHelper helper) {
        for (int x = 0; x < 7; x++) {
            for (int z = 0; z < 7; z++) {
                helper.setBlock(new BlockPos(x, 1, z), net.minecraft.world.level.block.Blocks.STONE);
                helper.setBlock(new BlockPos(x, 2, z), net.minecraft.world.level.block.Blocks.WATER);
                helper.setBlock(new BlockPos(x, 3, z), net.minecraft.world.level.block.Blocks.WATER);
            }
        }
        var s = helper.spawn(com.porcupinestudios.stormlight.entity.SAEntities.SARPENTHYN.get(), new BlockPos(3, 2, 3));
        s.setAnchored(true);
        float h0 = s.getHealth();
        s.hurt(helper.getLevel().damageSources().generic(), 4);
        float lost = h0 - s.getHealth();
        helper.assertTrue(lost > 0 && lost < 2, "an anchored sarpenthyn should take a quarter of the blow, lost " + lost);
        net.minecraft.world.phys.Vec3 v = s.getDeltaMovement();
        s.knockback(2, 1, 0);
        helper.assertTrue(s.getDeltaMovement().equals(v) && !s.isPushable() && !s.isPushedByFluid(),
                "an anchored sarpenthyn should not be moved");
        s.setAnchored(false);
        s.invulnerableTime = 0;
        float h1 = s.getHealth();
        s.hurt(helper.getLevel().damageSources().generic(), 4);
        helper.assertTrue(h1 - s.getHealth() >= 3.9f, "a free sarpenthyn should take the full blow");
        helper.succeed();
    }

    /** Santhids: one takes a drowning swimmer on its back, keeps them breathing and sets them down on the nearest shore. */
    @GameTest(template = "empty", timeoutTicks = 240)
    public static void santhidsCarryTheDrowningAshore(GameTestHelper helper) {
        for (int x = -10; x < 16; x++) {
            for (int z = -10; z < 22; z++) {
                helper.setBlock(new BlockPos(x, 1, z), net.minecraft.world.level.block.Blocks.STONE);
                for (int y = 2; y <= 5; y++) {
                    helper.setBlock(new BlockPos(x, y, z), x >= 13 ? net.minecraft.world.level.block.Blocks.STONE
                            : net.minecraft.world.level.block.Blocks.WATER);
                }
            }
        }
        var santhid = helper.spawn(com.porcupinestudios.stormlight.entity.SAEntities.SANTHID.get(), new BlockPos(5, 2, 6));
        var player = helper.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        player.moveTo(helper.absoluteVec(new net.minecraft.world.phys.Vec3(5.5, 3, 6.5)));
        player.setAirSupply(10);
        helper.assertTrue(santhid.rescue(player), "the santhid found no shore or couldn't take the swimmer");
        helper.assertTrue(santhid.getPassengers().contains(player) && player.getAirSupply() == player.getMaxAirSupply(),
                "a rescued swimmer should ride the santhid, breathing");
        int bankX = helper.absolutePos(new BlockPos(13, 0, 0)).getX();
        helper.assertTrue(santhid.shore() != null && santhid.shore().getX() >= bankX, "the santhid should head for the bank: " + santhid.shore());
        helper.succeedWhen(() -> {
            helper.assertTrue(!player.isPassenger(), "still carrying the swimmer");
            helper.assertTrue(player.getX() >= bankX && player.getY() >= helper.absolutePos(new BlockPos(0, 6, 0)).getY(),
                    "the swimmer should be set down on the bank: " + player.position());
            // clear the pool so neighbouring tests aren't flooded
            for (int x = -10; x < 16; x++) {
                for (int z = -10; z < 22; z++) {
                    for (int y = 2; y <= 5; y++) {
                        helper.setBlock(new BlockPos(x, y, z), net.minecraft.world.level.block.Blocks.AIR);
                    }
                }
            }
        });
    }

    /** Larkins: drink loose and carried infused spheres dun one at a time, never their owner's. */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void larkinsDrinkStormlight(GameTestHelper helper) {
        var level = helper.getLevel();
        long now = level.getGameTime();
        var larkin = helper.spawn(com.porcupinestudios.stormlight.entity.SAEntities.LARKIN.get(), new BlockPos(3, 2, 3));
        var sphere = com.porcupinestudios.stormlight.weather.Highstorms.SPHERE.get();
        net.minecraft.world.item.ItemStack loose = new net.minecraft.world.item.ItemStack(sphere);
        com.porcupinestudios.stormlight.weather.Highstorms.infuse(loose, now);
        var item = new net.minecraft.world.entity.item.ItemEntity(level, larkin.getX() + 1, larkin.getY(), larkin.getZ(), loose);
        level.addFreshEntity(item);
        helper.assertTrue(larkin.drinkFrom(item), "the larkin didn't drink the loose sphere");
        helper.assertTrue(!com.porcupinestudios.stormlight.weather.Highstorms.infused(item.getItem(), now), "the loose sphere should be dun");
        var player = helper.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        net.minecraft.world.item.ItemStack purse = new net.minecraft.world.item.ItemStack(sphere, 3);
        com.porcupinestudios.stormlight.weather.Highstorms.infuse(purse, now);
        player.getInventory().setItem(0, purse);
        helper.assertTrue(larkin.drinkFrom(player), "the larkin didn't drink from the player's purse");
        int lit = 0, dun = 0;
        for (var st : player.getInventory().items) {
            if (st.is(sphere)) {
                if (com.porcupinestudios.stormlight.weather.Highstorms.infused(st, now)) {
                    lit += st.getCount();
                } else {
                    dun += st.getCount();
                }
            }
        }
        helper.assertTrue(lit == 2 && dun == 1, "one sphere of three should go dun: lit " + lit + ", dun " + dun);
        larkin.tame(player);
        helper.assertTrue(!larkin.drinkFrom(player), "a tame, unhurt larkin shouldn't drink its owner's spheres");
        larkin.setHealth(larkin.getMaxHealth() - 3);
        helper.assertTrue(larkin.drinkFrom(player), "a hurt tame larkin should drink from its owner's purse");
        item.discard();
        helper.succeed();
    }

    /** Graspers: a cremling stepping by is eaten, a player is nipped and held; the tentacles draw back in after. */
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void graspersEatCremlings(GameTestHelper helper) {
        BlockPos hole = new BlockPos(3, 2, 3);
        helper.setBlock(hole.below(), net.minecraft.world.level.block.Blocks.STONE);
        helper.setBlock(hole, SAContent.GRASPER.get());
        var level = helper.getLevel();
        var cremling = helper.spawn(com.porcupinestudios.stormlight.entity.SAEntities.CREMLING.get(), hole);
        helper.assertTrue(com.porcupinestudios.stormlight.block.GrasperBlock.strike(level, helper.absolutePos(hole), cremling),
                "the grasper didn't strike");
        helper.assertTrue(!cremling.isAlive(), "the cremling should be eaten");
        helper.assertBlockProperty(hole, com.porcupinestudios.stormlight.block.GrasperBlock.EXTENDED, true);
        var player = helper.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        helper.assertTrue(!com.porcupinestudios.stormlight.block.GrasperBlock.strike(level, helper.absolutePos(hole), player),
                "a grasper with its tentacles out shouldn't strike again");
        helper.runAfterDelay(50, () -> {
            helper.assertBlockProperty(hole, com.porcupinestudios.stormlight.block.GrasperBlock.EXTENDED, false);
            float h = player.getHealth();
            helper.assertTrue(com.porcupinestudios.stormlight.block.GrasperBlock.strike(level, helper.absolutePos(hole), player),
                    "the grasper didn't strike the player");
            helper.assertTrue(player.getHealth() < h && player.hasEffect(net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN),
                    "a struck player should be nipped and held");
            helper.succeed();
        });
    }

    /** Gumfrem: a grown one yields a tiny gemheart when killed, a calf none; they breed on the chulls' food. */
    @GameTest(template = "empty", timeoutTicks = 40)
    public static void gumfremGrowGemhearts(GameTestHelper helper) {
        for (int x = 0; x < 7; x++) {
            for (int z = 0; z < 7; z++) {
                helper.setBlock(new BlockPos(x, 1, z), net.minecraft.world.level.block.Blocks.STONE);
            }
        }
        var type = com.porcupinestudios.stormlight.entity.SAEntities.GUMFREM.get();
        var adult = helper.spawn(type, new BlockPos(2, 2, 2));
        var calf = helper.spawn(type, new BlockPos(5, 2, 5));
        calf.setBaby(true);
        helper.assertTrue(adult.isFood(new net.minecraft.world.item.ItemStack(SAContent.ROCKBUD.get())),
                "gumfrem should eat the chulls' food");
        adult.kill();
        calf.kill();
        helper.runAfterDelay(5, () -> {
            var gem = com.porcupinestudios.stormlight.entity.SAEntities.TINY_GEMHEART.get();
            var items = helper.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                    new net.minecraft.world.phys.AABB(helper.absolutePos(BlockPos.ZERO)).inflate(10), i -> i.getItem().is(gem));
            helper.assertTrue(items.size() == 1, "one gemheart (from the grown gumfrem only), got " + items.size());
            items.forEach(net.minecraft.world.entity.Entity::discard);
            helper.succeed();
        });
    }

    /** Rats: food left on the ground is eaten a bite at a time; anything else is left. */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void ratsEatDroppedFood(GameTestHelper helper) {
        var level = helper.getLevel();
        var rat = helper.spawn(com.porcupinestudios.stormlight.entity.SAEntities.RAT.get(), new BlockPos(3, 2, 3));
        var food = new net.minecraft.world.entity.item.ItemEntity(level, rat.getX(), rat.getY(), rat.getZ(),
                new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BREAD, 2));
        var stone = new net.minecraft.world.entity.item.ItemEntity(level, rat.getX(), rat.getY(), rat.getZ(),
                new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.COBBLESTONE));
        level.addFreshEntity(food);
        level.addFreshEntity(stone);
        helper.assertTrue(rat.eat(food) && food.getItem().getCount() == 1, "a rat should take one bite of the bread");
        helper.assertTrue(rat.eat(food) && !food.isAlive(), "the second bite should finish the bread");
        helper.assertTrue(!rat.eat(stone), "a rat shouldn't eat stone");
        stone.discard();
        helper.succeed();
    }

    /** Cremling swarms: after a storm cremlings come up round a player, never past the cap. */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void cremlingsSwarmAfterStorms(GameTestHelper helper) {
        for (int x = -12; x < 13; x++) {
            for (int z = -12; z < 13; z++) {
                helper.setBlock(new BlockPos(x, 1, z), net.minecraft.world.level.block.Blocks.STONE);
            }
        }
        var level = helper.getLevel();
        BlockPos centre = helper.absolutePos(new BlockPos(0, 2, 0));
        var random = net.minecraft.util.RandomSource.create(5);
        int total = 0;
        for (int i = 0; i < 20; i++) {
            total += com.porcupinestudios.stormlight.entity.CremlingSwarms.spawnAround(level, centre, random);
        }
        var about = level.getEntitiesOfClass(com.porcupinestudios.stormlight.entity.Cremling.class,
                new net.minecraft.world.phys.AABB(centre).inflate(14, 8, 14));
        helper.assertTrue(total > 0 && about.size() == total, "cremlings should come up round the player: " + total + " / " + about.size());
        helper.assertTrue(total <= 12, "no more than the cap should come: " + total);
        about.forEach(net.minecraft.world.entity.Entity::discard);
        for (int x = -12; x < 13; x++) {
            for (int z = -12; z < 13; z++) {
                helper.setBlock(new BlockPos(x, 1, z), net.minecraft.world.level.block.Blocks.AIR);
            }
        }
        helper.succeed();
    }

    /** Songlings: each plays its own rhythm (at least three of eight beats), and one set on a rock face starts its song. */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void songlingsKeepTheirOwnRhythm(GameTestHelper helper) {
        java.util.Set<Integer> rhythms = new java.util.HashSet<>();
        for (int i = 0; i < 64; i++) {
            int r = com.porcupinestudios.stormlight.block.SonglingBlock.rhythm(new BlockPos(i * 7, 64, i * 13));
            helper.assertTrue(Integer.bitCount(r & 0xFF) >= 3, "a songling with fewer than three beats: " + r);
            rhythms.add(r);
        }
        helper.assertTrue(rhythms.size() > 20, "songlings should play many rhythms, got " + rhythms.size());
        BlockPos rock = new BlockPos(4, 2, 4), at = rock.west();
        helper.setBlock(rock, net.minecraft.world.level.block.Blocks.STONE);
        helper.setBlock(at, SAContent.SONGLING.get().defaultBlockState()
                .setValue(net.minecraft.world.level.block.MultifaceBlock.getFaceProperty(net.minecraft.core.Direction.EAST), true));
        helper.assertTrue(helper.getLevel().getBlockTicks().hasScheduledTick(helper.absolutePos(at), SAContent.SONGLING.get()),
                "a placed songling should start its song");
        helper.succeed();
    }

    /**
     * Haspers: a cluster on bare rock spreads over the stone in the rain, but no further than its crowding allows, and
     * thins out in the dry.
     */
    @GameTest(template = "empty", timeoutTicks = 40)
    public static void haspersSwellInTheRainAndThinInTheDry(GameTestHelper helper) {
        var level = helper.getLevel();
        for (int x = 0; x < 9; x++) {
            for (int z = 0; z < 9; z++) {
                helper.setBlock(new BlockPos(x, 1, z), net.minecraft.world.level.block.Blocks.STONE);
                helper.setBlock(new BlockPos(x, 2, z), net.minecraft.world.level.block.Blocks.AIR);
            }
        }
        var block = SAContent.HASPER_CLUSTER.get();
        BlockPos at = new BlockPos(4, 2, 4);
        helper.setBlock(at, block.defaultBlockState().setValue(
                net.minecraft.world.level.block.MultifaceBlock.getFaceProperty(net.minecraft.core.Direction.DOWN), true));
        java.util.function.IntSupplier count = () -> {
            int n = 0;
            for (BlockPos p : BlockPos.betweenClosed(helper.absolutePos(new BlockPos(0, 2, 0)), helper.absolutePos(new BlockPos(8, 2, 8)))) {
                n += level.getBlockState(p).is(block) ? 1 : 0;
            }
            return n;
        };
        net.minecraft.util.RandomSource rnd = net.minecraft.util.RandomSource.create(5);
        for (int i = 0; i < 400; i++) {
            for (BlockPos p : BlockPos.betweenClosed(helper.absolutePos(new BlockPos(0, 2, 0)), helper.absolutePos(new BlockPos(8, 2, 8)))) {
                var st = level.getBlockState(p);
                if (st.is(block) && rnd.nextInt(8) == 0) {
                    block.grow(st, level, p.immutable(), rnd, true);
                }
            }
        }
        int wet = count.getAsInt();
        for (int i = 0; i < 400; i++) {
            for (BlockPos p : BlockPos.betweenClosed(helper.absolutePos(new BlockPos(0, 2, 0)), helper.absolutePos(new BlockPos(8, 2, 8)))) {
                var st = level.getBlockState(p);
                if (st.is(block) && rnd.nextInt(8) == 0) {
                    block.grow(st, level, p.immutable(), rnd, false);
                }
            }
        }
        int dry = count.getAsInt();
        helper.assertTrue(wet > 3, "haspers should spread in the rain, got " + wet);
        helper.assertTrue(wet <= 30, "haspers should stop at their crowding, got " + wet);
        helper.assertTrue(dry < wet || wet <= 3, "haspers should thin in the dry: " + wet + " wet, " + dry + " dry");
        helper.succeed();
    }

    /**
     * Kurls: in the shell a kurl takes a quarter of the harm and can't be pushed; a father lays a clutch and keeps to
     * it; the clutch hatches into young, and once it's gone the father wanders free again.
     */
    @GameTest(template = "empty", timeoutTicks = 80)
    public static void kurlsHideInShellsAndFathersGuardClutches(GameTestHelper helper) {
        for (int x = 0; x < 9; x++) {
            for (int z = 0; z < 9; z++) {
                helper.setBlock(new BlockPos(x, 1, z), net.minecraft.world.level.block.Blocks.STONE);
            }
        }
        var type = com.porcupinestudios.stormlight.entity.SAEntities.KURL.get();
        var hiding = helper.spawn(type, new BlockPos(2, 2, 2));
        hiding.setTucked(true);
        float before = hiding.getHealth();
        hiding.hurt(helper.getLevel().damageSources().generic(), 8);
        float lost = before - hiding.getHealth();
        helper.assertTrue(lost > 0 && lost <= 2.5f, "a tucked kurl should take about a quarter of 8 harm, took " + lost);
        helper.assertTrue(!hiding.isPushable(), "a tucked kurl should not be pushed");
        var father = helper.spawn(type, new BlockPos(6, 2, 6));
        helper.assertTrue(father.layClutch(helper.getLevel()), "no room for a clutch");
        BlockPos clutch = father.clutch();
        helper.assertTrue(helper.getLevel().getBlockState(clutch).is(SAContent.KURL_EGGS.get()), "no eggs at the clutch");
        helper.assertTrue(father.guarding(), "the father should keep to his clutch");
        com.porcupinestudios.stormlight.block.KurlEggsBlock.hatch(helper.getLevel(), clutch, helper.getLevel().random);
        long young = helper.getEntities(type).stream().filter(k -> k.isBaby()).count();
        helper.assertTrue(young >= 2, "the clutch should hatch at least two young, got " + young);
        helper.succeedWhen(() -> helper.assertTrue(!father.guarding(), "the father still guards a hatched clutch"));
    }

    /**
     * Marat's grain cycle (canon): a disc creature walks to Marat grain and eats it, then leaves a polyp where it stands;
     * the polyp creeps west.
     */
    @GameTest(template = "empty", timeoutTicks = 600)
    public static void maratDiscsEatGrainAndPolypsCreepWest(GameTestHelper helper) {
        for (int x = 0; x < 8; x++) {
            for (int z = 0; z < 8; z++) {
                helper.setBlock(new BlockPos(x, 1, z), net.minecraft.world.level.block.Blocks.STONE);
            }
        }
        // a pen round the plot, so a wandering disc stays within sight of the grain (it used to stroll off: flaky)
        for (int a = -1; a <= 8; a++) {
            for (int y = 2; y <= 3; y++) {
                for (BlockPos p : new BlockPos[] {new BlockPos(a, y, -1), new BlockPos(a, y, 8), new BlockPos(-1, y, a), new BlockPos(8, y, a)}) {
                    helper.setBlock(p, net.minecraft.world.level.block.Blocks.BARRIER);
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
