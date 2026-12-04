package com.porcupinestudios.ringrealms.gametest;

import static com.porcupinestudios.ringrealms.gametest.ColonyTests.FARM;
import static com.porcupinestudios.ringrealms.gametest.ColonyTests.check;
import static com.porcupinestudios.ringrealms.gametest.ColonyTests.choose;
import static com.porcupinestudios.ringrealms.gametest.ColonyTests.colony;
import static com.porcupinestudios.ringrealms.gametest.ColonyTests.end;
import static com.porcupinestudios.ringrealms.gametest.ColonyTests.farm;
import static com.porcupinestudios.ringrealms.gametest.ColonyTests.ground;
import static com.porcupinestudios.ringrealms.gametest.ColonyTests.room;
import static com.porcupinestudios.ringrealms.gametest.ColonyTests.settle;

import com.porcupinestudios.ringrealms.RingRealms;
import com.porcupinestudios.ringrealms.def.Defs;
import com.porcupinestudios.ringrealms.sim.Bodies;
import com.porcupinestudios.ringrealms.sim.Chests;
import com.porcupinestudios.ringrealms.sim.ColonySim;
import com.porcupinestudios.ringrealms.sim.Logistics;
import com.porcupinestudios.ringrealms.state.Colony;
import com.porcupinestudios.ringrealms.state.Room;
import com.porcupinestudios.ringrealms.state.Stock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Workplace chests and couriers ({@code docs/plans/ring-realms-logistics.md}): goods go from workplace to storehouse and
 * storehouse to workplace, straight across between workplaces, outputs ride back on the same round trip, a full chest
 * stops the work, a chest shows its depot and counts what a player does, and a courier body carries the load.
 */
@GameTestHolder(RingRealms.MOD_ID)
@PrefixGameTestTemplate(false)
public final class LogisticsTests {
    private static final ResourceLocation MAN = RingRealms.id("man");
    private static final ResourceLocation COBBLE = mc("cobblestone");
    private static final ResourceLocation COAL = mc("coal");
    private static final ResourceLocation STONE = mc("stone");

    private LogisticsTests() {}

    private static ResourceLocation mc(String path) {
        return ResourceLocation.withDefaultNamespace(path);
    }

    /** A masonry (stonecutter, a chest) at x0..x0+6; returns its room. */
    private static Room masonry(GameTestHelper h, Colony c, int x0, int z0) {
        c.research.done.add(RingRealms.id("stonecraft"));
        BlockPos plaque = room(h, x0, z0, x0 + 6, z0 + 6, o -> {
            h.setBlock(o.getX() + 3, 1, o.getZ() + 4, Blocks.STONECUTTER);
            h.setBlock(o.getX() + 5, 1, o.getZ() + 5, Blocks.CHEST);
        });
        int before = c.rooms.size();
        String msg = choose(h.getLevel(), c, plaque, "room:ringrealms:masonry").getString();
        check(c.rooms.size() == before + 1, "masonry refused: " + msg);
        return c.rooms.get(c.rooms.size() - 1);
    }

    /** Colonists with these jobs, in order. */
    private static void staff(GameTestHelper h, Colony c, long seed, String... jobs) {
        settle(c, MAN, jobs.length, h.getLevel().getGameTime(), RandomSource.create(seed));
        for (int i = 0; i < jobs.length; i++) {
            c.living().get(i).job = RingRealms.id(jobs[i]);
        }
    }

    private static Container chest(GameTestHelper h, int x, int z) {
        return (Container) h.getLevel().getBlockEntity(h.absolutePos(new BlockPos(x, 1, z)));
    }

