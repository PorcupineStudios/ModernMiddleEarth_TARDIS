package com.porcupinestudios.ringrealms.gametest;

import static com.porcupinestudios.ringrealms.gametest.ColonyTests.FARM;
import static com.porcupinestudios.ringrealms.gametest.ColonyTests.HOUSE;
import static com.porcupinestudios.ringrealms.gametest.ColonyTests.check;
import static com.porcupinestudios.ringrealms.gametest.ColonyTests.choose;
import static com.porcupinestudios.ringrealms.gametest.ColonyTests.colony;
import static com.porcupinestudios.ringrealms.gametest.ColonyTests.end;
import static com.porcupinestudios.ringrealms.gametest.ColonyTests.farm;
import static com.porcupinestudios.ringrealms.gametest.ColonyTests.ground;
import static com.porcupinestudios.ringrealms.gametest.ColonyTests.house;
import static com.porcupinestudios.ringrealms.gametest.ColonyTests.room;
import static com.porcupinestudios.ringrealms.gametest.ColonyTests.settle;

import com.porcupinestudios.ringrealms.RingRealms;
import com.porcupinestudios.ringrealms.body.ColonistEntity;
import com.porcupinestudios.ringrealms.body.PathBudget;
import com.porcupinestudios.ringrealms.body.Routes;
import com.porcupinestudios.ringrealms.sim.Assign;
import com.porcupinestudios.ringrealms.sim.Bodies;
import com.porcupinestudios.ringrealms.sim.ColonySim;
import com.porcupinestudios.ringrealms.state.Colonist;
import com.porcupinestudios.ringrealms.state.Colony;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Colonists' bodies doing the visible work near a player: farmers reap, foresters fell, sleepers go to bed, and a body
 * that is stuck gets free by itself. Day tests share a batch that sets a working hour; the night one its own.
 */
@GameTestHolder(RingRealms.MOD_ID)
@PrefixGameTestTemplate(false)
public final class BodyTests {
    static final String DAY = "ringrealms_bodies";
    static final String NIGHT = "ringrealms_bodies_night";
    private static final ResourceLocation MAN = RingRealms.id("man");

    private BodyTests() {}

    /** For conditions waited on: not yet (the test keeps waiting), not a crash. */
    static void until(boolean ok, String message) {
        if (!ok) {
            throw new GameTestAssertException(message);
        }
    }

    /** Sets the hour of the day (0 is sunrise). Only from a test in a batch of its own. */
    static void hour(ServerLevel level, int hour) {
        long day = level.getDayTime() / ColonySim.DAY;
        level.setDayTime(day * ColonySim.DAY + hour * 1000L + 500);
    }

    /** One colonist with a job, nobody else's jobs open, its body made. */
    static Colonist worker(GameTestHelper h, Colony c, String job, long seed) {
        ServerLevel level = h.getLevel();
        settle(c, MAN, 1, level.getGameTime(), RandomSource.create(seed));
        Colonist p = c.living().get(0);
        p.job = RingRealms.id(job);
        // c.seen stays false: with no player near, the ticker would take the bodies away again
        return p;
    }

    /**
     * Work owed at the job's sites, as the colony's step would have owed it: bodies only do owed work, so watching
     * gets no more done than not ({@code sim/WorkLedger}).
     */
    static void owe(Colony c, String job, double n) {
        var def = com.porcupinestudios.ringrealms.def.Defs.JOBS.entries().get(RingRealms.id(job));
        for (var site : c.sites) {
            String k = com.porcupinestudios.ringrealms.sim.WorkLedger.key(site, def);
            if (k != null && def.placeType().map(site.type::equals).orElse(false)) {
                c.vars.put(k, n);
            }
        }
    }

