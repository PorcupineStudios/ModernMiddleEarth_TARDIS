package com.porcupinestudios.ringrealms.gametest;

import com.porcupinestudios.ringrealms.body.Routes;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import com.porcupinestudios.ringrealms.RRContent;
import com.porcupinestudios.ringrealms.world.PlaqueBlock;
import com.porcupinestudios.ringrealms.RingRealms;
import com.porcupinestudios.ringrealms.def.Defs;
import com.porcupinestudios.ringrealms.def.RaceDef;
import com.porcupinestudios.ringrealms.def.Settings;
import com.porcupinestudios.ringrealms.rules.Starvation;
import com.porcupinestudios.ringrealms.rules.block.RuleProgram;
import com.porcupinestudios.ringrealms.sim.Bodies;
import com.porcupinestudios.ringrealms.sim.Building;
import com.porcupinestudios.ringrealms.sim.CatchUp;
import com.porcupinestudios.ringrealms.sim.ColonySim;
import com.porcupinestudios.ringrealms.sim.Founding;
import com.porcupinestudios.ringrealms.sim.Places;
import com.porcupinestudios.ringrealms.sim.Recruit;
import com.porcupinestudios.ringrealms.state.BuildOrder;
import com.porcupinestudios.ringrealms.state.Colonies;
import com.porcupinestudios.ringrealms.state.Colonist;
import com.porcupinestudios.ringrealms.state.Colony;
import com.porcupinestudios.ringrealms.state.Site;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Phase 1's done-when (docs/plans/ring-realms.md): a colony of two races feeds itself through a season unseen and is
 * caught up when a player arrives; starvation goes through its four steps; a rule changes production when stock
 * falls; a step of 100 colonists stays inside the tick budget. Plus founding, the room and site scans and a
 * blueprint built by unseen builders. Each test builds its rooms and sites in the world, so the scans that mark them
 * (and recheck them while unseen) are the real ones.
 */