    /**
     * Unwatched, a courier brings the masonry its cobblestone from the storehouse and takes its stone back to the
     * storehouse on the same walk.
     */
    @GameTest(template = "field")
    public static void courierFetchesAndReturns(GameTestHelper h) {
        ground(h, 30);
        Colony c = colony(h);
        ServerLevel level = h.getLevel();
        try {
            Room m = masonry(h, c, 4, 4);
            staff(h, c, 61, "mason", "courier");
            c.stock.add(COBBLE, 64);
            c.stock.add(COAL, 10);
            Stock depot = Logistics.depot(c, m);
            depot.add(STONE, 40);
            Logistics.step(level, c, 1.0);
            check(depot.count(COBBLE) > 0 && depot.count(COAL) > 0, "nothing brought: " + depot.view());
            // stone is also a mason's input (for stone bricks), so a few batches' worth stay
            check(c.stock.count(STONE) >= 20 && depot.count(STONE) + c.stock.count(STONE) == 40,
                    "stone not taken back: depot " + depot.view() + ", stores " + c.stock.view());
            Logistics.Stats st = Logistics.stats(c);
            check(st.roundTrips >= 1, "no round trip: " + st.trips + " trips");
        } finally {
            end(h, c);
        }
        h.succeed();
    }

    /** With none in the storehouse, the masonry's cobblestone is fetched straight from the farm that holds some. */
    @GameTest(template = "field")
    public static void straightAcross(GameTestHelper h) {
        ground(h, 30);
        Colony c = colony(h);
        ServerLevel level = h.getLevel();
        try {
            Room m = masonry(h, c, 4, 4);
            String msg = choose(level, c, farm(h, 14, 4, 3, ((CropBlock) Blocks.WHEAT).getStateForAge(0)), FARM)
                    .getString();
            check(c.sites.size() == 1, "farm refused: " + msg);
            staff(h, c, 62, "mason", "courier");
            c.stock.add(COAL, 10);
            Logistics.depot(c, c.sites.get(0)).add(COBBLE, 40);
            Logistics.step(level, c, 1.0);
            Stock depot = Logistics.depot(c, m);
            check(depot.count(COBBLE) > 0, "no cobblestone across: masonry " + depot.view() + ", farm "
                    + Logistics.depot(c, c.sites.get(0)).view());
            check(Logistics.stats(c).across >= 1, "not counted as across");
            check(c.stock.count(COBBLE) == 0 || depot.count(COBBLE) >= 16, "went by the storehouse");
        } finally {
            end(h, c);
        }
        h.succeed();
    }

    /** A masonry whose chest is full makes nothing until its goods are carried off; then it works again. */
    @GameTest(template = "field")
    public static void fullChestStopsWork(GameTestHelper h) {
        ground(h, 30);
        Colony c = colony(h);
        ServerLevel level = h.getLevel();
        try {
            Room m = masonry(h, c, 4, 4);
            staff(h, c, 63, "mason", "mason", "mason");
            c.stock.add(mc("bread"), 100);
            Stock depot = Logistics.depot(c, m);
            depot.add(COBBLE, 64);
            depot.add(COAL, 8);
            Chests.sync(level, c);
            int slots = Chests.slots(level, c, Logistics.key(m));
            check(slots == 27, "chest slots " + slots);
            depot.add(STONE, 64 * 25); // with the cobblestone and coal: 27 stacks
            check(Logistics.full(level, c, Logistics.key(m)), "not full: " + depot.view());
            long now = level.getGameTime();
            ColonySim.step(level, c, now + Defs.settings().sim().periodTicks());
            check(depot.count(COBBLE) == 64, "worked with a full chest: " + depot.count(COBBLE));
            ColonySim.advance(level, c, now + ColonySim.DAY);
            // with no courier the masons carry their own goods off, more slowly, and work again
            check(depot.count(STONE) < 64 * 25, "the full chest was never emptied: " + depot.view());
            check(Logistics.total(c, COBBLE) < 64 || Logistics.total(c, mc("stone_bricks")) > 0,
                    "no work once emptied: " + depot.view());
        } finally {
            end(h, c);
        }
        h.succeed();
    }