    /** The colony's bodies and colonists in words, for a failing test's message. */
    static String describe(ServerLevel level, Colony c) {
        StringBuilder out = new StringBuilder("hour " + com.porcupinestudios.ringrealms.sim.Schedules.hour(
                level.getDayTime()) + ", seen " + c.seen);
        for (Colonist p : c.living()) {
            var b = Bodies.body(level, c, p.id());
            out.append("; ").append(p.name()).append(' ').append(p.job).append(' ').append(p.state).append(" working ")
                    .append(p.working()).append(" body ").append(b instanceof ColonistEntity e ? e.debug() : "none");
        }
        return out.toString();
    }

    /**
     * Puts every body of the colony that stands outside the test's plot at {@code at} (relative). A body is made where
     * its colonist would be, which can be up to 4 blocks round the Hall at (1, 1, 1): outside the plot, behind the
     * barrier round it, where it can never get in.
     */
    static void inside(GameTestHelper h, Colony c, BlockPos at) {
        ServerLevel level = h.getLevel();
        var plot = h.getBounds();
        BlockPos to = h.absolutePos(at);
        for (ColonistEntity b : level.getEntitiesOfClass(ColonistEntity.class, plot.inflate(16),
                b -> c.id().equals(b.colonyId()))) {
            if (!plot.contains(b.position())) {
                b.teleportTo(to.getX() + 0.5, to.getY(), to.getZ() + 0.5);
            }
        }
    }

    static ColonistEntity body(ServerLevel level, Colony c, BlockPos near) {
        List<ColonistEntity> bodies = level.getEntitiesOfClass(ColonistEntity.class, new AABB(near).inflate(40),
                b -> c.id().equals(b.colonyId()));
        until(!bodies.isEmpty(), "no body");
        return bodies.get(0);
    }

    /** A farmer's body reaps the ripe wheat into the stores and sows the cell again. */
    @GameTest(template = "field", batch = DAY, timeoutTicks = 1200)
    public static void farmerReaps(GameTestHelper h) {
        ground(h, 40);
        Colony c = colony(h);
        ServerLevel level = h.getLevel();
        Colonist p = worker(h, c, "farmer", 21);
        String msg = choose(level, c, farm(h, 4, 4, 3, ((CropBlock) Blocks.WHEAT).getStateForAge(7)), FARM).getString();
        check(c.sites.size() == 1, "farm refused: " + msg);
        c.stock.add(ResourceLocation.withDefaultNamespace("wheat_seeds"), 20);
        hour(level, 2);
        owe(c, "farmer", 64);
        Bodies.sync(level, c);
        h.succeedWhen(() -> {
            p.job = RingRealms.id("farmer");
            until(com.porcupinestudios.ringrealms.sim.Logistics.total(c, ResourceLocation.withDefaultNamespace("wheat")) >= 2, "reaped "
                    + com.porcupinestudios.ringrealms.sim.Logistics.total(c, ResourceLocation.withDefaultNamespace("wheat")));
            int sown = 0;
            for (int x = 5; x <= 7; x++) {
                for (int z = 5; z <= 7; z++) {
                    var st = level.getBlockState(h.absolutePos(new BlockPos(x, 1, z)));
                    if (st.getBlock() instanceof CropBlock crop && !crop.isMaxAge(st)) {
                        sown++;
                    }
                }
            }
            until(sown > 0, "nothing sown again");
            end(h, c);
        });
    }