@GameTestHolder(RingRealms.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ColonyTests {
    private static final long DAY = ColonySim.DAY;
    private static final ResourceLocation MAN = RingRealms.id("man");
    private static final ResourceLocation HOBBIT = RingRealms.id("hobbit");
    private static final ResourceLocation BREAD = ResourceLocation.withDefaultNamespace("bread");
    private static final ResourceLocation WHEAT = ResourceLocation.withDefaultNamespace("wheat");

    private static final org.slf4j.Logger LOGGER = com.mojang.logging.LogUtils.getLogger();

    private ColonyTests() {}

    /**
     * The shipped settings, but Town Halls may stand next to each other (tests run side by side) and nobody deserts
     * (a starving or homeless test colonist would otherwise walk off mid-test; JusticeTests tests desertion with
     * settings of its own).
     */
    static void settings() {
        Settings s = Settings.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(
                "{\"sim\":{\"hall_gap\":0},\"justice\":{\"crime\":{\"desert_per_day\":0}}}")).getOrThrow();
        Defs.overrideSettings(s);
    }

    /** A colony at the test's corner with no settlers or food; removed again by {@link #end}. */
    static Colony colony(GameTestHelper h) {
        return colony(h, UUID.randomUUID());
    }

    /** {@link #colony(GameTestHelper)} owned by {@code owner}. */
    static Colony colony(GameTestHelper h, UUID owner) {
        settings();
        ServerLevel level = h.getLevel();
        BlockPos hall = h.absolutePos(new BlockPos(1, 1, 1));
        level.setBlock(hall, RRContent.TOWN_HALL.get().defaultBlockState(), 3);
        Founding.Result r = Founding.found(level, hall, owner, "Test", true);
        if (!r.ok()) {
            throw new AssertionError("founding failed: " + r.problem().getString());
        }
        Colony c = r.colony();
        c.colonists.clear();
        for (var e : new ArrayList<>(c.stock.view().entrySet())) {
            c.stock.take(e.getKey(), e.getValue());
        }
        c.lastStep = level.getGameTime();
        c.steps = 1; // the first step's recheck would come before the test has marked anything
        return c;
    }

    /** Registers the building behind a plaque as a type ({@code room:<id>} or {@code site:<id>}), as its screen does. */
    static net.minecraft.network.chat.Component choose(ServerLevel level, Colony c, BlockPos plaque, String type) {
        return Places.choose(level, c, plaque, type).message();
    }

    static final String HOUSE = "room:ringrealms:house";
    static final String DORMITORY = "room:ringrealms:dormitory";
    static final String FARM = "site:ringrealms:farm";

    static void end(GameTestHelper h, Colony c) {
        Bodies.remove(h.getLevel(), c);
        com.porcupinestudios.ringrealms.body.Routes.forget(c);
        com.porcupinestudios.ringrealms.sim.Quarry.forget(c);
        com.porcupinestudios.ringrealms.sim.Logistics.forget(c);
        com.porcupinestudios.ringrealms.sim.Chests.forget(c);
        com.porcupinestudios.ringrealms.sim.Barks.forget(c);
        com.porcupinestudios.ringrealms.body.OffWork.forget(c);
        Colonies.get(h.getLevel().getServer()).remove(c.id());
        Defs.overrideSettings(null);
    }

    static void settle(Colony c, ResourceLocation raceId, int n, long now, RandomSource random) {
        RaceDef race = Defs.race(raceId).orElseThrow(() -> new AssertionError("race not loaded: " + raceId));
        for (int i = 0; i < n; i++) {
            c.colonists.add(Recruit.make(raceId, race, Optional.empty(), Optional.empty(), c, now, random));
        }
    }

    /** Ground of planks under the whole test area, air above. */
    static void ground(GameTestHelper h, int size) {
        for (int x = 0; x < size; x++) {
            for (int z = 0; z < size; z++) {
                h.setBlock(x, 0, z, Blocks.OAK_PLANKS);
                for (int y = 1; y < 7; y++) {
                    if (!(x == 1 && y == 1 && z == 1)) {
                        h.setBlock(x, y, z, Blocks.AIR);
                    }
                }
            }
        }
    }

    /**
     * A closed room: plank walls three high, a roof, an oak door in the north wall, interior {@code x0+1..x1-1} by
     * {@code z0+1..z1-1} at y 1. {@code furnish} fills the inside. Returns the marker's (absolute) place.
     */
    static BlockPos room(GameTestHelper h, int x0, int z0, int x1, int z1, Consumer<BlockPos> furnish) {
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
                boolean wall = x == x0 || x == x1 || z == z0 || z == z1;
                for (int y = 1; y <= 3; y++) {
                    h.setBlock(x, y, z, wall ? Blocks.OAK_PLANKS : Blocks.AIR);
                }
                h.setBlock(x, 4, z, Blocks.OAK_PLANKS);
            }
        }
        int dx = (x0 + x1) / 2;
        BlockState door = Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.SOUTH);
        h.getLevel().setBlock(h.absolutePos(new BlockPos(dx, 1, z0)), door.setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER),
                2);
        h.getLevel().setBlock(h.absolutePos(new BlockPos(dx, 2, z0)), door.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER),
                2);
        furnish.accept(new BlockPos(x0, 0, z0));
        // a plaque hung inside, on the north wall
        BlockPos marker = h.absolutePos(new BlockPos(x0 + 1, 2, z0 + 1));
        h.getLevel().setBlock(marker, RRContent.PLAQUE.get().defaultBlockState()
                .setValue(PlaqueBlock.FACING, Direction.SOUTH), 2);
        return marker;
    }

    static void bed(GameTestHelper h, int x, int z) {
        BlockState foot = Blocks.RED_BED.defaultBlockState().setValue(BedBlock.FACING, Direction.SOUTH);
        h.getLevel().setBlock(h.absolutePos(new BlockPos(x, 1, z)), foot.setValue(BedBlock.PART, BedPart.FOOT), 2);
        h.getLevel().setBlock(h.absolutePos(new BlockPos(x, 1, z + 1)), foot.setValue(BedBlock.PART, BedPart.HEAD), 2);
    }

    /** A house with {@code beds} beds in two rows. */
    static BlockPos house(GameTestHelper h, int x0, int z0, int beds) {
        int across = (beds + 1) / 2;
        return room(h, x0, z0, x0 + across + 2, z0 + 7, o -> {
            for (int i = 0; i < beds; i++) {
                bed(h, x0 + 2 + i % across, z0 + (i < across ? 2 : 5));
            }
        });
    }

    /** A fenced farm of {@code n} by {@code n} farmland with {@code crop} on it; returns the marker's place. */
    static BlockPos farm(GameTestHelper h, int x0, int z0, int n, BlockState crop) {
        for (int x = x0; x <= x0 + n + 1; x++) {
            for (int z = z0; z <= z0 + n + 1; z++) {
                boolean edge = x == x0 || x == x0 + n + 1 || z == z0 || z == z0 + n + 1;
                h.getLevel().setBlock(h.absolutePos(new BlockPos(x, 0, z)),
                        edge ? Blocks.OAK_PLANKS.defaultBlockState() : Blocks.FARMLAND.defaultBlockState(), 2);
                h.getLevel().setBlock(h.absolutePos(new BlockPos(x, 1, z)),
                        edge ? Blocks.OAK_FENCE.defaultBlockState() : crop, 2);
            }
        }
        // a plaque hung outside, on the north fence
        BlockPos marker = h.absolutePos(new BlockPos(x0 + 1, 1, z0 - 1));
        h.getLevel().setBlock(marker, RRContent.PLAQUE.get().defaultBlockState()
                .setValue(PlaqueBlock.FACING, Direction.NORTH), 2);
        return marker;
    }

    static void check(boolean ok, String message) {
        if (!ok) {
            throw new AssertionError(message);
        }
    }

    // ---- tests

    /** Founding makes a colony with the first settlers and the starter food, and breaking the limit is refused. */
    @GameTest(template = "field")
    public static void founding(GameTestHelper h) {
        settings();
        ServerLevel level = h.getLevel();
        BlockPos hall = h.absolutePos(new BlockPos(1, 1, 1));
        Founding.Result r = Founding.found(level, hall, UUID.randomUUID(), "Founders", true);
        check(r.ok(), "founding failed");
        Colony c = r.colony();
        try {
            check(c.living().size() == Defs.settings().sim().firstSettlers(),
                    "first settlers: " + c.living().size());
            check(c.stock.count(BREAD) == 24, "starter bread: " + c.stock.count(BREAD));
            check(Colonies.get(level.getServer()).atHall(level.dimension(), hall).isPresent(), "not saved at hall");
            for (Colonist p : c.living()) {
                check(Defs.race(p.who.race()).isPresent(), "unknown race " + p.who.race());
                check(p.who.stats().size() == Recruit.STATS.size(), "stats: " + p.who.stats());
            }
        } finally {
            end(h, c);
        }
        h.succeed();
    }

    /** The room fill finds a house with its beds and door; the fence fill finds a farm and its crop. */
    @GameTest(template = "field")
    public static void scans(GameTestHelper h) {
        ground(h, 40);
        Colony c = colony(h);
        try {
            BlockPos houseMarker = house(h, 4, 4, 4);
            var msg = choose(h.getLevel(), c, houseMarker, HOUSE).getString();
            check(c.rooms.size() == 1, "house not marked: " + msg);
            check(c.rooms.get(0).type().equals(RingRealms.id("house")), "room type " + c.rooms.get(0).type());
            check(c.rooms.get(0).beds().size() == 4, "beds " + c.rooms.get(0).beds().size());
            check(c.rooms.get(0).doors().size() == 1, "doors " + c.rooms.get(0).doors().size());
            BlockPos farmMarker = farm(h, 4, 20, 6, Blocks.WHEAT.defaultBlockState());
            choose(h.getLevel(), c, farmMarker, FARM);
            check(c.sites.size() == 1, "farm not marked");
            Site s = c.sites.get(0);
            check(s.type.equals(RingRealms.id("farm")), "site type " + s.type);
            check(s.cells.size() == 36, "farm cells " + s.cells.size());
            check(ResourceLocation.withDefaultNamespace("wheat").equals(s.crop), "crop " + s.crop);
            // a plaque hung outside a house, on its north wall, finds the house behind it
            BlockPos inside = house(h, 20, 4, 2);
            h.getLevel().removeBlock(inside, false);
            BlockPos outside = h.absolutePos(new BlockPos(21, 2, 3));
            h.getLevel().setBlock(outside, RRContent.PLAQUE.get().defaultBlockState()
                    .setValue(PlaqueBlock.FACING, Direction.NORTH), 2);
            msg = choose(h.getLevel(), c, outside, HOUSE).getString();
            check(c.rooms.size() == 2 && c.rooms.get(1).marker().equals(outside), "outside plaque: " + msg);
            // opening the roof makes it no room: the recheck keeps it registered but unused, and mending it
            // brings it back with its settings
            int first = c.rooms.get(0).id();
            h.setBlock(6, 4, 6, Blocks.AIR);
            Places.recheck(h.getLevel(), c);
            check(c.rooms.size() == 2 && c.openRooms().size() == 1, "roofless house still in use");
            check(!c.control(first).problem.isEmpty(), "roofless house has no problem");
            h.setBlock(6, 4, 6, Blocks.OAK_PLANKS);
            Places.recheck(h.getLevel(), c);
            check(c.openRooms().size() == 2 && c.control(first).problem.isEmpty(), "mended house not back");
            // a plaque that is gone forgets its house
            h.getLevel().removeBlock(outside, false);
            check(c.rooms.size() == 1, "house of a broken plaque kept");
        } finally {
            end(h, c);
        }
        h.succeed();
    }

    /**
     * 20 colonists of two races in a house with 20 beds and a 12 by 12 carrot farm feed themselves for a season (30
     * days) with nobody near, and nobody starves. When a player arrives the farm's crops stand at the stage their
     * clock reached and bodies stand in the colony.
     */
    @GameTest(template = "field", timeoutTicks = 200)
    public static void seasonUnseen(GameTestHelper h) {
        ground(h, 40);
        Colony c = colony(h);
        ServerLevel level = h.getLevel();
        try {
            long now = level.getGameTime();
            RandomSource random = RandomSource.create(42);
            settle(c, MAN, 10, now, random);
            settle(c, HOBBIT, 10, now, random);
            c.stock.add(BREAD, 40);
            var msg = choose(level, c, house(h, 4, 4, 20), DORMITORY).getString();
            check(c.rooms.size() == 1 && c.rooms.get(0).beds().size() == 20, "house with 20 beds not marked: " + msg);
            choose(level, c, farm(h, 4, 22, 12, Blocks.CARROTS.defaultBlockState()), FARM);
            check(c.sites.size() == 1, "farm not marked");
            long end = now + 30 * DAY + DAY / 2;
            ColonySim.advance(level, c, end);
            long dead = c.colonists.stream().filter(p -> !p.alive).count();
            check(dead == 0, dead + " colonists died: " + c.colonists.stream().filter(p -> !p.alive)
                    .map(p -> p.cause).toList());
            for (Colonist p : c.living()) {
                check(p.starvation == Starvation.FED, p.who.name() + " is starving (step " + p.starvation + ")");
            }
            check(c.living().stream().anyMatch(p -> p.who.race().equals(MAN))
                    && c.living().stream().anyMatch(p -> p.who.race().equals(HOBBIT)), "a race is gone");
            check(ColonySim.foodPoints(c) > 0, "the stores are empty");
            Site farm = c.sites.get(0);
            check(farm.workedCells > 0, "nobody farmed");
            // a player arrives
            c.seen = true;
            CatchUp.arrive(level, c, end);
            // 40 bread can't feed 20 for 30 days: the rest came out of the ground, and every cell stands sown again
            int sown = 0;
            for (int i = 0; i < farm.cells.size(); i++) {
                BlockState s = level.getBlockState(farm.cell(i).above());
                if (s.getBlock() instanceof CropBlock) {
                    sown++;
                }
            }
            int grown = sown;
            check(sown >= farm.cells.size() - 1, "farm not kept sown: " + sown + " of " + farm.cells.size());
            LOGGER.info("Ring Realms season: {} alive, mood {}, stores {}, farm worked {} cells, {} crops grown",
                    c.living().size(), Math.round(c.living().stream().mapToDouble(p -> p.mood).average().orElse(0)),
                    c.stock.view(), farm.workedCells, grown);
            Bodies.sync(level, c);
            check(Bodies.count(c) == c.living().size(), "bodies " + Bodies.count(c) + " for " + c.living().size());
        } finally {
            end(h, c);
        }
        h.succeed();
    }

    /** With no food a colonist goes through mood, work, bed and death, in that order. */
    @GameTest(template = "field")
    public static void starvationSteps(GameTestHelper h) {
        Colony c = colony(h);
        ServerLevel level = h.getLevel();
        try {
            long now = level.getGameTime();
            settle(c, MAN, 2, now, RandomSource.create(7));
            Colonist p = c.colonists.get(0);
            List<Integer> seen = new ArrayList<>();
            boolean starvingThought = false;
            long period = Defs.settings().sim().periodTicks();
            for (long t = now + period; t <= now + 12 * DAY && p.alive; t += period) {
                ColonySim.advance(level, c, t);
                if (seen.isEmpty() || seen.get(seen.size() - 1) != p.starvation) {
                    seen.add(p.starvation);
                }
                if (p.starvation == Starvation.MOOD) {
                    starvingThought |= ColonySim.held(c, p, t).stream()
                            .anyMatch(x -> x.id().equals(RingRealms.id("starving").toString()));
                }
            }
            check(seen.equals(List.of(0, 1, 2, 3, 4)), "steps went " + seen);
            check(!p.alive && "starvation".equals(p.cause), "alive " + p.alive + ", cause " + p.cause);
            check(starvingThought, "no starving thought at the mood step");
        } finally {
            end(h, c);
        }
        h.succeed();
    }

    /**
     * A rule sets the cooks to 0 while bread is plentiful and to 2 when it falls below 20: wheat is only baked after
     * the stock falls.
     */
    @GameTest(template = "field")
    public static void ruleChangesProduction(GameTestHelper h) {
        ground(h, 40);
        Colony c = colony(h);
        ServerLevel level = h.getLevel();
        try {
            long now = level.getGameTime();
            settle(c, MAN, 4, now, RandomSource.create(3));
            var msg = choose(level, c, room(h, 4, 4, 10, 10, o -> {
                h.setBlock(o.getX() + 2, 1, o.getZ() + 5, Blocks.FURNACE);
                h.setBlock(o.getX() + 3, 1, o.getZ() + 5, Blocks.CRAFTING_TABLE);
            }), "room:ringrealms:kitchen");
            check(c.rooms.size() == 1 && c.rooms.get(0).type().equals(RingRealms.id("kitchen")), "kitchen not marked: " + msg.getString());
            String json = "{\"name\":\"Bread\",\"body\":[{\"type\":\"if\",\"cond\":{\"type\":\"compare\",\"op\":\"<\","
                    + "\"a\":{\"type\":\"stock\",\"item\":\"minecraft:bread\"},\"b\":{\"type\":\"num\",\"value\":20}},"
                    + "\"then\":[{\"type\":\"set_quota\",\"job\":\"ringrealms:cook\",\"value\":{\"type\":\"num\",\"value\":2}}],"
                    + "\"else\":[{\"type\":\"set_quota\",\"job\":\"ringrealms:cook\",\"value\":{\"type\":\"num\",\"value\":0}}]}]}";
            c.programs.addAll(RuleProgram.fromJson(json).getOrThrow());
            c.stock.add(BREAD, 60);
            c.stock.add(WHEAT, 600);
            long period = Defs.settings().sim().periodTicks();
            long t = now + period;
            ColonySim.advance(level, c, t);
            check(c.quotas.getOrDefault(RingRealms.id("cook"), -1) == 0, "rule didn't stop the cooks");
            int wheat = c.stock.count(WHEAT);
            t += DAY;
            ColonySim.advance(level, c, t);
            check(c.stock.count(BREAD) >= 20, "bread fell too soon");
            check(c.stock.count(WHEAT) == wheat, "wheat baked while bread was plentiful");
            c.stock.take(BREAD, c.stock.count(BREAD) - 5);
            ColonySim.advance(level, c, t + period);
            check(c.quotas.getOrDefault(RingRealms.id("cook"), -1) == 2, "rule didn't start the cooks");
            ColonySim.advance(level, c, t + period + DAY);
            check(c.stock.count(WHEAT) < wheat, "no wheat baked after bread fell");
        } finally {
            end(h, c);
        }
        h.succeed();
    }

    /** One step of a 100 colonist colony takes under 2 ms on average (the ticker runs a step per colony per period). */
    @GameTest(template = "field")
    public static void tickBudget(GameTestHelper h) {
        ground(h, 40);
        Colony c = colony(h);
        ServerLevel level = h.getLevel();
        try {
            long now = level.getGameTime();
            RandomSource random = RandomSource.create(9);
            settle(c, MAN, 50, now, random);
            settle(c, HOBBIT, 50, now, random);
            c.stock.add(BREAD, 100_000);
            choose(level, c, house(h, 4, 4, 20), DORMITORY);
            choose(level, c, farm(h, 4, 22, 12, Blocks.WHEAT.defaultBlockState()), FARM);
            long period = Defs.settings().sim().periodTicks();
            long t = now;
            for (int i = 0; i < 100; i++) {
                ColonySim.step(level, c, t += period);
            }
            // whole days, so each holds the same work; a busy machine only ever adds time, so the quickest day is the cost
            int steps = (int) Math.ceilDiv(24000L, period);
            double ms = Double.MAX_VALUE;
            for (int day = 0; day < 10; day++) {
                long start = System.nanoTime();
                for (int i = 0; i < steps; i++) {
                    ColonySim.step(level, c, t += period);
                }
                ms = Math.min(ms, (System.nanoTime() - start) / 1e6 / steps);
            }
            LOGGER.info("Ring Realms tick budget: {} ms per step of {} colonists", String.format("%.3f", ms),
                    c.living().size());
            check(c.living().size() >= 100, "colonists died: " + c.living().size());
            check(ms < 2.0, "a step of 100 colonists took " + ms + " ms");
        } finally {
            end(h, c);
        }
        h.succeed();
    }

    /** Unseen builders put up a blueprint from the stores' blocks; it is done when every block stands. */
    @GameTest(template = "field")
    public static void unseenBuilders(GameTestHelper h) {
        ground(h, 40);
        Colony c = colony(h);
        ServerLevel level = h.getLevel();
        try {
            long now = level.getGameTime();
            settle(c, MAN, 4, now, RandomSource.create(5));
            c.stock.add(BREAD, 200);
            c.stock.add(ResourceLocation.withDefaultNamespace("cobblestone"), 64);
            c.stock.add(ResourceLocation.withDefaultNamespace("oak_planks"), 128);
            BuildOrder order = new BuildOrder("structure:ringrealms:test_hut", h.absolutePos(new BlockPos(20, 1, 20)),
                    "none", "none", 0, 0, 0);
            check(!Building.pieces(level, order).isEmpty(), "test_hut blueprint not found");
            c.builds.add(order);
            ColonySim.advance(level, c, now + 3 * DAY);
            check(c.builds.isEmpty(), "build not finished: " + (c.builds.isEmpty() ? "" : c.builds.get(0).missing
                    + " missing"));
            check(Building.done(level, order), "blueprint doesn't stand");
        } finally {
            end(h, c);
        }
        h.succeed();
    }

    /**
     * Doors and beds: a blueprint's two-block pieces cost one item and go up whole (a lone door half used to break
     * and be paid for again and again).
     */
    @GameTest(template = "field")
    public static void buildersDoorsAndBeds(GameTestHelper h) {
        ground(h, 40);
        Colony c = colony(h);
        ServerLevel level = h.getLevel();
        try {
            long now = level.getGameTime();
            settle(c, MAN, 4, now, RandomSource.create(9));
            c.stock.add(BREAD, 200);
            // build the model, save it as a blueprint, then clear it away
            BlockPos at = h.absolutePos(new BlockPos(20, 1, 20));
            for (int x = 0; x < 3; x++) {
                level.setBlock(at.offset(x, 0, 0), Blocks.COBBLESTONE.defaultBlockState(), 2);
            }
            BlockState door = Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.SOUTH);
            level.setBlock(at.offset(0, 1, 0), door.setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER), 2);
            level.setBlock(at.offset(0, 2, 0), door.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER), 2);
            BlockState bed = Blocks.RED_BED.defaultBlockState().setValue(BedBlock.FACING, Direction.EAST);
            level.setBlock(at.offset(1, 1, 0), bed.setValue(BedBlock.PART, BedPart.FOOT), 2);
            level.setBlock(at.offset(2, 1, 0), bed.setValue(BedBlock.PART, BedPart.HEAD), 2);
            ResourceLocation id = RingRealms.id("test_door_bed_" + Long.toHexString(level.getGameTime()));
            var template = level.getStructureManager().getOrCreate(id);
            template.fillFromWorld(level, at, new net.minecraft.core.Vec3i(3, 3, 1), false, null);
            for (BlockPos p : BlockPos.betweenClosed(at, at.offset(2, 2, 0))) {
                level.setBlock(p, Blocks.AIR.defaultBlockState(), 2 | 16);
            }
            c.stock.add(ResourceLocation.withDefaultNamespace("cobblestone"), 3);
            c.stock.add(ResourceLocation.withDefaultNamespace("oak_door"), 5);
            c.stock.add(ResourceLocation.withDefaultNamespace("red_bed"), 5);
            BuildOrder order = new BuildOrder("structure:" + id, at, "none", "none", 0, 0, 0);
            check(Building.pieces(level, order).size() == 7, "pieces " + Building.pieces(level, order).size());
            c.builds.add(order);
            ColonySim.advance(level, c, now + 2 * DAY);
            check(c.builds.isEmpty(), "build not finished");
            check(level.getBlockState(at.offset(0, 2, 0)).is(Blocks.OAK_DOOR)
                    && level.getBlockState(at.offset(2, 1, 0)).is(Blocks.RED_BED), "a door or bed is missing a half");
            check(c.stock.count(ResourceLocation.withDefaultNamespace("oak_door")) == 4
                    && c.stock.count(ResourceLocation.withDefaultNamespace("red_bed")) == 4,
                    "paid " + (5 - c.stock.count(ResourceLocation.withDefaultNamespace("oak_door"))) + " doors, "
                            + (5 - c.stock.count(ResourceLocation.withDefaultNamespace("red_bed"))) + " beds");
        } finally {
            end(h, c);
        }
        h.succeed();
    }
}