    /**
     * A workplace chest shows its depot's goods; what a player takes out or puts in is counted, their own named items
     * are left alone, and a chest broken open counts as emptied.
     */
    @GameTest(template = "field")
    public static void chestMirrorsDepot(GameTestHelper h) {
        ground(h, 30);
        Colony c = colony(h);
        ServerLevel level = h.getLevel();
        try {
            Room m = masonry(h, c, 4, 4);
            Stock depot = Logistics.depot(c, m);
            depot.add(STONE, 10);
            Chests.sync(level, c);
            Container box = chest(h, 9, 9);
            check(box.countItem(Items.STONE) == 10, "chest shows " + box.countItem(Items.STONE) + " stone");
            // a player takes 6 stone, puts in 5 cobblestone and a named sword of their own
            for (int i = 0; i < box.getContainerSize(); i++) {
                if (box.getItem(i).is(Items.STONE)) {
                    box.getItem(i).shrink(6);
                }
            }
            box.setItem(20, new ItemStack(Items.COBBLESTONE, 5));
            ItemStack sword = new ItemStack(Items.IRON_SWORD);
            sword.set(DataComponents.CUSTOM_NAME, Component.literal("Sting"));
            box.setItem(26, sword);
            Chests.sync(level, c);
            check(depot.count(STONE) == 4 && depot.count(COBBLE) == 5, "player's changes not counted: "
                    + depot.view());
            check(box.getItem(26).has(DataComponents.CUSTOM_NAME), "the player's sword was moved");
            check(depot.count(mc("iron_sword")) == 0, "the player's sword was counted");
            // the depot changes (a worker used stone): the chest follows
            depot.take(STONE, 4);
            Chests.sync(level, c);
            check(box.countItem(Items.STONE) == 0 && box.countItem(Items.COBBLESTONE) == 5, "chest not rewritten");
            // broken: its goods drop in the world, so the depot loses them
            h.setBlock(9, 1, 9, Blocks.AIR);
            Chests.sync(level, c);
            check(depot.count(COBBLE) == 0, "broken chest still counted: " + depot.view());
        } finally {
            end(h, c);
        }
        h.succeed();
    }

    private static String describe(ServerLevel level, Colony c) {
        var b = Bodies.body(level, c, c.living().get(0).id());
        return b == null ? "none" : b.blockPosition().toShortString() + " hour "
                + com.porcupinestudios.ringrealms.sim.Schedules.hour(level.getDayTime());
    }

    /** A courier's body walks to the storehouse and the masonry's chest and carries the cobblestone over. */
    @GameTest(template = "field", batch = BodyTests.DAY, timeoutTicks = 2400)
    public static void courierBodyCarries(GameTestHelper h) {
        ground(h, 30);
        Colony c = colony(h);
        ServerLevel level = h.getLevel();
        Room m = masonry(h, c, 4, 4);
        staff(h, c, 64, "courier", "mason");
        // a storehouse chest by the Hall, with room to stand on every side
        h.setBlock(3, 1, 2, Blocks.CHEST);
        c.stock.add(COBBLE, 64);
        c.stock.add(COAL, 10);
        BodyTests.hour(level, 2);
        Bodies.sync(level, c);
        // no unwatched step: it would carry the goods by the numbers before the body gets there
        c.lastStep = level.getGameTime() + 1_000_000;
        h.succeedWhen(() -> {
            c.lastStep = level.getGameTime() + 1_000_000;
            c.living().get(0).job = RingRealms.id("courier");
            BodyTests.until(Logistics.stats(c).bodyStops >= 2 && Logistics.depot(c, m).count(COBBLE) > 0,
                    "stops " + Logistics.stats(c).bodyStops + ", masonry " + Logistics.depot(c, m).view()
                            + ", stores " + c.stock.view() + ", plans " + Logistics.plan(level, c).size()
                            + ", trips " + c.depots.trips.size() + ", body " + describe(level, c) + ", jobs "
                            + c.living().stream().map(p -> p.job + "/" + p.working()).toList());
            end(h, c);
        });
    }
}
