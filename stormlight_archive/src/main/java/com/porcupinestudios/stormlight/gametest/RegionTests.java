package com.porcupinestudios.stormlight.gametest;

import com.porcupinestudios.stormlight.SAContent;
import com.porcupinestudios.stormlight.StormlightArchive;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Each designed region's features really grow where they are meant to (docs/plans/roshar-regions/): on a patch of
 * the region's ground built in the test world, every configured feature is placed a few times and must leave its
 * blocks. Catches feature JSON that loads but places nothing (wrong predicates, roots that can't reach the bed).
 */
@GameTestHolder(StormlightArchive.MOD_ID)
@PrefixGameTestTemplate(false)
public final class RegionTests {
    private RegionTests() {}

    /** A 21x21 lake: lakebed stone four deep, water two deep over it, open air above. Returns the bed's top. */
    private static BlockPos lake(GameTestHelper helper, int depth) {
        ServerLevel level = helper.getLevel();
        BlockPos c = helper.absolutePos(new BlockPos(1, 4, 1)).offset(16, 0, 16);
        for (int dx = -10; dx <= 10; dx++) {
            for (int dz = -10; dz <= 10; dz++) {
                for (int dy = -4; dy <= 12; dy++) {
                    Block b = dy <= 0 ? SAContent.STONES.stream().filter(s -> s.getId().getPath().equals("lakebed_stone"))
                            .findFirst().orElseThrow().get() : dy <= depth ? Blocks.WATER : Blocks.AIR;
                    level.setBlock(c.offset(dx, dy, dz), b.defaultBlockState(), 2);
                }
            }
        }
        return c;
    }

    private static boolean place(ServerLevel level, String id, BlockPos pos, long seed) {
        ConfiguredFeature<?, ?> f = level.registryAccess().registryOrThrow(Registries.CONFIGURED_FEATURE)
                .get(ResourceLocation.fromNamespaceAndPath(StormlightArchive.MOD_ID, id));
        if (f == null) {
            throw new IllegalStateException("no configured feature " + id);
        }
        return f.place(level, level.getChunkSource().getGenerator(), RandomSource.create(seed), pos);
    }

    private static int count(ServerLevel level, BlockPos c, int r, java.util.function.Predicate<BlockPos> test) {
        int n = 0;
        for (BlockPos p : BlockPos.betweenClosed(c.offset(-r, -8, -r), c.offset(r, 14, r))) {
            if (test.test(p)) {
                n++;
            }
        }
        return n;
    }

    @GameTest(template = "empty", batch = "regions_purelake", timeoutTicks = 200)
    public static void purelakeFeaturesGrow(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos bed = lake(helper, 1);
        BlockPos water = bed.above();
        boolean grew = false;
        for (int i = 0; i < 8 && !grew; i++) {
            grew = place(level, "gnarlroot_shallows", water, 100 + i);
        }
        final boolean tree = grew;
        int logs = count(level, bed, 10, p -> level.getBlockState(p).is(SAContent.GNARLROOT_LOG.get()));
        int fronds = count(level, bed, 10, p -> level.getBlockState(p).is(SAContent.GNARLROOT_FRONDS.get()));
        for (int i = 0; i < 4; i++) {
            place(level, "stagm_shallows", water.offset(-6, 0, -6), 200 + i);
            place(level, "ribbonfrond", water.offset(6, 0, -6), 300 + i);
            place(level, "lakebed_pebbles", water.offset(-6, 0, 6), 400 + i);
        }
        place(level, "drainholes", bed.offset(6, 0, 6), 500);
        int stagm = count(level, bed, 10, p -> level.getBlockState(p).is(SAContent.STAGM.get()));
        int ribbons = count(level, bed, 10, p -> level.getBlockState(p).is(SAContent.RIBBONFROND.get()));
        int pebbles = count(level, bed, 10, p -> level.getBlockState(p).is(SAContent.LAKEBED_PEBBLES.get()));
        int holes = count(level, bed.offset(6, 0, 6), 2, p -> p.getY() <= bed.getY()
                && level.getFluidState(p).is(Fluids.WATER));
        helper.succeedIf(() -> {
            helper.assertTrue(tree && logs >= 4 && fronds > 0, "a gnarlroot grows in the shallows (logs " + logs + ", fronds " + fronds + ")");
            helper.assertTrue(stagm > 0, "stagm grows in the shallows");
            helper.assertTrue(ribbons > 0, "ribbonfrond grows under water");
            helper.assertTrue(pebbles > 0, "pebbles lie on the bed");
            helper.assertTrue(holes >= 3, "drain holes open into the bed (" + holes + " water blocks below the bed)");
        });
    }

    /** A 21x21 meadow: dirt under grass, open air above. Returns the grass's top. */
    private static BlockPos meadow(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos c = helper.absolutePos(new BlockPos(1, 4, 1)).offset(16, 0, 16);
        for (int dx = -10; dx <= 10; dx++) {
            for (int dz = -10; dz <= 10; dz++) {
                for (int dy = -4; dy <= 16; dy++) {
                    Block b = dy < 0 ? Blocks.DIRT : dy == 0 ? Blocks.GRASS_BLOCK : Blocks.AIR;
                    level.setBlock(c.offset(dx, dy, dz), b.defaultBlockState(), 2);
                }
            }
        }
        return c;
    }

    @GameTest(template = "empty", batch = "regions_shinovar", timeoutTicks = 200)
    public static void shinovarFeaturesGrow(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = meadow(helper);
        for (int i = 0; i < 4; i++) {
            place(level, "wild_strawberries", ground.offset(-5, 1, -5), 600 + i);
        }
        boolean grew = false;
        for (int i = 0; i < 8 && !grew; i++) {
            grew = place(level, "shin_trees", ground.offset(5, 1, 5), 700 + i);
        }
        final boolean tree = grew;
        int berries = count(level, ground, 10, p -> level.getBlockState(p).is(SAContent.STRAWBERRY_PLANT.get()));
        helper.succeedIf(() -> {
            helper.assertTrue(berries > 0, "wild strawberries grow on grass");
            helper.assertTrue(tree, "a Shin tree grows on the meadow");
        });
    }

    @GameTest(template = "empty", batch = "regions_reshi", timeoutTicks = 200)
    public static void reshiFeaturesGrow(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = meadow(helper);
        Block carapace = SAContent.STONES.stream().filter(s -> s.getId().getPath().equals("greatshell_carapace"))
                .findFirst().orElseThrow().get();
        for (BlockPos p : BlockPos.betweenClosed(ground.offset(-10, -2, -10), ground.offset(10, 0, 10))) {
            level.setBlock(p, carapace.defaultBlockState(), 2);
        }
        boolean grew = false;
        for (int i = 0; i < 8 && !grew; i++) {
            grew = place(level, "frondtrees", ground.offset(5, 1, 5), 800 + i);
        }
        final boolean tree = grew;
        for (int i = 0; i < 3; i++) {
            place(level, "tidecups", ground.offset(-5, 1, -5), 900 + i);
        }
        place(level, "carapace_spines", ground.offset(-5, 1, 5), 950);
        int cups = count(level, ground, 10, p -> level.getBlockState(p).is(SAContent.TIDECUP.get()));
        int spine = count(level, ground.offset(-5, 0, 5), 0, p -> p.getY() > ground.getY() && level.getBlockState(p).is(carapace));
        helper.succeedIf(() -> {
            helper.assertTrue(tree, "a frondtree grows on carapace");
            helper.assertTrue(cups > 0, "tidecups grow");
            helper.assertTrue(spine >= 2, "a carapace spine rises (" + spine + ")");
        });
    }

    @GameTest(template = "empty", batch = "regions_frostlands", timeoutTicks = 200)
    public static void frostlandsFeaturesGrow(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = meadow(helper);
        Block shale = SAContent.STONES.stream().filter(s -> s.getId().getPath().equals("frostland_shale"))
                .findFirst().orElseThrow().get();
        for (BlockPos p : BlockPos.betweenClosed(ground.offset(-10, -2, -10), ground.offset(10, 0, 10))) {
            level.setBlock(p, shale.defaultBlockState(), 2);
        }
        for (BlockPos p : BlockPos.betweenClosed(ground.offset(4, 1, 0), ground.offset(4, 4, 8))) {
            level.setBlock(p, shale.defaultBlockState(), 2);          // a wall for the rime
        }
        for (int i = 0; i < 3; i++) {
            place(level, "frost_lee_stonegrass", ground.offset(4, 1, 4), 1300 + i);
        }
        int lee = count(level, ground, 10, p -> p.getX() < ground.getX() + 4 && level.getBlockState(p).is(SAContent.STONEGRASS.get()));
        int windward = count(level, ground, 10, p -> p.getX() > ground.getX() + 4 && level.getBlockState(p).is(SAContent.STONEGRASS.get()));
        for (int i = 0; i < 3; i++) {
            place(level, "lait_growth", ground.offset(-5, 1, -5), 1000 + i);
            place(level, "rimefrost", ground.offset(5, 2, 4), 1100 + i);
            place(level, "rimefrost", ground.offset(3, 2, 4), 1200 + i);
        }
        int plants = count(level, ground, 10, p -> level.getBlockState(p).is(SAContent.ROCKBUD.get())
                || SAContent.PLANTS.stream().anyMatch(b -> level.getBlockState(p).is(b.get())));
        int rime = count(level, ground, 10, p -> level.getBlockState(p).is(SAContent.RIMEFROST.get()));
        helper.succeedIf(() -> {
            helper.assertTrue(plants > 3, "a lait fills with growth (" + plants + ")");
            helper.assertTrue(rime > 0, "rime clings to the shale");
            helper.assertTrue(lee > 3 && windward == 0, "stonegrass gathers in the lee of the rock (" + lee + " west, " + windward + " east)");
        });
    }

    @GameTest(template = "empty", batch = "regions_alethkar", timeoutTicks = 200)
    public static void alethkarFeaturesGrow(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = meadow(helper);
        for (BlockPos p : BlockPos.betweenClosed(ground.offset(-10, -2, -10), ground.offset(10, 0, 10))) {
            level.setBlock(p, Blocks.STONE.defaultBlockState(), 2);
        }
        boolean grew = false;
        for (int i = 0; i < 10 && !grew; i++) {
            grew = place(level, "markel_trees", ground.above(), 1300 + i);
        }
        final boolean tree = grew;
        for (int i = 0; i < 4; i++) {
            place(level, "snarlbrush_thickets", ground.offset(1, 1, 1), 1400 + i);
        }
        int logs = count(level, ground, 10, p -> level.getBlockState(p).is(SAContent.MARKEL_LOG.get()));
        int snarl = count(level, ground, 10, p -> level.getBlockState(p).is(SAContent.SNARLBRUSH.get()));
        helper.succeedIf(() -> {
            helper.assertTrue(tree && logs >= 3, "a short markel tree grows on rock (" + logs + " logs)");
            helper.assertTrue(snarl > 0, "snarlbrush grows round its base");
        });
    }

    @GameTest(template = "empty", batch = "regions_horneater", timeoutTicks = 200)
    public static void horneaterFeaturesGrow(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = meadow(helper);
        Block slate = SAContent.STONES.stream().filter(s -> s.getId().getPath().equals("horneater_slate"))
                .findFirst().orElseThrow().get();
        // the lakes reach 12 blocks out: a wide slate pad with open air over it
        for (BlockPos p : BlockPos.betweenClosed(ground.offset(-15, -4, -15), ground.offset(15, 8, 15))) {
            level.setBlock(p, p.getY() <= ground.getY() ? slate.defaultBlockState() : Blocks.AIR.defaultBlockState(), 2);
        }
        boolean made = false;
        for (int i = 0; i < 6 && !made; i++) {
            made = place(level, "emerald_pools", ground.above(), 1500 + i);
        }
        final boolean pool = made;
        for (int i = 0; i < 8; i++) {
            // round the shore, where the moss grows in the world (the lake fills the middle)
            place(level, "pool_moss", ground.offset((i % 4 < 2 ? 1 : -1) * (i % 2 == 0 ? 9 : 4), 1, (i % 4 < 2 ? 1 : -1) * (i % 2 == 0 ? 4 : 9)), 1600 + i);
        }
        int water = count(level, ground, 8, p -> p.getY() <= ground.getY() && level.getFluidState(p).is(Fluids.WATER));
        int moss = count(level, ground, 15, p -> level.getBlockState(p).is(SAContent.ROCK_MOSS_CARPET.get()));
        helper.succeedIf(() -> {
            helper.assertTrue(pool && water >= 6, "a hot pool opens in the slate (" + water + " water)");
            helper.assertTrue(moss > 0, "moss rings the pool");
        });
    }

    /** Thaylenah: mastwood stands tall in a grove, fingermoss and frillbloom grow on bare rock, marble boulders sit on it. */
    @GameTest(template = "empty", batch = "regions_thaylenah", timeoutTicks = 200)
    public static void thaylenahFeaturesGrow(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = meadow(helper);
        for (BlockPos p : BlockPos.betweenClosed(ground.offset(-10, -4, -10), ground)) {
            level.setBlock(p, Blocks.ANDESITE.defaultBlockState(), 2);
        }
        for (BlockPos p : BlockPos.betweenClosed(ground.offset(-10, 0, -10), ground.offset(10, 0, 10))) {
            level.setBlock(p, Blocks.ANDESITE.defaultBlockState(), 2);
        }
        boolean tree = false;
        for (int i = 0; i < 6 && !tree; i++) {
            tree = place(level, "mastwood_lone", ground.above(), 1700 + i);
        }
        for (int i = 0; i < 3; i++) {
            place(level, "fingermoss", ground.offset(5, 1, 5), 1800 + i);
            place(level, "frillbloom", ground.offset(-5, 1, -5), 1900 + i);
        }
        int logs = count(level, ground, 10, p -> level.getBlockState(p).is(SAContent.MASTWOOD_LOG.get()));
        int moss = count(level, ground, 10, p -> level.getBlockState(p).is(SAContent.FINGERMOSS.get()));
        int frill = count(level, ground, 10, p -> level.getBlockState(p).is(SAContent.FRILLBLOOM.get()));
        helper.succeedIf(() -> {
            helper.assertTrue(logs >= 9, "a mastwood grows tall (" + logs + " logs)");
            helper.assertTrue(moss > 0 && frill > 0, "fingermoss and frillbloom on the rock (" + moss + ", " + frill + ")");
        });
    }

    /** Jah Keved: a jella tree grows its bright crown, and veden marble breaks the andesite. */
    @GameTest(template = "empty", batch = "regions_jahkeved", timeoutTicks = 200)
    public static void jahKevedFeaturesGrow(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = meadow(helper);
        for (BlockPos p : BlockPos.betweenClosed(ground.offset(-10, -4, -10), ground.offset(10, 0, 10))) {
            level.setBlock(p, Blocks.ANDESITE.defaultBlockState(), 2);
        }
        boolean tree = false;
        for (int i = 0; i < 6 && !tree; i++) {
            tree = place(level, "jella_trees", ground.above(), 2000 + i);
        }
        boolean quarry = false;
        for (int i = 0; i < 6 && !quarry; i++) {
            quarry = place(level, "veden_quarry_stone", ground.offset(6, 0, 6), 2100 + i);
        }
        int logs = count(level, ground, 10, p -> level.getBlockState(p).is(SAContent.JELLA_LOG.get()));
        int leaves = count(level, ground, 10, p -> level.getBlockState(p).is(SAContent.JELLA_LEAVES_GOLD.get())
                || level.getBlockState(p).is(SAContent.JELLA_LEAVES_ROSE.get()));
        int marble = count(level, ground, 10, p -> level.getBlockState(p).getBlock().builtInRegistryHolder().key()
                .location().getPath().equals("veden_marble"));
        helper.succeedIf(() -> {
            helper.assertTrue(logs >= 3 && leaves >= 10, "a jella tree grows (" + logs + " logs, " + leaves + " leaves)");
            helper.assertTrue(marble >= 10, "veden marble in the ground (" + marble + ")");
        });
    }

    /** Herdaz: wild lavis polyps cluster on the granite, moss grows on it. */
    @GameTest(template = "empty", batch = "regions_herdaz", timeoutTicks = 200)
    public static void herdazFeaturesGrow(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = meadow(helper);
        for (BlockPos p : BlockPos.betweenClosed(ground.offset(-10, -4, -10), ground.offset(10, 0, 10))) {
            level.setBlock(p, Blocks.GRANITE.defaultBlockState(), 2);
        }
        for (int i = 0; i < 3; i++) {
            place(level, "lavis_clusters", ground.offset(4, 1, 4), 2200 + i);
            place(level, "granite_moss", ground.offset(-4, 1, -4), 2300 + i);
        }
        int lavis = count(level, ground, 10, p -> level.getBlockState(p).is(SAContent.LAVIS_POLYP.get()));
        int moss = count(level, ground, 10, p -> level.getBlockState(p).is(SAContent.ROCK_MOSS_CARPET.get()));
        helper.succeedIf(() -> {
            helper.assertTrue(lavis >= 3, "lavis polyps cluster (" + lavis + ")");
            helper.assertTrue(moss >= 5, "moss on the granite (" + moss + ")");
        });
    }

    /** Kharbranth: shalebark runs over a boulder, bellblooms grow on the rock. */
    @GameTest(template = "empty", batch = "regions_kharbranth", timeoutTicks = 200)
    public static void kharbranthFeaturesGrow(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = meadow(helper);
        for (BlockPos p : BlockPos.betweenClosed(ground.offset(-10, -4, -10), ground.offset(10, 0, 10))) {
            level.setBlock(p, Blocks.ANDESITE.defaultBlockState(), 2);
        }
        for (BlockPos p : BlockPos.betweenClosed(ground.offset(-2, 1, -2), ground.offset(2, 3, 2))) {
            level.setBlock(p, Blocks.ANDESITE.defaultBlockState(), 2);
        }
        for (int i = 0; i < 6; i++) {
            place(level, "shalebark_wilds", ground.offset(3, 1, 0), 2400 + i);
        }
        for (int i = 0; i < 3; i++) {
            place(level, "bellblooms", ground.offset(-6, 1, -6), 2500 + i);
        }
        int bells = count(level, ground, 10, p -> level.getBlockState(p).is(SAContent.BELLBLOOM.get()));
        int shale = count(level, ground, 10, p -> level.getBlockState(p).getBlock().builtInRegistryHolder().key()
                .location().getPath().startsWith("shalebark"));
        helper.succeedIf(() -> {
            helper.assertTrue(bells > 0, "bellblooms on the rock (" + bells + ")");
            helper.assertTrue(shale > 0, "shalebark on the boulder (" + shale + ")");
        });
    }

    /** Rira: a sunken grove floods a hollow in the rock and sinkwoods stand in its water. */
    @GameTest(template = "empty", batch = "regions_rira", timeoutTicks = 200)
    public static void riraFeaturesGrow(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = meadow(helper);
        for (BlockPos p : BlockPos.betweenClosed(ground.offset(-15, -4, -15), ground.offset(15, 14, 15))) {
            level.setBlock(p, p.getY() <= ground.getY() ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState(), 2);
        }
        boolean grove = false;
        for (int i = 0; i < 6 && !grove; i++) {
            grove = place(level, "sunken_groves", ground.above(), 2600 + i);
        }
        boolean dry = false;
        for (int i = 0; i < 6 && !dry; i++) {
            dry = place(level, "sinkwood_dry", ground.offset(12, 1, 12), 2700 + i);
        }
        int water = count(level, ground, 12, p -> p.getY() <= ground.getY() && level.getFluidState(p).is(Fluids.WATER));
        int logs = count(level, ground, 15, p -> level.getBlockState(p).is(SAContent.SINKWOOD_LOG.get()));
        // sinkwood stays squat (no tall trees outside Shinovar)
        int tallest = 0;
        for (BlockPos p : BlockPos.betweenClosed(ground.offset(-15, 0, -15), ground.offset(15, 14, 15))) {
            if (level.getBlockState(p).is(SAContent.SINKWOOD_LOG.get())) {
                tallest = Math.max(tallest, p.getY() - ground.getY());
            }
        }
        final int top = tallest;
        final boolean g = grove;
        helper.succeedIf(() -> {
            helper.assertTrue(g && water >= 20, "a sunken grove floods the hollow (" + water + " water)");
            helper.assertTrue(logs >= 6, "sinkwoods stand (" + logs + " logs)");
            helper.assertTrue(top <= 5, "sinkwood stays squat (" + top + " high)");
        });
    }

    /** Babatharnam: hinge trees grow, standing or lying flat whole; snails on the rock. */
    @GameTest(template = "empty", batch = "regions_babatharnam", timeoutTicks = 200)
    public static void babatharnamFeaturesGrow(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = meadow(helper);
        for (BlockPos p : BlockPos.betweenClosed(ground.offset(-10, -4, -10), ground.offset(10, 0, 10))) {
            level.setBlock(p, Blocks.STONE.defaultBlockState(), 2);
        }
        for (int i = 0; i < 4; i++) {
            place(level, "hinge_trees", ground.above(), 2800 + i);
        }
        for (int i = 0; i < 3; i++) {
            place(level, "babath_snails", ground.offset(-6, 1, 6), 2900 + i);
        }
        int upright = count(level, ground, 10, p -> level.getBlockState(p).is(SAContent.HINGETREE_LOG.get())
                && level.getBlockState(p).getValue(net.minecraft.world.level.block.RotatedPillarBlock.AXIS) == net.minecraft.core.Direction.Axis.Y);
        int flat = count(level, ground, 10, p -> level.getBlockState(p).is(SAContent.HINGETREE_LOG.get())
                && level.getBlockState(p).getValue(net.minecraft.world.level.block.RotatedPillarBlock.AXIS) != net.minecraft.core.Direction.Axis.Y);
        int snails = count(level, ground, 10, p -> level.getBlockState(p).is(SAContent.BABATH_SNAIL.get()));
        helper.succeedIf(() -> {
            helper.assertTrue(upright + flat >= 3, "hinge trees grow, squat (" + upright + " upright, " + flat + " flat logs)");
            helper.assertTrue(snails > 0, "snails on the rock (" + snails + ")");
        });
    }

    /** Alethkar: vivim grows in low hedges of branches all joined into one lattice, rooted on the rock; a branch set
     *  beside another joins it. */
    @GameTest(template = "empty", batch = "regions_vivim", timeoutTicks = 200)
    public static void vivimHedgesTangle(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = meadow(helper);
        for (BlockPos p : BlockPos.betweenClosed(ground.offset(-10, -4, -10), ground.offset(10, 0, 10))) {
            level.setBlock(p, Blocks.STONE.defaultBlockState(), 2);
        }
        for (int i = 0; i < 2; i++) {
            place(level, "vivim_thickets", ground.above(), 4100 + i);
        }
        var vivim = SAContent.VIVIM.get();
        int branches = count(level, ground, 10, p -> level.getBlockState(p).is(vivim));
        int rooted = count(level, ground, 10, p -> level.getBlockState(p).is(vivim)
                && level.getBlockState(p).getValue(net.minecraft.world.level.block.PipeBlock.DOWN)
                && !level.getBlockState(p.below()).is(vivim));
        int wrong = count(level, ground, 10, p -> {
            var st = level.getBlockState(p);
            if (!st.is(vivim)) {
                return false;
            }
            for (var d : net.minecraft.core.Direction.values()) {
                if (st.getValue(net.minecraft.world.level.block.PipeBlock.PROPERTY_BY_DIRECTION.get(d))
                        != com.porcupinestudios.stormlight.block.VivimBlock.joins(level, p, d)) {
                    return true;
                }
            }
            return false;
        });
        int tallest = 0;
        for (BlockPos p : BlockPos.betweenClosed(ground.offset(-10, 1, -10), ground.offset(10, 8, 10))) {
            if (level.getBlockState(p).is(vivim)) {
                tallest = Math.max(tallest, p.getY() - ground.getY());
            }
        }
        // a branch placed by hand beside a stem joins it, and the stem joins back
        BlockPos a = ground.offset(9, 1, 9), b = a.east();
        level.setBlock(a.above(), Blocks.AIR.defaultBlockState(), 3);
        level.setBlock(a, vivim.defaultBlockState(), 3);
        level.setBlock(b, vivim.connected(level, b), 3);
        boolean joined = level.getBlockState(a).getValue(net.minecraft.world.level.block.PipeBlock.EAST)
                && level.getBlockState(b).getValue(net.minecraft.world.level.block.PipeBlock.WEST);
        int maxHeight = tallest;
        helper.succeedIf(() -> {
            helper.assertTrue(branches >= 12, "vivim hedges grow (" + branches + " branches)");
            helper.assertTrue(rooted >= 4, "stems root on the rock (" + rooted + ")");
            helper.assertTrue(wrong == 0, "every branch joins its neighbours (" + wrong + " out of step)");
            helper.assertTrue(maxHeight <= 3, "the hedge stays low (" + maxHeight + " high)");
            helper.assertTrue(joined, "a branch set beside another joins it");
        });
    }

    /** Nature spren: lifespren over plants, not over bare rock, nor in the dark when a pack sets a light floor; rainspren on open ground in the
     *  rain; windspren only in a strong wind under open sky. */
    @GameTest(template = "empty", batch = "regions_spren", timeoutTicks = 100)
    public static void natureSprenChooseTheirPlaces(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = meadow(helper);
        for (BlockPos p : BlockPos.betweenClosed(ground.offset(-3, 0, -3), ground.offset(3, 0, 3))) {
            level.setBlock(p, Blocks.STONE.defaultBlockState(), 2);
        }
        level.setBlock(ground.offset(2, 1, 0), SAContent.VIVIM_LEAVES.get().defaultBlockState(), 2);
        var S = com.porcupinestudios.stormlight.spren.NatureSpren.Settings.DEFAULT;
        var day = new com.porcupinestudios.stormlight.spren.NatureSpren.Conditions(true, 15, 2, false);
        var night = new com.porcupinestudios.stormlight.spren.NatureSpren.Conditions(true, 4, 2, false);
        var rain = new com.porcupinestudios.stormlight.spren.NatureSpren.Conditions(true, 12, 2, true);
        var gale = new com.porcupinestudios.stormlight.spren.NatureSpren.Conditions(true, 15, 14, false);
        var galeCovered = new com.porcupinestudios.stormlight.spren.NatureSpren.Conditions(false, 15, 14, false);
        BlockPos byLeaves = ground.offset(1, 1, 0), bare = ground.offset(-2, 1, -2);
        BlockPos pool = ground.offset(-2, 0, 2);
        level.setBlock(pool, Blocks.WATER.defaultBlockState(), 2);
        BlockPos fireAt = pool.offset(0, 0, 4), coldAt = pool.offset(4, 0, 0);
        BlockPos inTown = ground.offset(6, 1, -6), townPlant = inTown.east();
        level.setBlock(inTown.below(), Blocks.OAK_PLANKS.defaultBlockState(), 2);
        level.setBlock(inTown, Blocks.AIR.defaultBlockState(), 2);
        level.setBlock(fireAt, Blocks.CAMPFIRE.defaultBlockState(), 2);
        level.setBlock(coldAt, Blocks.CAMPFIRE.defaultBlockState().setValue(net.minecraft.world.level.block.CampfireBlock.LIT, false), 2);
        level.setBlock(fireAt.above(), Blocks.AIR.defaultBlockState(), 2);
        level.setBlock(coldAt.above(), Blocks.AIR.defaultBlockState(), 2);
        helper.succeedIf(() -> {
            helper.assertTrue(com.porcupinestudios.stormlight.spren.NatureSpren.pick(level, byLeaves, 0, S, day)
                    == com.porcupinestudios.stormlight.spren.NatureSpren.Kind.LIFE, "lifespren by a plant by day");
            helper.assertTrue(com.porcupinestudios.stormlight.spren.NatureSpren.pick(level, bare, 0, S, day) == null,
                    "no lifespren over bare rock");
            var lit = new com.porcupinestudios.stormlight.spren.NatureSpren.Settings(S.samples(), S.radius(),
                    S.lifeChance(), 10, S.windChance(), S.windMinSpeed(), S.rainChance(), S.frontLeadTicks(),
                    S.wallTicks(), S.frontWindBoost(), S.riddensTicks(), S.afterStormTicks(), S.afterStormLifeBoost(),
                    S.riverChance(), S.steamChance());
            helper.assertTrue(com.porcupinestudios.stormlight.spren.NatureSpren.pick(level, byLeaves, 0, S, night)
                    == com.porcupinestudios.stormlight.spren.NatureSpren.Kind.LIFE, "lifespren at night too");
            helper.assertTrue(com.porcupinestudios.stormlight.spren.NatureSpren.pick(level, byLeaves, 0, lit, night) == null,
                    "a light floor keeps them to the day");
            helper.assertTrue(com.porcupinestudios.stormlight.spren.NatureSpren.pick(level, bare, 0, S, rain)
                    == com.porcupinestudios.stormlight.spren.NatureSpren.Kind.RAIN, "rainspren on open ground in rain");
            helper.assertTrue(com.porcupinestudios.stormlight.spren.NatureSpren.pick(level, bare, 0, S, gale)
                    == com.porcupinestudios.stormlight.spren.NatureSpren.Kind.WIND, "windspren in a gale");
            helper.assertTrue(com.porcupinestudios.stormlight.spren.NatureSpren.pick(level, bare, 0, S, galeCovered) == null,
                    "no windspren under cover");
            helper.assertTrue(com.porcupinestudios.stormlight.spren.NatureSpren.pick(level, ground, 0, S, day) == null,
                    "no spren inside rock");
            helper.assertTrue(com.porcupinestudios.stormlight.spren.NatureSpren.pick(level, byLeaves, 0.99, S, day) == null,
                    "spren are uncommon");
            // highstorms: windspren crowd the coming front even in still air; lifespren gather after the storm
            double r = S.windChance() * 10;                  // far above the usual windspren chance, under the front's
            var coming = new com.porcupinestudios.stormlight.spren.NatureSpren.Conditions(true, 15, 1, false, -300);
            var calm = new com.porcupinestudios.stormlight.spren.NatureSpren.Conditions(true, 15, 1, false, Double.NaN);
            helper.assertTrue(com.porcupinestudios.stormlight.spren.NatureSpren.pick(level, bare, r, S, coming)
                    == com.porcupinestudios.stormlight.spren.NatureSpren.Kind.WIND, "windspren crowd a storm's front");
            helper.assertTrue(com.porcupinestudios.stormlight.spren.NatureSpren.pick(level, bare, r, S, calm) == null,
                    "no windspren in still air without a storm");
            double l = S.lifeChance() * 1.5;
            var after = new com.porcupinestudios.stormlight.spren.NatureSpren.Conditions(true, 15, 1, false,
                    S.riddensTicks() + 100);
            helper.assertTrue(com.porcupinestudios.stormlight.spren.NatureSpren.pick(level, byLeaves, l, S, after)
                    == com.porcupinestudios.stormlight.spren.NatureSpren.Kind.LIFE, "lifespren gather after a storm");
            helper.assertTrue(com.porcupinestudios.stormlight.spren.NatureSpren.pick(level, byLeaves, l, S, day) == null,
                    "fewer lifespren on an ordinary day");
            // riverspren swim just under the water's surface; steam rises only off warm water
            var warm = new com.porcupinestudios.stormlight.spren.NatureSpren.Conditions(true, 15, 1, false, Double.NaN, true);
            helper.assertTrue(com.porcupinestudios.stormlight.spren.NatureSpren.pick(level, pool, 0, S, day)
                    == com.porcupinestudios.stormlight.spren.NatureSpren.Kind.RIVER, "riverspren in the water");
            helper.assertTrue(com.porcupinestudios.stormlight.spren.NatureSpren.pick(level, pool.above(), 0, S, warm)
                    == com.porcupinestudios.stormlight.spren.NatureSpren.Kind.STEAM, "steam over warm water");
            helper.assertTrue(com.porcupinestudios.stormlight.spren.NatureSpren.pick(level, pool.above(), 0, S, day)
                    != com.porcupinestudios.stormlight.spren.NatureSpren.Kind.STEAM, "no steam over cold water");
            // lifespren thin out in towns: by a plant on planks the usual chance isn't enough
            level.setBlock(townPlant, SAContent.VIVIM_LEAVES.get().defaultBlockState(), 2);
            double townRoll = S.lifeChance() * 0.5;
            helper.assertTrue(com.porcupinestudios.stormlight.spren.NatureSpren.pick(level, byLeaves, townRoll, S, day)
                    == com.porcupinestudios.stormlight.spren.NatureSpren.Kind.LIFE, "lifespren by a wild plant");
            helper.assertTrue(com.porcupinestudios.stormlight.spren.NatureSpren.pick(level, inTown, townRoll, S, day) == null,
                    "fewer lifespren by a plant in town");
            // rainspren gather where water lies; flamespren dance over a lit campfire, not an unlit one
            double wetRoll = S.rainChance() * 2;
            helper.assertTrue(com.porcupinestudios.stormlight.spren.NatureSpren.pick(level, pool.above(), wetRoll, S, rain)
                    == com.porcupinestudios.stormlight.spren.NatureSpren.Kind.RAIN, "rainspren crowd a puddle");
            helper.assertTrue(com.porcupinestudios.stormlight.spren.NatureSpren.pick(level, bare, wetRoll, S, rain) == null,
                    "fewer rainspren on dry rock");
            helper.assertTrue(com.porcupinestudios.stormlight.spren.NatureSpren.pick(level, fireAt.above(), 0, S, day)
                    == com.porcupinestudios.stormlight.spren.NatureSpren.Kind.FLAME, "flamespren over a lit campfire");
            helper.assertTrue(com.porcupinestudios.stormlight.spren.NatureSpren.pick(level, coldAt.above(), 0, S, day)
                    != com.porcupinestudios.stormlight.spren.NatureSpren.Kind.FLAME, "none over an unlit one");
            // luckspren swarm round santhids (great shelled beasts), not round a pig
            var santhid = com.porcupinestudios.stormlight.entity.SAEntities.SANTHID.get().create(level);
            var pig = net.minecraft.world.entity.EntityType.PIG.create(level);
            helper.assertTrue(santhid != null && com.porcupinestudios.stormlight.spren.NatureSpren.lucksprenHost(santhid),
                    "luckspren round a santhid");
            helper.assertTrue(pig != null && !com.porcupinestudios.stormlight.spren.NatureSpren.lucksprenHost(pig),
                    "no luckspren round a pig");
        });
    }

    /** Bavland: a mine head: a laddered shaft going down, a headframe over it, a spoil heap with ore in it. */
    @GameTest(template = "empty", batch = "regions_bavland", timeoutTicks = 100)
    public static void bavlandMinesSinkShafts(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = meadow(helper);
        for (BlockPos p : BlockPos.betweenClosed(ground.offset(-10, -16, -10), ground.offset(10, 0, 10))) {
            level.setBlock(p, Blocks.STONE.defaultBlockState(), 2);
        }
        boolean placed = place(level, "bavland_mines", ground.above(), 5100);
        int ladders = count(level, ground, 10, p -> level.getBlockState(p).is(Blocks.LADDER));
        int posts = count(level, ground, 10, p -> level.getBlockState(p).is(Blocks.SPRUCE_LOG) && p.getY() > ground.getY());
        int ore = 0;
        for (BlockPos p : BlockPos.betweenClosed(ground.offset(-10, -16, -10), ground.offset(10, 8, 10))) {
            var st = level.getBlockState(p);
            if (st.is(Blocks.IRON_ORE) || st.is(Blocks.COPPER_ORE) || st.is(Blocks.COAL_ORE)) {
                ore++;
            }
        }
        int deepest = 0;
        for (BlockPos p : BlockPos.betweenClosed(ground.offset(-3, -16, -3), ground.offset(3, 0, 3))) {
            if (level.getBlockState(p).is(Blocks.LADDER)) {
                deepest = Math.max(deepest, ground.getY() - p.getY());
            }
        }
        final int o = ore, d = deepest;
        // clean up the shaft so it can't reach other tests' plots
        helper.succeedIf(() -> {
            helper.assertTrue(placed, "the mine head is placed");
            helper.assertTrue(d >= 7, "the shaft goes down (" + d + " deep)");
            helper.assertTrue(ladders >= 8, "a ladder down the shaft (" + ladders + ")");
            helper.assertTrue(posts >= 6, "a headframe stands over it (" + posts + " post blocks)");
            helper.assertTrue(o > 0, "ore shows in the spoil and the drift (" + o + ")");
        });
        for (BlockPos p : BlockPos.betweenClosed(ground.offset(-10, -16, -10), ground.offset(10, 8, 10))) {
            level.setBlock(p, p.getY() <= ground.getY() ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState(), 2);
        }
    }

    /** Iri: goldgrass grows in a swathe on the sandstone. */
    @GameTest(template = "empty", batch = "regions_iri", timeoutTicks = 200)
    public static void iriFeaturesGrow(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = meadow(helper);
        for (BlockPos p : BlockPos.betweenClosed(ground.offset(-10, -4, -10), ground.offset(10, 0, 10))) {
            level.setBlock(p, Blocks.SMOOTH_SANDSTONE.defaultBlockState(), 2);
        }
        for (int i = 0; i < 3; i++) {
            place(level, "goldgrass_swathes", ground.above(), 3000 + i);
        }
        int grass = count(level, ground, 10, p -> level.getBlockState(p).is(SAContent.GOLDGRASS.get()));
        helper.succeedIf(() -> helper.assertTrue(grass >= 20, "goldgrass in a swathe (" + grass + ")"));
    }

    /** Aimia: a greatshell's bleached remains lie in the ground with ribs rising; a dark spire stands. */
    @GameTest(template = "empty", batch = "regions_aimia", timeoutTicks = 200)
    public static void aimiaFeaturesGrow(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = meadow(helper);
        for (BlockPos p : BlockPos.betweenClosed(ground.offset(-15, -4, -15), ground.offset(15, 16, 15))) {
            level.setBlock(p, p.getY() <= ground.getY() ? Blocks.DEEPSLATE.defaultBlockState() : Blocks.AIR.defaultBlockState(), 2);
        }
        boolean remains = false;
        for (int i = 0; i < 6 && !remains; i++) {
            remains = place(level, "greatshell_remains", ground.above(), 3100 + i);
        }
        boolean spire = false;
        for (int i = 0; i < 6 && !spire; i++) {
            spire = place(level, "dark_spires", ground.offset(10, 1, -10), 3200 + i);
        }
        int above = count(level, ground, 15, p -> p.getY() > ground.getY() && level.getBlockState(p).getBlock()
                .builtInRegistryHolder().key().location().getPath().equals("dead_carapace"));
        final boolean r = remains, s = spire;
        helper.succeedIf(() -> {
            helper.assertTrue(r && above >= 6, "greatshell ribs rise from the ground (" + above + " blocks)");
            helper.assertTrue(s, "a dark spire stands");
        });
    }

    /** Natanatan: a stormbent tree grows, its trunk stepping west and its crown streaming west of the trunk's foot. */
    @GameTest(template = "empty", batch = "regions_natanatan", timeoutTicks = 200)
    public static void natanatanFeaturesGrow(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = meadow(helper);
        for (BlockPos p : BlockPos.betweenClosed(ground.offset(-10, -4, -10), ground.offset(10, 0, 10))) {
            level.setBlock(p, Blocks.TUFF.defaultBlockState(), 2);
        }
        boolean tree = false;
        for (int i = 0; i < 6 && !tree; i++) {
            tree = place(level, "stormbent_lone", ground.above(), 3300 + i);
        }
        int west = count(level, ground, 10, p -> p.getX() < ground.getX() - 1 && level.getBlockState(p).is(SAContent.STORMBENT_LEAVES.get()));
        int east = count(level, ground, 10, p -> p.getX() > ground.getX() + 1 && level.getBlockState(p).is(SAContent.STORMBENT_LEAVES.get()));
        final boolean t = tree;
        helper.succeedIf(() -> helper.assertTrue(t && west > east, "the crown streams west (" + west + " west, " + east + " east)"));
    }

    /** The Storm Barrens: a storm ridge rises highest at its eastern head and tapers west; stonebiters grow. */
    @GameTest(template = "empty", batch = "regions_stormbarrens", timeoutTicks = 200)
    public static void stormBarrensFeaturesGrow(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = meadow(helper);
        for (BlockPos p : BlockPos.betweenClosed(ground.offset(-15, -4, -15), ground.offset(15, 14, 15))) {
            level.setBlock(p, p.getY() <= ground.getY() ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState(), 2);
        }
        BlockPos head = ground.offset(12, 1, 0);
        boolean ridge = place(level, "storm_ridges", head, 3400);
        for (int i = 0; i < 3; i++) {
            place(level, "stonebiters", ground.offset(0, 1, 10), 3500 + i);
        }
        int nearHead = count(level, head, 1, p -> p.getY() > ground.getY() + 2 && level.getBlockState(p).is(Blocks.SMOOTH_BASALT));
        int nearTail = count(level, head.offset(-11, 0, 0), 1, p -> p.getY() > ground.getY() + 2 && level.getBlockState(p).is(Blocks.SMOOTH_BASALT));
        int biters = count(level, ground, 15, p -> level.getBlockState(p).is(SAContent.STONEBITER.get()));
        helper.succeedIf(() -> {
            helper.assertTrue(ridge && nearHead > nearTail, "the ridge is high at its head and low at its tail (" + nearHead + " vs " + nearTail + ")");
            helper.assertTrue(biters > 0, "stonebiters grow (" + biters + ")");
        });
    }

    /** Urithiru: deep snow drifts lie on the peaks' rock. */
    @GameTest(template = "empty", batch = "regions_urithiru", timeoutTicks = 200)
    public static void urithiruFeaturesGrow(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = meadow(helper);
        for (BlockPos p : BlockPos.betweenClosed(ground.offset(-10, -4, -10), ground.offset(10, 0, 10))) {
            level.setBlock(p, Blocks.CALCITE.defaultBlockState(), 2);
        }
        for (int i = 0; i < 3; i++) {
            place(level, "deep_snow", ground.above(), 3600 + i);
        }
        int deep = count(level, ground, 10, p -> level.getBlockState(p).is(Blocks.SNOW)
                && level.getBlockState(p).getValue(net.minecraft.world.level.block.SnowLayerBlock.LAYERS) >= 2);
        helper.succeedIf(() -> helper.assertTrue(deep >= 10, "deep snow drifts (" + deep + ")"));
    }

    /** The Misted Mountains: the soil pockets keep to the side facing Shinovar; with no Shinovar to the west of the test
     *  ground (the test world isn't Roshar) none opens. */
    @GameTest(template = "empty", batch = "regions_misted", timeoutTicks = 200)
    public static void mistedFeaturesGrow(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = meadow(helper);
        for (BlockPos p : BlockPos.betweenClosed(ground.offset(-10, -4, -10), ground.offset(10, 0, 10))) {
            level.setBlock(p, Blocks.ANDESITE.defaultBlockState(), 2);
        }
        net.minecraft.world.level.levelgen.placement.PlacedFeature pf = level.registryAccess()
                .registryOrThrow(Registries.PLACED_FEATURE).get(ResourceLocation.fromNamespaceAndPath(StormlightArchive.MOD_ID, "soil_pockets"));
        boolean any = false;
        for (int i = 0; i < 6; i++) {
            any |= pf.place(level, level.getChunkSource().getGenerator(), RandomSource.create(3700 + i), ground.above());
        }
        boolean disk = place(level, "soil_pockets", ground, 3790);
        final boolean filtered = !any, d = disk;
        helper.succeedIf(() -> {
            helper.assertTrue(d, "the soil pocket itself grows");
            helper.assertTrue(filtered, "no Earth soil away from Shinovar's side");
        });
    }

    /** Greater Hexi: the hunched trees bend west down to near the ground; the storm ripples keep to Hexi (none in the
     *  test world, which isn't Roshar), and a ripple stays on rock. */
    @GameTest(template = "empty", batch = "regions_hexi", timeoutTicks = 200)
    public static void hexiFeaturesGrow(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = meadow(helper);
        for (BlockPos p : BlockPos.betweenClosed(ground.offset(-12, -4, -12), ground.offset(12, 10, 12))) {
            level.setBlock(p, p.getY() <= ground.getY() ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState(), 2);
        }
        BlockPos base = ground.offset(6, 1, 0);
        boolean tree = place(level, "hexi_trees", base, 3700);
        int lowWest = count(level, base.offset(-5, 0, 0), 2, p -> p.getX() < base.getX() - 2 && p.getY() <= base.getY() + 1
                && level.getBlockState(p).is(SAContent.HUNCHWOOD_LOG.get()));
        int east = count(level, base.offset(3, 3, 0), 2, p -> p.getX() > base.getX() && level.getBlockState(p).is(SAContent.HUNCHWOOD_LOG.get()));
        boolean ripples = place(level, "hexi_ripples", ground.offset(-8, 1, -8), 3701)
                | place(level, "hexi_ripples_open", ground.offset(-8, 1, -8), 3702);
        BlockPos crust = ground.offset(-6, 1, 6);
        level.setBlock(crust, SAContent.HEXI_RIPPLE.get().defaultBlockState(), 3);
        boolean stays = SAContent.HEXI_RIPPLE.get().defaultBlockState().canSurvive(level, crust);
        helper.succeedIf(() -> {
            helper.assertTrue(tree && lowWest > 0 && east == 0, "the tree bends west to the ground (" + lowWest + " low west, " + east + " east)");
            helper.assertTrue(!ripples, "no ripples outside Hexi");
            helper.assertTrue(stays, "a ripple stays on rock");
        });
    }

    /** Marat: brushgrass grows in swathes on the steppe's tuff. */
    @GameTest(template = "empty", batch = "regions_marat", timeoutTicks = 200)
    public static void maratFeaturesGrow(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = meadow(helper);
        for (BlockPos p : BlockPos.betweenClosed(ground.offset(-10, -4, -10), ground.offset(10, 0, 10))) {
            level.setBlock(p, Blocks.TUFF.defaultBlockState(), 2);
        }
        place(level, "brushgrass_swathes", ground.above(), 3800);
        int grass = count(level, ground, 10, p -> level.getBlockState(p).is(SAContent.BRUSHGRASS.get()));
        helper.succeedIf(() -> helper.assertTrue(grass >= 15, "brushgrass swathes (" + grass + ")"));
    }

    /** The central highlands: a stumpweight keeps its leaves on the lee (west) side only; scalespray and dendroliths grow. */
    @GameTest(template = "empty", batch = "regions_central", timeoutTicks = 200)
    public static void centralHighlandsFeaturesGrow(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = meadow(helper);
        for (BlockPos p : BlockPos.betweenClosed(ground.offset(-14, -4, -14), ground.offset(14, 14, 14))) {
            level.setBlock(p, p.getY() <= ground.getY() ? Blocks.ANDESITE.defaultBlockState() : Blocks.AIR.defaultBlockState(), 2);
        }
        BlockPos stump = ground.offset(0, 1, 0);
        boolean grew = place(level, "stumpweight_groves", stump, 3900);
        int west = count(level, stump, 4, p -> p.getX() < stump.getX() && level.getBlockState(p).is(SAContent.STUMPWEIGHT_LEAVES.get()));
        int east = count(level, stump, 4, p -> p.getX() > stump.getX() && level.getBlockState(p).is(SAContent.STUMPWEIGHT_LEAVES.get()));
        boolean scale = false, dendro = false;
        for (int i = 0; i < 4 && !(scale && dendro); i++) {
            scale |= place(level, "scalespray_trees", ground.offset(-8 + i, 1, 9), 3910 + i);
            dendro |= place(level, "dendroliths", ground.offset(8 - i, 1, -9), 3920 + i);
        }
        boolean s2 = scale, d2 = dendro;
        helper.succeedIf(() -> {
            helper.assertTrue(west > 0 && east == 0, "stumpweight leaves only on the lee side (" + west + " west, " + east + " east)");
            helper.assertTrue(s2 && d2, "scalespray and dendrolith trees grow");
        });
    }

    /** The northern highlands: knobweed grows only where rock stands to its east (in the rock's lee). */
    @GameTest(template = "empty", batch = "regions_northern", timeoutTicks = 200)
    public static void northernHighlandsFeaturesGrow(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = meadow(helper);
        for (BlockPos p : BlockPos.betweenClosed(ground.offset(-10, -4, -10), ground.offset(10, 4, 10))) {
            level.setBlock(p, p.getY() <= ground.getY() ? Blocks.TUFF.defaultBlockState() : Blocks.AIR.defaultBlockState(), 2);
        }
        for (int z = -8; z <= 8; z++) {                       // a low wall of tuff running north to south
            level.setBlock(ground.offset(0, 1, z), Blocks.TUFF.defaultBlockState(), 2);
        }
        for (int i = 0; i < 3; i++) {
            place(level, "knobweed_lee", ground.offset(0, 1, 0), 4000 + i);
        }
        int lee = count(level, ground, 10, p -> level.getBlockState(p).is(SAContent.KNOBWEED.get()) && p.getX() == ground.getX() - 1);
        int other = count(level, ground, 10, p -> level.getBlockState(p).is(SAContent.KNOBWEED.get()) && p.getX() != ground.getX() - 1);
        helper.succeedIf(() -> helper.assertTrue(lee > 0 && other == 0, "knobweed only in the lee of the rock (" + lee + " lee, " + other + " elsewhere)"));
    }

    /** Steen: stormwater cracks fill with water and longroot on the chalky rock; breachtrees grow. */
    @GameTest(template = "empty", batch = "regions_steen", timeoutTicks = 200)
    public static void steenFeaturesGrow(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = meadow(helper);
        for (BlockPos p : BlockPos.betweenClosed(ground.offset(-12, -4, -12), ground.offset(12, 10, 12))) {
            level.setBlock(p, p.getY() <= ground.getY() ? Blocks.DIORITE.defaultBlockState() : Blocks.AIR.defaultBlockState(), 2);
        }
        for (int i = 0; i < 4; i++) {
            place(level, "stormwater_cracks", ground.offset(-6, 1, -6 + 4 * i), 4100 + i);
        }
        int water = count(level, ground, 12, p -> level.getFluidState(p).is(Fluids.WATER));
        int roots = count(level, ground, 12, p -> level.getBlockState(p).is(SAContent.LONGROOT.get()));
        boolean tree = false;
        for (int i = 0; i < 4 && !tree; i++) {
            tree = place(level, "breachtree_groves", ground.offset(6, 1, -6 + 4 * i), 4110 + i);
        }
        boolean t2 = tree;
        helper.succeedIf(() -> {
            helper.assertTrue(water > 0 && roots > 0, "stormwater cracks with longroot (" + water + " water, " + roots + " longroot)");
            helper.assertTrue(t2, "a breachtree grows");
        });
    }

    /** The uncharted isles: spirebud colonies grow tall columns with living tips. */
    @GameTest(template = "empty", batch = "regions_isles", timeoutTicks = 200)
    public static void islesFeaturesGrow(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = meadow(helper);
        for (BlockPos p : BlockPos.betweenClosed(ground.offset(-8, -4, -8), ground.offset(8, 16, 8))) {
            level.setBlock(p, p.getY() <= ground.getY() ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState(), 2);
        }
        boolean grew = place(level, "spirebud_colonies", ground.above(), 4200);
        int body = count(level, ground, 8, p -> level.getBlockState(p).is(SAContent.SPIREBUD.get()));
        int tips = count(level, ground, 8, p -> level.getBlockState(p).is(SAContent.SPIREBUD_TIP.get()));
        int tall = count(level, ground, 8, p -> p.getY() >= ground.getY() + 3 && level.getBlockState(p).is(SAContent.SPIREBUD.get()));
        helper.succeedIf(() -> helper.assertTrue(grew && tall > 0 && tips > 0, "a spirebud colony (" + body + " body, " + tips + " tips, " + tall + " high)"));
    }

    /** Makabak: a drop-dead's two strands wind up a woven trunk with branches climbing out of the top; drain cracks cut
     *  the bare rock. */
    @GameTest(template = "empty", batch = "regions_makabak", timeoutTicks = 200)
    public static void makabakFeaturesGrow(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = meadow(helper);
        for (BlockPos p : BlockPos.betweenClosed(ground.offset(-12, -4, -12), ground.offset(12, 18, 12))) {
            level.setBlock(p, p.getY() <= ground.getY() ? Blocks.SANDSTONE.defaultBlockState() : Blocks.AIR.defaultBlockState(), 2);
        }
        BlockPos base = ground.offset(-6, 1, -6);
        boolean tree = place(level, "dropdeads", base, 4300);
        int high = count(level, base, 12, p -> p.getY() >= base.getY() + 7 && level.getBlockState(p).is(SAContent.DROPDEAD_LOG.get()));
        int gaps = 0;
        for (int y = 3; y < 6; y++) {                        // the woven trunk is open in places, not a solid column
            for (int[] t : new int[][]{{0, 0}, {1, 0}, {1, 1}, {0, 1}}) {
                if (level.isEmptyBlock(base.offset(t[0], y, t[1]))) {
                    gaps++;
                }
            }
        }
        BlockPos crackAt = ground.offset(6, 1, 6);
        boolean crack = place(level, "drain_cracks", crackAt, 4301);
        int open = count(level, ground.offset(6, 0, 6), 8, p -> p.getY() == ground.getY() && level.isEmptyBlock(p));
        int g2 = gaps;
        helper.succeedIf(() -> {
            helper.assertTrue(tree && high > 0 && g2 > 0, "a tall woven drop-dead (" + high + " high, " + g2 + " gaps)");
            helper.assertTrue(crack && open > 0, "a drain crack cuts the rock (" + open + ")");
        });
    }

    /** The seas: sea fronds grow on the shallow floor under water; shell beds turn the sand to broken carapace and crystal flecks grow on them. */
    @GameTest(template = "empty", batch = "regions_seas", timeoutTicks = 200)
    public static void seasFeaturesGrow(GameTestHelper helper) {
        BlockPos floor = lake(helper, 4);
        ServerLevel level = helper.getLevel();
        for (int i = 0; i < 3; i++) {
            place(level, "sea_fronds", floor.above(), 4400 + i);
        }
        int fronds = count(level, floor, 8, p -> level.getBlockState(p).is(SAContent.SEA_FROND.get()));
        level.setBlock(floor.offset(-3, 0, -3), Blocks.SAND.defaultBlockState(), 2);
        boolean bed = place(level, "shell_beds", floor.offset(-3, 0, -3), 4410);
        Block carapace = SAContent.STONES.stream().filter(s -> s.getId().getPath().equals("dead_carapace")).findFirst().orElseThrow().get();
        int shells = count(level, floor, 8, p -> level.getBlockState(p).is(carapace));
        for (int i = 0; i < 4; i++) {
            place(level, "shell_crystals", floor.offset(-3, 1, -3), 4420 + i);
        }
        int crystals = count(level, floor, 8, p -> level.getBlockState(p).is(SAContent.SHELL_CRYSTALS.get())
                && level.getBlockState(p.below()).is(carapace) && level.getFluidState(p).isSource());
        for (int i = 0; i < 4; i++) {
            place(level, "shellfood_beds", floor.offset(3, 1, 3), 4430 + i);
        }
        int beds = count(level, floor, 8, p -> level.getBlockState(p).is(SAContent.SHELLFOOD_BED.get()) && level.getFluidState(p).isSource());
        helper.succeedIf(() -> {
            helper.assertTrue(beds > 0, "shellfood beds under water (" + beds + ")");
            helper.assertTrue(fronds > 0, "sea fronds grow under water (" + fronds + ")");
            helper.assertTrue(bed && shells > 0, "a shell bed (" + shells + ")");
            helper.assertTrue(crystals > 0, "crystal flecks on the shell bed, under water (" + crystals + ")");
        });
    }

    /** Shadesmar: an obsidian mushroom stands tree-high on obsidian; glass ferns grow on it; glass trees grow. */
    @GameTest(template = "empty", batch = "regions_shadesmar", timeoutTicks = 200)
    public static void shadesmarFeaturesGrow(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = meadow(helper);
        for (BlockPos p : BlockPos.betweenClosed(ground.offset(-12, -4, -12), ground.offset(12, 16, 12))) {
            level.setBlock(p, p.getY() <= ground.getY() ? Blocks.OBSIDIAN.defaultBlockState() : Blocks.AIR.defaultBlockState(), 2);
        }
        BlockPos m = ground.offset(-6, 1, -6);
        boolean mush = place(level, "stone_mushrooms", m, 4500);
        int cap = count(level, m, 4, p -> p.getY() >= m.getY() + 4 && level.getBlockState(p).is(Blocks.OBSIDIAN));
        place(level, "glassferns", ground.offset(6, 1, 6), 4501);
        int ferns = count(level, ground, 12, p -> level.getBlockState(p).is(SAContent.GLASSFERN.get()) || level.getBlockState(p).is(SAContent.GLASSFERN_BLACK.get())
                || level.getBlockState(p).is(SAContent.GLASSFERN_ROSE.get()) || level.getBlockState(p).is(SAContent.GLASSFERN_AMBER.get()));
        boolean tree = false;
        for (int i = 0; i < 4 && !tree; i++) {
            tree = place(level, "glass_jungle", ground.offset(6, 1, -8 + 3 * i), 4510 + i);
        }
        boolean t2 = tree;
        helper.succeedIf(() -> {
            helper.assertTrue(mush && cap >= 5, "a tree-high obsidian mushroom (" + cap + " cap blocks)");
            helper.assertTrue(ferns > 0, "glass ferns (" + ferns + ")");
            helper.assertTrue(t2, "a glass-leaved tree grows");
        });
    }

    /** Lee vines cling only to a wall's west (lee) face, brittles only to its east (storm) face. */
    @GameTest(template = "empty", batch = "regions_lee", timeoutTicks = 200)
    public static void leeVinesAndBrittles(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = meadow(helper);
        for (BlockPos p : BlockPos.betweenClosed(ground.offset(-8, -2, -8), ground.offset(8, 6, 8))) {
            level.setBlock(p, p.getY() <= ground.getY() ? Blocks.SANDSTONE.defaultBlockState() : Blocks.AIR.defaultBlockState(), 2);
        }
        for (int z = -6; z <= 6; z++) {                       // a wall two high running north to south
            for (int y = 1; y <= 2; y++) {
                level.setBlock(ground.offset(0, y, z), Blocks.SANDSTONE.defaultBlockState(), 2);
            }
        }
        place(level, "lee_vines", ground.above(), 4600);
        place(level, "brittles", ground.above(), 4601);
        int westVines = count(level, ground, 8, p -> level.getBlockState(p).is(SAContent.LEE_VINES.get()) && p.getX() == ground.getX() - 1);
        int vinesElsewhere = count(level, ground, 8, p -> level.getBlockState(p).is(SAContent.LEE_VINES.get()) && p.getX() != ground.getX() - 1);
        int eastBrittles = count(level, ground, 8, p -> level.getBlockState(p).is(SAContent.BRITTLES.get()) && p.getX() == ground.getX() + 1);
        int brittlesElsewhere = count(level, ground, 8, p -> level.getBlockState(p).is(SAContent.BRITTLES.get()) && p.getX() != ground.getX() + 1);
        helper.succeedIf(() -> {
            helper.assertTrue(westVines > 0 && vinesElsewhere == 0, "vines only on the lee face (" + westVines + ", " + vinesElsewhere + " elsewhere)");
            helper.assertTrue(eastBrittles > 0 && brittlesElsewhere == 0, "brittles only on the storm face (" + eastBrittles + ", " + brittlesElsewhere + " elsewhere)");
        });
    }

    /** Kholinar: a windblade rises as a thin banded fin of several strata, taller than wide. */
    @GameTest(template = "empty", batch = "regions_kholinar", timeoutTicks = 200)
    public static void kholinarWindbladesRise(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = meadow(helper);
        place(level, "windblades", ground.above(), 7100);
        BlockPos centre = new BlockPos((ground.getX() >> 4) * 16 + 8, ground.getY(), (ground.getZ() >> 4) * 16 + 8);
        java.util.Set<net.minecraft.world.level.block.Block> kinds = new java.util.HashSet<>();
        int n = 0, top = Integer.MIN_VALUE;
        for (BlockPos p : BlockPos.betweenClosed(centre.offset(-24, -4, -24), centre.offset(24, 40, 24))) {
            var b = level.getBlockState(p).getBlock();
            if (b == Blocks.RED_TERRACOTTA || b == Blocks.WHITE_TERRACOTTA || b == Blocks.YELLOW_TERRACOTTA
                    || b == Blocks.ORANGE_TERRACOTTA || b == Blocks.TERRACOTTA) {
                kinds.add(b);
                n++;
                top = Math.max(top, p.getY());
            }
        }
        final int count = n, height = top - ground.getY();
        helper.succeedIf(() -> {
            helper.assertTrue(count > 100, "a windblade rises (" + count + " blocks)");
            helper.assertTrue(kinds.size() >= 4, "its sides show strata (" + kinds.size() + " kinds)");
            helper.assertTrue(height >= 6, "it stands tall (" + height + ")");
        });
    }

    /** Lavis farms: rows of polyps on dried-crem beds with bare furrows between, and a breakwall to the east. */
    @GameTest(template = "empty", batch = "regions_farms", timeoutTicks = 200)
    public static void lavisFarmsGrowInRows(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = meadow(helper);
        BlockPos centre = new BlockPos((ground.getX() >> 4) * 16 + 8, ground.getY(), (ground.getZ() >> 4) * 16 + 8);
        for (BlockPos p : BlockPos.betweenClosed(centre.offset(-16, -2, -16), centre.offset(16, 0, 16))) {
            level.setBlock(p, Blocks.STONE.defaultBlockState(), 2);
        }
        for (BlockPos p : BlockPos.betweenClosed(centre.offset(-16, 1, -16), centre.offset(16, 6, 16))) {
            level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
        }
        boolean placed = place(level, "lavis_farms", centre.above(), 7300);
        int polyps = 0, beds = 0, walls = 0;
        java.util.Set<Integer> rows = new java.util.HashSet<>();
        for (BlockPos p : BlockPos.betweenClosed(centre.offset(-16, -1, -16), centre.offset(16, 3, 16))) {
            var s = level.getBlockState(p);
            if (s.is(SAContent.LAVIS_POLYP.get())) {
                polyps++;
                rows.add(p.getZ());
            } else if (s.is(SAContent.DRIED_CREM.get())) {
                beds++;
            } else if (s.is(Blocks.COBBLESTONE)) {
                walls++;
            }
        }
        final int fp = polyps, fb = beds, fw = walls, fr = rows.size();
        helper.succeedIf(() -> {
            helper.assertTrue(placed, "the farm wasn't placed on level rock");
            helper.assertTrue(fp > 30 && fb >= fp, "polyps on beds (" + fp + " polyps, " + fb + " beds)");
            helper.assertTrue(fr >= 4, "in rows (" + fr + ")");
            helper.assertTrue(fw >= 6, "a breakwall (" + fw + ")");
        });
    }

    /** Shadesmar's glass ferns shatter to a stub when something walks through, and grow back. */
    @GameTest(template = "empty", batch = "regions_shatter", timeoutTicks = 200)
    public static void glassfernsShatterWhenWalkedThrough(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = meadow(helper);
        BlockPos fern = ground.above();
        level.setBlock(ground, Blocks.OBSIDIAN.defaultBlockState(), 2);
        level.setBlock(fern, SAContent.GLASSFERN.get().defaultBlockState(), 2);
        var s = level.getBlockState(fern);
        s.entityInside(level, fern, withMotion(net.minecraft.world.entity.EntityType.PIG.create(level), fern));
        var after = level.getBlockState(fern);
        helper.assertTrue(after.is(SAContent.GLASSFERN.get()) && after.getValue(com.porcupinestudios.stormlight.block.ShatteringPlantBlock.SHATTERED),
                "the fern didn't shatter: " + after);
        helper.assertTrue(after.isRandomlyTicking(), "the stub never grows back");
        for (int i = 0; i < 400 && level.getBlockState(fern).getValue(com.porcupinestudios.stormlight.block.ShatteringPlantBlock.SHATTERED); i++) {
            level.getBlockState(fern).randomTick(level, fern, level.random);
        }
        helper.assertFalse(level.getBlockState(fern).getValue(com.porcupinestudios.stormlight.block.ShatteringPlantBlock.SHATTERED),
                "the stub didn't grow back");
        helper.succeed();
    }

    private static net.minecraft.world.entity.Entity withMotion(net.minecraft.world.entity.Entity e, BlockPos at) {
        e.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        e.setDeltaMovement(0.2, 0, 0);
        return e;
    }

    /** Shadesmar: red glass trees whose limbs end in minerals. */
    @GameTest(template = "empty", batch = "regions_mineral_trees", timeoutTicks = 200)
    public static void mineralTreesGrowInShadesmar(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = meadow(helper);
        for (BlockPos p : BlockPos.betweenClosed(ground.offset(-6, -1, -6), ground.offset(6, 0, 6))) {
            level.setBlock(p, Blocks.OBSIDIAN.defaultBlockState(), 2);
        }
        for (BlockPos p : BlockPos.betweenClosed(ground.offset(-6, 1, -6), ground.offset(6, 14, 6))) {
            level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
        }
        boolean grew = false;
        for (int i = 0; i < 10 && !grew; i++) {
            grew = place(level, "mineral_trees", ground.above(), 7500 + i);
        }
        int trunk = count(level, ground, 8, p -> level.getBlockState(p).is(Blocks.RED_STAINED_GLASS));
        int tips = count(level, ground, 8, p -> level.getBlockState(p).is(Blocks.AMETHYST_BLOCK)
                || level.getBlockState(p).is(Blocks.CALCITE) || level.getBlockState(p).is(Blocks.RAW_COPPER_BLOCK));
        final boolean g = grew;
        helper.succeedIf(() -> {
            helper.assertTrue(g && trunk >= 4, "a red trunk grows (" + trunk + ")");
            helper.assertTrue(tips >= 1, "its limbs end in minerals (" + tips + ")");
        });
    }

    /** Alethkar: lurg cocoons cling to the lee (west) faces of rock, never the storm side. */
    @GameTest(template = "empty", batch = "regions_lurgs", timeoutTicks = 200)
    public static void lurgCocoonsClingToTheLee(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = meadow(helper);
        for (BlockPos p : BlockPos.betweenClosed(ground.offset(-1, 1, -4), ground.offset(1, 3, 4))) {
            level.setBlock(p, Blocks.STONE.defaultBlockState(), 2);
        }
        for (int i = 0; i < 6; i++) {
            place(level, "lurg_cocoons", ground.above(), 7700 + i);
        }
        int west = count(level, ground, 6, p -> p.getX() < ground.getX() - 1 && level.getBlockState(p).is(SAContent.LURG_COCOON.get()));
        int east = count(level, ground, 6, p -> p.getX() > ground.getX() + 1 && level.getBlockState(p).is(SAContent.LURG_COCOON.get()));
        helper.succeedIf(() -> helper.assertTrue(west > 0 && east == 0, "cocoons in the lee (" + west + " west, " + east + " east)"));
    }

    /**
     * Rosharan trees (Aaron 2026-12-21: short, stubby, sturdy and stone-like): markel, jella, mastwood and valaplume
     * grow no taller than 9 above the ground, carry more leaves to the lee (west) than the windward side, and send roots
     * down into the rock.
     */
    @GameTest(template = "empty", batch = "regions_storm_trees", timeoutTicks = 200)
    public static void stormTreesAreSquatAndLeanToTheLee(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = meadow(helper);
        for (BlockPos p : BlockPos.betweenClosed(ground.offset(-8, -3, -8), ground.offset(8, 0, 8))) {
            level.setBlock(p, Blocks.STONE.defaultBlockState(), 2);
        }
        StringBuilder bad = new StringBuilder();
        String[] kinds = {"markel_trees", "jella_trees", "mastwood_lone", "valaplumes"};
        for (int k = 0; k < kinds.length; k++) {
            for (BlockPos p : BlockPos.betweenClosed(ground.offset(-8, 1, -8), ground.offset(8, 16, 8))) {
                level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
            }
            boolean grew = false;
            for (int i = 0; i < 10 && !grew; i++) {
                grew = place(level, kinds[k], ground.above(), 8100 + k * 10 + i);
            }
            int top = 0, west = 0, east = 0, roots = 0;
            for (BlockPos p : BlockPos.betweenClosed(ground.offset(-8, -3, -8), ground.offset(8, 16, 8))) {
                var st = level.getBlockState(p);
                if (st.is(net.minecraft.tags.BlockTags.LEAVES)) {
                    top = Math.max(top, p.getY() - ground.getY());
                    west += p.getX() < ground.getX() ? 1 : 0;
                    east += p.getX() > ground.getX() ? 1 : 0;
                } else if (p.getY() <= ground.getY() && st.is(net.minecraft.tags.BlockTags.LOGS)) {
                    roots++;
                }
            }
            if (!grew || top > 9 || west <= east || roots == 0) {
                bad.append(kinds[k]).append(": grew ").append(grew).append(", top ").append(top).append(", leaves west ")
                        .append(west).append(" east ").append(east).append(", roots ").append(roots).append("; ");
            }
        }
        helper.succeedIf(() -> helper.assertTrue(bad.isEmpty(), bad.toString()));
    }

    /** Jah Keved: valaplumes, narrow trees of red needles, and Eyes of Ishi bushes. */
    @GameTest(template = "empty", batch = "regions_valaplume", timeoutTicks = 200)
    public static void valaplumesAndEyesOfIshiGrow(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = meadow(helper);
        for (BlockPos p : BlockPos.betweenClosed(ground.offset(-8, -1, -8), ground.offset(8, 0, 8))) {
            level.setBlock(p, Blocks.STONE.defaultBlockState(), 2);
        }
        for (BlockPos p : BlockPos.betweenClosed(ground.offset(-8, 1, -8), ground.offset(8, 14, 8))) {
            level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
        }
        boolean grew = false;
        for (int i = 0; i < 10 && !grew; i++) {
            grew = place(level, "valaplumes", ground.offset(-4, 1, -4), 7900 + i);
        }
        for (int i = 0; i < 3; i++) {
            place(level, "eyes_of_ishi", ground.offset(4, 1, 4), 7950 + i);
        }
        int leaves = count(level, ground, 8, p -> level.getBlockState(p).is(SAContent.VALAPLUME_LEAVES.get()));
        int bushes = count(level, ground, 8, p -> level.getBlockState(p).is(SAContent.EYES_OF_ISHI.get()));
        final boolean g = grew;
        helper.succeedIf(() -> {
            helper.assertTrue(g && leaves > 8, "a valaplume grows (" + leaves + " leaves)");
            helper.assertTrue(bushes > 0, "Eyes of Ishi (" + bushes + ")");
        });
    }

    /** Kharbranth: snails crawl only beside shalebark. */
    @GameTest(template = "empty", batch = "regions_shalebark_snails", timeoutTicks = 200)
    public static void snailsKeepToShalebark(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = meadow(helper);
        for (BlockPos p : BlockPos.betweenClosed(ground.offset(-7, 0, -7), ground.offset(7, 0, 7))) {
            level.setBlock(p, Blocks.STONE.defaultBlockState(), 2);
        }
        for (BlockPos p : BlockPos.betweenClosed(ground.offset(-7, 1, -7), ground.offset(7, 5, 7))) {
            level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
        }
        for (int z = -3; z <= 3; z++) {
            level.setBlock(ground.offset(0, 1, z), SAContent.SHALEBARK_CRUSTS.get(0).get().defaultBlockState(), 2);
        }
        for (int i = 0; i < 6; i++) {
            place(level, "shalebark_snails", ground.above(), 8100 + i);
        }
        int near = count(level, ground, 7, p -> Math.abs(p.getX() - ground.getX()) <= 1 && level.getBlockState(p).is(SAContent.BABATH_SNAIL.get()));
        int far = count(level, ground, 7, p -> Math.abs(p.getX() - ground.getX()) > 1 && level.getBlockState(p).is(SAContent.BABATH_SNAIL.get()));
        helper.succeedIf(() -> helper.assertTrue(near > 0 && far == 0, "snails beside the shalebark (" + near + " near, " + far + " away)"));
    }

    /** Horneater Peaks: lakefruit trees grow, and thick grass gathers by a warm pool (the trees' nearness is in their placement). */
    @GameTest(template = "empty", batch = "regions_warm_ring", timeoutTicks = 200)
    public static void warmRingGrowsByThePools(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = meadow(helper);
        for (BlockPos p : BlockPos.betweenClosed(ground.offset(-12, -3, -12), ground.offset(12, 0, 12))) {
            level.setBlock(p, Blocks.STONE.defaultBlockState(), 2);
        }
        for (BlockPos p : BlockPos.betweenClosed(ground.offset(-12, 1, -12), ground.offset(12, 12, 12))) {
            level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
        }
        for (BlockPos p : BlockPos.betweenClosed(ground.offset(-2, -1, -2), ground.offset(2, 0, 2))) {
            level.setBlock(p, Blocks.WATER.defaultBlockState(), 2);
        }
        boolean tree = false;
        for (int i = 0; i < 12 && !tree; i++) {
            tree = place(level, "lakefruit_trees", ground.offset(5, 1, i % 3 - 1), 8200 + i);
        }
        for (int i = 0; i < 4; i++) {
            place(level, "warm_ring_grass", ground.offset(0, 1, 0), 8300 + i);
        }
        int grass = count(level, ground, 12, p -> level.getBlockState(p).is(SAContent.STONEGRASS.get()));
        final boolean t = tree;
        helper.succeedIf(() -> {
            helper.assertTrue(t, "no lakefruit tree by the pool");
            helper.assertTrue(grass > 5, "thick grass by the pool (" + grass + ")");
        });
    }

    /** Knobweed sap clears poison; a blackbane leaf poisons whoever eats it. */
    @GameTest(template = "empty", batch = "regions_herbs", timeoutTicks = 200)
    public static void knobweedSapHealsAndBlackbanePoisons(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        var pig = net.minecraft.world.entity.EntityType.PIG.create(level);
        pig.moveTo(helper.absoluteVec(new net.minecraft.world.phys.Vec3(2, 2, 2)));
        level.addFreshEntity(pig);
        SAContent.BLACKBANE_LEAF.get().finishUsingItem(new net.minecraft.world.item.ItemStack(SAContent.BLACKBANE_LEAF.get()), level, pig);
        helper.assertTrue(pig.hasEffect(net.minecraft.world.effect.MobEffects.POISON), "blackbane didn't poison");
        SAContent.KNOBWEED_SAP.get().finishUsingItem(new net.minecraft.world.item.ItemStack(SAContent.KNOBWEED_SAP.get()), level, pig);
        helper.assertFalse(pig.hasEffect(net.minecraft.world.effect.MobEffects.POISON), "knobweed sap didn't clear the poison");
        helper.assertTrue(pig.hasEffect(net.minecraft.world.effect.MobEffects.REGENERATION), "knobweed sap didn't help heal");
        SAContent.FIREMOSS_PINCH.get().finishUsingItem(new net.minecraft.world.item.ItemStack(SAContent.FIREMOSS_PINCH.get()), level, pig);
        helper.assertTrue(pig.hasEffect(net.minecraft.world.effect.MobEffects.DAMAGE_RESISTANCE), "firemoss didn't dull pain");
        SAContent.FIREMOSS_PINCH.get().finishUsingItem(new net.minecraft.world.item.ItemStack(SAContent.FIREMOSS_PINCH.get()), level, pig);
        helper.assertTrue(pig.hasEffect(net.minecraft.world.effect.MobEffects.CONFUSION), "a second pinch of firemoss didn't leave it reeling");
        SAContent.RIDGEBARK_STRIP.get().finishUsingItem(new net.minecraft.world.item.ItemStack(SAContent.RIDGEBARK_STRIP.get()), level, pig);
        helper.assertTrue(pig.hasEffect(net.minecraft.world.effect.MobEffects.MOVEMENT_SPEED), "ridgebark didn't quicken");
        SAContent.WINTERWORT_OIL.get().finishUsingItem(new net.minecraft.world.item.ItemStack(SAContent.WINTERWORT_OIL.get()), level, pig);
        helper.assertTrue(pig.hasEffect(net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN), "winterwort oil didn't sedate");
        BlockPos fire = helper.absolutePos(new BlockPos(5, 2, 5));
        level.setBlock(fire.below(), Blocks.STONE.defaultBlockState(), 2);
        level.setBlock(fire, Blocks.CAMPFIRE.defaultBlockState(), 2);
        var player = helper.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        var sprig = new net.minecraft.world.item.ItemStack(SAContent.TRUTHBERRY_SPRIG.get());
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, sprig);
        sprig.useOn(new net.minecraft.world.item.context.UseOnContext(player, net.minecraft.world.InteractionHand.MAIN_HAND,
                new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(fire), net.minecraft.core.Direction.UP, fire, false)));
        helper.assertTrue(!level.getEntitiesOfClass(net.minecraft.world.entity.AreaEffectCloud.class, new net.minecraft.world.phys.AABB(fire).inflate(2)).isEmpty(),
                "a truthberry sprig on a campfire made no smoke");
        helper.assertTrue(level.getServer().getRecipeManager().byKey(StormlightArchive.id("breachtree_cloth")).isPresent(),
                "no recipe spins breachtree cotton into cloth");
        pig.discard();
        helper.succeed();
    }

    /** Hexi: a nomad camp, hide tents and a fire pit, sheltered by a windbreak on the east. */
    @GameTest(template = "empty", batch = "regions_nomads", timeoutTicks = 200)
    public static void nomadCampsShelterInTheLee(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = meadow(helper);
        BlockPos centre = new BlockPos((ground.getX() >> 4) * 16 + 8, ground.getY(), (ground.getZ() >> 4) * 16 + 8);
        for (BlockPos p : BlockPos.betweenClosed(centre.offset(-12, -2, -12), centre.offset(12, 0, 12))) {
            level.setBlock(p, Blocks.STONE.defaultBlockState(), 2);
        }
        for (BlockPos p : BlockPos.betweenClosed(centre.offset(-12, 1, -12), centre.offset(12, 5, 12))) {
            level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
        }
        place(level, "nomad_camps", centre.above(), 8500);
        int hide = 0, eastWall = 0, westWall = 0, fire = 0;
        for (BlockPos p : BlockPos.betweenClosed(centre.offset(-12, 0, -12), centre.offset(12, 4, 12))) {
            var s = level.getBlockState(p);
            if (s.is(Blocks.BROWN_WOOL)) hide++;
            if (s.is(Blocks.CAMPFIRE)) fire++;
            if (s.is(Blocks.COBBLESTONE)) {
                if (p.getX() > centre.getX() + 2) eastWall++;
                if (p.getX() < centre.getX() - 2) westWall++;
            }
        }
        final int h = hide, e = eastWall, w = westWall, f = fire;
        helper.succeedIf(() -> {
            helper.assertTrue(h >= 16, "hide tents (" + h + ")");
            helper.assertTrue(f == 1, "a fire pit (" + f + ")");
            helper.assertTrue(e > 8 && w == 0, "a windbreak on the east only (" + e + " east, " + w + " west)");
        });
    }

    /** The Purelake: a village of cottages stood in the water, floors flooded, with a raised table, traps and rafts. */
    @GameTest(template = "empty", batch = "regions_purelake_village", timeoutTicks = 200)
    public static void purelakeCottagesHaveFloodedFloors(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = meadow(helper);
        BlockPos centre = new BlockPos((ground.getX() >> 4) * 16 + 8, ground.getY(), (ground.getZ() >> 4) * 16 + 8);
        for (BlockPos p : BlockPos.betweenClosed(centre.offset(-24, -2, -24), centre.offset(24, 0, 24))) {
            level.setBlock(p, Blocks.STONE.defaultBlockState(), 2);
        }
        for (BlockPos p : BlockPos.betweenClosed(centre.offset(-24, 1, -24), centre.offset(24, 1, 24))) {
            level.setBlock(p, Blocks.WATER.defaultBlockState(), 2);
        }
        for (BlockPos p : BlockPos.betweenClosed(centre.offset(-24, 2, -24), centre.offset(24, 8, 24))) {
            level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
        }
        place(level, "purelake_villages", centre.offset(0, 2, 0), 4242);
        int walls = 0, floodedInside = 0, tables = 0, stakes = 0, rafts = 0;
        for (BlockPos p : BlockPos.betweenClosed(centre.offset(-24, 1, -24), centre.offset(24, 5, 24))) {
            var s = level.getBlockState(p);
            if (s.is(net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(com.porcupinestudios.stormlight.StormlightArchive.id("lakebed_stone")))) walls++;
            if (s.is(Blocks.MANGROVE_SLAB)) tables++;
            if (s.is(Blocks.MANGROVE_FENCE) && s.getValue(net.minecraft.world.level.block.FenceBlock.WATERLOGGED)) stakes++;
            if (s.is(Blocks.OAK_SLAB)) rafts++;
            // water on the floor under a roof: a flooded cottage floor
            if (p.getY() == centre.getY() + 1 && s.is(Blocks.WATER) && level.getBlockState(p.above(3)).is(Blocks.SPRUCE_SLAB)) {
                floodedInside++;
            }
        }
        final int w = walls, f = floodedInside, t = tables, st = stakes, r = rafts;
        helper.succeedIf(() -> {
            helper.assertTrue(w >= 40, "cottage walls (" + w + ")");
            helper.assertTrue(f >= 9, "flooded floors under roofs (" + f + ")");
            helper.assertTrue(t >= 3, "raised tables (" + t + ")");
            helper.assertTrue(st >= 8, "fish trap stakes and table legs (" + st + ")");
            helper.assertTrue(r >= 3, "rafts (" + r + ")");
        });
    }

    /**
     * Urithiru, small: tiers stepping in toward a flat east face, banded strata walls with windows, a shaft through the
     * middle, furrowed terraces, and the ring of Oathgate platforms before it.
     */
    @GameTest(template = "empty", batch = "regions_urithiru", timeoutTicks = 400)
    public static void urithiruRisesInTiers(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = meadow(helper);
        BlockPos centre = new BlockPos((ground.getX() >> 4) * 16 + 8, ground.getY() + 8, (ground.getZ() >> 4) * 16 + 8);
        int R = 62;
        for (BlockPos p : BlockPos.betweenClosed(centre.offset(-R, -6, -R), centre.offset(R, 34, R))) {
            level.setBlock(p, p.getY() < centre.getY() ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState(), 2);
        }
        java.util.List<net.minecraft.world.level.block.state.BlockState> strata = new java.util.ArrayList<>();
        for (String c : new String[] {"brown", "yellow", "red", "orange", "emerald"}) {
            strata.add(net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(com.porcupinestudios.stormlight.StormlightArchive.id("strata_" + c)).defaultBlockState());
        }
        var lamp = net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(com.porcupinestudios.stormlight.StormlightArchive.id("sphere_lamp")).defaultBlockState();
        var config = new com.porcupinestudios.stormlight.world.UrithiruFeature.Config(centre.getX(), centre.getZ(), centre.getY(), 40, 3, 8, 4,
                strata, Blocks.SMOOTH_STONE.defaultBlockState(), Blocks.LIGHT_BLUE_STAINED_GLASS.defaultBlockState(), lamp,
                Blocks.COARSE_DIRT.defaultBlockState(), Blocks.SMOOTH_STONE.defaultBlockState(), Blocks.POLISHED_ANDESITE.defaultBlockState(), 5, Blocks.CHISELED_STONE_BRICKS.defaultBlockState());
        var feature = new com.porcupinestudios.stormlight.world.UrithiruFeature();
        for (int cx = (centre.getX() - R + 2) >> 4; cx <= (centre.getX() + R - 2) >> 4; cx++) {
            for (int cz = (centre.getZ() - R + 2) >> 4; cz <= (centre.getZ() + R - 2) >> 4; cz++) {
                feature.place(new net.minecraft.world.level.levelgen.feature.FeaturePlaceContext<>(java.util.Optional.empty(), level,
                        level.getChunkSource().getGenerator(), net.minecraft.util.RandomSource.create(1),
                        new BlockPos(cx * 16, centre.getY(), cz * 16), config));
            }
        }
        int strataN = 0, glass = 0, furrow = 0, pads = 0, east = 0, lamps = 0;
        for (BlockPos p : BlockPos.betweenClosed(centre.offset(-R, -2, -R), centre.offset(R, 34, R))) {
            var s = level.getBlockState(p);
            int dx = p.getX() - centre.getX();
            if (strata.contains(s)) strataN++;
            if (s.is(Blocks.LIGHT_BLUE_STAINED_GLASS)) { glass++; if (dx == 0) east++; }
            if (s.is(Blocks.COARSE_DIRT)) furrow++;
            if (s.is(Blocks.POLISHED_ANDESITE) && dx > 0) pads++;
            if (s.is(lamp.getBlock())) lamps++;
        }
        boolean shaftOpen = level.getBlockState(centre.offset(-8, 12, 0)).isAir() && level.getBlockState(centre.offset(-8, 4, 0)).isAir();
        boolean topClear = level.getBlockState(centre.offset(-10, 27, 0)).isAir();
        boolean stepped = !level.getBlockState(centre.offset(-36, 4, 0)).isAir() && level.getBlockState(centre.offset(-36, 12, 0)).isAir();
        for (BlockPos p : BlockPos.betweenClosed(centre.offset(-R, -6, -R), centre.offset(R, 34, R))) {
            level.setBlock(p, p.getY() < helper.absolutePos(BlockPos.ZERO).getY() ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState(), 2);
        }
        final int st = strataN, g = glass, f = furrow, pa = pads, e = east, la = lamps;
        helper.succeedIf(() -> {
            helper.assertTrue(st >= 2000, "strata walls (" + st + ")");
            helper.assertTrue(g >= 300, "windows (" + g + ")");
            helper.assertTrue(e >= 100, "glazed bays on the flat east face (" + e + ")");
            helper.assertTrue(f >= 100, "furrowed terraces (" + f + ")");
            helper.assertTrue(pa >= 300, "Oathgate platforms (" + pa + ")");
            helper.assertTrue(la >= 20, "lamps inside (" + la + ")");
            helper.assertTrue(shaftOpen, "the shaft is open through the middle");
            helper.assertTrue(topClear, "nothing above the top tier");
            helper.assertTrue(stepped, "the tiers step in");
        });
    }

    /**
     * The Purelake: the Skybreakers' stronghold, a walled basalt compound with barracks, barred cells, a spire with ledges
     * for flying drills, and a pier out over the lake with barrels sunk beside it.
     */
    @GameTest(template = "empty", batch = "regions_skybreaker_compound", timeoutTicks = 300)
    public static void skybreakersTrainOnTheLake(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = meadow(helper);
        BlockPos centre = new BlockPos((ground.getX() >> 4) * 16 + 8, ground.getY() + 8, (ground.getZ() >> 4) * 16 + 8);
        for (BlockPos p : BlockPos.betweenClosed(centre.offset(-28, -6, -28), centre.offset(36, 50, 72))) {
            boolean lake = p.getZ() - centre.getZ() > 32;
            level.setBlock(p, p.getY() < centre.getY() - (lake ? 2 : 0) ? Blocks.STONE.defaultBlockState()
                    : lake && p.getY() == centre.getY() - 2 ? Blocks.WATER.defaultBlockState() : Blocks.AIR.defaultBlockState(), 2);
        }
        var config = new com.porcupinestudios.stormlight.world.SkybreakerCompoundFeature.Config(centre.getX(), centre.getZ(), centre.getY(),
                Blocks.SMOOTH_BASALT.defaultBlockState(), Blocks.POLISHED_BASALT.defaultBlockState(), Blocks.POLISHED_DEEPSLATE.defaultBlockState(),
                Blocks.PACKED_MUD.defaultBlockState(), Blocks.DARK_OAK_PLANKS.defaultBlockState(), Blocks.DARK_OAK_FENCE.defaultBlockState(),
                Blocks.IRON_BARS.defaultBlockState(), Blocks.LANTERN.defaultBlockState(), Blocks.BARREL.defaultBlockState(),
                Blocks.POLISHED_DEEPSLATE_SLAB.defaultBlockState(), java.util.List.of(Blocks.RED_CARPET.defaultBlockState()));
        var feature = new com.porcupinestudios.stormlight.world.SkybreakerCompoundFeature();
        for (int cx = (centre.getX() - 26) >> 4; cx <= (centre.getX() + 34) >> 4; cx++) {
            for (int cz = (centre.getZ() - 26) >> 4; cz <= (centre.getZ() + 70) >> 4; cz++) {
                feature.place(new net.minecraft.world.level.levelgen.feature.FeaturePlaceContext<>(java.util.Optional.empty(), level,
                        level.getChunkSource().getGenerator(), net.minecraft.util.RandomSource.create(1),
                        new BlockPos(cx * 16, centre.getY(), cz * 16), config));
            }
        }
        int basalt = 0, bars = 0, deck = 0, sunk = 0, ledges = 0, tall = 0, pouches = 0;
        for (BlockPos p : BlockPos.betweenClosed(centre.offset(-28, -6, -28), centre.offset(36, 50, 72))) {
            var s = level.getBlockState(p);
            if (s.is(Blocks.SMOOTH_BASALT)) { basalt++; if (p.getY() > centre.getY() + 30) tall++; }
            if (s.is(Blocks.IRON_BARS)) bars++;
            if (s.is(Blocks.DARK_OAK_PLANKS)) deck++;
            if (s.is(Blocks.BARREL)) sunk++;
            if (s.is(Blocks.POLISHED_DEEPSLATE_SLAB)) ledges++;
            if (s.is(Blocks.RED_CARPET)) pouches++;
        }
        for (BlockPos p : BlockPos.betweenClosed(centre.offset(-28, -6, -28), centre.offset(36, 50, 72))) {
            level.setBlock(p, p.getY() < helper.absolutePos(BlockPos.ZERO).getY() ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState(), 2);
        }
        final int b = basalt, ba = bars, d = deck, s = sunk, l = ledges, t = tall, po = pouches;
        helper.succeedIf(() -> {
            helper.assertTrue(b >= 1200, "basalt walls and halls (" + b + ")");
            helper.assertTrue(ba >= 20, "barred cells (" + ba + ")");
            helper.assertTrue(t >= 50, "a tall spire (" + t + ")");
            helper.assertTrue(l >= 15, "ledges for flying drills (" + l + ")");
            helper.assertTrue(d >= 60, "a pier over the lake (" + d + ")");
            helper.assertTrue(s >= 2, "barrels sunk for the squires to fetch (" + s + ")");
            helper.assertTrue(po >= 10, "powder pouches on poles in the lake (" + po + ")");
        });
    }

    /**
     * Marat: Rossen Dar, a small copy: courtyard houses of dried crem, a canopied bazaar by the harbour, crem piers into
     * the sea, and walled villas of crem round grain gardens in the north.
     */
    @GameTest(template = "empty", batch = "regions_rossen_dar", timeoutTicks = 400)
    public static void rossenDarTradesInCrem(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = meadow(helper);
        BlockPos centre = new BlockPos((ground.getX() >> 4) * 16 + 8, ground.getY() + 8, (ground.getZ() >> 4) * 16 + 8);
        int R = 70, W = 35;
        for (BlockPos p : BlockPos.betweenClosed(centre.offset(-R - 4, -10, -R - 4), centre.offset(R + 4, 30, R + 34))) {
            boolean sea = p.getZ() - centre.getZ() > W;
            level.setBlock(p, p.getY() < centre.getY() - (sea ? 5 : 0) ? Blocks.STONE.defaultBlockState()
                    : sea && p.getY() < centre.getY() ? Blocks.WATER.defaultBlockState() : Blocks.AIR.defaultBlockState(), 2);
        }
        var dried = net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(com.porcupinestudios.stormlight.StormlightArchive.id("dried_crem")).defaultBlockState();
        var hard = net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(com.porcupinestudios.stormlight.StormlightArchive.id("hardened_crem")).defaultBlockState();
        var fresh = net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(com.porcupinestudios.stormlight.StormlightArchive.id("crem")).defaultBlockState();
        var config = new com.porcupinestudios.stormlight.world.RossenDarFeature.Config(centre.getX(), centre.getZ(), R, centre.getY(),
                dried, hard, fresh, Blocks.PACKED_MUD.defaultBlockState(), Blocks.WHEAT.defaultBlockState(),
                java.util.List.of(Blocks.ORANGE_WOOL.defaultBlockState()), java.util.List.of(Blocks.BARREL.defaultBlockState()), "courtyard", 0);
        var feature = new com.porcupinestudios.stormlight.world.RossenDarFeature();
        for (int cx = (centre.getX() - R - 2) >> 4; cx <= (centre.getX() + R + 2) >> 4; cx++) {
            for (int cz = (centre.getZ() - R - 2) >> 4; cz <= (centre.getZ() + R + 32) >> 4; cz++) {
                feature.place(new net.minecraft.world.level.levelgen.feature.FeaturePlaceContext<>(java.util.Optional.empty(), level,
                        level.getChunkSource().getGenerator(), net.minecraft.util.RandomSource.create(1),
                        new BlockPos(cx * 16, centre.getY(), cz * 16), config));
            }
        }
        int driedN = 0, freshN = 0, canopy = 0, wares = 0, grain = 0, pier = 0;
        for (BlockPos p : BlockPos.betweenClosed(centre.offset(-R - 4, -6, -R - 4), centre.offset(R + 4, 30, R + 34))) {
            var s = level.getBlockState(p);
            int dz = p.getZ() - centre.getZ();
            if (s.is(dried.getBlock())) driedN++;
            if (s.is(fresh.getBlock())) freshN++;
            if (s.is(Blocks.ORANGE_WOOL)) canopy++;
            if (s.is(Blocks.BARREL)) wares++;
            if (s.is(Blocks.WHEAT)) grain++;
            if (s.is(hard.getBlock()) && dz > W + 3 && p.getY() == centre.getY() - 1) pier++;
        }
        for (BlockPos p : BlockPos.betweenClosed(centre.offset(-R - 4, -10, -R - 4), centre.offset(R + 4, 30, R + 34))) {
            level.setBlock(p, p.getY() < helper.absolutePos(BlockPos.ZERO).getY() ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState(), 2);
        }
        final int d = driedN, f = freshN, ca = canopy, wa = wares, g = grain, pi = pier;
        helper.succeedIf(() -> {
            helper.assertTrue(d >= 2000, "dried-crem houses (" + d + ")");
            helper.assertTrue(f >= 150, "fresh-crem villas (" + f + ")");
            helper.assertTrue(ca >= 30, "bazaar canopies (" + ca + ")");
            helper.assertTrue(wa >= 10, "wares on the stalls (" + wa + ")");
            helper.assertTrue(g >= 10, "grain in the villa gardens (" + g + ")");
            helper.assertTrue(pi >= 20, "piers into the sea (" + pi + ")");
        });
    }

    /**
     * The Frostlands: a frostleaf bush sheds leaves a few blocks off, and fallen leaves root as new bushes, or wither
     * where the bushes are already crowded (WoR 17).
     */
    @GameTest(template = "empty", batch = "regions_frostleaf", timeoutTicks = 200)
    public static void frostleafLeavesRootAsNewShoots(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = meadow(helper);
        for (BlockPos p : BlockPos.betweenClosed(ground.offset(-10, -1, -10), ground.offset(10, 6, 10))) {
            level.setBlock(p, p.getY() < ground.getY() ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState(), 2);
        }
        var bush = com.porcupinestudios.stormlight.SAContent.FROSTLEAF.get();
        var leaf = com.porcupinestudios.stormlight.SAContent.FROSTLEAF_FALLEN.get();
        level.setBlock(ground, bush.defaultBlockState(), 2);
        var random = net.minecraft.util.RandomSource.create(5);
        for (int i = 0; i < 400; i++) {
            level.getBlockState(ground).randomTick(level, ground, random);
        }
        java.util.List<BlockPos> leaves = new java.util.ArrayList<>();
        for (BlockPos p : BlockPos.betweenClosed(ground.offset(-10, -1, -10), ground.offset(10, 3, 10))) {
            if (level.getBlockState(p).is(leaf)) leaves.add(p.immutable());
        }
        int fell = leaves.size();
        for (int i = 0; i < 200; i++) {
            for (BlockPos p : leaves) {
                if (level.getBlockState(p).is(leaf)) level.getBlockState(p).randomTick(level, p, random);
            }
        }
        int bushes = 0;
        for (BlockPos p : BlockPos.betweenClosed(ground.offset(-10, -1, -10), ground.offset(10, 3, 10))) {
            if (level.getBlockState(p).is(bush) && !p.equals(ground)) bushes++;
        }
        // crowded: a leaf among five bushes withers rather than roots
        BlockPos c = ground.offset(0, 0, 8);
        for (int[] o : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}}) {
            level.setBlock(c.offset(o[0], 0, o[1]), bush.defaultBlockState(), 2);
        }
        level.setBlock(c, leaf.defaultBlockState(), 2);
        for (int i = 0; i < 300 && level.getBlockState(c).is(leaf); i++) {
            level.getBlockState(c).randomTick(level, c, random);
        }
        boolean crowdedRooted = level.getBlockState(c).is(bush);
        final int f = fell, b = bushes;
        helper.succeedIf(() -> {
            helper.assertTrue(f >= 5, "leaves shed (" + f + ")");
            helper.assertTrue(b >= 1, "fallen leaves rooted as bushes (" + b + ")");
            helper.assertTrue(!crowdedRooted, "no rooting among crowded bushes");
        });
    }

    /**
     * The Frostlands: crustspine stands in stalks a few blocks high, its green tips can pull in, and it is brittle:
     * something running through snaps it and the stalk above crumbles, while something walking slowly passes.
     */
    @GameTest(template = "empty", batch = "regions_crustspine", timeoutTicks = 100)
    public static void crustspineSnapsWhenRunThrough(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        var spine = com.porcupinestudios.stormlight.SAContent.CRUSTSPINE.get();
        BlockPos base = helper.absolutePos(new BlockPos(1, 1, 1));
        level.setBlock(base.below(), Blocks.STONE.defaultBlockState(), 3);
        for (int i = 0; i < 4; i++) {
            level.setBlock(base.above(i), spine.defaultBlockState(), 3);
        }
        helper.assertTrue(spine.defaultBlockState().hasProperty(com.porcupinestudios.stormlight.block.RetractingPlantBlock.DRAWN),
                "crustspine tips can draw in");
        helper.assertTrue(spine.defaultBlockState().canSurvive(level, base.above(4)), "a segment stands on a segment");
        var walker = net.minecraft.world.entity.EntityType.ZOMBIE.create(level);
        walker.setPos(base.getX() + 0.5, base.getY() + 1, base.getZ() + 0.5);
        walker.setDeltaMovement(0.1, 0, 0);
        level.getBlockState(base.above()).entityInside(level, base.above(), walker);
        helper.assertTrue(level.getBlockState(base.above(3)).is(spine), "a slow walker passes through");
        walker.setDeltaMovement(0.35, 0, 0);
        level.getBlockState(base.above()).entityInside(level, base.above(), walker);
        helper.succeedWhen(() -> {
            helper.assertTrue(level.getBlockState(base).is(spine), "the stump below the snap stands");
            for (int i = 1; i < 4; i++) {
                helper.assertTrue(level.getBlockState(base.above(i)).isAir(), "segment " + i + " snapped or crumbled");
            }
        });
    }

    /**
     * Kharbranth: a crack in a mountain open to the harbour, daub houses on its terraces with bells, the Conclave in the
     * rock at its end and the Palanaeum's shelves in a pit beneath it, piers at the mouth.
     */
    @GameTest(template = "empty", batch = "regions_kharbranth", timeoutTicks = 200)
    public static void kharbranthRingsWithBells(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = meadow(helper);
        BlockPos mouth = new BlockPos((ground.getX() >> 4) * 16 + 8, ground.getY() + 8, (ground.getZ() >> 4) * 16 + 8);
        int W = 50, L = 100, SEA = 26;
        BlockPos lo = mouth.offset(-W - 32, -32, -L - 64), hi = mouth.offset(W + 32, 90, SEA + 2);
        for (BlockPos p : BlockPos.betweenClosed(lo, hi)) {
            boolean sea = p.getZ() - mouth.getZ() > 0;
            level.setBlock(p, p.getY() < mouth.getY() - (sea ? 5 : 0) ? Blocks.STONE.defaultBlockState()
                    : sea && p.getY() < mouth.getY() ? Blocks.WATER.defaultBlockState() : Blocks.AIR.defaultBlockState(), 2);
        }
        var lamp = com.porcupinestudios.stormlight.SAContent.SPHERE_LAMP.get().defaultBlockState();
        var layout = new com.porcupinestudios.stormlight.world.KharbranthPlan.Layout(mouth.getX(), mouth.getZ(), mouth.getY(), W, L, 8, 3, 70, 12, 24, 2, 2, 16, 22, 12, new com.porcupinestudios.stormlight.world.KharbranthPlan.Port(new com.porcupinestudios.stormlight.world.KharbranthPlan.Range(10, 16), new com.porcupinestudios.stormlight.world.KharbranthPlan.Range(6, 8), new com.porcupinestudios.stormlight.world.KharbranthPlan.Range(8, 14), new com.porcupinestudios.stormlight.world.KharbranthPlan.Range(25, 35), new com.porcupinestudios.stormlight.world.KharbranthPlan.Range(20, 30), new com.porcupinestudios.stormlight.world.KharbranthPlan.Range(3, 5), new com.porcupinestudios.stormlight.world.KharbranthPlan.Range(12, 30), new com.porcupinestudios.stormlight.world.KharbranthPlan.Range(10, 20), new com.porcupinestudios.stormlight.world.KharbranthPlan.Range(4, 6), new com.porcupinestudios.stormlight.world.KharbranthPlan.Range(60, 90), new com.porcupinestudios.stormlight.world.KharbranthPlan.Range(8, 10), 4, 1 / 15f));
        var palette = new com.porcupinestudios.stormlight.world.KharbranthFeature.Palette(Blocks.ANDESITE.defaultBlockState(),
                Blocks.TUFF.defaultBlockState(), Blocks.SNOW_BLOCK.defaultBlockState(), Blocks.STONE_BRICKS.defaultBlockState(),
                Blocks.POLISHED_ANDESITE.defaultBlockState(), Blocks.SMOOTH_STONE.defaultBlockState(), Blocks.GLASS_PANE.defaultBlockState(),
                Blocks.SPRUCE_DOOR.defaultBlockState(), Blocks.BOOKSHELF.defaultBlockState(), lamp, Blocks.ANDESITE_WALL.defaultBlockState(),
                Blocks.SPRUCE_SLAB.defaultBlockState(), Blocks.SPRUCE_LOG.defaultBlockState(), Blocks.WHITE_TERRACOTTA.defaultBlockState(),
                java.util.List.of(Blocks.FERN.defaultBlockState()));
        var detail = new com.porcupinestudios.stormlight.world.KharbranthFeature.Detail(Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState(),
                Blocks.SPRUCE_TRAPDOOR.defaultBlockState(), Blocks.SPRUCE_SLAB.defaultBlockState(), java.util.List.of(Blocks.FLOWER_POT.defaultBlockState()),
                java.util.List.of(Blocks.BARREL.defaultBlockState()), Blocks.STONE_BRICK_STAIRS.defaultBlockState()
                        .setValue(net.minecraft.world.level.block.StairBlock.HALF, net.minecraft.world.level.block.state.properties.Half.TOP),
                Blocks.STONE_BRICK_SLAB.defaultBlockState(), Blocks.SPRUCE_SLAB.defaultBlockState(), java.util.List.of(Blocks.WHITE_WOOL.defaultBlockState()),
                java.util.List.of(java.util.List.of(Blocks.RED_TERRACOTTA.defaultBlockState()), java.util.List.of(Blocks.ORANGE_TERRACOTTA.defaultBlockState())),
                java.util.List.of(1, 1), Blocks.CHAIN.defaultBlockState(), Blocks.IRON_DOOR.defaultBlockState(),
                Blocks.CALCITE.defaultBlockState(), Blocks.CUT_COPPER.defaultBlockState());
        var terrace = new com.porcupinestudios.stormlight.world.KharbranthFeature.Terrace(Blocks.DEEPSLATE_BRICKS.defaultBlockState(),
                Blocks.TUFF_BRICKS.defaultBlockState(), 0.3f, Blocks.CALCITE.defaultBlockState(), Blocks.DEEPSLATE_BRICK_STAIRS.defaultBlockState(), 5, 7);
        var rock = new com.porcupinestudios.stormlight.world.KharbranthFeature.Rock(java.util.List.of(Blocks.STONE.defaultBlockState()), 0.25f,
                java.util.List.of(Blocks.TUFF.defaultBlockState(), Blocks.DEEPSLATE.defaultBlockState()), 25, 0.15f,
                java.util.List.of(Blocks.CALCITE.defaultBlockState(), Blocks.DIORITE.defaultBlockState()), 60, 0.1f,
                Blocks.GRAVEL.defaultBlockState(), 60, 2);
        var slide = new com.porcupinestudios.stormlight.world.KharbranthFeature.Slide(java.util.List.of(Blocks.COBBLESTONE.defaultBlockState()),
                12, 1f, 0.2f, 2, 80);
        var config = new com.porcupinestudios.stormlight.world.KharbranthFeature.Config(layout, palette, detail, terrace, rock, slide);
        var feature = new com.porcupinestudios.stormlight.world.KharbranthFeature();
        for (int cx = lo.getX() >> 4; cx <= hi.getX() >> 4; cx++) {
            for (int cz = lo.getZ() >> 4; cz <= hi.getZ() >> 4; cz++) {
                feature.place(new net.minecraft.world.level.levelgen.feature.FeaturePlaceContext<>(java.util.Optional.empty(), level,
                        level.getChunkSource().getGenerator(), net.minecraft.util.RandomSource.create(1),
                        new BlockPos(cx * 16, mouth.getY(), cz * 16), config));
            }
        }
        int daub = 0, bells = 0, shelves = 0, lamps = 0, piers = 0, stairs = 0, high = 0, hosp = 0, slid = 0, slidEast = 0;
        for (BlockPos p : BlockPos.betweenClosed(lo, hi)) {
            var s = level.getBlockState(p);
            if (s.is(Blocks.RED_TERRACOTTA) || s.is(Blocks.ORANGE_TERRACOTTA)) daub++;
            if (s.is(Blocks.BELL)) bells++;
            if (s.is(Blocks.BOOKSHELF)) shelves++;
            if (s.is(lamp.getBlock())) lamps++;
            if (s.is(Blocks.SPRUCE_LOG) && p.getZ() > mouth.getZ()) piers++;
            if (s.is(Blocks.STONE_BRICK_STAIRS)) stairs++;
            if (s.is(Blocks.WHITE_TERRACOTTA)) hosp++;
            if (s.is(Blocks.ANDESITE) && p.getY() > mouth.getY() + 20) high++;
            if (s.is(Blocks.COBBLESTONE)) { slid++; if (p.getX() > mouth.getX()) slidEast++; }
        }
        for (BlockPos p : BlockPos.betweenClosed(lo, hi)) {
            level.setBlock(p, p.getY() < helper.absolutePos(BlockPos.ZERO).getY() ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState(), 2);
        }
        final int d = daub, b = bells, sh = shelves, la = lamps, pi = piers, st = stairs, hi2 = high, ho = hosp, sl = slid, se = slidEast;
        helper.succeedIf(() -> {
            helper.assertTrue(d >= 250, "daub houses (" + d + ") bells " + b + " shelves " + sh + " lamps " + la + " piers " + pi + " stairs " + st + " mountain " + hi2);
            helper.assertTrue(b >= 3, "bells (" + b + ") daub " + d);
            helper.assertTrue(sh >= 100, "Palanaeum shelves (" + sh + ")");
            helper.assertTrue(la >= 10, "lamps in the Conclave and Palanaeum (" + la + ")");
            helper.assertTrue(pi >= 6, "piers into the harbour (" + pi + ")");
            helper.assertTrue(st >= 6, "the stair street (" + st + ")");
            helper.assertTrue(hi2 >= 500, "the mountain round the crack (" + hi2 + ")");
            helper.assertTrue(ho >= 150, "the hospital (" + ho + ")");
            helper.assertTrue(sl >= 20 && se * 4 >= sl * 3, "rockslides on the east slopes (" + se + " of " + sl + ")");
        });
    }

    /** Herdaz: an occupiers' camp, a square of ditch and stakes round rows of canvas tents, a red pavilion and a chull pen. */
    @GameTest(template = "empty", batch = "regions_occupation_camp", timeoutTicks = 200)
    public static void occupationCampsHoldHerdaz(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = meadow(helper);
        BlockPos centre = new BlockPos((ground.getX() >> 4) * 16 + 8, ground.getY(), (ground.getZ() >> 4) * 16 + 8);
        for (BlockPos p : BlockPos.betweenClosed(centre.offset(-24, -3, -24), centre.offset(24, 14, 24))) {
            level.setBlock(p, p.getY() <= centre.getY() ? Blocks.GRANITE.defaultBlockState() : Blocks.AIR.defaultBlockState(), 2);
        }
        place(level, "occupation_camps", centre.above(), 778);
        int canvas = 0, red = 0, stakes = 0, pen = 0, fires = 0, ditch = 0;
        for (BlockPos p : BlockPos.betweenClosed(centre.offset(-24, -1, -24), centre.offset(24, 14, 24))) {
            var s = level.getBlockState(p);
            if (s.is(Blocks.LIGHT_GRAY_WOOL)) canvas++;
            if (s.is(Blocks.RED_WOOL)) red++;
            if (s.is(Blocks.DARK_OAK_FENCE)) stakes++;
            if (s.is(Blocks.SPRUCE_FENCE)) pen++;
            if (s.is(Blocks.CAMPFIRE)) fires++;
            if (p.getY() == centre.getY() && s.isAir()) ditch++;
        }
        int chulls = level.getEntitiesOfClass(com.porcupinestudios.stormlight.entity.Chull.class,
                new net.minecraft.world.phys.AABB(centre).inflate(24)).size();
        level.getEntitiesOfClass(com.porcupinestudios.stormlight.entity.Chull.class,
                new net.minecraft.world.phys.AABB(centre).inflate(24)).forEach(e -> e.discard());
        for (BlockPos p : BlockPos.betweenClosed(centre.offset(-24, -3, -24), centre.offset(24, 14, 24))) {
            level.setBlock(p, p.getY() < helper.absolutePos(BlockPos.ZERO).getY() ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState(), 2);
        }
        final int cv = canvas, r = red, st = stakes, pe = pen, f = fires, d = ditch, ch = chulls;
        helper.succeedIf(() -> {
            helper.assertTrue(cv >= 150, "canvas tents (" + cv + ")");
            helper.assertTrue(r >= 60, "the officers' pavilion (" + r + ")");
            helper.assertTrue(st >= 60, "a line of stakes (" + st + ")");
            helper.assertTrue(pe >= 20, "a chull pen (" + pe + ")");
            helper.assertTrue(f == 2, "two cookfires (" + f + ")");
            helper.assertTrue(d >= 120, "a ditch round it (" + d + ")");
            helper.assertTrue(ch == 2, "chulls in the pen (" + ch + ")");
        });
    }

    /** Shinovar: a farmstead all of timber and earth (no stone: the Shin hold it holy), with wheat, a pasture and sheep. */
    @GameTest(template = "empty", batch = "regions_shin_farmstead", timeoutTicks = 200)
    public static void shinFarmsteadsAreTimberAndEarth(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = meadow(helper);
        BlockPos centre = new BlockPos((ground.getX() >> 4) * 16 + 8, ground.getY(), (ground.getZ() >> 4) * 16 + 8);
        for (BlockPos p : BlockPos.betweenClosed(centre.offset(-24, -3, -24), centre.offset(24, -1, 24))) {
            level.setBlock(p, Blocks.DIRT.defaultBlockState(), 2);
        }
        for (BlockPos p : BlockPos.betweenClosed(centre.offset(-24, 0, -24), centre.offset(24, 0, 24))) {
            level.setBlock(p, Blocks.GRASS_BLOCK.defaultBlockState(), 2);
        }
        for (BlockPos p : BlockPos.betweenClosed(centre.offset(-24, 1, -24), centre.offset(24, 10, 24))) {
            level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
        }
        place(level, "shin_farmsteads", centre.above(), 777);
        int timber = 0, stone = 0, wheat = 0, fences = 0, roof = 0;
        for (BlockPos p : BlockPos.betweenClosed(centre.offset(-24, 0, -24), centre.offset(24, 10, 24))) {
            var s = level.getBlockState(p);
            if (s.is(Blocks.SPRUCE_PLANKS) || s.is(Blocks.DARK_OAK_LOG)) timber++;
            if (s.is(net.minecraft.tags.BlockTags.BASE_STONE_OVERWORLD) || s.is(Blocks.COBBLESTONE)) stone++;
            if (s.is(Blocks.WHEAT)) wheat++;
            if (s.is(Blocks.SPRUCE_FENCE)) fences++;
            if (s.is(Blocks.DARK_OAK_STAIRS)) roof++;
        }
        int sheep = level.getEntitiesOfClass(net.minecraft.world.entity.animal.Sheep.class,
                new net.minecraft.world.phys.AABB(centre).inflate(24)).size();
        final int t = timber, st = stone, w = wheat, f = fences, ro = roof, sh = sheep;
        helper.succeedIf(() -> {
            helper.assertTrue(t >= 50, "timber house (" + t + ")");
            helper.assertTrue(st == 0, "no stone (" + st + ")");
            helper.assertTrue(w >= 60, "wheat (" + w + ")");
            helper.assertTrue(f >= 28, "pasture fence (" + f + ")");
            helper.assertTrue(ro >= 30, "a pitched roof (" + ro + ")");
            helper.assertTrue(sh >= 3, "sheep (" + sh + ")");
        });
    }

    /** The Horneater Peaks: an Unkalaki hamlet of domed slate huts round a warm pool, doors toward the water. */
    @GameTest(template = "empty", batch = "regions_unkalaki", timeoutTicks = 200)
    public static void unkalakiHutsRingAWarmPool(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = meadow(helper);
        BlockPos centre = new BlockPos((ground.getX() >> 4) * 16 + 8, ground.getY(), (ground.getZ() >> 4) * 16 + 8);
        for (BlockPos p : BlockPos.betweenClosed(centre.offset(-24, -3, -24), centre.offset(24, 0, 24))) {
            level.setBlock(p, Blocks.STONE.defaultBlockState(), 2);
        }
        for (BlockPos p : BlockPos.betweenClosed(centre.offset(-24, 1, -24), centre.offset(24, 8, 24))) {
            level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
        }
        for (BlockPos p : BlockPos.betweenClosed(centre.offset(-4, -1, -4), centre.offset(4, 0, 4))) {
            level.setBlock(p, Blocks.WATER.defaultBlockState(), 2);
        }
        place(level, "unkalaki_towns", centre.above(), 31);
        var slate = net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(com.porcupinestudios.stormlight.StormlightArchive.id("horneater_slate"));
        int walls = 0, caps = 0, pots = 0;
        for (BlockPos p : BlockPos.betweenClosed(centre.offset(-24, 1, -24), centre.offset(24, 6, 24))) {
            var s = level.getBlockState(p);
            if (s.is(slate)) walls++;
            if (s.is(Blocks.POLISHED_DEEPSLATE)) caps++;
            if (s.is(Blocks.WATER_CAULDRON)) pots++;
        }
        final int w = walls, cp = caps, pt = pots;
        helper.succeedIf(() -> {
            helper.assertTrue(cp >= 3, "domed huts, one cap each (" + cp + ")");
            helper.assertTrue(w >= 3 * 25, "slate walls (" + w + ")");
            helper.assertTrue(pt >= 2, "cook pots by the doors (" + pt + ")");
        });
    }

    /**
     * Yeddaw (Tashikk): trenches cut into the rock in a spiral round the Indicium's mound, walls painted in colour
     * columns with doors up a step. A small copy of the city in the test area (the real one sits at its map label).
     */
    @GameTest(template = "empty", batch = "regions_yeddaw", timeoutTicks = 200)
    public static void yeddawIsCutIntoTheGround(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = meadow(helper);
        BlockPos centre = new BlockPos((ground.getX() >> 4) * 16 + 8, ground.getY(), (ground.getZ() >> 4) * 16 + 8);
        int R = 40;
        for (BlockPos p : BlockPos.betweenClosed(centre.offset(-R - 2, -12, -R - 2), centre.offset(R + 2, 0, R + 2))) {
            level.setBlock(p, Blocks.STONE.defaultBlockState(), 2);
        }
        for (BlockPos p : BlockPos.betweenClosed(centre.offset(-R - 2, 1, -R - 2), centre.offset(R + 2, 16, R + 2))) {
            level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
        }
        var config = new com.porcupinestudios.stormlight.world.YeddawFeature.Config(centre.getX(), centre.getZ(), R, 5, 12, 5,
                Blocks.SMOOTH_SANDSTONE.defaultBlockState(), Blocks.CHISELED_SANDSTONE.defaultBlockState(),
                Blocks.SANDSTONE_STAIRS.defaultBlockState(), SAContent.LEE_VINES.get().defaultBlockState(),
                SAContent.ROCKBUD.get().defaultBlockState(), SAContent.BRITTLES.get().defaultBlockState(),
                java.util.List.of(Blocks.ORANGE_TERRACOTTA.defaultBlockState(), Blocks.LIGHT_BLUE_TERRACOTTA.defaultBlockState()),
                Blocks.SPRUCE_PLANKS.defaultBlockState(), java.util.List.of(Blocks.DEAD_BUSH.defaultBlockState()));
        var feature = new com.porcupinestudios.stormlight.world.YeddawFeature();
        for (int cx = (centre.getX() - R) >> 4; cx <= (centre.getX() + R) >> 4; cx++) {
            for (int cz = (centre.getZ() - R) >> 4; cz <= (centre.getZ() + R) >> 4; cz++) {
                feature.place(new net.minecraft.world.level.levelgen.feature.FeaturePlaceContext<>(java.util.Optional.empty(), level,
                        level.getChunkSource().getGenerator(), net.minecraft.util.RandomSource.create(1),
                        new BlockPos(cx * 16, centre.getY() + 1, cz * 16), config));
            }
        }
        int floor = 0, paint = 0, indicium = 0, steps = 0, buds = 0;
        for (BlockPos p : BlockPos.betweenClosed(centre.offset(-R, -12, -R), centre.offset(R, 16, R))) {
            var s = level.getBlockState(p);
            if (s.is(Blocks.SMOOTH_SANDSTONE)) floor++;
            if (s.is(Blocks.ORANGE_TERRACOTTA) || s.is(Blocks.LIGHT_BLUE_TERRACOTTA)) paint++;
            if (s.is(Blocks.CHISELED_SANDSTONE) && p.getY() > centre.getY()) indicium++;
            if (s.is(Blocks.SANDSTONE_STAIRS)) steps++;
            if (s.is(SAContent.ROCKBUD.get())) buds++;
        }
        boolean outerTrench = com.porcupinestudios.stormlight.world.YeddawFeature.trench(config, centre.getX() + 18, centre.getZ());
        // the full-size city's plan (pure): garden bowls on the wall tops and a few bridges between them
        var full = new com.porcupinestudios.stormlight.world.YeddawFeature.Config(0, 0, 150, 7, 22, 7, config.floor(),
                config.indicium(), config.step(), config.vine(), config.crop(), config.brittle(), config.paints(), config.bridge(),
                config.garden());
        int bowls = 0, bridges = 0, dryBridges = 0;
        for (int x = -150; x <= 150; x++) {
            for (int z = -150; z <= 150; z++) {
                if (com.porcupinestudios.stormlight.world.YeddawFeature.bowl(full, x, z) > 0) bowls++;
                if (com.porcupinestudios.stormlight.world.YeddawFeature.bridge(full, x, z)) {
                    if (com.porcupinestudios.stormlight.world.YeddawFeature.trench(full, x, z)) bridges++; else dryBridges++;
                }
            }
        }
        final int bw = bowls, br = bridges;
        helper.assertTrue(bw >= 200, "garden bowls on the wall tops (" + bw + ")");
        helper.assertTrue(br >= 6, "bridges over the trenches (" + br + ")");
        final int f = floor, pt = paint, in = indicium, st = steps, b = buds;
        helper.succeedIf(() -> {
            helper.assertTrue(outerTrench, "the plaza ring round the Indicium is a trench");
            helper.assertTrue(f >= 400, "trench floors (" + f + ")");
            helper.assertTrue(pt >= 300, "painted walls (" + pt + ")");
            helper.assertTrue(in >= 200, "the Indicium's mound over the ground (" + in + ")");
            helper.assertTrue(st >= 3, "doors up a step (" + st + ")");
            helper.assertTrue(b >= 5, "rockbud farms on the flats (" + b + ")");
        });
    }

    /**
     * Sesemalex Dar (Emul): broad troughs on a grid round a sunken plaza with a dais, a lip along each trough's edge, a
     * drain crack with water down the middle, houses against the walls with roofs below the plain. A small copy.
     */
    @GameTest(template = "empty", batch = "regions_sesemalex", timeoutTicks = 200)
    public static void sesemalexDarSitsInTroughs(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = meadow(helper);
        BlockPos centre = new BlockPos((ground.getX() >> 4) * 16 + 8, ground.getY(), (ground.getZ() >> 4) * 16 + 8);
        centre = centre.above(16);          // room below for the troughs and their cracks
        int R = 56;
        for (BlockPos p : BlockPos.betweenClosed(centre.offset(-R - 2, -14, -R - 2), centre.offset(R + 2, 0, R + 2))) {
            level.setBlock(p, Blocks.STONE.defaultBlockState(), 2);
        }
        for (BlockPos p : BlockPos.betweenClosed(centre.offset(-R - 2, 1, -R - 2), centre.offset(R + 2, 6, R + 2))) {
            level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
        }
        var config = new com.porcupinestudios.stormlight.world.SesemalexDarFeature.Config(centre.getX(), centre.getZ(), R, 30, 6, 10,
                Blocks.POLISHED_GRANITE.defaultBlockState(), Blocks.BRICKS.defaultBlockState(),
                Blocks.CUT_RED_SANDSTONE.defaultBlockState(), Blocks.SMOOTH_STONE.defaultBlockState(),
                Blocks.CHISELED_STONE_BRICKS.defaultBlockState(), Blocks.LANTERN.defaultBlockState(),
                Blocks.SPRUCE_LOG.defaultBlockState());
        var feature = new com.porcupinestudios.stormlight.world.SesemalexDarFeature();
        for (int cx = (centre.getX() - R) >> 4; cx <= (centre.getX() + R) >> 4; cx++) {
            for (int cz = (centre.getZ() - R) >> 4; cz <= (centre.getZ() + R) >> 4; cz++) {
                feature.place(new net.minecraft.world.level.levelgen.feature.FeaturePlaceContext<>(java.util.Optional.empty(), level,
                        level.getChunkSource().getGenerator(), net.minecraft.util.RandomSource.create(1),
                        new BlockPos(cx * 16, centre.getY() + 1, cz * 16), config));
            }
        }
        int floor = 0, house = 0, roofHigh = 0, lip = 0, dais = 0, water = 0, logs = 0;
        for (BlockPos p : BlockPos.betweenClosed(centre.offset(-R, -14, -R), centre.offset(R, 6, R))) {
            var s = level.getBlockState(p);
            if (s.is(Blocks.POLISHED_GRANITE)) floor++;
            if (s.is(Blocks.BRICKS)) house++;
            if (s.is(Blocks.CUT_RED_SANDSTONE) && p.getY() > centre.getY()) roofHigh++;
            if (s.is(Blocks.SMOOTH_STONE)) lip++;
            if (s.is(Blocks.CHISELED_STONE_BRICKS)) dais++;
            if (s.is(Blocks.WATER)) water++;
            if (s.is(Blocks.SPRUCE_LOG)) logs++;
        }
        final int f = floor, h = house, rh = roofHigh, l = lip, d = dais, w = water, lg = logs;
        helper.succeedIf(() -> {
            helper.assertTrue(f >= 1500, "trough floors (" + f + ")");
            helper.assertTrue(h >= 100, "houses against the trough walls (" + h + ")");
            helper.assertTrue(rh == 0, "house roofs stay below the plain (" + rh + ")");
            helper.assertTrue(l >= 200, "a lip along the trough edges (" + l + ")");
            helper.assertTrue(d >= 150, "the dais in the plaza (" + d + ")");
            helper.assertTrue(w >= 50, "drain cracks with water at the bottom (" + w + ")");
            helper.assertTrue(lg >= 20, "barricades across the troughs' mouths (" + lg + ")");
        });
    }

    /**
     * Vedenar (Jah Keved): burned terraces of stone plates, the palace plate highest in the middle, house stumps of
     * blackened stone on them, ash and rubble. A small copy.
     */
    @GameTest(template = "empty", batch = "regions_vedenar", timeoutTicks = 200)
    public static void vedenarLiesBurnedOnItsTerraces(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = meadow(helper);
        BlockPos centre = new BlockPos((ground.getX() >> 4) * 16 + 8, ground.getY(), (ground.getZ() >> 4) * 16 + 8);
        int R = 56;
        for (BlockPos p : BlockPos.betweenClosed(centre.offset(-R - 2, -2, -R - 2), centre.offset(R + 2, 0, R + 2))) {
            level.setBlock(p, Blocks.STONE.defaultBlockState(), 2);
        }
        for (BlockPos p : BlockPos.betweenClosed(centre.offset(-R - 2, 1, -R - 2), centre.offset(R + 2, 16, R + 2))) {
            level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
        }
        var config = new com.porcupinestudios.stormlight.world.VedenarFeature.Config(centre.getX(), centre.getZ(), R, 12, 2,
                Blocks.CALCITE.defaultBlockState(), Blocks.BLACKSTONE.defaultBlockState(),
                Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS.defaultBlockState(), Blocks.COBBLED_DEEPSLATE.defaultBlockState(),
                Blocks.GRAY_CARPET.defaultBlockState(), Blocks.STRIPPED_DARK_OAK_LOG.defaultBlockState());
        var feature = new com.porcupinestudios.stormlight.world.VedenarFeature();
        for (int cx = (centre.getX() - R) >> 4; cx <= (centre.getX() + R) >> 4; cx++) {
            for (int cz = (centre.getZ() - R) >> 4; cz <= (centre.getZ() + R) >> 4; cz++) {
                feature.place(new net.minecraft.world.level.levelgen.feature.FeaturePlaceContext<>(java.util.Optional.empty(), level,
                        level.getChunkSource().getGenerator(), net.minecraft.util.RandomSource.create(1),
                        new BlockPos(cx * 16, centre.getY() + 1, cz * 16), config));
            }
        }
        int soot = 0, marble = 0, stumps = 0, ash = 0;
        for (BlockPos p : BlockPos.betweenClosed(centre.offset(-R, 1, -R), centre.offset(R, 16, R))) {
            var s = level.getBlockState(p);
            if (s.is(Blocks.BLACKSTONE)) soot++;
            if (s.is(Blocks.CALCITE)) marble++;
            if (s.is(Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS)) stumps++;
            if (s.is(Blocks.GRAY_CARPET)) ash++;
        }
        // the palace plate in the middle is the highest step
        int middle = 0;
        while (middle < 16 && !level.getBlockState(centre.above(middle + 1)).isAir()) middle++;
        final int so = soot, ma = marble, st = stumps, as = ash, mid = middle;
        helper.succeedIf(() -> {
            helper.assertTrue(so >= 1000, "sooted terraces (" + so + ")");
            helper.assertTrue(ma >= 200 && ma < so, "a little old pale stone through the soot (" + ma + ")");
            helper.assertTrue(st >= 40, "burned house stumps (" + st + ")");
            helper.assertTrue(as >= 20, "ash (" + as + ")");
            helper.assertTrue(mid >= 8, "the palace plate four steps up in the middle (" + mid + ")");
        });
    }

    /** The Storm Barrens: a little storm port, a squat lit lighthouse on the shore and stone huts inland, doors west. */
    @GameTest(template = "empty", batch = "regions_storm_port", timeoutTicks = 200)
    public static void stormPortsKeepALighthouse(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = meadow(helper);
        BlockPos centre = new BlockPos((ground.getX() >> 4) * 16 + 8, ground.getY(), (ground.getZ() >> 4) * 16 + 8);
        for (BlockPos p : BlockPos.betweenClosed(centre.offset(-24, -4, -24), centre.offset(24, 0, 24))) {
            level.setBlock(p, Blocks.STONE.defaultBlockState(), 2);
        }
        for (BlockPos p : BlockPos.betweenClosed(centre.offset(-24, 1, -24), centre.offset(24, 16, 24))) {
            level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
        }
        for (BlockPos p : BlockPos.betweenClosed(centre.offset(9, -3, -24), centre.offset(24, 0, 24))) {
            level.setBlock(p, Blocks.WATER.defaultBlockState(), 2);       // the sea, east
        }
        place(level, "storm_ports", centre.above(), 8);
        int tower = 0, huts = 0, lamps = 0, high = 0;
        for (BlockPos p : BlockPos.betweenClosed(centre.offset(-24, -3, -24), centre.offset(24, 16, 24))) {
            var s = level.getBlockState(p);
            if (s.is(Blocks.TUFF_BRICKS)) {
                tower++;
                high = Math.max(high, p.getY() - centre.getY());
            }
            if (s.is(Blocks.POLISHED_TUFF)) huts++;
            if (s.is(SAContent.SPHERE_LAMP.get())) lamps++;
        }
        final int t = tower, h = huts, l = lamps, hi = high;
        helper.succeedIf(() -> {
            helper.assertTrue(t >= 60, "a squat stone lighthouse (" + t + ")");
            helper.assertTrue(hi >= 6 && hi <= 8, "the lighthouse is short: " + hi + " high");
            helper.assertTrue(l == 1, "a sphere lamp in its crown (" + l + ")");
            helper.assertTrue(h >= 100, "stone huts inland (" + h + ")");
        });
    }

    /**
     * Thaylenah: a shipwrights' village (timber houses, a pier, a half-built hull on the slip) or a tall marble
     * lighthouse, by the sea. Seeds chosen for one of each.
     */
    @GameTest(template = "empty", batch = "regions_thaylen_harbour", timeoutTicks = 200)
    public static void thaylenCoastBuildsInWood(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = meadow(helper);
        BlockPos centre = new BlockPos((ground.getX() >> 4) * 16 + 8, ground.getY(), (ground.getZ() >> 4) * 16 + 8);
        int wood = 0, hull = 0, ribs = 0, marble = 0, lamps = 0, high = 0;
        for (long seed = 1; seed <= 12 && (wood == 0 || marble == 0); seed++) {
            for (BlockPos p : BlockPos.betweenClosed(centre.offset(-24, -4, -24), centre.offset(24, 0, 24))) {
                level.setBlock(p, Blocks.STONE.defaultBlockState(), 2);
            }
            for (BlockPos p : BlockPos.betweenClosed(centre.offset(-24, 1, -24), centre.offset(24, 24, 24))) {
                level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
            }
            for (BlockPos p : BlockPos.betweenClosed(centre.offset(9, -3, -24), centre.offset(24, 0, 24))) {
                level.setBlock(p, Blocks.WATER.defaultBlockState(), 2);       // the sea, east
            }
            place(level, "thaylen_harbours", centre.above(), seed);
            int w = 0, h = 0, rb = 0, mb = 0, lp = 0, hi = 0;
            for (BlockPos p : BlockPos.betweenClosed(centre.offset(-24, -3, -24), centre.offset(24, 24, 24))) {
                var s = level.getBlockState(p);
                if (s.is(Blocks.BIRCH_PLANKS)) w++;
                if (s.is(Blocks.DARK_OAK_PLANKS)) h++;
                if (s.is(Blocks.DARK_OAK_FENCE)) rb++;
                if (s.is(net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(com.porcupinestudios.stormlight.StormlightArchive.id("thaylen_marble")))) {
                    mb++;
                    hi = Math.max(hi, p.getY() - centre.getY());
                }
                if (s.is(SAContent.SPHERE_LAMP.get())) lp++;
            }
            if (w > 0 && wood == 0) {
                wood = w;
                hull = h;
                ribs = rb;
            }
            if (mb > 0 && marble == 0) {
                marble = mb;
                lamps = lp;
                high = hi;
            }
        }
        final int wd = wood, hl = hull, rb = ribs, mb = marble, lp = lamps, hi = high;
        helper.succeedIf(() -> {
            helper.assertTrue(wd >= 150, "timber houses (" + wd + ")");
            helper.assertTrue(hl >= 30 && rb >= 6, "a hull on the slip, planked and ribbed (" + hl + ", " + rb + " ribs)");
            helper.assertTrue(mb >= 150 && hi >= 18, "a tall marble lighthouse (" + mb + ", " + hi + " high)");
            helper.assertTrue(lp == 1, "its lamp (" + lp + ")");
        });
    }

    /** The Frostlands: a real lait, a shale crescent round the east with a sunken hollow of growth and a pool in its lee. */
    @GameTest(template = "empty", batch = "regions_lait_hollow", timeoutTicks = 200)
    public static void laitHollowsShelterGrowth(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = meadow(helper);
        BlockPos centre = new BlockPos((ground.getX() >> 4) * 16 + 8, ground.getY(), (ground.getZ() >> 4) * 16 + 8);
        for (BlockPos p : BlockPos.betweenClosed(centre.offset(-20, -4, -20), centre.offset(20, 0, 20))) {
            level.setBlock(p, Blocks.STONE.defaultBlockState(), 2);
        }
        for (BlockPos p : BlockPos.betweenClosed(centre.offset(-20, 1, -20), centre.offset(20, 12, 20))) {
            level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
        }
        place(level, "lait_hollows", centre.above(), 5);
        var shale = net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(com.porcupinestudios.stormlight.StormlightArchive.id("frostland_shale"));
        int eastRock = 0, westRock = 0, plants = 0, sunk = 0, water = 0;
        for (BlockPos p : BlockPos.betweenClosed(centre.offset(-20, -3, -20), centre.offset(20, 12, 20))) {
            var s = level.getBlockState(p);
            if (s.is(shale) && p.getY() > centre.getY()) {
                if (p.getX() > centre.getX() + 4) eastRock++;
                if (p.getX() < centre.getX() - 4) westRock++;
            }
            if (s.is(SAContent.ROCKBUD.get()) || s.is(SAContent.STONEGRASS.get())) {
                plants++;
                if (p.getY() <= centre.getY()) sunk++;
            }
            if (s.is(Blocks.WATER)) water++;
        }
        final int e = eastRock, w = westRock, pl = plants, sk = sunk, wa = water;
        helper.succeedIf(() -> {
            helper.assertTrue(e >= 60 && w < e / 4, "the crescent shelters from the east (" + e + " east, " + w + " west)");
            helper.assertTrue(pl >= 30 && sk >= pl / 2, "growth in the sunken hollow (" + pl + ", " + sk + " below the land)");
            helper.assertTrue(wa >= 1, "a pool at the bottom (" + wa + ")");
        });
    }

    /**
     * Kasitor: a small copy on a test shore (water to the west): brick houses with painted bands and tile roofs, the
     * quay, moles out into the water, the steps facing the bay.
     */
    @GameTest(template = "empty", batch = "regions_kasitor", timeoutTicks = 400)
    public static void kasitorIsABrickPortOnABay(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = meadow(helper);
        BlockPos centre = new BlockPos((ground.getX() >> 4) * 16 + 8, ground.getY() + 8, (ground.getZ() >> 4) * 16 + 8);
        int R = 60, W = 20;
        for (BlockPos p : BlockPos.betweenClosed(centre.offset(-R - 34, -10, -R - 4), centre.offset(R + 4, 30, R + 4))) {
            boolean sea = p.getX() - centre.getX() < -W;
            level.setBlock(p, p.getY() < centre.getY() - (sea ? 5 : 0) ? Blocks.STONE.defaultBlockState()
                    : sea && p.getY() < centre.getY() ? Blocks.WATER.defaultBlockState() : Blocks.AIR.defaultBlockState(), 2);
        }
        var config = new com.porcupinestudios.stormlight.world.KasitorFeature.Config(centre.getX(), centre.getZ(), R, centre.getY(),
                Blocks.BRICKS.defaultBlockState(), Blocks.MUD_BRICKS.defaultBlockState(), Blocks.ACACIA_STAIRS.defaultBlockState(),
                Blocks.PACKED_MUD.defaultBlockState(), Blocks.GLASS_PANE.defaultBlockState(), Blocks.ACACIA_DOOR.defaultBlockState(),
                java.util.List.of(Blocks.YELLOW_TERRACOTTA.defaultBlockState()), Blocks.ACACIA_PLANKS.defaultBlockState());
        var feature = new com.porcupinestudios.stormlight.world.KasitorFeature();
        for (int cx = (centre.getX() - R - 32) >> 4; cx <= (centre.getX() + R + 2) >> 4; cx++) {
            for (int cz = (centre.getZ() - R - 2) >> 4; cz <= (centre.getZ() + R + 2) >> 4; cz++) {
                feature.place(new net.minecraft.world.level.levelgen.feature.FeaturePlaceContext<>(java.util.Optional.empty(), level,
                        level.getChunkSource().getGenerator(), net.minecraft.util.RandomSource.create(1),
                        new BlockPos(cx * 16, centre.getY(), cz * 16), config));
            }
        }
        int bricks = 0, paint = 0, roof = 0, doors = 0, mole = 0;
        for (BlockPos p : BlockPos.betweenClosed(centre.offset(-R - 32, -6, -R - 2), centre.offset(R + 2, 30, R + 2))) {
            var s = level.getBlockState(p);
            int dx = p.getX() - centre.getX();
            if (s.is(Blocks.BRICKS)) bricks++;
            if (s.is(Blocks.YELLOW_TERRACOTTA)) paint++;
            if (s.is(Blocks.ACACIA_STAIRS)) roof++;
            if (s.is(Blocks.ACACIA_DOOR)) doors++;
            if (dx < -W - 3 && s.is(Blocks.PACKED_MUD) && p.getY() == centre.getY()) mole++;
        }
        for (BlockPos p : BlockPos.betweenClosed(centre.offset(-R - 34, -10, -R - 4), centre.offset(R + 4, 30, R + 4))) {
            level.setBlock(p, p.getY() < helper.absolutePos(BlockPos.ZERO).getY() ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState(), 2);
        }
        final int b = bricks, pa = paint, ro = roof, d = doors, mo = mole;
        helper.succeedIf(() -> {
            helper.assertTrue(b >= 1500, "brick (" + b + ")");
            helper.assertTrue(pa >= 100, "painted bands (" + pa + ")");
            helper.assertTrue(ro >= 200, "tile roofs (" + ro + ")");
            helper.assertTrue(d >= 20, "doors (" + d + ")");
            helper.assertTrue(mo >= 30, "moles out into the water (" + mo + ")");
        });
    }

    /**
     * Shinovar's Monasteries of Truth: a tall stone hall with gem lamps in its walls, battlements and the Herald's mural in
     * its floor, with a timber town on earth paths round it; and the Lightweavers', sunk in a cut and lit from above.
     */
    @GameTest(template = "empty", batch = "regions_shin_monastery", timeoutTicks = 400)
    public static void shinMonasteriesHoldTheHonorblades(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = meadow(helper);
        BlockPos centre = new BlockPos((ground.getX() >> 4) * 16 + 8, ground.getY() + 8, (ground.getZ() >> 4) * 16 + 8);
        int R = 46;
        var house = new com.porcupinestudios.stormlight.world.ShinFarmsteadFeature.Config(Blocks.DARK_OAK_LOG.defaultBlockState(),
                Blocks.SPRUCE_PLANKS.defaultBlockState(), Blocks.DARK_OAK_STAIRS.defaultBlockState(), Blocks.SPRUCE_FENCE.defaultBlockState(),
                Blocks.DIRT_PATH.defaultBlockState(), Blocks.WHEAT.defaultBlockState(), Blocks.HAY_BLOCK.defaultBlockState(),
                Blocks.DIRT.defaultBlockState(), 0);
        var lamp = net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(com.porcupinestudios.stormlight.StormlightArchive.id("sphere_lamp")).defaultBlockState();
        var feature = new com.porcupinestudios.stormlight.world.ShinMonasteryFeature();
        int[][] counts = new int[2][];
        String[] kinds = {"hall", "ravine"};
        for (int k = 0; k < 2; k++) {
            for (BlockPos p : BlockPos.betweenClosed(centre.offset(-R, -16, -R), centre.offset(R, 34, R))) {
                level.setBlock(p, p.getY() < centre.getY() - 1 ? Blocks.DIRT.defaultBlockState()
                        : p.getY() == centre.getY() - 1 ? Blocks.GRASS_BLOCK.defaultBlockState() : Blocks.AIR.defaultBlockState(), 2);
            }
            var site = new com.porcupinestudios.stormlight.world.ShinMonasteryFeature.Site("windrunner", kinds[k], centre.getX(), centre.getZ(),
                    java.util.List.of(Blocks.LIGHT_BLUE_TERRACOTTA.defaultBlockState(), Blocks.LIGHT_BLUE_CONCRETE.defaultBlockState(),
                            Blocks.WHITE_TERRACOTTA.defaultBlockState()));
            var config = new com.porcupinestudios.stormlight.world.ShinMonasteryFeature.Config(java.util.List.of(site), centre.getY(),
                    Blocks.TUFF_BRICKS.defaultBlockState(), Blocks.POLISHED_TUFF.defaultBlockState(), Blocks.CHISELED_TUFF_BRICKS.defaultBlockState(),
                    Blocks.POLISHED_TUFF.defaultBlockState(), Blocks.GLASS.defaultBlockState(), lamp, Blocks.DIRT_PATH.defaultBlockState(),
                    Blocks.COBBLED_DEEPSLATE.defaultBlockState(), Blocks.WATER.defaultBlockState(), Blocks.TUFF.defaultBlockState(), house);
            for (int cx = (centre.getX() - R + 4) >> 4; cx <= (centre.getX() + R - 4) >> 4; cx++) {
                for (int cz = (centre.getZ() - R + 4) >> 4; cz <= (centre.getZ() + R - 4) >> 4; cz++) {
                    feature.place(new net.minecraft.world.level.levelgen.feature.FeaturePlaceContext<>(java.util.Optional.empty(), level,
                            level.getChunkSource().getGenerator(), net.minecraft.util.RandomSource.create(1),
                            new BlockPos(cx * 16, centre.getY(), cz * 16), config));
                }
            }
            int wall = 0, lamps = 0, mural = 0, planks = 0, path = 0, glass = 0, high = 0;
            for (BlockPos p : BlockPos.betweenClosed(centre.offset(-R, -16, -R), centre.offset(R, 34, R))) {
                var s = level.getBlockState(p);
                if (s.is(Blocks.TUFF_BRICKS)) wall++;
                if (s.is(lamp.getBlock())) lamps++;
                if (s.is(Blocks.LIGHT_BLUE_TERRACOTTA)) mural++;
                if (s.is(Blocks.SPRUCE_PLANKS)) planks++;
                if (s.is(Blocks.DIRT_PATH)) path++;
                if (s.is(Blocks.GLASS)) glass++;
                if (s.is(Blocks.TUFF_BRICKS) && p.getY() >= centre.getY() + 16) high++;
            }
            counts[k] = new int[] {wall, lamps, mural, planks, path, glass, high};
        }
        for (BlockPos p : BlockPos.betweenClosed(centre.offset(-R, -16, -R), centre.offset(R, 34, R))) {
            level.setBlock(p, p.getY() < helper.absolutePos(BlockPos.ZERO).getY() ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState(), 2);
        }
        int[] hall = counts[0], ravine = counts[1];
        helper.succeedIf(() -> {
            helper.assertTrue(hall[0] >= 700, "a tall stone hall (" + hall[0] + ")");
            helper.assertTrue(hall[1] >= 16, "gem lamps set in the walls (" + hall[1] + ")");
            helper.assertTrue(hall[2] >= 10, "the Herald in the floor (" + hall[2] + ")");
            helper.assertTrue(hall[3] >= 150, "a timber town round it (" + hall[3] + ")");
            helper.assertTrue(hall[4] >= 60, "earth paths, not stone (" + hall[4] + ")");
            helper.assertTrue(hall[6] >= 20, "a tower over the roof (" + hall[6] + ")");
            helper.assertTrue(ravine[3] == 0, "no town by the Lightweavers' (" + ravine[3] + ")");
            helper.assertTrue(ravine[5] >= 20, "a skylight (" + ravine[5] + ")");
            helper.assertTrue(ravine[6] < hall[6], "the Lightweavers' sunk lower (" + ravine[6] + ")");
        });
    }

    /**
     * Azimir: a small copy with the Grand Market's bronze dome over stalls and the control building, the walled Bronze
     * Palace of bulbs, spires and bronze trees, and houses of Azish stone with patterned tile bands.
     */
    @GameTest(template = "empty", batch = "regions_azimir", timeoutTicks = 400)
    public static void azimirKeepsItsOathgateUnderADome(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = meadow(helper);
        BlockPos centre = new BlockPos((ground.getX() >> 4) * 16 + 8, ground.getY() + 8, (ground.getZ() >> 4) * 16 + 8);
        int R = 100;
        var stone = net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(com.porcupinestudios.stormlight.StormlightArchive.id("azish_stone"));
        for (BlockPos p : BlockPos.betweenClosed(centre.offset(-R - 4, -10, -R - 4), centre.offset(R + 4, 40, R + 4))) {
            level.setBlock(p, p.getY() < centre.getY() ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState(), 2);
        }
        var layout = new com.porcupinestudios.stormlight.world.AzimirFeature.Layout(centre.getX(), centre.getZ(), R, 20, 26, centre.getY());
        var palette = new com.porcupinestudios.stormlight.world.AzimirFeature.Palette(Blocks.WAXED_COPPER_BLOCK.defaultBlockState(),
                Blocks.WAXED_CUT_COPPER.defaultBlockState(), Blocks.WAXED_COPPER_GRATE.defaultBlockState(), Blocks.LIGHTNING_ROD.defaultBlockState(),
                stone.defaultBlockState(), Blocks.SMOOTH_SANDSTONE.defaultBlockState(), Blocks.GLASS_PANE.defaultBlockState(),
                Blocks.ACACIA_DOOR.defaultBlockState(), java.util.List.of(Blocks.ORANGE_GLAZED_TERRACOTTA.defaultBlockState()),
                java.util.List.of(Blocks.RED_WOOL.defaultBlockState(), Blocks.CYAN_WOOL.defaultBlockState()),
                Blocks.ACACIA_FENCE.defaultBlockState(), Blocks.CUT_SANDSTONE.defaultBlockState());
        var config = new com.porcupinestudios.stormlight.world.AzimirFeature.Config(layout, palette);
        var feature = new com.porcupinestudios.stormlight.world.AzimirFeature();
        for (int cx = (centre.getX() - R - 2) >> 4; cx <= (centre.getX() + R + 2) >> 4; cx++) {
            for (int cz = (centre.getZ() - R - 2) >> 4; cz <= (centre.getZ() + R + 2) >> 4; cz++) {
                feature.place(new net.minecraft.world.level.levelgen.feature.FeaturePlaceContext<>(java.util.Optional.empty(), level,
                        level.getChunkSource().getGenerator(), net.minecraft.util.RandomSource.create(1),
                        new BlockPos(cx * 16, centre.getY(), cz * 16), config));
            }
        }
        int dome = 0, spires = 0, grate = 0, canopy = 0, tiles = 0, doors = 0;
        for (BlockPos p : BlockPos.betweenClosed(centre.offset(-R - 2, -2, -R - 2), centre.offset(R + 2, 40, R + 2))) {
            var s = level.getBlockState(p);
            int dx = p.getX() - centre.getX(), dz = p.getZ() - centre.getZ();
            if (s.is(Blocks.WAXED_COPPER_BLOCK) && Math.hypot(dx, dz) <= 21) dome++;
            if (s.is(Blocks.LIGHTNING_ROD)) spires++;
            if (s.is(Blocks.WAXED_COPPER_GRATE)) grate++;
            if (s.is(Blocks.RED_WOOL) || s.is(Blocks.CYAN_WOOL)) canopy++;
            if (s.is(Blocks.ORANGE_GLAZED_TERRACOTTA)) tiles++;
            if (s.is(Blocks.ACACIA_DOOR)) doors++;
        }
        boolean oculus = level.getBlockState(centre.offset(1, 16, 1)).isAir();
        for (BlockPos p : BlockPos.betweenClosed(centre.offset(-R - 4, -10, -R - 4), centre.offset(R + 4, 40, R + 4))) {
            level.setBlock(p, p.getY() < helper.absolutePos(BlockPos.ZERO).getY() ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState(), 2);
        }
        final int dm = dome, sp = spires, gr = grate, ca = canopy, ti = tiles, d = doors;
        final boolean oc = oculus;
        helper.succeedIf(() -> {
            helper.assertTrue(dm >= 1500, "the market's dome (" + dm + ")");
            helper.assertTrue(oc, "an oculus at the crown");
            helper.assertTrue(sp >= 8, "spires on the market and the palace's bulbs (" + sp + ")");
            helper.assertTrue(gr >= 100, "bronze trees (" + gr + ")");
            helper.assertTrue(ca >= 40, "stall canopies (" + ca + ")");
            helper.assertTrue(ti >= 200, "patterned tile bands (" + ti + ")");
            helper.assertTrue(d >= 40, "house doors (" + d + ")");
        });
    }

    /**
     * Thaylen City: a small copy with marble terraces climbing east to the Royal Ward, the wall and ruined docks west,
     * ten domed temples with braziers, the Oathgate platform, timber houses, some fallen in.
     */
    @GameTest(template = "empty", batch = "regions_thaylen_city", timeoutTicks = 400)
    public static void thaylenCityClimbsToTheRoyalWard(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = meadow(helper);
        BlockPos centre = new BlockPos((ground.getX() >> 4) * 16 + 8, ground.getY() + 8, (ground.getZ() >> 4) * 16 + 8);
        int R = 100;
        var marble = net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(com.porcupinestudios.stormlight.StormlightArchive.id("thaylen_marble"));
        for (BlockPos p : BlockPos.betweenClosed(centre.offset(-R - 4, -10, -R - 4), centre.offset(R + 4, 40, R + 4))) {
            boolean sea = p.getX() - centre.getX() < -80;
            level.setBlock(p, p.getY() < centre.getY() - (sea ? 4 : 0) ? Blocks.STONE.defaultBlockState()
                    : sea && p.getY() < centre.getY() ? Blocks.WATER.defaultBlockState() : Blocks.AIR.defaultBlockState(), 2);
        }
        var layout = new com.porcupinestudios.stormlight.world.ThaylenCityFeature.Layout(centre.getX(), centre.getZ(), R, 70, 12, 3, 5,
                centre.getY());
        var palette = new com.porcupinestudios.stormlight.world.ThaylenCityFeature.Palette(marble.defaultBlockState(),
                Blocks.CALCITE.defaultBlockState(), Blocks.BIRCH_PLANKS.defaultBlockState(), Blocks.BIRCH_LOG.defaultBlockState(),
                Blocks.DARK_OAK_STAIRS.defaultBlockState(), Blocks.GLASS_PANE.defaultBlockState(), Blocks.BIRCH_DOOR.defaultBlockState(),
                Blocks.POLISHED_DIORITE.defaultBlockState(), Blocks.SPRUCE_PLANKS.defaultBlockState(), Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState(),
                Blocks.COBBLED_DEEPSLATE.defaultBlockState(), Blocks.CAMPFIRE.defaultBlockState(), Blocks.CHISELED_QUARTZ_BLOCK.defaultBlockState());
        var config = new com.porcupinestudios.stormlight.world.ThaylenCityFeature.Config(layout, palette, 0.3f);
        var feature = new com.porcupinestudios.stormlight.world.ThaylenCityFeature();
        for (int cx = (centre.getX() - R - 2) >> 4; cx <= (centre.getX() + R + 2) >> 4; cx++) {
            for (int cz = (centre.getZ() - R - 2) >> 4; cz <= (centre.getZ() + R + 2) >> 4; cz++) {
                feature.place(new net.minecraft.world.level.levelgen.feature.FeaturePlaceContext<>(java.util.Optional.empty(), level,
                        level.getChunkSource().getGenerator(), net.minecraft.util.RandomSource.create(1),
                        new BlockPos(cx * 16, centre.getY(), cz * 16), config));
            }
        }
        int wall = 0, braziers = 0, inlay = 0, doors = 0, rubble = 0, piers = 0, dome = 0;
        for (BlockPos p : BlockPos.betweenClosed(centre.offset(-R - 2, -8, -R - 2), centre.offset(R + 2, 40, R + 2))) {
            var s = level.getBlockState(p);
            int dx = p.getX() - centre.getX(), dy = p.getY() - centre.getY();
            if (s.is(marble) && dx < -70 && dx >= -78 && dy >= 4) wall++;
            if (s.is(marble) && dy >= 15 + 7) dome++;
            if (s.is(Blocks.CAMPFIRE)) braziers++;
            if (s.is(Blocks.CHISELED_QUARTZ_BLOCK)) inlay++;
            if (s.is(Blocks.BIRCH_DOOR)) doors++;
            if (s.is(Blocks.COBBLED_DEEPSLATE)) rubble++;
            if (s.is(Blocks.STRIPPED_SPRUCE_LOG)) piers++;
        }
        int low = surface(level, centre.offset(-55, 0, 30)), high = surface(level, centre.offset(85, 0, 10));
        for (BlockPos p : BlockPos.betweenClosed(centre.offset(-R - 4, -10, -R - 4), centre.offset(R + 4, 40, R + 4))) {
            level.setBlock(p, p.getY() < helper.absolutePos(BlockPos.ZERO).getY() ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState(), 2);
        }
        final int w = wall, b = braziers, in = inlay, d = doors, ru = rubble, pi = piers, dm = dome, lo = low, hi = high;
        helper.succeedIf(() -> {
            helper.assertTrue(w >= 300, "the squat wall (" + w + ")");
            helper.assertTrue(b == 10, "ten temples' braziers (" + b + ")");
            helper.assertTrue(dm >= 300, "temple domes (" + dm + ")");
            helper.assertTrue(in >= 40, "the Oathgate's inlay (" + in + ")");
            helper.assertTrue(d >= 40, "house doors (" + d + ")");
            helper.assertTrue(ru >= 30, "fallen houses (" + ru + ")");
            helper.assertTrue(pi >= 10, "pier posts (" + pi + ")");
            helper.assertTrue(hi - lo >= 12, "terraces climbing east (" + lo + " to " + hi + ")");
        });
    }

    private static int surface(ServerLevel level, BlockPos column) {
        return level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column.getX(), column.getZ());
    }

    /**
     * Kholinar: a small copy of the capital with its great wall and gates, windblades banded in bright strata,
     * scooped districts, the palace on its plinth, the Oathgate platform, and rows of wedge houses.
     */
    @GameTest(template = "empty", batch = "regions_kholinar", timeoutTicks = 400)
    public static void kholinarTrustsInItsWalls(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = meadow(helper);
        BlockPos centre = new BlockPos((ground.getX() >> 4) * 16 + 8, ground.getY() + 8, (ground.getZ() >> 4) * 16 + 8);
        int R = 90;
        for (BlockPos p : BlockPos.betweenClosed(centre.offset(-R - 4, -10, -R - 4), centre.offset(R + 4, -1, R + 4))) {
            level.setBlock(p, Blocks.STONE.defaultBlockState(), 2);
        }
        for (BlockPos p : BlockPos.betweenClosed(centre.offset(-R - 4, 0, -R - 4), centre.offset(R + 4, 40, R + 4))) {
            level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
        }
        var layout = new com.porcupinestudios.stormlight.world.KholinarFeature.Layout(centre.getX(), centre.getZ(), R, 5, 16, 8,
                3, 22, 70, 2, 4, centre.getY());
        var strata = java.util.List.of(Blocks.TERRACOTTA.defaultBlockState(), Blocks.RED_TERRACOTTA.defaultBlockState(),
                Blocks.YELLOW_TERRACOTTA.defaultBlockState(), Blocks.WHITE_TERRACOTTA.defaultBlockState());
        var palette = new com.porcupinestudios.stormlight.world.KholinarFeature.Palette(Blocks.POLISHED_ANDESITE.defaultBlockState(),
                Blocks.STONE_BRICKS.defaultBlockState(), SAContent.HARDENED_CREM.get().defaultBlockState(),
                Blocks.DARK_OAK_STAIRS.defaultBlockState(), Blocks.DARK_OAK_PLANKS.defaultBlockState(),
                Blocks.GLASS_PANE.defaultBlockState(), Blocks.DARK_OAK_DOOR.defaultBlockState(),
                Blocks.POLISHED_ANDESITE.defaultBlockState(), Blocks.SMOOTH_STONE.defaultBlockState(),
                Blocks.QUARTZ_BRICKS.defaultBlockState(), Blocks.STONE_BRICKS.defaultBlockState(),
                Blocks.CHISELED_STONE_BRICKS.defaultBlockState(), strata, java.util.List.of());
        var config = new com.porcupinestudios.stormlight.world.KholinarFeature.Config(layout, palette);
        var feature = new com.porcupinestudios.stormlight.world.KholinarFeature();
        for (int cx = (centre.getX() - R - 2) >> 4; cx <= (centre.getX() + R + 2) >> 4; cx++) {
            for (int cz = (centre.getZ() - R - 2) >> 4; cz <= (centre.getZ() + R + 2) >> 4; cz++) {
                feature.place(new net.minecraft.world.level.levelgen.feature.FeaturePlaceContext<>(java.util.Optional.empty(), level,
                        level.getChunkSource().getGenerator(), net.minecraft.util.RandomSource.create(1),
                        new BlockPos(cx * 16, centre.getY(), cz * 16), config));
            }
        }
        int wallHigh = 0, gateOpen = 0, terracotta = 0, finHigh = 0, palace = 0, inlay = 0, doors = 0, panes = 0;
        for (BlockPos p : BlockPos.betweenClosed(centre.offset(-R - 2, -8, -R - 2), centre.offset(R + 2, 40, R + 2))) {
            var s = level.getBlockState(p);
            int dy = p.getY() - centre.getY();
            if (s.is(Blocks.POLISHED_ANDESITE) && dy >= 12) wallHigh++;
            if (s.is(net.minecraft.tags.BlockTags.TERRACOTTA)) {
                terracotta++;
                if (dy >= 10) finHigh++;
            }
            if (s.is(Blocks.QUARTZ_BRICKS)) palace++;
            if (s.is(Blocks.CHISELED_STONE_BRICKS)) inlay++;
            if (s.is(Blocks.DARK_OAK_DOOR)) doors++;
            if (s.is(Blocks.GLASS_PANE)) panes++;
        }
        for (int y = 0; y < 10; y++) {
            if (level.getBlockState(centre.offset(0, y, -R + 2)).isAir()) gateOpen++;
        }
        // the copy is big enough to reach the next batches' plots: clear it away again
        for (BlockPos p : BlockPos.betweenClosed(centre.offset(-R - 4, -10, -R - 4), centre.offset(R + 4, 40, R + 4))) {
            level.setBlock(p, p.getY() < helper.absolutePos(BlockPos.ZERO).getY() ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState(), 2);
        }
        final int wh = wallHigh, go = gateOpen, te = terracotta, fh = finHigh, pa = palace, in = inlay, d = doors, pn = panes;
        helper.succeedIf(() -> {
            helper.assertTrue(wh >= 2000, "a great wall (" + wh + " blocks high up)");
            helper.assertTrue(go == 10, "an open gate (" + go + ")");
            helper.assertTrue(te >= 1500 && fh >= 30, "banded windblades and cuts (" + te + ", " + fh + " high up)");
            helper.assertTrue(pa >= 800, "the palace (" + pa + ")");
            helper.assertTrue(in >= 60, "the Oathgate's inlay (" + in + ")");
            helper.assertTrue(d >= 40, "house doors (" + d + ")");
            helper.assertTrue(pn >= 300, "glazed fronts (" + pn + ")");
        });
    }

    /**
     * Alethkar: a town of wedge houses (west fronts glazed, east backs blind), a commonwater cut in the middle, a
     * breakwall taller on the storm side, a manor; plenty of lots inside the wall.
     */
    @GameTest(template = "empty", batch = "regions_alethi_town", timeoutTicks = 200)
    public static void alethiTownsTurnTheirBacksToTheStorm(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = meadow(helper);
        BlockPos centre = new BlockPos((ground.getX() >> 4) * 16 + 8, ground.getY(), (ground.getZ() >> 4) * 16 + 8);
        for (BlockPos p : BlockPos.betweenClosed(centre.offset(-24, -8, -24), centre.offset(24, -1, 24))) {
            level.setBlock(p, Blocks.STONE.defaultBlockState(), 2);
        }
        for (BlockPos p : BlockPos.betweenClosed(centre.offset(-24, 0, -24), centre.offset(24, 14, 24))) {
            level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
        }
        int lots = com.porcupinestudios.stormlight.world.AlethiTownFeature.lotCount(21, 3);
        place(level, "alethi_towns", centre, 4242);
        int westGlass = 0, eastGlass = 0, water = 0, roof = 0, doors = 0;
        for (BlockPos p : BlockPos.betweenClosed(centre.offset(-23, -8, -23), centre.offset(23, 14, 23))) {
            var s = level.getBlockState(p);
            if (s.is(Blocks.GLASS_PANE)) {
                // a pane on a west front has open air to its west
                if (level.getBlockState(p.west()).isAir()) westGlass++;
                if (level.getBlockState(p.east()).isAir() && !level.getBlockState(p.west()).isAir()) eastGlass++;
            }
            if (s.is(Blocks.WATER) && Math.abs(p.getX() - centre.getX()) <= 4 && Math.abs(p.getZ() - centre.getZ()) <= 4) water++;
            if (s.is(Blocks.DARK_OAK_STAIRS)) roof++;
            if (s.is(Blocks.DARK_OAK_DOOR)) doors++;
        }
        int stormH = 0, leeH = 0;
        for (int y = 0; y < 10; y++) {
            if (level.getBlockState(centre.offset(20, y, 6)).is(Blocks.COBBLESTONE)) stormH++;
            if (level.getBlockState(centre.offset(-20, y, 6)).is(Blocks.COBBLESTONE)) leeH++;
        }
        final int l = lots, wg = westGlass, eg = eastGlass, w = water, ro = roof, d = doors, sh = stormH, lh = leeH;
        helper.succeedIf(() -> {
            helper.assertTrue(l >= 12, "house lots (" + l + ")");
            helper.assertTrue(wg >= 60, "glazed west fronts (" + wg + ")");
            helper.assertTrue(eg <= wg / 10, "blind east backs (" + eg + " vs " + wg + ")");
            helper.assertTrue(w >= 20, "the commonwater (" + w + ")");
            helper.assertTrue(ro >= 100, "tarred roofs (" + ro + ")");
            helper.assertTrue(d >= 16, "doors (" + d + ")");
            helper.assertTrue(sh > lh && lh >= 2, "breakwall taller to the storm (" + sh + " vs " + lh + ")");
        });
    }

    /**
     * Akinah (Aimia): dark rock walls in a tenfold pattern round a ten-sided dais, ruins under crem, a ring of tall
     * spikes. A small copy; the pattern's symmetry is checked on the full-size plan.
     */
    @GameTest(template = "empty", batch = "regions_akinah", timeoutTicks = 200)
    public static void akinahStandsInTenfoldRings(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = meadow(helper);
        BlockPos centre = new BlockPos((ground.getX() >> 4) * 16 + 8, ground.getY(), (ground.getZ() >> 4) * 16 + 8);
        int R = 40;
        for (BlockPos p : BlockPos.betweenClosed(centre.offset(-R - 8, -2, -R - 8), centre.offset(R + 8, 0, R + 8))) {
            level.setBlock(p, Blocks.STONE.defaultBlockState(), 2);
        }
        for (BlockPos p : BlockPos.betweenClosed(centre.offset(-R - 8, 1, -R - 8), centre.offset(R + 8, 24, R + 8))) {
            level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
        }
        var config = new com.porcupinestudios.stormlight.world.AkinahFeature.Config(centre.getX(), centre.getZ(), 34, 12, 42, 20, 13,
                Blocks.DEEPSLATE.defaultBlockState(), Blocks.CRACKED_DEEPSLATE_BRICKS.defaultBlockState(),
                SAContent.CREM.get().defaultBlockState(), SAContent.CREM_LAYER.get().defaultBlockState(),
                Blocks.POLISHED_BASALT.defaultBlockState(), Blocks.POLISHED_DEEPSLATE.defaultBlockState());
        var feature = new com.porcupinestudios.stormlight.world.AkinahFeature();
        for (int cx = (centre.getX() - R - 6) >> 4; cx <= (centre.getX() + R + 6) >> 4; cx++) {
            for (int cz = (centre.getZ() - R - 6) >> 4; cz <= (centre.getZ() + R + 6) >> 4; cz++) {
                feature.place(new net.minecraft.world.level.levelgen.feature.FeaturePlaceContext<>(java.util.Optional.empty(), level,
                        level.getChunkSource().getGenerator(), net.minecraft.util.RandomSource.create(1),
                        new BlockPos(cx * 16, centre.getY() + 1, cz * 16), config));
            }
        }
        int walls = 0, tall = 0, spikes = 0, crem = 0, dais = 0;
        for (BlockPos p : BlockPos.betweenClosed(centre.offset(-R - 6, -1, -R - 6), centre.offset(R + 6, 24, R + 6))) {
            var s = level.getBlockState(p);
            if (s.is(Blocks.DEEPSLATE)) {
                walls++;
                if (p.getY() >= centre.getY() + 9) tall++;
            }
            if (s.is(Blocks.POLISHED_BASALT) && p.getY() >= centre.getY() + 10) spikes++;
            if (s.is(SAContent.CREM.get()) || s.is(SAContent.CREM_LAYER.get())) crem++;
            if (s.is(Blocks.POLISHED_DEEPSLATE)) dais++;
        }
        // tenfold: the plan is the same turned a tenth of the way round
        var full = new com.porcupinestudios.stormlight.world.AkinahFeature.Config(0, 0, 72, 16, 96, 40, 13, config.rock(),
                config.ruin(), config.crem(), config.cremLayer(), config.spike(), config.dais());
        int same = 0, total = 0;
        for (int r = 12; r <= 70; r += 2) {
            for (int k = 0; k < 40; k++) {
                double a = k * Math.PI / 20 + 0.013;
                var here = com.porcupinestudios.stormlight.world.AkinahFeature.kind(full, (int) Math.round(r * Math.cos(a)), (int) Math.round(r * Math.sin(a)));
                double b = a + Math.PI / 5;
                var turned = com.porcupinestudios.stormlight.world.AkinahFeature.kind(full, (int) Math.round(r * Math.cos(b)), (int) Math.round(r * Math.sin(b)));
                total++;
                if ((here == com.porcupinestudios.stormlight.world.AkinahFeature.Kind.WALL) == (turned == com.porcupinestudios.stormlight.world.AkinahFeature.Kind.WALL)) same++;
            }
        }
        final int w = walls, t = tall, sp = spikes, cr = crem, d = dais, sm = same, tt = total;
        helper.succeedIf(() -> {
            helper.assertTrue(w >= 800 && t >= 100, "tall dark walls (" + w + ", " + t + " high up)");
            helper.assertTrue(sp >= 20, "a ring of tall spikes (" + sp + " blocks high up)");
            helper.assertTrue(cr >= 300, "crem over the ruins (" + cr + ")");
            helper.assertTrue(d >= 100, "the ten-sided dais (" + d + ")");
            helper.assertTrue(sm >= tt * 0.7, "the walls keep a tenfold symmetry (" + sm + " of " + tt + ")");
        });
    }

    /** The Purelake: two stone ridges with a raft in the crevice between, and a lit grotto in the western one. */
    @GameTest(template = "empty", batch = "regions_purelake_grotto", timeoutTicks = 200)
    public static void purelakeRidgesHoldAGrotto(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = meadow(helper);
        BlockPos centre = new BlockPos((ground.getX() >> 4) * 16 + 8, ground.getY(), (ground.getZ() >> 4) * 16 + 8);
        for (BlockPos p : BlockPos.betweenClosed(centre.offset(-12, -2, -12), centre.offset(12, 0, 12))) {
            level.setBlock(p, Blocks.STONE.defaultBlockState(), 2);
        }
        for (BlockPos p : BlockPos.betweenClosed(centre.offset(-12, 1, -12), centre.offset(12, 1, 12))) {
            level.setBlock(p, Blocks.WATER.defaultBlockState(), 2);
        }
        for (BlockPos p : BlockPos.betweenClosed(centre.offset(-12, 2, -12), centre.offset(12, 12, 12))) {
            level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
        }
        place(level, "purelake_grottos", centre.offset(0, 2, 0), 99);
        var lakebed = net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(com.porcupinestudios.stormlight.StormlightArchive.id("lakebed_stone"));
        int rock = 0, candles = 0, pickles = 0, raft = 0;
        for (BlockPos p : BlockPos.betweenClosed(centre.offset(-12, 1, -12), centre.offset(12, 12, 12))) {
            var s = level.getBlockState(p);
            if (s.is(lakebed)) rock++;
            if (s.is(Blocks.WHITE_CANDLE)) candles++;
            if (s.is(Blocks.SEA_PICKLE)) pickles++;
            if (s.is(Blocks.OAK_SLAB)) raft++;
        }
        boolean door = level.getBlockState(centre.offset(-5, 2, 0)).isAir() && level.getBlockState(centre.offset(-5, 3, 0)).isAir();
        final int ro = rock, ca = candles, pi = pickles, ra = raft;
        helper.succeedIf(() -> {
            helper.assertTrue(ro >= 100, "stone ridges (" + ro + ")");
            helper.assertTrue(ca >= 2 && pi >= 1, "a lit grotto (" + ca + " candles, " + pi + " sea pickles)");
            helper.assertTrue(door, "the grotto's door on the west");
            helper.assertTrue(ra >= 4, "a raft in the crevice (" + ra + ")");
        });
    }

    /** The Reshi Isles: a village of frond-roofed huts on posts, and a feeding rope hung over the water at the shore. */
    @GameTest(template = "empty", batch = "regions_reshi_village", timeoutTicks = 200)
    public static void reshiVillagesFeedTheirIsland(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = meadow(helper);
        BlockPos centre = new BlockPos((ground.getX() >> 4) * 16 + 8, ground.getY(), (ground.getZ() >> 4) * 16 + 8);
        for (BlockPos p : BlockPos.betweenClosed(centre.offset(-24, -3, -24), centre.offset(24, 0, 24))) {
            level.setBlock(p, Blocks.STONE.defaultBlockState(), 2);
        }
        for (BlockPos p : BlockPos.betweenClosed(centre.offset(-24, 1, -24), centre.offset(24, 10, 24))) {
            level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
        }
        for (BlockPos p : BlockPos.betweenClosed(centre.offset(16, -2, -24), centre.offset(24, 0, 24))) {
            level.setBlock(p, Blocks.WATER.defaultBlockState(), 2);       // the sea, east
        }
        place(level, "reshi_villages", centre.above(), 5);
        int thatch = 0, floors = 0, rope = 0;
        for (BlockPos p : BlockPos.betweenClosed(centre.offset(-24, 0, -24), centre.offset(24, 10, 24))) {
            var s = level.getBlockState(p);
            if (s.is(Blocks.DRIED_KELP_BLOCK)) thatch++;
            if (s.is(Blocks.JUNGLE_PLANKS)) floors++;
            if (s.is(Blocks.CHAIN)) rope++;
        }
        final int t = thatch, f = floors, ro = rope;
        helper.succeedIf(() -> {
            helper.assertTrue(t >= 3 * 50, "frond roofs (" + t + ")");
            helper.assertTrue(f >= 3 * 20, "hut floors (" + f + ")");
            helper.assertTrue(ro >= 2, "a feeding rope over the water (" + ro + ")");
        });
    }

    /**
     * Urithiru: thin air on the high peaks (stormlight/thin_air.json) covers Urithiru's peaks from y 240; a sprint builds
     * up breathlessness and rest brings it back twice as fast.
     */
    @GameTest(template = "empty", batch = "regions_thin_air")
    public static void thinAirWindsSprintersOnThePeaks(GameTestHelper helper) {
        var s = com.porcupinestudios.stormlight.weather.ThinAir.settings();
        helper.assertTrue(s.biomes().stream().anyMatch(b -> b.location().equals(com.porcupinestudios.stormlight.StormlightArchive.id("urithiru_peaks"))),
                "Urithiru's peaks have thin air");
        helper.assertTrue(s.minY() == 240, "from y 240 (" + s.minY() + ")");
        int n = 0;
        for (int i = 0; i < 10; i++) {
            n = com.porcupinestudios.stormlight.weather.ThinAir.step(n, true, s);
        }
        helper.assertTrue(n == 10, "ten ticks of sprinting (" + n + ")");
        n = com.porcupinestudios.stormlight.weather.ThinAir.step(n, false, s);
        helper.assertTrue(n == 8, "rest brings breath back twice as fast (" + n + ")");
        helper.succeed();
    }

    /** Marat: its grain pulls down into its burrow when something comes near (the client-side drawn state). */
    @GameTest(template = "empty", batch = "regions_marat_grain")
    public static void maratGrainPullsIntoItsBurrow(GameTestHelper helper) {
        var grain = SAContent.MARAT_GRAIN.get().defaultBlockState();
        helper.assertTrue(grain.hasProperty(com.porcupinestudios.stormlight.block.RetractingPlantBlock.DRAWN)
                && !grain.getValue(com.porcupinestudios.stormlight.block.RetractingPlantBlock.DRAWN), "marat grain stands open and can draw in");
        helper.succeed();
    }

    /** Jah Keved: a lighteyes' estate, a marble-walled garden of bright shalebark round a pool, a two-storey manor. */
    @GameTest(template = "empty", batch = "regions_veden_estate", timeoutTicks = 200)
    public static void vedenEstatesHaveWalledGardens(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = meadow(helper);
        BlockPos centre = new BlockPos((ground.getX() >> 4) * 16 + 8, ground.getY(), (ground.getZ() >> 4) * 16 + 8);
        for (BlockPos p : BlockPos.betweenClosed(centre.offset(-14, -3, -14), centre.offset(14, 0, 14))) {
            level.setBlock(p, Blocks.STONE.defaultBlockState(), 2);
        }
        for (BlockPos p : BlockPos.betweenClosed(centre.offset(-14, 1, -14), centre.offset(14, 12, 14))) {
            level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
        }
        place(level, "veden_estates", centre.above(), 3);
        var marble = net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(com.porcupinestudios.stormlight.StormlightArchive.id("veden_marble"));
        int walls = 0, fans = 0, water = 0, panes = 0;
        for (BlockPos p : BlockPos.betweenClosed(centre.offset(-12, 0, -12), centre.offset(12, 10, 12))) {
            var s = level.getBlockState(p);
            if (s.is(marble)) walls++;
            if (net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath().startsWith("shalebark_fan")) fans++;
            if (s.is(Blocks.WATER)) water++;
            if (s.is(Blocks.GLASS_PANE)) panes++;
        }
        final int w = walls, f = fans, wa = water, pa = panes;
        helper.succeedIf(() -> {
            helper.assertTrue(w >= 400, "marble walls and manor (" + w + ")");
            helper.assertTrue(f >= 10, "beds of shalebark (" + f + ")");
            helper.assertTrue(wa >= 9, "a garden pool (" + wa + ")");
            helper.assertTrue(pa >= 12, "manor windows (" + pa + ")");
        });
    }

    /** Herdaz: abandoned farmsteads, roofless granite walls broken down, rubble and overgrowth. */
    @GameTest(template = "empty", batch = "regions_herdaz_ruins", timeoutTicks = 200)
    public static void herdazFarmsteadsLieInRuins(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = meadow(helper);
        BlockPos centre = new BlockPos((ground.getX() >> 4) * 16 + 8, ground.getY(), (ground.getZ() >> 4) * 16 + 8);
        for (BlockPos p : BlockPos.betweenClosed(centre.offset(-24, -3, -24), centre.offset(24, 0, 24))) {
            level.setBlock(p, Blocks.STONE.defaultBlockState(), 2);
        }
        for (BlockPos p : BlockPos.betweenClosed(centre.offset(-24, 1, -24), centre.offset(24, 8, 24))) {
            level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
        }
        place(level, "herdaz_ruins", centre.above(), 12);
        int walls = 0, tall = 0, moss = 0;
        for (BlockPos p : BlockPos.betweenClosed(centre.offset(-24, 1, -24), centre.offset(24, 6, 24))) {
            var s = level.getBlockState(p);
            if (s.is(Blocks.POLISHED_GRANITE)) {
                walls++;
                if (p.getY() >= centre.getY() + 3) tall++;
            }
            if (s.is(SAContent.ROCK_MOSS_CARPET.get())) moss++;
        }
        final int w = walls, t = tall, m = moss;
        helper.succeedIf(() -> {
            helper.assertTrue(w >= 30, "broken walls (" + w + ")");
            helper.assertTrue(t < w / 2, "mostly broken down, not standing (" + t + " of " + w + " at full height)");
            helper.assertTrue(m >= 3, "moss inside (" + m + ")");
        });
    }

    /** Natanatan: ruins of the fallen Granite Kingdom, rough granite broken down among the undergrowth. */
    @GameTest(template = "empty", batch = "regions_natan_ruins", timeoutTicks = 200)
    public static void natanatanHoldsOldRuins(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = meadow(helper);
        BlockPos centre = new BlockPos((ground.getX() >> 4) * 16 + 8, ground.getY(), (ground.getZ() >> 4) * 16 + 8);
        for (BlockPos p : BlockPos.betweenClosed(centre.offset(-24, -3, -24), centre.offset(24, 0, 24))) {
            level.setBlock(p, Blocks.STONE.defaultBlockState(), 2);
        }
        for (BlockPos p : BlockPos.betweenClosed(centre.offset(-24, 1, -24), centre.offset(24, 8, 24))) {
            level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
        }
        place(level, "natan_ruins", centre.above(), 21);
        int walls = 0;
        for (BlockPos p : BlockPos.betweenClosed(centre.offset(-24, 1, -24), centre.offset(24, 6, 24))) {
            if (level.getBlockState(p).is(Blocks.GRANITE)) walls++;
        }
        final int w = walls;
        helper.succeedIf(() -> helper.assertTrue(w >= 30, "mossy old walls (" + w + ")"));
    }

    /** Steen: a merchant harbour, a railed pier out over the sea with cargo, and stone warehouses at its foot. */
    @GameTest(template = "empty", batch = "regions_steen_harbour", timeoutTicks = 200)
    public static void steenHarboursReachIntoTheSea(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = meadow(helper);
        BlockPos centre = new BlockPos((ground.getX() >> 4) * 16 + 8, ground.getY(), (ground.getZ() >> 4) * 16 + 8);
        for (BlockPos p : BlockPos.betweenClosed(centre.offset(-24, -4, -24), centre.offset(24, 0, 24))) {
            level.setBlock(p, Blocks.STONE.defaultBlockState(), 2);
        }
        for (BlockPos p : BlockPos.betweenClosed(centre.offset(-24, 1, -24), centre.offset(24, 10, 24))) {
            level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
        }
        for (BlockPos p : BlockPos.betweenClosed(centre.offset(10, -3, -24), centre.offset(24, 0, 24))) {
            level.setBlock(p, Blocks.WATER.defaultBlockState(), 2);       // the sea, east
        }
        place(level, "steen_harbours", centre.above(), 8);
        int deck = 0, overWater = 0, walls = 0, cargo = 0;
        for (BlockPos p : BlockPos.betweenClosed(centre.offset(-24, -3, -24), centre.offset(24, 8, 24))) {
            var s = level.getBlockState(p);
            if (s.is(Blocks.SPRUCE_PLANKS)) {
                deck++;
                if (level.getBlockState(p.below()).is(Blocks.WATER)) overWater++;
            }
            if (s.is(Blocks.POLISHED_DIORITE)) walls++;
            if (s.is(Blocks.BARREL)) cargo++;
        }
        final int d = deck, o = overWater, w = walls, cg = cargo;
        helper.succeedIf(() -> {
            helper.assertTrue(d >= 30 && o >= 20, "a pier over the water (" + d + " planks, " + o + " over water)");
            helper.assertTrue(w >= 2 * 50, "warehouses (" + w + ")");
            helper.assertTrue(cg >= 2, "cargo on the pier (" + cg + ")");
        });
    }

    /**
     * Roshar's foliage is never a cube of leaves (Aaron 2026-12-21; block/FoliageBlock): every leaves block of ours
     * is a foliage form with a smaller shape; tufts let you through, pads hold you up, folded foliage shrinks.
     */
    @GameTest(template = "empty", batch = "regions_foliage", timeoutTicks = 40)
    public static void rosharFoliageIsNeverALeafCube(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(1, 2, 1));
        int count = 0;
        for (var holder : net.minecraft.core.registries.BuiltInRegistries.BLOCK.getTagOrEmpty(net.minecraft.tags.BlockTags.LEAVES)) {
            var id = holder.unwrapKey().orElseThrow().location();
            if (!id.getNamespace().equals(com.porcupinestudios.stormlight.StormlightArchive.MOD_ID)) {
                continue;
            }
            count++;
            var block = holder.value();
            helper.assertTrue(block instanceof com.porcupinestudios.stormlight.block.FoliageBlock, id + " is a foliage form");
            var foliage = (com.porcupinestudios.stormlight.block.FoliageBlock) block;
            var state = block.defaultBlockState();
            helper.assertTrue(!net.minecraft.world.level.block.Block.isShapeFullBlock(state.getShape(level, pos)), id + " isn't a cube");
            var collision = state.getCollisionShape(level, pos);
            switch (foliage.form()) {
                case TENDRIL -> helper.assertTrue(collision.isEmpty(), id + ": tufts let you through");
                case PAD -> helper.assertTrue(collision.max(net.minecraft.core.Direction.Axis.Y) > 0.5, id + ": pads hold you up");
                default -> helper.assertTrue(!collision.isEmpty(), id + ": a knob or rib to bump into");
            }
            if (state.hasProperty(com.porcupinestudios.stormlight.block.StormFoldingLeavesBlock.FOLDED)) {
                var shut = state.setValue(com.porcupinestudios.stormlight.block.StormFoldingLeavesBlock.FOLDED, true);
                helper.assertTrue(shut.getShape(level, pos).max(net.minecraft.core.Direction.Axis.Y) < 0.5, id + " shrinks when folded");
            }
        }
        helper.assertTrue(count >= 18, "all our leaves were checked (" + count + ")");
        helper.succeed();
    }

    /** Herdaz: a yu-nerig pupates on the shore (a long carapace shell near the sea), never inland. */
    @GameTest(template = "empty", batch = "regions_yu_nerig", timeoutTicks = 100)
    public static void yuNerigPupateByTheSea(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = meadow(helper);
        for (int dx = -10; dx <= 10; dx++) {
            for (int dz = 6; dz <= 10; dz++) {
                level.setBlock(ground.offset(dx, 0, dz), Blocks.WATER.defaultBlockState(), 2);
                level.setBlock(ground.offset(dx, -1, dz), Blocks.WATER.defaultBlockState(), 2);
            }
        }
        boolean inland = place(level, "yu_nerig_pupae", ground.offset(0, 1, -9), 4700);
        boolean shore = false;
        for (int i = 0; i < 4 && !shore; i++) {
            shore = place(level, "yu_nerig_pupae", ground.offset(0, 1, 0), 4701 + i);
        }
        Block carapace = SAContent.STONES.stream().filter(b -> b.getId().getPath().equals("dead_carapace")).findFirst().orElseThrow().get();
        int shell = count(level, ground, 10, p -> p.getY() > ground.getY() && level.getBlockState(p).is(carapace));
        boolean sh = shore;
        helper.succeedIf(() -> {
            helper.assertTrue(!inland, "no pupa far from the sea");
            helper.assertTrue(sh && shell >= 10, "a ringed shell on the shore (" + shell + " ring blocks)");
        });
    }

    /** Jah Keved: a prickleshell pricks whoever strikes it up close, and pulls in under its spines when struck. */
    @GameTest(template = "empty", batch = "regions_prickleshell", timeoutTicks = 60)
    public static void prickleshellsPrickTheirAttackers(GameTestHelper helper) {
        BlockPos ground = meadow(helper);
        BlockPos rel = helper.relativePos(ground.above());
        var shell = helper.spawn(com.porcupinestudios.stormlight.entity.SAEntities.PRICKLESHELL.get(), rel);
        var zombie = helper.spawn(net.minecraft.world.entity.EntityType.ZOMBIE, rel.east());
        zombie.setNoAi(true);
        float before = zombie.getHealth();
        shell.hurt(helper.getLevel().damageSources().mobAttack(zombie), 2);
        helper.succeedIf(() -> {
            helper.assertTrue(zombie.getHealth() < before, "the spines prick the attacker (" + zombie.getHealth() + ")");
            helper.assertTrue(shell.tucked(), "struck, it pulls in");
        });
    }

    /** The Misted Mountains: a Shin watch post stands all of timber, with a ladder up and a signal fire on top. */
    @GameTest(template = "empty", batch = "regions_watch_post", timeoutTicks = 60)
    public static void shinWatchPostsStandOnTimber(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = meadow(helper);
        boolean placed = place(level, "shin_watch_posts", ground.above(), 4800);
        int fires = count(level, ground, 8, p -> level.getBlockState(p).is(Blocks.CAMPFIRE));
        int ladders = count(level, ground, 8, p -> level.getBlockState(p).is(Blocks.LADDER));
        int stone = count(level, ground, 8, p -> p.getY() > ground.getY() && level.getBlockState(p).is(net.minecraft.tags.BlockTags.BASE_STONE_OVERWORLD));
        helper.succeedIf(() -> {
            helper.assertTrue(placed && fires == 1, "a watch post with its signal fire (" + fires + ")");
            helper.assertTrue(ladders >= 6, "a ladder up (" + ladders + ")");
            helper.assertTrue(stone == 0, "no stone in it (" + stone + ")");
        });
    }

    /** Aimia: fake gemhearts lie on the rock, glass that shatters and gives nothing back. */
    @GameTest(template = "empty", batch = "regions_fake_gemheart", timeoutTicks = 60)
    public static void fakeGemheartsShatterToNothing(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = meadow(helper);
        boolean placed = false;
        for (int i = 0; i < 4 && !placed; i++) {
            placed = place(level, "fake_gemhearts", ground.above(), 4900 + i)
                    && count(level, ground, 8, p -> level.getBlockState(p).is(SAContent.FAKE_GEMHEART.get())) > 0;
        }
        BlockPos at = ground.offset(9, 1, 9);
        level.setBlock(at, SAContent.FAKE_GEMHEART.get().defaultBlockState(), 3);
        var drops = net.minecraft.world.level.block.Block.getDrops(level.getBlockState(at), level, at, null);
        boolean ok = placed;
        helper.succeedIf(() -> {
            helper.assertTrue(ok, "fake gemhearts on the rock");
            helper.assertTrue(drops.isEmpty(), "broken by hand it gives nothing (" + drops + ")");
        });
    }

    /** Natanatan: where the sea lies east, toward the storms, the coast is broken into tuff stacks standing in the water. */
    @GameTest(template = "empty", batch = "regions_crumbling_coast", timeoutTicks = 60)
    public static void natanatanCoastCrumblesToStacks(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = meadow(helper);
        for (int dx = 3; dx <= 14; dx++) {
            for (int dz = -10; dz <= 10; dz++) {
                for (int dy = 0; dy >= -3; dy--) {
                    level.setBlock(ground.offset(dx, dy, dz), Blocks.WATER.defaultBlockState(), 2);
                }
            }
        }
        boolean inland = place(level, "crumbling_coast", ground.offset(-14, 1, 0), 5100);
        boolean coast = false;
        for (int i = 0; i < 4 && !coast; i++) {
            coast = place(level, "crumbling_coast", ground.offset(0, 1, 0), 5101 + i)
                    && count(level, ground, 14, p -> p.getX() >= ground.getX() + 3 && p.getY() > ground.getY()
                            && level.getBlockState(p).is(Blocks.TUFF)) > 0;
        }
        int stack = count(level, ground, 14, p -> p.getX() >= ground.getX() + 3 && p.getY() > ground.getY()
                && (level.getBlockState(p).is(Blocks.TUFF) || level.getBlockState(p).is(Blocks.GRANITE)));
        boolean c = coast;
        for (BlockPos p : BlockPos.betweenClosed(ground.offset(-24, -6, -24), ground.offset(24, 14, 24))) {   // the stacks reach past this plot
            level.setBlock(p, p.getY() < helper.absolutePos(BlockPos.ZERO).getY() ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState(), 2);
        }
        helper.succeedIf(() -> {
            helper.assertTrue(!inland, "no stacks far from the sea");
            helper.assertTrue(c && stack >= 6, "rock stacks stand out of the eastern water (" + stack + ")");
        });
    }

    /** The Storm Barrens: their crumbling cliffs form on whichever side the sea lies (here the north), in basalt. */
    @GameTest(template = "empty", batch = "regions_barrens_cliffs", timeoutTicks = 60)
    public static void stormBarrensCliffsCrumbleAnySide(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = meadow(helper);
        for (int dz = -14; dz <= -3; dz++) {
            for (int dx = -10; dx <= 10; dx++) {
                for (int dy = 0; dy >= -3; dy--) {
                    level.setBlock(ground.offset(dx, dy, dz), Blocks.WATER.defaultBlockState(), 2);
                }
            }
        }
        boolean placed = false;
        for (int i = 0; i < 4 && !placed; i++) {
            placed = place(level, "crumbling_cliffs_barrens", ground.offset(0, 1, 0), 5200 + i)
                    && count(level, ground, 14, p -> p.getZ() <= ground.getZ() - 3 && p.getY() > ground.getY()
                            && level.getBlockState(p).is(Blocks.BASALT)) > 0;
        }
        boolean ok = placed;
        for (BlockPos p : BlockPos.betweenClosed(ground.offset(-24, -6, -24), ground.offset(24, 18, 24))) {   // the stacks reach past this plot
            level.setBlock(p, p.getY() < helper.absolutePos(BlockPos.ZERO).getY() ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState(), 2);
        }
        helper.succeedIf(() -> helper.assertTrue(ok, "basalt stacks stand in the northern water"));
    }

    /** Leetail grows only in the lee of rock: in a strip west of a wall, never east of it or out in the open. */
    @GameTest(template = "empty", batch = "regions_leetail", timeoutTicks = 60)
    public static void leetailTrailsWestOfRock(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = meadow(helper);
        int wx = ground.getX() + 1;
        for (int dz = -8; dz <= 8; dz++) {
            for (int dy = 1; dy <= 2; dy++) {
                level.setBlock(new BlockPos(wx, ground.getY() + dy, ground.getZ() + dz), Blocks.STONE.defaultBlockState(), 2);
            }
        }
        for (int i = 0; i < 4; i++) {
            place(level, "leetails", ground.above(), 5300 + i);
        }
        Block leetail = SAContent.LEETAIL.get();
        int lee = count(level, ground, 9, p -> level.getBlockState(p).is(leetail) && p.getX() < wx && p.getX() >= wx - 3);
        int wrong = count(level, ground, 9, p -> level.getBlockState(p).is(leetail) && (p.getX() > wx || p.getX() < wx - 3));
        helper.succeedIf(() -> {
            helper.assertTrue(lee > 3, "leetail in the wall's lee (" + lee + ")");
            helper.assertTrue(wrong == 0, "none on the windward side or out in the open (" + wrong + ")");
        });
    }

    /** Nookwort grows only in nooks: every one has rock on two sides that meet, as in the inside corner of an L wall. */
    @GameTest(template = "empty", batch = "regions_nookwort", timeoutTicks = 60)
    public static void nookwortHidesInCorners(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = meadow(helper);
        int wx = ground.getX() + 2, wz = ground.getZ() + 2;
        for (int d = -5; d <= 0; d++) {
            for (int dy = 1; dy <= 2; dy++) {
                level.setBlock(new BlockPos(wx, ground.getY() + dy, wz + d), Blocks.STONE.defaultBlockState(), 2);
                level.setBlock(new BlockPos(wx + d, ground.getY() + dy, wz), Blocks.STONE.defaultBlockState(), 2);
            }
        }
        for (int i = 0; i < 4; i++) {
            place(level, "nookworts", ground.above(), 5400 + i);
        }
        Block nookwort = SAContent.NOOKWORT.get();
        java.util.function.Predicate<BlockPos> solid = q -> level.getBlockState(q).isSolid();
        int inNook = count(level, ground, 9, p -> level.getBlockState(p).is(nookwort)
                && (solid.test(p.east()) || solid.test(p.west())) && (solid.test(p.north()) || solid.test(p.south())));
        int all = count(level, ground, 9, p -> level.getBlockState(p).is(nookwort));
        helper.succeedIf(() -> {
            helper.assertTrue(inNook >= 1, "nookwort in the wall's corner (" + inNook + ")");
            helper.assertTrue(all == inNook, "none along a plain wall or in the open (" + (all - inNook) + ")");
        });
    }

    /** House Davar's quarries: a stepped pit open to the sky, floored and faced with Veden marble. */
    @GameTest(template = "empty", batch = "regions_davar", timeoutTicks = 60)
    public static void davarQuarriesCutSteppedMarblePits(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = meadow(helper);
        boolean placed = place(level, "davar_quarries", ground.above(), 5501);
        int cx = (ground.getX() >> 4) * 16 + 8, cz = (ground.getZ() >> 4) * 16 + 8;
        int top = ground.getY() + 1;
        int open = 0;
        for (int dy = 1; dy <= 6; dy++) {
            if (level.getBlockState(new BlockPos(cx, top - dy, cz)).isAir()
                    || !level.getBlockState(new BlockPos(cx, top - dy, cz)).isSolid()) {
                open++;
            }
        }
        boolean marbleFloor = level.getBlockState(new BlockPos(cx, top - 7, cz)).is(net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(com.porcupinestudios.stormlight.StormlightArchive.id("veden_marble")));
        int finalOpen = open;
        for (BlockPos p : BlockPos.betweenClosed(new BlockPos(cx - 16, top - 10, cz - 16), new BlockPos(cx + 16, top + 8, cz + 16))) {
            level.setBlock(p, p.getY() < helper.absolutePos(BlockPos.ZERO).getY() ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState(), 2);
        }
        helper.succeedIf(() -> {
            helper.assertTrue(placed, "the quarry was cut");
            helper.assertTrue(finalOpen == 6, "the pit is open six blocks down at its middle (" + finalOpen + ")");
            helper.assertTrue(marbleFloor, "its floor is Veden marble");
        });
    }

    /** The Purelake's bed is furrowed: grooves cut under the water, while the dry bank beside it is left whole. */
    @GameTest(template = "empty", batch = "regions_furrows", timeoutTicks = 60)
    public static void lakebedFurrowsCutOnlyUnderWater(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = meadow(helper);
        int cx = (ground.getX() >> 4) * 16 + 8, cz = (ground.getZ() >> 4) * 16 + 8;
        int y = ground.getY();
        // a shallow lake over the whole chunk, two blocks of water on stone
        for (int dx = -22; dx <= 22; dx++) {
            for (int dz = -22; dz <= 22; dz++) {
                for (int dy = -4; dy <= 0; dy++) {
                    level.setBlock(new BlockPos(cx + dx, y + dy, cz + dz), Blocks.STONE.defaultBlockState(), 2);
                }
                for (int dy = 1; dy <= 2; dy++) {
                    level.setBlock(new BlockPos(cx + dx, y + dy, cz + dz), dx < 14 ? Blocks.WATER.defaultBlockState() : Blocks.AIR.defaultBlockState(), 2);
                }
            }
        }
        for (int i = 0; i < 3; i++) {
            place(level, "lakebed_furrows", new BlockPos(cx, y + 1, cz), 5700 + i);
        }
        int cut = 0, dryCut = 0;
        for (int dx = -22; dx <= 22; dx++) {
            for (int dz = -22; dz <= 22; dz++) {
                if (!level.getBlockState(new BlockPos(cx + dx, y, cz + dz)).isSolid()) {
                    if (dx < 14) {
                        cut++;
                    } else {
                        dryCut++;
                    }
                }
            }
        }
        int fc = cut, fd = dryCut;
        for (BlockPos p : BlockPos.betweenClosed(new BlockPos(cx - 22, y - 6, cz - 22), new BlockPos(cx + 22, y + 4, cz + 22))) {
            level.setBlock(p, p.getY() < helper.absolutePos(BlockPos.ZERO).getY() ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState(), 2);
        }
        helper.succeedIf(() -> {
            helper.assertTrue(fc > 10, "furrows cut into the bed under water (" + fc + ")");
            helper.assertTrue(fd == 0, "none on dry ground (" + fd + ")");
        });
    }

    /** A Shin pasture: a timber-fenced paddock with a gate, a trough of water and grazing animals, and no stone. */
    @GameTest(template = "empty", batch = "regions_shin_pasture", timeoutTicks = 60)
    public static void shinPastureFencesItsHerd(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = meadow(helper);
        int cx = (ground.getX() >> 4) * 16 + 8, cz = (ground.getZ() >> 4) * 16 + 8;
        for (int dx = -18; dx <= 18; dx++) {
            for (int dz = -18; dz <= 18; dz++) {
                for (int dy = -3; dy <= 32; dy++) {   // high: a neighbour test's leftovers above would be read as the ground
                    level.setBlock(new BlockPos(cx + dx, ground.getY() + dy, cz + dz),
                            dy < 0 ? Blocks.DIRT.defaultBlockState() : dy == 0 ? Blocks.GRASS_BLOCK.defaultBlockState() : Blocks.AIR.defaultBlockState(), 2);
                }
            }
        }
        boolean placed = place(level, "shin_pastures", ground.above(), 5901);
        int fences = 0, gates = 0, water = 0, stone = 0;
        for (BlockPos p : BlockPos.betweenClosed(new BlockPos(cx - 18, ground.getY() - 2, cz - 18), new BlockPos(cx + 18, ground.getY() + 3, cz + 18))) {
            net.minecraft.world.level.block.state.BlockState s = level.getBlockState(p);
            fences += s.is(Blocks.SPRUCE_FENCE) ? 1 : 0;
            gates += s.is(Blocks.SPRUCE_FENCE_GATE) ? 1 : 0;
            water += s.is(Blocks.WATER) ? 1 : 0;
            stone += s.is(net.minecraft.tags.BlockTags.BASE_STONE_OVERWORLD) ? 1 : 0;
        }
        var box = new net.minecraft.world.phys.AABB(cx - 18, ground.getY() - 2, cz - 18, cx + 18, ground.getY() + 6, cz + 18);
        int animals = level.getEntitiesOfClass(net.minecraft.world.entity.animal.Animal.class, box).size();
        level.getEntitiesOfClass(net.minecraft.world.entity.animal.Animal.class, box).forEach(e -> e.discard());
        int f = fences, g = gates, w = water, st = stone;
        for (BlockPos p : BlockPos.betweenClosed(new BlockPos(cx - 18, ground.getY() - 3, cz - 18), new BlockPos(cx + 18, ground.getY() + 32, cz + 18))) {
            level.setBlock(p, p.getY() < helper.absolutePos(BlockPos.ZERO).getY() ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState(), 2);
        }
        helper.succeedIf(() -> {
            helper.assertTrue(placed, "the pasture was laid out");
            helper.assertTrue(f >= 60, "a fence ring (" + f + ")");
            helper.assertTrue(g == 1, "one gate (" + g + ")");
            helper.assertTrue(w == 3, "a trough of three water (" + w + ")");
            helper.assertTrue(animals >= 3, "animals grazing (" + animals + ")");
            helper.assertTrue(st == 0, "no stone (" + st + ")");
        });
    }

    /** Stormlichen crusts bare ground in patches, flat on top of it. */
    @GameTest(template = "empty", batch = "regions_stormlichen", timeoutTicks = 60)
    public static void stormlichenCrustsTheGround(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = meadow(helper);
        for (int i = 0; i < 3; i++) {
            place(level, "stormlichen", ground.above(), 6200 + i);
        }
        Block lichen = SAContent.STORMLICHEN.get();
        int flat = count(level, ground, 9, p -> level.getBlockState(p).is(lichen) && level.getBlockState(p.below()).isSolid());
        int floating = count(level, ground, 9, p -> level.getBlockState(p).is(lichen) && !level.getBlockState(p.below()).isSolid());
        helper.succeedIf(() -> {
            helper.assertTrue(flat > 8, "a crust of stormlichen (" + flat + ")");
            helper.assertTrue(floating == 0, "none hanging in the air (" + floating + ")");
        });
    }

    /** Pass 83: the biomes that had only cremlings now have animals that fit them. */
    @GameTest(template = "empty", batch = "regions_more_fauna", timeoutTicks = 20)
    public static void sparseBiomesHaveAnimals(GameTestHelper helper) {
        var biomes = helper.getLevel().registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.BIOME);
        String[][] want = {{"hexi_highlands", "kurl"}, {"horneater_foothills", "kurl"}, {"horneater_foothills", "mink"},
                {"reshi_coast", "kurl"}, {"misted_foothills", "mink"}, {"emul_rocklands", "rat"}, {"makabak_plains", "rat"},
                {"makabak_plains", "chull"}, {"makabak_dropdead_stands", "chull"}, {"reshi_isles", "kurl"},
                {"reshi_frond_jungle", "kurl"}, {"babatharnam_jungle", "kurl"}, {"babatharnam_jungle", "mink"}, {"uncharted_isles", "kurl"}};
        StringBuilder missing = new StringBuilder();
        for (String[] w : want) {
            var biome = biomes.get(com.porcupinestudios.stormlight.StormlightArchive.id(w[0]));
            var type = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.get(com.porcupinestudios.stormlight.StormlightArchive.id(w[1]));
            boolean found = biome != null && biome.getMobSettings().getMobs(net.minecraft.world.entity.MobCategory.CREATURE).unwrap()
                    .stream().anyMatch(d -> d.type == type);
            if (!found) missing.append(' ').append(w[0]).append('/').append(w[1]);
        }
        helper.succeedIf(() -> helper.assertTrue(missing.isEmpty(), "spawns missing:" + missing));
    }

    /** Rimeknot: knots on the peaks' bare rock, none on the snow between. */
    @GameTest(template = "empty", batch = "regions_rimeknot", timeoutTicks = 60)
    public static void rimeknotHoldsToBareRock(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = meadow(helper);
        for (BlockPos p : BlockPos.betweenClosed(ground.offset(-9, -3, -9), ground.offset(9, 4, 9))) {
            boolean snow = p.getX() < ground.getX();
            level.setBlock(p, p.getY() > ground.getY() ? Blocks.AIR.defaultBlockState()
                    : snow ? Blocks.SNOW_BLOCK.defaultBlockState() : Blocks.STONE.defaultBlockState(), 2);
        }
        for (int i = 0; i < 4; i++) {
            place(level, "rimeknots", ground.offset(0, 1, -6 + 4 * i), 8200 + i);
        }
        Block knot = SAContent.RIMEKNOT.get();
        int rock = count(level, ground.above(), 9, p -> level.getBlockState(p).is(knot) && level.getBlockState(p.below()).is(Blocks.STONE));
        int snow = count(level, ground.above(), 9, p -> level.getBlockState(p).is(knot) && level.getBlockState(p.below()).is(Blocks.SNOW_BLOCK));
        helper.succeedIf(() -> {
            helper.assertTrue(rock >= 5, "rimeknots on the bare rock (" + rock + ")");
            helper.assertTrue(snow == 0, "none on the snow (" + snow + ")");
        });
    }

    /** Floodwrack: mats grow on the chasm floor's rock. */
    @GameTest(template = "empty", batch = "regions_floodwrack", timeoutTicks = 60)
    public static void floodwrackMatsTheChasmFloor(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = meadow(helper);
        for (BlockPos p : BlockPos.betweenClosed(ground.offset(-9, -3, -9), ground.offset(9, 4, 9))) {
            level.setBlock(p, p.getY() > ground.getY() ? Blocks.AIR.defaultBlockState() : Blocks.TUFF.defaultBlockState(), 2);
        }
        for (int i = 0; i < 4; i++) {
            place(level, "floodwrack", ground.offset(0, 1, -6 + 4 * i), 8600 + i);
        }
        Block wrack = SAContent.FLOODWRACK.get();
        int mats = count(level, ground.above(), 9, p -> level.getBlockState(p).is(wrack));
        helper.succeedIf(() -> helper.assertTrue(mats >= 5, "floodwrack on the chasm floor (" + mats + ")"));
    }

    /** Barnaclebud: clumps grow on the Uncharted isles' bare sea rock. */
    @GameTest(template = "empty", batch = "regions_barnaclebud", timeoutTicks = 60)
    public static void barnaclebudsClingToSeaRock(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = meadow(helper);
        for (BlockPos p : BlockPos.betweenClosed(ground.offset(-9, -3, -9), ground.offset(9, 4, 9))) {
            level.setBlock(p, p.getY() > ground.getY() ? Blocks.AIR.defaultBlockState() : Blocks.STONE.defaultBlockState(), 2);
        }
        for (int i = 0; i < 4; i++) {
            place(level, "barnaclebuds", ground.offset(0, 1, -6 + 4 * i), 8500 + i);
        }
        Block bud = SAContent.BARNACLEBUD.get();
        int buds = count(level, ground.above(), 9, p -> level.getBlockState(p).is(bud));
        helper.succeedIf(() -> helper.assertTrue(buds >= 5, "barnaclebuds on the sea rock (" + buds + ")"));
    }

    /** Bonewort: ribs grow on the Barrens ridge tuff. */
    @GameTest(template = "empty", batch = "regions_bonewort", timeoutTicks = 60)
    public static void bonewortsRibTheBarrensRidges(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = meadow(helper);
        for (BlockPos p : BlockPos.betweenClosed(ground.offset(-9, -3, -9), ground.offset(9, 4, 9))) {
            level.setBlock(p, p.getY() > ground.getY() ? Blocks.AIR.defaultBlockState() : Blocks.TUFF.defaultBlockState(), 2);
        }
        for (int i = 0; i < 4; i++) {
            place(level, "boneworts", ground.offset(0, 1, -3 + 2 * i), 9925 + i);
        }
        Block bone = SAContent.BONEWORT.get();
        int bones = count(level, ground.above(), 9, p -> level.getBlockState(p).is(bone));
        // clear every rib the patches threw, even past the plot, so a neighbouring test's ground stays clean
        for (BlockPos p : BlockPos.betweenClosed(ground.offset(-16, -2, -16), ground.offset(16, 4, 16))) {
            if (level.getBlockState(p).is(bone)) level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
        }
        helper.succeedIf(() -> helper.assertTrue(bones >= 5, "bonewort on the Barrens ridges (" + bones + ")"));
    }

    /** Crookstem: crooks grow on the Urithiru scree gravel. */
    @GameTest(template = "empty", batch = "regions_crookstem", timeoutTicks = 60)
    public static void crookstemsBendOverTheScree(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = meadow(helper);
        for (BlockPos p : BlockPos.betweenClosed(ground.offset(-9, -3, -9), ground.offset(9, 4, 9))) {
            level.setBlock(p, p.getY() > ground.getY() ? Blocks.AIR.defaultBlockState()
                    : p.getY() == ground.getY() ? Blocks.GRAVEL.defaultBlockState() : Blocks.STONE.defaultBlockState(), 2);
        }
        for (int i = 0; i < 4; i++) {
            place(level, "crookstems", ground.offset(0, 1, -3 + 2 * i), 9935 + i);
        }
        Block crook = SAContent.CROOKSTEM.get();
        int crooks = count(level, ground.above(), 9, p -> level.getBlockState(p).is(crook));
        // clear every crook the patches threw, even past the plot, so a neighbouring test's ground stays clean
        for (BlockPos p : BlockPos.betweenClosed(ground.offset(-16, -2, -16), ground.offset(16, 4, 16))) {
            if (level.getBlockState(p).is(crook)) level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
        }
        helper.succeedIf(() -> helper.assertTrue(crooks >= 5, "crookstem on the scree (" + crooks + ")"));
    }

    /** Flaresprig: sprigs grow on the Horneater ridge tuff. */
    @GameTest(template = "empty", batch = "regions_flaresprig", timeoutTicks = 60)
    public static void flaresprigsForkOnTheSlateRidges(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = meadow(helper);
        for (BlockPos p : BlockPos.betweenClosed(ground.offset(-9, -3, -9), ground.offset(9, 4, 9))) {
            level.setBlock(p, p.getY() > ground.getY() ? Blocks.AIR.defaultBlockState() : Blocks.TUFF.defaultBlockState(), 2);
        }
        for (int i = 0; i < 4; i++) {
            place(level, "flaresprigs", ground.offset(0, 1, -3 + 2 * i), 9945 + i);
        }
        Block sprig = SAContent.FLARESPRIG.get();
        int sprigs = count(level, ground.above(), 9, p -> level.getBlockState(p).is(sprig));
        // clear every sprig the patches threw, even past the plot, so a neighbouring test's ground stays clean
        for (BlockPos p : BlockPos.betweenClosed(ground.offset(-16, -2, -16), ground.offset(16, 4, 16))) {
            if (level.getBlockState(p).is(sprig)) level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
        }
        helper.succeedIf(() -> helper.assertTrue(sprigs >= 5, "flaresprig on the slate ridges (" + sprigs + ")"));
    }

    /** Dewspire: spires grow on the Misted slopes' andesite. */
    @GameTest(template = "empty", batch = "regions_dewspire", timeoutTicks = 60)
    public static void dewspiresRiseOnTheMistedSlopes(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = meadow(helper);
        for (BlockPos p : BlockPos.betweenClosed(ground.offset(-9, -3, -9), ground.offset(9, 4, 9))) {
            level.setBlock(p, p.getY() > ground.getY() ? Blocks.AIR.defaultBlockState() : Blocks.ANDESITE.defaultBlockState(), 2);
        }
        for (int i = 0; i < 4; i++) {
            place(level, "dewspires", ground.offset(0, 1, -3 + 2 * i), 9955 + i);
        }
        Block spire = SAContent.DEWSPIRE.get();
        int spires = count(level, ground.above(), 9, p -> level.getBlockState(p).is(spire));
        // clear every spire the patches threw, even past the plot, so a neighbouring test's ground stays clean
        for (BlockPos p : BlockPos.betweenClosed(ground.offset(-16, -2, -16), ground.offset(16, 4, 16))) {
            if (level.getBlockState(p).is(spire)) level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
        }
        helper.succeedIf(() -> helper.assertTrue(spires >= 5, "dewspire on the Misted slopes (" + spires + ")"));
    }

    /** Spearwort: stems grow in the broken fields' coarse dirt. */
    @GameTest(template = "empty", batch = "regions_spearwort", timeoutTicks = 60)
    public static void spearwortsStandInTheBrokenFields(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = meadow(helper);
        for (BlockPos p : BlockPos.betweenClosed(ground.offset(-9, -3, -9), ground.offset(9, 4, 9))) {
            level.setBlock(p, p.getY() > ground.getY() ? Blocks.AIR.defaultBlockState() : Blocks.COARSE_DIRT.defaultBlockState(), 2);
        }
        for (int i = 0; i < 4; i++) {
            place(level, "spearworts", ground.offset(0, 1, -3 + 2 * i), 9965 + i);
        }
        Block spear = SAContent.SPEARWORT.get();
        int spears = count(level, ground.above(), 9, p -> level.getBlockState(p).is(spear));
        // clear every stem the patches threw, even past the plot, so a neighbouring test's ground stays clean
        for (BlockPos p : BlockPos.betweenClosed(ground.offset(-16, -2, -16), ground.offset(16, 4, 16))) {
            if (level.getBlockState(p).is(spear)) level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
        }
        helper.succeedIf(() -> helper.assertTrue(spears >= 5, "spearwort in the broken fields (" + spears + ")"));
    }

    /** Rollpad: pads grow on the longroot-flat mud. */
    @GameTest(template = "empty", batch = "regions_rollpad", timeoutTicks = 60)
    public static void rollpadsSpreadOnTheLongrootFlats(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = meadow(helper);
        for (BlockPos p : BlockPos.betweenClosed(ground.offset(-9, -3, -9), ground.offset(9, 4, 9))) {
            level.setBlock(p, p.getY() > ground.getY() ? Blocks.AIR.defaultBlockState() : Blocks.PACKED_MUD.defaultBlockState(), 2);
        }
        for (int i = 0; i < 4; i++) {
            place(level, "rollpads", ground.offset(0, 1, -3 + 2 * i), 9975 + i);
        }
        Block pad = SAContent.ROLLPAD.get();
        int pads = count(level, ground.above(), 9, p -> level.getBlockState(p).is(pad));
        // clear every pad the patches threw, even past the plot, so a neighbouring test's ground stays clean
        for (BlockPos p : BlockPos.betweenClosed(ground.offset(-16, -2, -16), ground.offset(16, 4, 16))) {
            if (level.getBlockState(p).is(pad)) level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
        }
        helper.succeedIf(() -> helper.assertTrue(pads >= 5, "rollpad on the longroot flats (" + pads + ")"));
    }

    /** Plateleaf: tiers grow on the shell-graveyard calcite. */
    @GameTest(template = "empty", batch = "regions_plateleaf", timeoutTicks = 60)
    public static void plateleavesTierTheShellGraveyard(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = meadow(helper);
        for (BlockPos p : BlockPos.betweenClosed(ground.offset(-9, -3, -9), ground.offset(9, 4, 9))) {
            level.setBlock(p, p.getY() > ground.getY() ? Blocks.AIR.defaultBlockState() : Blocks.CALCITE.defaultBlockState(), 2);
        }
        for (int i = 0; i < 4; i++) {
            place(level, "plateleaves", ground.offset(0, 1, -3 + 2 * i), 9995 + i);
        }
        Block plate = SAContent.PLATELEAF.get();
        int plates = count(level, ground.above(), 9, p -> level.getBlockState(p).is(plate));
        // clear every tier the patches threw, even past the plot, so a neighbouring test's ground stays clean
        for (BlockPos p : BlockPos.betweenClosed(ground.offset(-16, -2, -16), ground.offset(16, 4, 16))) {
            if (level.getBlockState(p).is(plate)) level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
        }
        helper.succeedIf(() -> helper.assertTrue(plates >= 5, "plateleaf in the shell graveyard (" + plates + ")"));
    }

    /** Beadwort: bead sprays grow on the Hexi ripples. */
    @GameTest(template = "empty", batch = "regions_beadwort", timeoutTicks = 60)
    public static void beadwortsBeadTheRipples(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = meadow(helper);
        for (BlockPos p : BlockPos.betweenClosed(ground.offset(-9, -3, -9), ground.offset(9, 4, 9))) {
            level.setBlock(p, p.getY() > ground.getY() ? Blocks.AIR.defaultBlockState() : Blocks.BROWN_TERRACOTTA.defaultBlockState(), 2);
        }
        for (int i = 0; i < 4; i++) {
            place(level, "beadworts", ground.offset(0, 1, -3 + 2 * i), 9990 + i);
        }
        Block bead = SAContent.BEADWORT.get();
        int beads = count(level, ground.above(), 9, p -> level.getBlockState(p).is(bead));
        // clear every spray the patches threw, even past the plot, so a neighbouring test's ground stays clean
        for (BlockPos p : BlockPos.betweenClosed(ground.offset(-16, -2, -16), ground.offset(16, 4, 16))) {
            if (level.getBlockState(p).is(bead)) level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
        }
        helper.succeedIf(() -> helper.assertTrue(beads >= 5, "beadwort on the Hexi ripples (" + beads + ")"));
    }

    /** Funnelwort: rosettes grow on the runoff clay. */
    @GameTest(template = "empty", batch = "regions_funnelwort", timeoutTicks = 60)
    public static void funnelwortsDrinkTheRunoff(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = meadow(helper);
        for (BlockPos p : BlockPos.betweenClosed(ground.offset(-9, -3, -9), ground.offset(9, 4, 9))) {
            level.setBlock(p, p.getY() > ground.getY() ? Blocks.AIR.defaultBlockState() : Blocks.CLAY.defaultBlockState(), 2);
        }
        for (int i = 0; i < 4; i++) {
            place(level, "funnelworts", ground.offset(0, 1, -3 + 2 * i), 9980 + i);
        }
        Block funnel = SAContent.FUNNELWORT.get();
        int funnels = count(level, ground.above(), 9, p -> level.getBlockState(p).is(funnel));
        // clear every rosette the patches threw, even past the plot, so a neighbouring test's ground stays clean
        for (BlockPos p : BlockPos.betweenClosed(ground.offset(-16, -2, -16), ground.offset(16, 4, 16))) {
            if (level.getBlockState(p).is(funnel)) level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
        }
        helper.succeedIf(() -> helper.assertTrue(funnels >= 5, "funnelwort on runoff clay (" + funnels + ")"));
    }

    /** Tufthorn: knobs grow on the Marat tor granite. */
    @GameTest(template = "empty", batch = "regions_tufthorn", timeoutTicks = 60)
    public static void tufthornsBristleAmongTheTors(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = meadow(helper);
        for (BlockPos p : BlockPos.betweenClosed(ground.offset(-9, -3, -9), ground.offset(9, 4, 9))) {
            level.setBlock(p, p.getY() > ground.getY() ? Blocks.AIR.defaultBlockState() : Blocks.GRANITE.defaultBlockState(), 2);
        }
        for (int i = 0; i < 4; i++) {
            place(level, "tufthorns", ground.offset(0, 1, -3 + 2 * i), 9970 + i);
        }
        Block knob = SAContent.TUFTHORN.get();
        int knobs = count(level, ground.above(), 9, p -> level.getBlockState(p).is(knob));
        // clear every knob the patches threw, even past the plot, so a neighbouring test's ground stays clean
        for (BlockPos p : BlockPos.betweenClosed(ground.offset(-16, -2, -16), ground.offset(16, 4, 16))) {
            if (level.getBlockState(p).is(knob)) level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
        }
        helper.succeedIf(() -> helper.assertTrue(knobs >= 5, "tufthorn among the tors (" + knobs + ")"));
    }

    /** Clampleaf: leaf pairs grow on the Alethi farm mud. */
    @GameTest(template = "empty", batch = "regions_clampleaf", timeoutTicks = 60)
    public static void clampleavesEdgeTheAlethiFields(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = meadow(helper);
        for (BlockPos p : BlockPos.betweenClosed(ground.offset(-9, -3, -9), ground.offset(9, 4, 9))) {
            level.setBlock(p, p.getY() > ground.getY() ? Blocks.AIR.defaultBlockState() : Blocks.PACKED_MUD.defaultBlockState(), 2);
        }
        for (int i = 0; i < 4; i++) {
            place(level, "clampleaves", ground.offset(0, 1, -3 + 2 * i), 9960 + i);
        }
        Block clamp = SAContent.CLAMPLEAF.get();
        int clamps = count(level, ground.above(), 9, p -> level.getBlockState(p).is(clamp));
        // clear every leaf pair the patches threw, even past the plot, so a neighbouring test's ground stays clean
        for (BlockPos p : BlockPos.betweenClosed(ground.offset(-16, -2, -16), ground.offset(16, 4, 16))) {
            if (level.getBlockState(p).is(clamp)) level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
        }
        helper.succeedIf(() -> helper.assertTrue(clamps >= 5, "clampleaf on Alethi farm mud (" + clamps + ")"));
    }

    /** Spoolwort: ribbons grow on the Iri prairie ground. */
    @GameTest(template = "empty", batch = "regions_spoolwort", timeoutTicks = 60)
    public static void spoolwortsRibbonThePrairie(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = meadow(helper);
        for (BlockPos p : BlockPos.betweenClosed(ground.offset(-9, -3, -9), ground.offset(9, 4, 9))) {
            level.setBlock(p, p.getY() > ground.getY() ? Blocks.AIR.defaultBlockState() : Blocks.YELLOW_TERRACOTTA.defaultBlockState(), 2);
        }
        for (int i = 0; i < 4; i++) {
            place(level, "spoolworts", ground.offset(0, 1, -3 + 2 * i), 9950 + i);
        }
        Block spool = SAContent.SPOOLWORT.get();
        int spools = count(level, ground.above(), 9, p -> level.getBlockState(p).is(spool));
        // clear every ribbon the patches threw, even past the plot, so a neighbouring test's ground stays clean
        for (BlockPos p : BlockPos.betweenClosed(ground.offset(-16, -2, -16), ground.offset(16, 4, 16))) {
            if (level.getBlockState(p).is(spool)) level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
        }
        helper.succeedIf(() -> helper.assertTrue(spools >= 5, "spoolwort on the Iri prairie (" + spools + ")"));
    }

    /** Lanternwort: cages grow on the mastwood-forest andesite. */
    @GameTest(template = "empty", batch = "regions_lanternwort", timeoutTicks = 60)
    public static void lanternwortsLightTheMastwoodFloor(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = meadow(helper);
        for (BlockPos p : BlockPos.betweenClosed(ground.offset(-9, -3, -9), ground.offset(9, 4, 9))) {
            level.setBlock(p, p.getY() > ground.getY() ? Blocks.AIR.defaultBlockState() : Blocks.ANDESITE.defaultBlockState(), 2);
        }
        for (int i = 0; i < 4; i++) {
            place(level, "lanternworts", ground.offset(0, 1, -3 + 2 * i), 9900 + i);
        }
        Block lantern = SAContent.LANTERNWORT.get();
        int lanterns = count(level, ground.above(), 9, p -> level.getBlockState(p).is(lantern));
        // clear every cage the patches threw, even past the plot, so a neighbouring test's ground stays clean
        for (BlockPos p : BlockPos.betweenClosed(ground.offset(-16, -2, -16), ground.offset(16, 4, 16))) {
            if (level.getBlockState(p).is(lantern)) level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
        }
        helper.succeedIf(() -> helper.assertTrue(lanterns >= 5, "lanternwort on the mastwood floor (" + lanterns + ")"));
    }

    /** Dustplume: plumes grow on the quarry-hill calcite. */
    @GameTest(template = "empty", batch = "regions_dustplume", timeoutTicks = 60)
    public static void dustplumesFeatherTheQuarryHills(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = meadow(helper);
        for (BlockPos p : BlockPos.betweenClosed(ground.offset(-9, -3, -9), ground.offset(9, 4, 9))) {
            level.setBlock(p, p.getY() > ground.getY() ? Blocks.AIR.defaultBlockState() : Blocks.CALCITE.defaultBlockState(), 2);
        }
        for (int i = 0; i < 4; i++) {
            place(level, "dustplumes", ground.offset(0, 1, -3 + 2 * i), 9800 + i);
        }
        Block plume = SAContent.DUSTPLUME.get();
        int plumes = count(level, ground.above(), 9, p -> level.getBlockState(p).is(plume));
        // clear every plume the patches threw, even past the plot, so a neighbouring test's ground stays clean
        for (BlockPos p : BlockPos.betweenClosed(ground.offset(-16, -2, -16), ground.offset(16, 4, 16))) {
            if (level.getBlockState(p).is(plume)) level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
        }
        helper.succeedIf(() -> helper.assertTrue(plumes >= 5, "dustplume on quarry calcite (" + plumes + ")"));
    }

    /** Shellcoil: fronds grow on the jella-wood andesite. */
    @GameTest(template = "empty", batch = "regions_shellcoil", timeoutTicks = 60)
    public static void shellcoilsUncurlInTheJellaWoods(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = meadow(helper);
        for (BlockPos p : BlockPos.betweenClosed(ground.offset(-9, -3, -9), ground.offset(9, 4, 9))) {
            level.setBlock(p, p.getY() > ground.getY() ? Blocks.AIR.defaultBlockState() : Blocks.ANDESITE.defaultBlockState(), 2);
        }
        for (int i = 0; i < 4; i++) {
            place(level, "shellcoils", ground.offset(0, 1, -3 + 2 * i), 9700 + i);
        }
        Block coil = SAContent.SHELLCOIL.get();
        int coils = count(level, ground.above(), 9, p -> level.getBlockState(p).is(coil));
        // clear every frond the patches threw, even past the plot, so a neighbouring test's ground stays clean
        for (BlockPos p : BlockPos.betweenClosed(ground.offset(-16, -2, -16), ground.offset(16, 4, 16))) {
            if (level.getBlockState(p).is(coil)) level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
        }
        helper.succeedIf(() -> helper.assertTrue(coils >= 5, "shellcoil in the jella woods (" + coils + ")"));
    }

    /** Rimebulb: bulbs grow on Aimia's packed ice. */
    @GameTest(template = "empty", batch = "regions_rimebulb", timeoutTicks = 60)
    public static void rimebulbsSitOnTheScour(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = meadow(helper);
        for (BlockPos p : BlockPos.betweenClosed(ground.offset(-9, -3, -9), ground.offset(9, 4, 9))) {
            level.setBlock(p, p.getY() > ground.getY() ? Blocks.AIR.defaultBlockState() : Blocks.PACKED_ICE.defaultBlockState(), 2);
        }
        for (int i = 0; i < 4; i++) {
            place(level, "rimebulbs", ground.offset(0, 1, -3 + 2 * i), 9600 + i);
        }
        Block bulb = SAContent.RIMEBULB.get();
        int bulbs = count(level, ground.above(), 9, p -> level.getBlockState(p).is(bulb));
        // clear every bulb the patches threw, even past the plot, so a neighbouring test's ground stays clean
        for (BlockPos p : BlockPos.betweenClosed(ground.offset(-16, -2, -16), ground.offset(16, 4, 16))) {
            if (level.getBlockState(p).is(bulb)) level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
        }
        helper.succeedIf(() -> helper.assertTrue(bulbs >= 5, "rimebulb on Aimian ice (" + bulbs + ")"));
    }

    /** Knucklewort: knuckles grow on the Storm Barrens blackstone. */
    @GameTest(template = "empty", batch = "regions_knucklewort", timeoutTicks = 60)
    public static void knucklewortsGripTheBarrens(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = meadow(helper);
        for (BlockPos p : BlockPos.betweenClosed(ground.offset(-9, -3, -9), ground.offset(9, 4, 9))) {
            level.setBlock(p, p.getY() > ground.getY() ? Blocks.AIR.defaultBlockState() : Blocks.BLACKSTONE.defaultBlockState(), 2);
        }
        for (int i = 0; i < 4; i++) {
            place(level, "knuckleworts", ground.offset(0, 1, -3 + 2 * i), 9500 + i);
        }
        Block knuckle = SAContent.KNUCKLEWORT.get();
        int knuckles = count(level, ground.above(), 9, p -> level.getBlockState(p).is(knuckle));
        // clear every knuckle the patches threw, even past the plot, so a neighbouring test's ground stays clean
        for (BlockPos p : BlockPos.betweenClosed(ground.offset(-16, -2, -16), ground.offset(16, 4, 16))) {
            if (level.getBlockState(p).is(knuckle)) level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
        }
        helper.succeedIf(() -> helper.assertTrue(knuckles >= 5, "knucklewort on Barrens blackstone (" + knuckles + ")"));
    }

    /** Crestwort: combs grow on the Herdaz granite. */
    @GameTest(template = "empty", batch = "regions_crestwort", timeoutTicks = 60)
    public static void crestwortsCombTheHerdazGranite(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = meadow(helper);
        for (BlockPos p : BlockPos.betweenClosed(ground.offset(-9, -3, -9), ground.offset(9, 4, 9))) {
            level.setBlock(p, p.getY() > ground.getY() ? Blocks.AIR.defaultBlockState() : Blocks.GRANITE.defaultBlockState(), 2);
        }
        for (int i = 0; i < 4; i++) {
            place(level, "crestworts", ground.offset(0, 1, -3 + 2 * i), 9400 + i);
        }
        Block crest = SAContent.CRESTWORT.get();
        int crests = count(level, ground.above(), 9, p -> level.getBlockState(p).is(crest));
        // clear every comb the patches threw, even past the plot, so a neighbouring test's ground stays clean
        for (BlockPos p : BlockPos.betweenClosed(ground.offset(-16, -2, -16), ground.offset(16, 4, 16))) {
            if (level.getBlockState(p).is(crest)) level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
        }
        helper.succeedIf(() -> helper.assertTrue(crests >= 5, "crestwort on Herdaz granite (" + crests + ")"));
    }

    /** Fancomb: fans grow on the Makabak ridge sandstone. */
    @GameTest(template = "empty", batch = "regions_fancomb", timeoutTicks = 60)
    public static void fancombsFanOnRidgeSandstone(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = meadow(helper);
        for (BlockPos p : BlockPos.betweenClosed(ground.offset(-9, -3, -9), ground.offset(9, 4, 9))) {
            level.setBlock(p, p.getY() > ground.getY() ? Blocks.AIR.defaultBlockState() : Blocks.SMOOTH_SANDSTONE.defaultBlockState(), 2);
        }
        for (int i = 0; i < 4; i++) {
            place(level, "fancombs", ground.offset(0, 1, -3 + 2 * i), 9300 + i);
        }
        Block fan = SAContent.FANCOMB.get();
        int fans = count(level, ground.above(), 9, p -> level.getBlockState(p).is(fan));
        // clear every fan the patches threw, even past the plot, so a neighbouring test's ground stays clean
        for (BlockPos p : BlockPos.betweenClosed(ground.offset(-16, -2, -16), ground.offset(16, 4, 16))) {
            if (level.getBlockState(p).is(fan)) level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
        }
        helper.succeedIf(() -> helper.assertTrue(fans >= 5, "fancomb on ridge sandstone (" + fans + ")"));
    }

    /** Foldbell: bells grow on Steen's pale rock. */
    @GameTest(template = "empty", batch = "regions_foldbell", timeoutTicks = 60)
    public static void foldbellsNodOnSteenRock(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = meadow(helper);
        for (BlockPos p : BlockPos.betweenClosed(ground.offset(-9, -3, -9), ground.offset(9, 4, 9))) {
            level.setBlock(p, p.getY() > ground.getY() ? Blocks.AIR.defaultBlockState() : Blocks.DIORITE.defaultBlockState(), 2);
        }
        for (int i = 0; i < 4; i++) {
            place(level, "foldbells", ground.offset(0, 1, -3 + 2 * i), 9200 + i);
        }
        Block bell = SAContent.FOLDBELL.get();
        int bells = count(level, ground.above(), 9, p -> level.getBlockState(p).is(bell));
        // clear every bell the patches threw, even past the plot, so a neighbouring test's ground stays clean
        for (BlockPos p : BlockPos.betweenClosed(ground.offset(-16, -2, -16), ground.offset(16, 4, 16))) {
            if (level.getBlockState(p).is(bell)) level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
        }
        helper.succeedIf(() -> helper.assertTrue(bells >= 5, "foldbell on Steen rock (" + bells + ")"));
    }

    /** Gritwort: cushions grow on the gravel round Rira's mines. */
    @GameTest(template = "empty", batch = "regions_gritwort", timeoutTicks = 60)
    public static void gritwortsCushionTheMineGravel(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = meadow(helper);
        for (BlockPos p : BlockPos.betweenClosed(ground.offset(-9, -3, -9), ground.offset(9, 4, 9))) {
            level.setBlock(p, p.getY() > ground.getY() ? Blocks.AIR.defaultBlockState()
                    : p.getY() == ground.getY() ? Blocks.GRAVEL.defaultBlockState() : Blocks.STONE.defaultBlockState(), 2);
        }
        for (int i = 0; i < 4; i++) {
            place(level, "gritworts", ground.offset(0, 1, -3 + 2 * i), 9100 + i);
        }
        Block cushion = SAContent.GRITWORT.get();
        int cushions = count(level, ground.above(), 9, p -> level.getBlockState(p).is(cushion));
        // clear every cushion the patches threw, even past the plot, so a neighbouring test's ground stays clean
        for (BlockPos p : BlockPos.betweenClosed(ground.offset(-16, -2, -16), ground.offset(16, 4, 16))) {
            if (level.getBlockState(p).is(cushion)) level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
        }
        helper.succeedIf(() -> helper.assertTrue(cushions >= 5, "gritwort on the mine gravel (" + cushions + ")"));
    }

    /** Pikeleaf: sheaves grow on Emul's red rock. */
    @GameTest(template = "empty", batch = "regions_pikeleaf", timeoutTicks = 60)
    public static void pikeleavesStandOnRedRock(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = meadow(helper);
        for (BlockPos p : BlockPos.betweenClosed(ground.offset(-9, -3, -9), ground.offset(9, 4, 9))) {
            level.setBlock(p, p.getY() > ground.getY() ? Blocks.AIR.defaultBlockState() : Blocks.RED_TERRACOTTA.defaultBlockState(), 2);
        }
        for (int i = 0; i < 4; i++) {
            place(level, "pikeleaves", ground.offset(0, 1, -3 + 2 * i), 9000 + i);
        }
        Block sheaf = SAContent.PIKELEAF.get();
        int sheaves = count(level, ground.above(), 9, p -> level.getBlockState(p).is(sheaf));
        // clear every sheaf the patches threw, even past the plot, so a neighbouring test's ground stays clean
        for (BlockPos p : BlockPos.betweenClosed(ground.offset(-16, -2, -16), ground.offset(16, 4, 16))) {
            if (level.getBlockState(p).is(sheaf)) level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
        }
        helper.succeedIf(() -> helper.assertTrue(sheaves >= 5, "pikeleaf on the red rock (" + sheaves + ")"));
    }

    /** Cremwort: knobs grow on the Marat crem pans' clay. */
    @GameTest(template = "empty", batch = "regions_cremwort", timeoutTicks = 60)
    public static void cremwortsCrustOnCremPans(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = meadow(helper);
        for (BlockPos p : BlockPos.betweenClosed(ground.offset(-9, -3, -9), ground.offset(9, 4, 9))) {
            level.setBlock(p, p.getY() > ground.getY() ? Blocks.AIR.defaultBlockState() : Blocks.CLAY.defaultBlockState(), 2);
        }
        for (int i = 0; i < 4; i++) {
            place(level, "cremworts", ground.offset(0, 1, -3 + 2 * i), 8900 + i);
        }
        Block knob = SAContent.CREMWORT.get();
        int knobs = count(level, ground.above(), 9, p -> level.getBlockState(p).is(knob));
        // clear every knob the patches threw, even past the plot, so a neighbouring test's ground stays clean
        for (BlockPos p : BlockPos.betweenClosed(ground.offset(-16, -2, -16), ground.offset(16, 4, 16))) {
            if (level.getBlockState(p).is(knob)) level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
        }
        helper.succeedIf(() -> helper.assertTrue(knobs >= 5, "cremwort on the crem pans (" + knobs + ")"));
    }

    /** Boltcress: fans grow on the Storm Barrens' dark flats. */
    @GameTest(template = "empty", batch = "regions_boltcress", timeoutTicks = 60)
    public static void boltcressFansOnDarkFlats(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = meadow(helper);
        for (BlockPos p : BlockPos.betweenClosed(ground.offset(-9, -3, -9), ground.offset(9, 4, 9))) {
            level.setBlock(p, p.getY() > ground.getY() ? Blocks.AIR.defaultBlockState() : Blocks.SMOOTH_BASALT.defaultBlockState(), 2);
        }
        for (int i = 0; i < 4; i++) {
            place(level, "boltcress", ground.offset(0, 1, -3 + 2 * i), 8800 + i);
        }
        Block fan = SAContent.BOLTCRESS.get();
        int fans = count(level, ground.above(), 9, p -> level.getBlockState(p).is(fan));
        // clear every fan the patches threw, even past the plot, so a neighbouring test's ground stays clean
        for (BlockPos p : BlockPos.betweenClosed(ground.offset(-16, -2, -16), ground.offset(16, 4, 16))) {
            if (level.getBlockState(p).is(fan)) level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
        }
        helper.succeedIf(() -> helper.assertTrue(fans >= 5, "boltcress on the dark flats (" + fans + ")"));
    }

    /** Clasproot: discs grow on the Hexi scoured slopes' bare rock. */
    @GameTest(template = "empty", batch = "regions_clasproot", timeoutTicks = 60)
    public static void clasprootsHugBareRock(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = meadow(helper);
        for (BlockPos p : BlockPos.betweenClosed(ground.offset(-9, -3, -9), ground.offset(9, 4, 9))) {
            level.setBlock(p, p.getY() > ground.getY() ? Blocks.AIR.defaultBlockState() : Blocks.ANDESITE.defaultBlockState(), 2);
        }
        for (int i = 0; i < 4; i++) {
            place(level, "clasproots", ground.offset(0, 1, -6 + 4 * i), 8700 + i);
        }
        Block disc = SAContent.CLASPROOT.get();
        int discs = count(level, ground.above(), 9, p -> level.getBlockState(p).is(disc));
        helper.succeedIf(() -> helper.assertTrue(discs >= 5, "clasproots on the bare rock (" + discs + ")"));
    }

    /** Shellcap: rosettes grow on the Reshi isles' shell ridges. */
    @GameTest(template = "empty", batch = "regions_shellcap", timeoutTicks = 60)
    public static void shellcapsGrowOnShellRidges(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = meadow(helper);
        Block carapace = SAContent.STONES.stream().filter(b -> b.getId().getPath().equals("dead_carapace")).findFirst().orElseThrow().get();
        for (BlockPos p : BlockPos.betweenClosed(ground.offset(-9, -3, -9), ground.offset(9, 4, 9))) {
            level.setBlock(p, p.getY() > ground.getY() ? Blocks.AIR.defaultBlockState() : carapace.defaultBlockState(), 2);
        }
        for (int i = 0; i < 4; i++) {
            place(level, "shellcaps", ground.offset(0, 1, -6 + 4 * i), 8600 + i);
        }
        Block cap = SAContent.SHELLCAP.get();
        int caps = count(level, ground.above(), 9, p -> level.getBlockState(p).is(cap));
        helper.succeedIf(() -> helper.assertTrue(caps >= 5, "shellcaps on the shell ridge (" + caps + ")"));
    }

    /** Rustcup: cups grow on Emul's red rock. */
    @GameTest(template = "empty", batch = "regions_rustcup", timeoutTicks = 60)
    public static void rustcupsGrowOnRedRock(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = meadow(helper);
        for (BlockPos p : BlockPos.betweenClosed(ground.offset(-9, -3, -9), ground.offset(9, 4, 9))) {
            level.setBlock(p, p.getY() > ground.getY() ? Blocks.AIR.defaultBlockState() : Blocks.RED_TERRACOTTA.defaultBlockState(), 2);
        }
        for (int i = 0; i < 4; i++) {
            place(level, "rustcups", ground.offset(0, 1, -6 + 4 * i), 8400 + i);
        }
        Block cup = SAContent.RUSTCUP.get();
        int cups = count(level, ground.above(), 9, p -> level.getBlockState(p).is(cup));
        helper.succeedIf(() -> helper.assertTrue(cups >= 5, "rustcups on the red rock (" + cups + ")"));
    }

    /** Stonefist: bulbs only in the lee (west) of a rock wall, none out on the open ground. */
    @GameTest(template = "empty", batch = "regions_stonefist", timeoutTicks = 60)
    public static void stonefistsHideInTheLee(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = meadow(helper);
        for (BlockPos p : BlockPos.betweenClosed(ground.offset(-9, -3, -9), ground.offset(9, 4, 9))) {
            boolean wall = p.getX() == ground.getX() && p.getY() <= ground.getY() + 2;
            level.setBlock(p, p.getY() <= ground.getY() || wall ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState(), 2);
        }
        for (int i = 0; i < 4; i++) {
            place(level, "stonefists", ground.offset(0, 1, -6 + 4 * i), 8600 + i);
        }
        Block fist = SAContent.STONEFIST.get();
        int lee = count(level, ground.above(), 9, p -> level.getBlockState(p).is(fist) && p.getX() >= ground.getX() - 2 && p.getX() < ground.getX());
        int open = count(level, ground.above(), 9, p -> level.getBlockState(p).is(fist) && (p.getX() < ground.getX() - 2 || p.getX() > ground.getX()));
        helper.succeedIf(() -> {
            helper.assertTrue(lee >= 4, "stonefists in the wall's lee (" + lee + ")");
            helper.assertTrue(open == 0, "none in the open (" + open + ")");
        });
    }

    /** The Frostlands' ice pans: rockbuds keep to the rock, none on the ice. */
    @GameTest(template = "empty", batch = "regions_ice_pans", timeoutTicks = 60)
    public static void rockbudsKeepOffTheIce(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = meadow(helper);
        for (BlockPos p : BlockPos.betweenClosed(ground.offset(-9, -3, -9), ground.offset(9, 4, 9))) {
            boolean ice = p.getX() < ground.getX();
            level.setBlock(p, p.getY() > ground.getY() ? Blocks.AIR.defaultBlockState()
                    : ice ? Blocks.PACKED_ICE.defaultBlockState() : Blocks.STONE.defaultBlockState(), 2);
        }
        for (int i = 0; i < 8; i++) {
            place(level, "rockbuds_off_ice", ground.offset(0, 1, -7 + 2 * i), 8800 + i);
        }
        Block bud = SAContent.ROCKBUD.get();
        int rock = count(level, ground.above(), 9, p -> level.getBlockState(p).is(bud) && level.getBlockState(p.below()).is(Blocks.STONE));
        int ice = count(level, ground.above(), 9, p -> level.getBlockState(p).is(bud) && level.getBlockState(p.below()).is(Blocks.PACKED_ICE));
        helper.succeedIf(() -> {
            helper.assertTrue(rock >= 3, "rockbuds on the rock (" + rock + ")");
            helper.assertTrue(ice == 0, "none on the ice (" + ice + ")");
        });
    }

    /** Iri's strands: sand and shingle only where the golden ground meets water. */
    @GameTest(template = "empty", batch = "regions_iri_strands", timeoutTicks = 60)
    public static void iriStrandsLineTheWater(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = meadow(helper);
        for (BlockPos p : BlockPos.betweenClosed(ground.offset(-10, -3, -10), ground.offset(10, 4, 10))) {
            boolean pool = p.getX() <= ground.getX() - 4 && p.getY() == ground.getY();
            level.setBlock(p, p.getY() > ground.getY() ? Blocks.AIR.defaultBlockState()
                    : pool ? Blocks.WATER.defaultBlockState() : Blocks.SMOOTH_SANDSTONE.defaultBlockState(), 2);
        }
        for (int i = 0; i < 4; i++) {
            place(level, "iri_strands", ground.offset(0, 1, -6 + 4 * i), 8100 + i);
        }
        int near = 0, far = 0;
        for (BlockPos p : BlockPos.betweenClosed(ground.offset(-3, 0, -10), ground.offset(10, 0, 10))) {
            var st = level.getBlockState(p);
            if (st.is(Blocks.SAND) || st.is(Blocks.GRAVEL) || st.is(Blocks.SANDSTONE)) {
                if (p.getX() <= ground.getX() - 4 + 3) near++; else far++;
            }
        }
        final int n = near, f = far;
        helper.succeedIf(() -> {
            helper.assertTrue(n >= 6, "sand and shingle along the water (" + n + ")");
            helper.assertTrue(f == 0, "none away from it (" + f + ")");
        });
    }

    /** Rock moss, the storm-hardened ground patch: natural stone to worldgen, mined with a pickaxe, soft underfoot. */
    @GameTest(template = "empty", batch = "regions_rock_moss", timeoutTicks = 20)
    public static void rockMossIsStoneUnderfoot(GameTestHelper helper) {
        Block moss = net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(com.porcupinestudios.stormlight.StormlightArchive.id("rock_moss"));
        net.minecraft.world.level.block.state.BlockState state = moss.defaultBlockState();
        helper.setBlock(BlockPos.ZERO.above(), state);
        helper.succeedIf(() -> {
            helper.assertTrue(moss != net.minecraft.world.level.block.Blocks.AIR, "rock_moss is registered");
            helper.assertTrue(state.is(net.minecraft.tags.BlockTags.BASE_STONE_OVERWORLD), "worldgen treats it as natural stone");
            helper.assertTrue(state.is(net.minecraft.tags.BlockTags.MINEABLE_WITH_PICKAXE), "a pickaxe mines it");
            helper.assertTrue(state.getSoundType() == net.minecraft.world.level.block.SoundType.MOSS, "it sounds like moss");
        });
    }

    /** Loess, the dry lands' ground: a spade digs it, pools may cut into it, and stonegrass roots on it. */
    @GameTest(template = "empty", batch = "regions_loess", timeoutTicks = 20)
    public static void loessIsGroundForPlantsAndPools(GameTestHelper helper) {
        net.minecraft.world.level.block.state.BlockState loess = SAContent.LOESS.get().defaultBlockState();
        BlockPos ground = BlockPos.ZERO.above();
        helper.setBlock(ground, loess);
        helper.succeedIf(() -> {
            helper.assertTrue(loess.is(net.minecraft.tags.BlockTags.MINEABLE_WITH_SHOVEL), "a spade digs it");
            helper.assertTrue(loess.is(net.minecraft.tags.BlockTags.create(com.porcupinestudios.stormlight.StormlightArchive.id("pool_replaceable"))),
                    "ponds may form in it");
            helper.assertTrue(SAContent.STONEGRASS.get().defaultBlockState().canSurvive(helper.getLevel(), helper.absolutePos(ground.above())),
                    "stonegrass roots on it");
        });
    }

    /** A broken Aimian fabrial: a plinth, its toppled copper cage, a ring of posts and a patch of living moss round it. */
    @GameTest(template = "empty", batch = "regions_fabrial", timeoutTicks = 60)
    public static void brokenFabrialKeepsAPatchGreen(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = meadow(helper);
        int cx = (ground.getX() >> 4) * 16 + 8, cz = (ground.getZ() >> 4) * 16 + 8;
        for (int dx = -12; dx <= 12; dx++) {
            for (int dz = -12; dz <= 12; dz++) {
                for (int dy = -3; dy <= 6; dy++) {
                    level.setBlock(new BlockPos(cx + dx, ground.getY() + dy, cz + dz),
                            dy <= 0 ? Blocks.DEEPSLATE.defaultBlockState() : Blocks.AIR.defaultBlockState(), 2);
                }
            }
        }
        boolean placed = place(level, "broken_fabrials", ground.above(), 6401);
        int moss = 0, plinth = 0, cage = 0, posts = 0;
        for (BlockPos p : BlockPos.betweenClosed(new BlockPos(cx - 12, ground.getY() - 1, cz - 12), new BlockPos(cx + 12, ground.getY() + 6, cz + 12))) {
            var st = level.getBlockState(p);
            moss += st.is(Blocks.MOSS_BLOCK) ? 1 : 0;
            plinth += st.is(Blocks.CHISELED_DEEPSLATE) ? 1 : 0;
            cage += st.is(Blocks.OXIDIZED_COPPER_GRATE) ? 1 : 0;
            posts += st.is(Blocks.POLISHED_DEEPSLATE) ? 1 : 0;
        }
        int m = moss, pl = plinth, cg = cage, ps = posts;
        for (BlockPos p : BlockPos.betweenClosed(new BlockPos(cx - 12, ground.getY() - 3, cz - 12), new BlockPos(cx + 12, ground.getY() + 6, cz + 12))) {
            level.setBlock(p, p.getY() < helper.absolutePos(BlockPos.ZERO).getY() ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState(), 2);
        }
        helper.succeedIf(() -> {
            helper.assertTrue(placed, "the fabrial ruin was placed");
            helper.assertTrue(m > 40, "a patch of living moss (" + m + ")");
            helper.assertTrue(pl == 9, "a 3x3 plinth (" + pl + ")");
            helper.assertTrue(cg >= 2, "the toppled cage (" + cg + ")");
            helper.assertTrue(ps >= 7, "a ring of posts (" + ps + ")");
        });
    }
}
