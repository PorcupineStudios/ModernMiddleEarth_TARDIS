package com.porcupinestudios.ringrealms.gametest;

import static com.porcupinestudios.ringrealms.gametest.ColonyTests.check;
import static com.porcupinestudios.ringrealms.gametest.ColonyTests.choose;
import static com.porcupinestudios.ringrealms.gametest.ColonyTests.colony;
import static com.porcupinestudios.ringrealms.gametest.ColonyTests.end;
import static com.porcupinestudios.ringrealms.gametest.ColonyTests.ground;
import static com.porcupinestudios.ringrealms.gametest.ColonyTests.room;
import static com.porcupinestudios.ringrealms.gametest.ColonyTests.settle;

import com.porcupinestudios.ringrealms.RRContent;
import com.porcupinestudios.ringrealms.RingRealms;
import com.porcupinestudios.ringrealms.body.ColonistEntity;
import com.porcupinestudios.ringrealms.sim.Bodies;
import com.porcupinestudios.ringrealms.sim.ColonySim;
import com.porcupinestudios.ringrealms.state.Colonist;
import com.porcupinestudios.ringrealms.state.Colony;
import com.porcupinestudios.ringrealms.world.PlaqueBlock;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The professions and their buildings: each makes its goods from the stores or its land, and bodies work at it. */
@GameTestHolder(RingRealms.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ProfessionTests {
    private static final ResourceLocation MAN = RingRealms.id("man");

    private ProfessionTests() {}

    /** For conditions waited on: not yet (the test keeps waiting), not a crash. */
    private static void until(boolean ok, String message) {
        if (!ok) {
            throw new net.minecraft.gametest.framework.GameTestAssertException(message);
        }
    }

    private static ResourceLocation mc(String path) {
        return ResourceLocation.withDefaultNamespace(path);
    }

    private static void stock(Colony c, Map<String, Integer> items) {
        items.forEach((k, v) -> c.stock.add(mc(k), v));
    }

    private static int count(Colony c, String... items) {
        int n = 0;
        for (String i : items) {
            n += com.porcupinestudios.ringrealms.sim.Logistics.total(c, mc(i));
        }
        return n;
    }

    private static void research(Colony c, String id) {
        c.research.done.add(RingRealms.id(id));
    }

    private static void at(GameTestHelper h, BlockPos o, int dx, int dz, Block b) {
        h.setBlock(o.getX() + dx, 1, o.getZ() + dz, b);
    }

    /** A fenced site of {@code n} by {@code n} cells: {@code floor} under, {@code above} on top; returns its plaque. */
    static BlockPos site(GameTestHelper h, int x0, int z0, int n, BlockState floor, BlockState above) {
        ServerLevel level = h.getLevel();
        for (int x = x0; x <= x0 + n + 1; x++) {
            for (int z = z0; z <= z0 + n + 1; z++) {
                boolean edge = x == x0 || x == x0 + n + 1 || z == z0 || z == z0 + n + 1;
                level.setBlock(h.absolutePos(new BlockPos(x, 0, z)), edge ? Blocks.OAK_PLANKS.defaultBlockState() : floor,
                        2);
                level.setBlock(h.absolutePos(new BlockPos(x, 1, z)), edge ? Blocks.OAK_FENCE.defaultBlockState() : above,
                        2);
            }
        }
        BlockPos marker = h.absolutePos(new BlockPos(x0 + 1, 1, z0 - 1));
        level.setBlock(marker, RRContent.PLAQUE.get().defaultBlockState().setValue(PlaqueBlock.FACING, Direction.NORTH),
                2);
        return marker;
    }

    private static BlockPos smithy(GameTestHelper h, int x0, int z0) {
        return room(h, x0, z0, x0 + 6, z0 + 6, o -> {
            at(h, o, 3, 4, Blocks.ANVIL);
            at(h, o, 5, 5, Blocks.FURNACE);
        });
    }

    /** A smithy is locked until Metalworking; then blacksmiths smelt ore and forge tools. */
    @GameTest(template = "field")
    public static void blacksmithsForge(GameTestHelper h) {
        ground(h, 40);
        Colony c = colony(h);
        ServerLevel level = h.getLevel();
        try {
            long now = level.getGameTime();
            settle(c, MAN, 4, now, RandomSource.create(11));
            BlockPos plaque = smithy(h, 4, 4);
            String no = choose(level, c, plaque, "room:ringrealms:smithy").getString();
            check(c.rooms.isEmpty(), "a smithy before Metalworking: " + no);
            research(c, "metalworking");
            String msg = choose(level, c, plaque, "room:ringrealms:smithy").getString();
            check(c.rooms.size() == 1, "smithy refused: " + msg);
            stock(c, Map.of("raw_iron", 30, "coal", 30, "stick", 20, "bread", 100));
            ColonySim.advance(level, c, now + ColonySim.DAY);
            long smiths = c.living().stream().filter(p -> RingRealms.id("blacksmith").equals(p.job)).count();
            check(smiths >= 1, "no blacksmith: " + c.living().stream().map(p -> p.job).toList());
            check(count(c, "raw_iron") < 30, "no ore smelted: depots " + c.depots.stores);
            int made = count(c, "iron_ingot", "iron_hoe", "iron_axe", "iron_pickaxe", "shears", "bucket", "iron_nugget");
            check(made > 0, "nothing forged: " + c.stock.view());
        } finally {
            end(h, c);
        }
        h.succeed();
    }

    /** Carpenters saw logs into planks and more; masons (after Stonecraft) dress cobble into stone and bricks. */
    @GameTest(template = "field")
    public static void carpentersAndMasons(GameTestHelper h) {
        ground(h, 40);
        Colony c = colony(h);
        ServerLevel level = h.getLevel();
        try {
            long now = level.getGameTime();
            settle(c, MAN, 6, now, RandomSource.create(12));
            research(c, "woodworking");
            research(c, "stonecraft");
            String a = choose(level, c, room(h, 4, 4, 10, 10, o -> {
                at(h, o, 3, 4, Blocks.CRAFTING_TABLE);
                at(h, o, 5, 5, Blocks.CHEST);
            }), "room:ringrealms:workshop").getString();
            String b = choose(level, c, room(h, 14, 4, 20, 10, o -> at(h, o, 3, 4, Blocks.STONECUTTER)),
                    "room:ringrealms:masonry").getString();
            check(c.rooms.size() == 2, "rooms refused: " + a + " / " + b);
            stock(c, Map.of("oak_log", 20, "cobblestone", 64, "coal", 10, "bread", 100));
            ColonySim.advance(level, c, now + ColonySim.DAY);
            check(count(c, "oak_log") < 20 && count(c, "oak_planks", "stick", "bowl", "chest", "oak_slab") > 0,
                    "no carpentry: " + c.stock.view());
            check(count(c, "stone", "stone_bricks", "cobblestone_wall") > 0, "no masonry: " + c.stock.view());
        } finally {
            end(h, c);
        }
        h.succeed();
    }

    /** Weavers spin string into wool; tanners (after Animal husbandry) cure hides into leather. */
    @GameTest(template = "field")
    public static void weaversAndTanners(GameTestHelper h) {
        ground(h, 40);
        Colony c = colony(h);
        ServerLevel level = h.getLevel();
        try {
            long now = level.getGameTime();
            settle(c, MAN, 6, now, RandomSource.create(13));
            research(c, "animal_husbandry");
            String a = choose(level, c, room(h, 4, 4, 10, 10, o -> at(h, o, 3, 4, Blocks.LOOM)),
                    "room:ringrealms:weavery").getString();
            String b = choose(level, c, room(h, 14, 4, 20, 10, o -> {
                at(h, o, 3, 4, Blocks.WATER_CAULDRON);
                at(h, o, 5, 5, Blocks.BARREL);
            }), "room:ringrealms:tannery").getString();
            check(c.rooms.size() == 2, "rooms refused: " + a + " / " + b);
            stock(c, Map.of("string", 40, "rabbit_hide", 40, "bread", 100));
            ColonySim.advance(level, c, now + ColonySim.DAY);
            check(count(c, "white_wool", "white_carpet", "white_bed", "white_banner") > 0, "no weaving: "
                    + c.stock.view());
            check(count(c, "rabbit_hide") < 40 && count(c, "leather", "leather_boots", "leather_chestplate", "lead") > 0,
                    "no tanning: " + c.stock.view());
        } finally {
            end(h, c);
        }
        h.succeed();
    }

    /** In an infirmary (after Medicine) the hurt mend faster than the day's own rest would mend them. */
    @GameTest(template = "field")
    public static void healersMend(GameTestHelper h) {
        ground(h, 40);
        Colony c = colony(h);
        ServerLevel level = h.getLevel();
        try {
            long now = level.getGameTime();
            settle(c, MAN, 4, now, RandomSource.create(14));
            research(c, "letters");
            research(c, "medicine");
            String msg = choose(level, c, room(h, 4, 4, 11, 11, o -> {
                bed(h, o.getX() + 2, o.getZ() + 3);
                bed(h, o.getX() + 5, o.getZ() + 3);
                at(h, o, 3, 6, Blocks.BREWING_STAND);
            }), "room:ringrealms:infirmary").getString();
            check(c.rooms.size() == 1, "infirmary refused: " + msg);
            stock(c, Map.of("bread", 100));
            List<Colonist> people = c.living();
            people.get(0).health = 10;
            people.get(1).health = 10;
            ColonySim.advance(level, c, now + ColonySim.DAY);
            check(c.living().stream().anyMatch(p -> RingRealms.id("healer").equals(p.job)), "no healer");
            // a day's own rest gives 20
            check(people.get(0).health > 35 && people.get(1).health > 35, "healers didn't help: "
                    + people.get(0).health + ", " + people.get(1).health);
        } finally {
            end(h, c);
        }
        h.succeed();
    }

    private static void bed(GameTestHelper h, int x, int z) {
        BlockState foot = Blocks.WHITE_BED.defaultBlockState().setValue(BedBlock.FACING, Direction.SOUTH);
        h.getLevel().setBlock(h.absolutePos(new BlockPos(x, 1, z)), foot.setValue(BedBlock.PART, BedPart.FOOT), 2);
        h.getLevel().setBlock(h.absolutePos(new BlockPos(x, 1, z + 1)), foot.setValue(BedBlock.PART, BedPart.HEAD), 2);
    }

    /** Fisheries catch from their real water (the fishing loot table) and apiaries take only from full hives. */
    @GameTest(template = "field")
    public static void landProfessions(GameTestHelper h) {
        ground(h, 40);
        Colony c = colony(h);
        ServerLevel level = h.getLevel();
        try {
            long now = level.getGameTime();
            settle(c, MAN, 10, now, RandomSource.create(15));
            research(c, "stonecraft");
            research(c, "animal_husbandry");
            BlockState air = Blocks.AIR.defaultBlockState();
            String q = choose(level, c, site(h, 3, 4, 5, Blocks.STONE.defaultBlockState(), air), "site:ringrealms:quarry")
                    .getString();
            String f = choose(level, c, site(h, 11, 4, 5, Blocks.DIRT.defaultBlockState(),
                    Blocks.WATER.defaultBlockState()), "site:ringrealms:fishery").getString();
            String p = "";
            BlockPos apiary = site(h, 27, 4, 5, Blocks.GRASS_BLOCK.defaultBlockState(), air);
            BlockState full = Blocks.BEEHIVE.defaultBlockState().setValue(net.minecraft.world.level.block.BeehiveBlock.HONEY_LEVEL, 5);
            h.setBlock(29, 1, 6, full);
            h.setBlock(31, 1, 8, full);
            h.setBlock(30, 1, 6, Blocks.BEEHIVE); // empty: the bees haven't filled it, so it gives nothing
            String a = choose(level, c, apiary, "site:ringrealms:apiary").getString();
            check(c.sites.size() == 3, "sites refused: " + q + " / " + f + " / " + p + " / " + a);
            stock(c, Map.of("bread", 200));
            ColonySim.advance(level, c, now + 6 * ColonySim.DAY);
            check(count(c, "cod", "salmon") > 0, "no fish: " + c.stock.view());
            // only the two full hives gave, three each, and they start again
            check(count(c, "honeycomb") == 6, "honeycomb " + c.stock.view() + " jobs "
                    + c.living().stream().map(x -> x.job + "/" + x.state).toList());
            check(h.getBlockState(new BlockPos(29, 1, 6)).getValue(net.minecraft.world.level.block.BeehiveBlock.HONEY_LEVEL) == 0,
                    "the hive wasn't emptied");
        } finally {
            end(h, c);
        }
        h.succeed();
    }

    /**
     * A blacksmith's body goes to the anvil at work, holds the hammer and plays the hammering animation. Its own batch:
     * it sets the time of day to a working hour.
     */
    @GameTest(template = "field", batch = "ringrealms_bodies", timeoutTicks = 400)
    public static void bodiesWorkAtTheirStation(GameTestHelper h) {
        ground(h, 40);
        Colony c = colony(h);
        ServerLevel level = h.getLevel();
        long now = level.getGameTime();
        settle(c, MAN, 1, now, RandomSource.create(16));
        research(c, "metalworking");
        String msg = choose(level, c, smithy(h, 4, 4), "room:ringrealms:smithy").getString();
        check(c.rooms.size() == 1, "smithy refused: " + msg);
        Colonist smith = c.living().get(0);
        smith.job = RingRealms.id("blacksmith");
        c.quotas.put(RingRealms.id("guard"), 0);
        c.quotas.put(RingRealms.id("courier"), 0);
        long day = level.getDayTime() / ColonySim.DAY;
        level.setDayTime(day * ColonySim.DAY + 2500); // hour 2: work
        BlockPos anvil = h.absolutePos(new BlockPos(7, 1, 8));
        Bodies.sync(level, c);
        h.succeedWhen(() -> {
            smith.job = RingRealms.id("blacksmith");
            List<ColonistEntity> bodies = level.getEntitiesOfClass(ColonistEntity.class, new AABB(anvil).inflate(20),
                    b -> c.id().equals(b.colonyId()));
            until(!bodies.isEmpty(), "no body");
            ColonistEntity b = bodies.get(0);
            until(b.getMainHandItem().is(Items.MACE), "holds " + b.getMainHandItem());
            until(b.distanceToSqr(anvil.getX() + 0.5, anvil.getY(), anvil.getZ() + 0.5) < 2.5 * 2.5,
                    "not at the anvil: " + b.blockPosition() + " anvil " + anvil);
            until(b.animation().equals("ringrealms:hammer"), "animation '" + b.animation() + "'");
            end(h, c);
        });
    }

    /** Blocks gone from the test quarry's four known layers. */
    private static int dugOut(GameTestHelper h) {
        int removed = 0;
        for (int x = 5; x <= 9; x++) {
            for (int z = 5; z <= 9; z++) {
                for (int y = -3; y <= 0; y++) {
                    if (h.getLevel().getBlockState(h.absolutePos(new BlockPos(x, y, z))).isAir()) {
                        removed++;
                    }
                }
            }
        }
        return removed;
    }

    /**
     * A 5 by 5 quarry over four known layers (the test floor sits just above the world's bottom): stone, an iron ore,
     * a coal ore, and a water pocket at one side.
     */
    static BlockPos quarry(GameTestHelper h, int x0, int z0) {
        BlockPos plaque = site(h, x0, z0, 5, Blocks.STONE.defaultBlockState(), Blocks.AIR.defaultBlockState());
        for (int x = x0 + 1; x <= x0 + 5; x++) {
            for (int z = z0 + 1; z <= z0 + 5; z++) {
                for (int y = -3; y <= -1; y++) {
                    h.setBlock(x, y, z, Blocks.STONE);
                }
            }
        }
        h.setBlock(x0 + 3, -1, z0 + 3, Blocks.IRON_ORE);
        h.setBlock(x0 + 2, -2, z0 + 4, Blocks.COAL_ORE);
        h.setBlock(x0 + 5, -2, z0 + 3, Blocks.WATER);
        h.setBlock(x0 + 3, 1, z0, Blocks.OAK_FENCE_GATE); // the way in, in the north fence
        return plaque;
    }

    /**
     * Unseen, a quarry's owed work is dug for real: the goods are exactly the blocks taken (stone as cobblestone, ore
     * as raw iron and coal), a stair is left from the plaque down, and the rock round the water is left standing.
     */
    @GameTest(template = "field")
    public static void quarryDigsRealGround(GameTestHelper h) {
        ground(h, 40);
        Colony c = colony(h);
        ServerLevel level = h.getLevel();
        try {
            long now = level.getGameTime();
            settle(c, MAN, 1, now, RandomSource.create(17));
            research(c, "stonecraft");
            String q = choose(level, c, quarry(h, 4, 4), "site:ringrealms:quarry").getString();
            check(c.sites.size() == 1, "quarry refused: " + q);
            var dig = com.porcupinestudios.ringrealms.def.Defs.SITES.entries().get(RingRealms.id("quarry")).dig().get();
            int dug = com.porcupinestudios.ringrealms.sim.Quarry.digOwed(level, c, c.sites.get(0), dig, 40,
                    new net.minecraft.world.item.ItemStack(Items.IRON_PICKAXE));
            int removed = dugOut(h);
            int goods = c.stock.total() + c.depots.stores.values().stream().mapToInt(x -> x.total()).sum();
            check(dug == 40 && removed == 40, dug + " dug, " + removed + " blocks gone");
            check(goods == removed, goods + " goods for " + removed + " blocks: " + c.stock.view());
            check(count(c, "raw_iron") == 1 && count(c, "cobblestone") == 39, "goods " + c.depots.stores);
            // layer 2 is under way: the rock beside the water stands, the water stays
            check(level.getBlockState(h.absolutePos(new BlockPos(8, -2, 7))).is(Blocks.STONE)
                    && level.getBlockState(h.absolutePos(new BlockPos(9, -2, 6))).is(Blocks.STONE),
                    "the rock beside the water was dug");
            check(!level.getBlockState(h.absolutePos(new BlockPos(9, -2, 7))).getFluidState().isEmpty(),
                    "the water is gone");
            // the simulation digs a quarryman's owed day the same way
            c.stock.add(mc("bread"), 50);
            Colonist p = c.living().get(0);
            ColonySim.advance(level, c, now + ColonySim.DAY);
            check(RingRealms.id("quarryman").equals(p.job), "no quarryman: " + p.job);
            check(dugOut(h) > removed, "the owed day dug nothing");
            // the stair: the plaque's corner cell keeps its top block, the next cell round keeps the one below
            var plan = com.porcupinestudios.ringrealms.sim.Quarry.plan(level, c, c.sites.get(0),
                    com.porcupinestudios.ringrealms.def.Defs.SITES.entries().get(RingRealms.id("quarry")).dig().get());
            BlockPos s0 = plan.ring().get(0).atY(plan.top());
            BlockPos s1 = plan.ring().get(1).atY(plan.top() - 1);
            check(!level.getBlockState(s0).isAir() && !level.getBlockState(s1).isAir(), "no stair at " + s0 + ", " + s1);
            // the steps are cut into the wall: the rock under them stays
            check(!level.getBlockState(s0.below()).isAir() && !level.getBlockState(s1.below()).isAir(),
                    "a step was undercut at " + s0 + ", " + s1);
            check(c.vars.getOrDefault("_dig:" + c.sites.get(0).id, 0.0) < 1, "work still owed though loaded");
        } finally {
            end(h, c);
        }
        h.succeed();
    }

    /**
     * Unwatched farm work is done in the world: only ripe crops are reaped, for their own drops, and each is sown again
     * from what it gave; green ones are left standing.
     */
    @GameTest(template = "field")
    public static void unseenFarmReapsWhatIsRipe(GameTestHelper h) {
        ground(h, 40);
        Colony c = colony(h);
        ServerLevel level = h.getLevel();
        try {
            settle(c, MAN, 1, level.getGameTime(), RandomSource.create(31));
            var carrots = (net.minecraft.world.level.block.CropBlock) Blocks.CARROTS;
            String msg = choose(level, c, site(h, 4, 4, 4, Blocks.FARMLAND.defaultBlockState(),
                    carrots.getStateForAge(0)), ColonyTests.FARM).getString();
            check(c.sites.size() == 1, "farm refused: " + msg);
            var site = c.sites.get(0);
            for (int i = 0; i < site.cells.size(); i += 2) {
                level.setBlock(site.cell(i).above(), carrots.getStateForAge(carrots.getMaxAge()), 2);
            }
            int ripe = (site.cells.size() + 1) / 2;
            int worked = com.porcupinestudios.ringrealms.sim.Fields.work(level, c, site, "farm", site.cells.size());
            check(worked == ripe, worked + " cells worked, " + ripe + " were ripe");
            check(count(c, "carrot") >= ripe, "the harvest " + c.stock.view() + " for " + ripe + " ripe");
            for (int i = 0; i < site.cells.size(); i++) {
                BlockState s = level.getBlockState(site.cell(i).above());
                check(s.is(Blocks.CARROTS) && carrots.getAge(s) == 0, "cell " + i + " is " + s);
            }
        } finally {
            end(h, c);
        }
        h.succeed();
    }

    /** Unwatched forestry: saplings grow into trees by the clock, are felled whole for their logs and planted again. */
    @GameTest(template = "field")
    public static void unseenForestryFellsRealTrees(GameTestHelper h) {
        ground(h, 40);
        Colony c = colony(h);
        ServerLevel level = h.getLevel();
        try {
            settle(c, MAN, 1, level.getGameTime(), RandomSource.create(37));
            research(c, "forestry");
            BlockPos plaque = site(h, 4, 4, 7, Blocks.DIRT.defaultBlockState(), Blocks.AIR.defaultBlockState());
            h.setBlock(6, 1, 6, Blocks.OAK_SAPLING);
            h.setBlock(10, 1, 10, Blocks.OAK_SAPLING);
            String msg = choose(level, c, plaque, "site:ringrealms:forestry").getString();
            check(c.sites.size() == 1, "forestry refused: " + msg);
            var site = c.sites.get(0);
            var def = com.porcupinestudios.ringrealms.def.Defs.SITES.entries().get(RingRealms.id("forestry"));
            com.porcupinestudios.ringrealms.sim.Fields.grow(level, site, def, 100, RandomSource.create(5));
            int logs = 0;
            for (BlockPos q : BlockPos.betweenClosed(h.absolutePos(new BlockPos(4, 1, 4)),
                    h.absolutePos(new BlockPos(12, 12, 12)))) {
                if (level.getBlockState(q).is(net.minecraft.tags.BlockTags.LOGS)) {
                    logs++;
                }
            }
            check(logs >= 8, "the saplings didn't grow: " + logs + " logs");
            com.porcupinestudios.ringrealms.sim.Fields.work(level, c, site, "chop", site.cells.size());
            check(count(c, "oak_log") == logs, count(c, "oak_log") + " logs kept of " + logs + " grown: "
                    + c.stock.view());
            int standing = 0;
            int saplings = 0;
            for (BlockPos q : BlockPos.betweenClosed(h.absolutePos(new BlockPos(4, 1, 4)),
                    h.absolutePos(new BlockPos(12, 12, 12)))) {
                BlockState s = level.getBlockState(q);
                standing += s.is(net.minecraft.tags.BlockTags.LOGS) ? 1 : 0;
                saplings += s.is(net.minecraft.tags.BlockTags.SAPLINGS) ? 1 : 0;
            }
            check(standing == 0, standing + " logs left standing");
            check(saplings > 0 || count(c, "oak_sapling") == 0, "saplings in store but none planted: "
                    + c.stock.view());
        } finally {
            end(h, c);
        }
        h.succeed();
    }

    /**
     * An unwatched pasture gives only what its animals give: sheep are sheared, cows milked into buckets from the
     * stores, the kind with more adults than {@code keep} is slaughtered for its own loot, and a kind with its food in
     * the stores is bred.
     */
    @GameTest(template = "field")
    public static void pastureWorkedForReal(GameTestHelper h) {
        ground(h, 40);
        Colony c = colony(h);
        ServerLevel level = h.getLevel();
        try {
            long now = level.getGameTime();
            settle(c, MAN, 4, now, RandomSource.create(41));
            research(c, "animal_husbandry");
            BlockPos plaque = site(h, 4, 4, 9, Blocks.GRASS_BLOCK.defaultBlockState(), Blocks.AIR.defaultBlockState());
            h.setBlock(9, 1, 9, Blocks.HAY_BLOCK);
            String msg = choose(level, c, plaque, "site:ringrealms:pasture").getString();
            check(c.sites.size() == 1, "pasture refused: " + msg);
            for (int i = 0; i < 3; i++) {
                h.spawn(net.minecraft.world.entity.EntityType.SHEEP, 6 + i * 2, 1, 6);
            }
            for (int i = 0; i < 6; i++) {
                h.spawn(net.minecraft.world.entity.EntityType.COW, 5 + i, 1, 11);
            }
            var site = c.sites.get(0);
            check(com.porcupinestudios.ringrealms.sim.Herds.animals(level, site).size() == 9, "animals not penned: "
                    + com.porcupinestudios.ringrealms.sim.Herds.animals(level, site).size());
            stock(c, Map.of("bread", 100, "bucket", 2, "wheat", 4));
            ColonySim.advance(level, c, now + ColonySim.DAY);
            var jobs = c.living().stream().map(x -> String.valueOf(x.job)).toList();
            check(jobs.contains("ringrealms:herder") && jobs.contains("ringrealms:butcher"), "jobs " + jobs);
            check(count(c, "white_wool") >= 3, "sheep not sheared: " + c.stock.view());
            check(count(c, "milk_bucket") == 2 && count(c, "bucket") == 0, "cows not milked: " + c.stock.view());
            check(count(c, "beef") > 0, "nothing slaughtered: " + c.stock.view());
            List<net.minecraft.world.entity.animal.Animal> left = com.porcupinestudios.ringrealms.sim.Herds.animals(level,
                    site);
            long cows = left.stream().filter(a -> a instanceof net.minecraft.world.entity.animal.Cow && !a.isBaby())
                    .count();
            long calves = left.stream().filter(a -> a instanceof net.minecraft.world.entity.animal.Cow && a.isBaby())
                    .count();
            check(cows == 4, cows + " cows kept, 4 wanted");
            check(calves >= 1 && count(c, "wheat") <= 2, calves + " calves bred, wheat " + count(c, "wheat"));
        } finally {
            end(h, c);
        }
        h.succeed();
    }

    /**
     * Watching changes nothing ({@code docs/plans/ring-realms-watch-parity.md}): a quarryman's day owes the same
     * blocks watched or not. Unwatched the step digs them; watched it leaves bodies a short backlog and digs the rest,
     * so dug plus owed is the same either way, and bodies (none here) could only take from that backlog.
     */
    @GameTest(template = "field")
    public static void quarryOwesTheSameWatchedOrNot(GameTestHelper h) {
        ground(h, 40);
        Colony c = colony(h);
        ServerLevel level = h.getLevel();
        try {
            long now = level.getGameTime();
            settle(c, MAN, 1, now, RandomSource.create(17));
            research(c, "stonecraft");
            String q = choose(level, c, quarry(h, 4, 4), "site:ringrealms:quarry").getString();
            check(c.sites.size() == 1, "quarry refused: " + q);
            c.stock.add(mc("bread"), 200);
            String k = "_dig:" + c.sites.get(0).id;
            ColonySim.advance(level, c, now + ColonySim.DAY);
            double unwatched = dugOut(h) + c.vars.getOrDefault(k, 0.0);
            int before = dugOut(h);
            double owedBefore = c.vars.getOrDefault(k, 0.0);
            c.seen = true; // watched, but no bodies made: only the step's share is dug
            ColonySim.advance(level, c, now + 2 * ColonySim.DAY);
            double watched = dugOut(h) - before + c.vars.getOrDefault(k, 0.0) - owedBefore;
            check(unwatched > 5 && Math.abs(watched - unwatched) <= Math.max(2, unwatched * 0.1),
                    "a day owes " + unwatched + " unwatched but " + watched + " watched");
            double keep = Math.max(1, unwatched * com.porcupinestudios.ringrealms.def.Defs.settings().work()
                    .seenBacklogDays());
            check(c.vars.getOrDefault(k, 0.0) <= keep + 1,
                    "watched, bodies are left " + c.vars.getOrDefault(k, 0.0) + " blocks, more than the backlog " + keep);
        } finally {
            c.seen = false;
            end(h, c);
        }
        h.succeed();
    }
}