    /** A forester's body fells a tree standing in the forestry (its trunk is not the floor). */
    @GameTest(template = "field", batch = DAY, timeoutTicks = 1200)
    public static void foresterFells(GameTestHelper h) {
        ground(h, 40);
        Colony c = colony(h);
        ServerLevel level = h.getLevel();
        Colonist p = worker(h, c, "forester", 22);
        BlockPos plaque = ProfessionTests.site(h, 4, 4, 5, Blocks.DIRT.defaultBlockState(),
                Blocks.AIR.defaultBlockState());
        h.setBlock(6, 1, 6, Blocks.OAK_SAPLING);
        h.setBlock(8, 1, 6, Blocks.OAK_SAPLING);
        for (int y = 1; y <= 4; y++) {
            h.setBlock(7, y, 8, Blocks.OAK_LOG);
        }
        String msg = choose(level, c, plaque, "site:ringrealms:forestry").getString();
        check(c.sites.size() == 1, "forestry refused: " + msg);
        hour(level, 2);
        owe(c, "forester", 64);
        Bodies.sync(level, c);
        h.succeedWhen(() -> {
            p.job = RingRealms.id("forester");
            until(com.porcupinestudios.ringrealms.sim.Logistics.total(c, ResourceLocation.withDefaultNamespace("oak_log")) >= 2, "felled "
                    + com.porcupinestudios.ringrealms.sim.Logistics.total(c, ResourceLocation.withDefaultNamespace("oak_log"))
                    + "; " + describe(level, c));
            end(h, c);
        });
    }

    /** A body walled in where it can't reach its work is put down at its work after {@code stuck_ticks}. */
    @GameTest(template = "field", batch = DAY, timeoutTicks = 1200)
    public static void stuckBodyGetsFree(GameTestHelper h) {
        ground(h, 40);
        Colony c = colony(h);
        ServerLevel level = h.getLevel();
        Colonist p = worker(h, c, "cook", 23);
        String msg = choose(level, c, room(h, 4, 4, 10, 10, o -> {
            h.setBlock(o.getX() + 3, 1, o.getZ() + 4, Blocks.FURNACE);
            h.setBlock(o.getX() + 5, 1, o.getZ() + 5, Blocks.CRAFTING_TABLE);
        }), "room:ringrealms:kitchen").getString();
        check(c.rooms.size() == 1, "kitchen refused: " + msg);
        // a glass box well away from the kitchen
        for (int x = 24; x <= 26; x++) {
            for (int z = 24; z <= 26; z++) {
                for (int y = 1; y <= 3; y++) {
                    boolean inside = x == 25 && z == 25 && y < 3;
                    h.setBlock(x, y, z, inside ? Blocks.AIR : Blocks.GLASS);
                }
            }
        }
        hour(level, 2);
        Bodies.sync(level, c);
        BlockPos box = h.absolutePos(new BlockPos(25, 1, 25));
        BlockPos stove = h.absolutePos(new BlockPos(7, 1, 8));
        ColonistEntity b = body(level, c, box);
        b.teleportTo(box.getX() + 0.5, box.getY(), box.getZ() + 0.5);
        h.succeedWhen(() -> {
            p.job = RingRealms.id("cook");
            until(b.distanceToSqr(stove.getX() + 0.5, stove.getY(), stove.getZ() + 0.5) < 4 * 4,
                    "still away from the stove: " + b.blockPosition());
            end(h, c);
        });
    }

    /** At night a body goes to its bed at home and sleeps. */
    @GameTest(template = "field", batch = NIGHT, timeoutTicks = 1200)
    public static void sleepersGoToBed(GameTestHelper h) {
        ground(h, 40);
        Colony c = colony(h);
        ServerLevel level = h.getLevel();
        settle(c, MAN, 1, level.getGameTime(), RandomSource.create(24));
        String msg = choose(level, c, house(h, 4, 4, 1), HOUSE).getString();
        check(c.rooms.size() == 1, "house refused: " + msg);
        Assign.homes(c);
        Colonist p = c.living().get(0);
        check(p.home >= 0, "no home");
        hour(level, 17);
        Bodies.sync(level, c);
        h.succeedWhen(() -> {
            ColonistEntity b = body(level, c, h.absolutePos(new BlockPos(6, 1, 6)));
            until(b.isSleeping(), "awake at " + b.blockPosition());
            end(h, c);
        });
    }

    private static BlockPos kitchen(GameTestHelper h, Colony c) {
        String msg = choose(h.getLevel(), c, room(h, 24, 24, 30, 30, o -> {
            h.setBlock(o.getX() + 3, 1, o.getZ() + 4, Blocks.FURNACE);
            h.setBlock(o.getX() + 5, 1, o.getZ() + 5, Blocks.CRAFTING_TABLE);
        }), "room:ringrealms:kitchen").getString();
        check(c.rooms.size() == 1, "kitchen refused: " + msg);
        return h.absolutePos(new BlockPos(27, 1, 28));
    }

    /** Every colonist a cook, bodies made and all put down by the Hall. */
    private static List<ColonistEntity> cooksAtTheHall(GameTestHelper h, Colony c, int n, long seed) {
        ServerLevel level = h.getLevel();
        settle(c, MAN, n, level.getGameTime(), RandomSource.create(seed));
        c.living().forEach(p -> p.job = RingRealms.id("cook"));
        hour(level, 2);
        Bodies.sync(level, c);
        BlockPos start = h.absolutePos(new BlockPos(3, 1, 4));
        List<ColonistEntity> bodies = level.getEntitiesOfClass(ColonistEntity.class, new AABB(start).inflate(60),
                b -> c.id().equals(b.colonyId()));
        for (int i = 0; i < bodies.size(); i++) {
            bodies.get(i).teleportTo(start.getX() + 0.5 + i % 4, start.getY(), start.getZ() + 0.5 + i / 4 % 4);
        }
        return bodies;
    }

    /** The first body to walk to a place leaves its path as the trunk; the next joins it instead of searching. */
    @GameTest(template = "field", batch = DAY, timeoutTicks = 1200)
    public static void bodiesShareATrunk(GameTestHelper h) {
        ground(h, 40);
        Colony c = colony(h);
        ServerLevel level = h.getLevel();
        BlockPos stove = kitchen(h, c);
        List<ColonistEntity> bodies = cooksAtTheHall(h, c, 2, 31);
        check(bodies.size() == 2, "bodies " + bodies.size());
        h.succeedWhen(() -> {
            c.living().forEach(p -> p.job = RingRealms.id("cook"));
            var st = Routes.stats(c);
            until(st.learned == 1 && st.joined >= 1, "learned " + st.learned + ", joined " + st.joined);
            for (ColonistEntity b : bodies) {
                until(b.distanceToSqr(stove.getX(), stove.getY(), stove.getZ()) < 5 * 5, "not in the kitchen: "
                        + b.blockPosition());
            }
            end(h, c);
        });
    }

    /** A trunk that a wall has since cut is dropped when a body sticks on it, and the body still gets there. */
    @GameTest(template = "field", batch = DAY, timeoutTicks = 1600)
    public static void cutTrunkIsDropped(GameTestHelper h) {
        ground(h, 40);
        Colony c = colony(h);
        ServerLevel level = h.getLevel();
        BlockPos stove = kitchen(h, c);
        List<ColonistEntity> bodies = cooksAtTheHall(h, c, 1, 32);
        ColonistEntity b = bodies.get(0);
        boolean[] walled = {false};
        h.succeedWhen(() -> {
            c.living().forEach(p -> p.job = RingRealms.id("cook"));
            var st = Routes.stats(c);
            until(st.learned >= 1, "no trunk yet");
            if (!walled[0]) {
                // there and stopped: built while the body still walks, the wall can make it search a path of its own
                // (no trunk left to drop), and put back at the start it then follows that, never the trunk (failed
                // so about one run in forty, 2026-12)
                until(b.distanceToSqr(stove.getX(), stove.getY(), stove.getZ()) < 5 * 5 && b.getNavigation().isDone(),
                        "first walk");
                // a glass wall across the whole field between the Hall and the kitchen, then back to the Hall
                for (int x = 0; x < 40; x++) {
                    for (int y = 1; y <= 3; y++) {
                        h.setBlock(x, y, 15, Blocks.GLASS);
                    }
                }
                BlockPos start = h.absolutePos(new BlockPos(3, 1, 4));
                b.teleportTo(start.getX() + 0.5, start.getY(), start.getZ() + 0.5);
                walled[0] = true;
            }
            until(st.dropped >= 1, "trunk not dropped");
            until(b.distanceToSqr(stove.getX(), stove.getY(), stove.getZ()) < 5 * 5, "not back in the kitchen: "
                    + b.blockPosition());
            end(h, c);
        });
    }

    /** Forty bodies setting off at once search no more than the budget a tick, and all get going. */
    @GameTest(template = "field", batch = DAY, timeoutTicks = 1200)
    public static void pathBudgetHolds(GameTestHelper h) {
        ground(h, 40);
        Colony c = colony(h);
        ServerLevel level = h.getLevel();
        BlockPos stove = kitchen(h, c);
        PathBudget.resetMost();
        List<ColonistEntity> bodies = cooksAtTheHall(h, c, 40, 33);
        check(bodies.size() >= 30, "bodies " + bodies.size());
        int budget = com.porcupinestudios.ringrealms.def.Defs.settings().sim().pathBudget();
        h.succeedWhen(() -> {
            c.living().forEach(p -> p.job = RingRealms.id("cook"));
            until(PathBudget.most() <= budget, "searches in a tick: " + PathBudget.most());
            long there = bodies.stream().filter(b -> b.distanceToSqr(stove.getX(), stove.getY(), stove.getZ()) < 8 * 8)
                    .count();
            until(there >= bodies.size() * 3 / 4, there + " of " + bodies.size() + " reached the kitchen");
            check(PathBudget.most() <= budget, "searches in a tick: " + PathBudget.most());
            end(h, c);
        });
    }

    /** A quarryman's body mines the pit for real, then climbs out by the stair when sent elsewhere. */
    @GameTest(template = "field", batch = DAY, timeoutTicks = 2400)
    public static void quarrymanDigsAndClimbsOut(GameTestHelper h) {
        ground(h, 40);
        Colony c = colony(h);
        ServerLevel level = h.getLevel();
        Colonist p = worker(h, c, "quarryman", 34);
        c.research.done.add(RingRealms.id("stonecraft"));
        String msg = choose(level, c, ProfessionTests.quarry(h, 4, 4), "site:ringrealms:quarry").getString();
        check(c.sites.size() == 1, "quarry refused: " + msg);
        var dig = com.porcupinestudios.ringrealms.def.Defs.SITES.entries().get(RingRealms.id("quarry")).dig().get();
        int dug = com.porcupinestudios.ringrealms.sim.Quarry.digOwed(level, c, c.sites.get(0), dig, 60,
                new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_PICKAXE));
        check(dug == 60, "dug " + dug);
        BlockPos stove = kitchen(h, c);
        int before = com.porcupinestudios.ringrealms.sim.Logistics.total(c, ResourceLocation.withDefaultNamespace("cobblestone"));
        hour(level, 2);
        owe(c, "quarryman", 64);
        Bodies.sync(level, c);
        BlockPos bottom = h.absolutePos(new BlockPos(7, -1, 7));
        ColonistEntity b = body(level, c, bottom);
        b.teleportTo(bottom.getX() + 0.5, bottom.getY(), bottom.getZ() + 0.5);
        int[] phase = {0};
        h.succeedWhen(() -> {
            if (phase[0] == 0) {
                p.job = RingRealms.id("quarryman");
                until(com.porcupinestudios.ringrealms.sim.Logistics.total(c, ResourceLocation.withDefaultNamespace("cobblestone")) >= before + 3,
                        "mined " + (com.porcupinestudios.ringrealms.sim.Logistics.total(c, ResourceLocation.withDefaultNamespace("cobblestone")) - before));
                phase[0] = 1;
                b.teleportTo(bottom.getX() + 0.5, bottom.getY(), bottom.getZ() + 0.5);
                Routes.stats(c).rescued = 0;
            }
            p.job = RingRealms.id("cook");
            until(b.distanceToSqr(stove.getX(), stove.getY(), stove.getZ()) < 5 * 5, "still in the pit at "
                    + b.blockPosition());
            check(Routes.stats(c).rescued == 0, "it had to be lifted out");
            end(h, c);
        });
    }

    /** A butcher's body walks up to the cows over the keep and slaughters them for their own loot. */
    @GameTest(template = "field", batch = DAY, timeoutTicks = 1200)
    public static void butcherSlaughters(GameTestHelper h) {
        ground(h, 40);
        Colony c = colony(h);
        ServerLevel level = h.getLevel();
        Colonist p = worker(h, c, "butcher", 43);
        c.research.done.add(RingRealms.id("animal_husbandry"));
        BlockPos plaque = ProfessionTests.site(h, 4, 4, 7, Blocks.GRASS_BLOCK.defaultBlockState(),
                Blocks.AIR.defaultBlockState());
        h.setBlock(8, 1, 8, Blocks.HAY_BLOCK);
        h.setBlock(9, 1, 4, Blocks.OAK_FENCE_GATE);
        String msg = choose(level, c, plaque, "site:ringrealms:pasture").getString();
        check(c.sites.size() == 1, "pasture refused: " + msg);
        for (int i = 0; i < 6; i++) {
            h.spawn(net.minecraft.world.entity.EntityType.COW, 5 + i, 1, 10);
        }
        var site = c.sites.get(0);
        hour(level, 2);
        owe(c, "butcher", 64);
        Bodies.sync(level, c);
        h.succeedWhen(() -> {
            p.job = RingRealms.id("butcher");
            long cows = com.porcupinestudios.ringrealms.sim.Herds.animals(level, site).size();
            until(cows == 4 && com.porcupinestudios.ringrealms.sim.Logistics.total(c, ResourceLocation.withDefaultNamespace("beef")) > 0, cows + " cows, stores "
                    + c.stock.view());
            end(h, c);
        });
    }

    /** A beekeeper's body goes to the hive the bees have filled and takes its honeycomb; the empty hive is left be. */
    @GameTest(template = "field", batch = DAY, timeoutTicks = 1200)
    public static void beekeeperTakesFullHive(GameTestHelper h) {
        ground(h, 40);
        Colony c = colony(h);
        ServerLevel level = h.getLevel();
        Colonist p = worker(h, c, "beekeeper", 47);
        BlockPos plaque = ProfessionTests.site(h, 4, 4, 6, Blocks.GRASS_BLOCK.defaultBlockState(),
                Blocks.AIR.defaultBlockState());
        h.setBlock(6, 1, 6, Blocks.BEEHIVE);
        h.setBlock(9, 1, 9, Blocks.BEEHIVE.defaultBlockState()
                .setValue(net.minecraft.world.level.block.BeehiveBlock.HONEY_LEVEL, 5));
        h.setBlock(9, 1, 4, Blocks.OAK_FENCE_GATE);
        String msg = choose(level, c, plaque, "site:ringrealms:apiary").getString();
        check(c.sites.size() == 1, "apiary refused: " + msg);
        hour(level, 2);
        owe(c, "beekeeper", 64);
        Bodies.sync(level, c);
        h.succeedWhen(() -> {
            p.job = RingRealms.id("beekeeper");
            until(com.porcupinestudios.ringrealms.sim.Logistics.total(c, ResourceLocation.withDefaultNamespace("honeycomb")) == 3, "stores " + c.stock.view());
            until(h.getBlockState(new BlockPos(9, 1, 9))
                    .getValue(net.minecraft.world.level.block.BeehiveBlock.HONEY_LEVEL) == 0, "the hive is still full");
            end(h, c);
        });
    }
}
