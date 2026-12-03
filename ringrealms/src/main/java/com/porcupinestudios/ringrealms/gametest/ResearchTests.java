package com.porcupinestudios.ringrealms.gametest;

import static com.porcupinestudios.ringrealms.gametest.ColonyTests.check;
import static com.porcupinestudios.ringrealms.gametest.ColonyTests.colony;
import static com.porcupinestudios.ringrealms.gametest.ColonyTests.end;
import static com.porcupinestudios.ringrealms.gametest.ColonyTests.ground;
import static com.porcupinestudios.ringrealms.gametest.ColonyTests.room;
import static com.porcupinestudios.ringrealms.gametest.ColonyTests.settle;

import com.porcupinestudios.ringrealms.RRContent;
import com.porcupinestudios.ringrealms.RingRealms;
import com.porcupinestudios.ringrealms.def.Defs;
import com.porcupinestudios.ringrealms.sim.ColonySim;
import com.porcupinestudios.ringrealms.sim.CreateCompat;
import com.porcupinestudios.ringrealms.sim.Machines;
import com.porcupinestudios.ringrealms.sim.Places;
import com.porcupinestudios.ringrealms.sim.Policies;
import com.porcupinestudios.ringrealms.sim.Prestige;
import com.porcupinestudios.ringrealms.sim.Research;
import com.porcupinestudios.ringrealms.state.Colony;
import com.porcupinestudios.ringrealms.state.MachinePost;
import com.porcupinestudios.ringrealms.world.MachinePostBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Phase 2's done-when (docs/plans/ring-realms.md): scholars in a library research unseen, paying paper and books,
 * and unlock a job the colony then fills; race research takes only its race's scholars; a fork closes its rival;
 * prestige and milestones gate projects; a machine post stops its machine without an operator and when worn out,
 * and runs again once manned and oiled; with Create loaded, the Create patch is on.
 */
@GameTestHolder(RingRealms.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ResearchTests {
    private static final long DAY = ColonySim.DAY;
    private static final ResourceLocation MAN = RingRealms.id("man");
    private static final ResourceLocation DWARF = RingRealms.id("dwarf");
    private static final ResourceLocation PAPER = ResourceLocation.withDefaultNamespace("paper");
    private static final ResourceLocation BOOK = ResourceLocation.withDefaultNamespace("book");
    private static final ResourceLocation BREAD = ResourceLocation.withDefaultNamespace("bread");
    private static final ResourceLocation MACHINIST = RingRealms.id("machinist");
    private static final ResourceLocation OIL = RingRealms.id("machine_oil");

    private ResearchTests() {}

    /** A library (lectern and two bookshelves), marked for the colony. */
    private static void library(GameTestHelper h, Colony c) {
        var msg = ColonyTests.choose(h.getLevel(), c, room(h, 4, 4, 10, 10, o -> {
            h.setBlock(o.getX() + 3, 1, o.getZ() + 5, Blocks.LECTERN);
            h.setBlock(o.getX() + 4, 1, o.getZ() + 5, Blocks.BOOKSHELF);
            h.setBlock(o.getX() + 5, 1, o.getZ() + 5, Blocks.BOOKSHELF);
        }), "room:ringrealms:library");
        check(c.rooms.size() == 1 && c.rooms.get(0).type().equals(RingRealms.id("library")),
                "library not marked: " + msg.getString());
    }

    private static BlockPos post(GameTestHelper h, Colony c) {
        BlockPos pos = h.absolutePos(new BlockPos(20, 1, 20));
        h.getLevel().setBlock(pos, RRContent.MACHINE_POST.get().defaultBlockState(), 3);
        Machines.add(c, pos);
        return pos;
    }

    private static boolean powered(GameTestHelper h, BlockPos pos) {
        return h.getLevel().getBlockState(pos).getValue(MachinePostBlock.POWERED);
    }

    private static long machinists(Colony c) {
        return c.living().stream().filter(p -> MACHINIST.equals(p.job)).count();
    }

    /**
     * Scholars research Woodworking then Machinery unseen, paying paper then books; Machinery unlocks the machine
     * operator, and the colony puts someone at its machine post.
     */
    @GameTest(template = "field", timeoutTicks = 200)
    public static void scholarsUnlockAJob(GameTestHelper h) {
        ground(h, 40);
        Colony c = colony(h);
        ServerLevel level = h.getLevel();
        try {
            long now = level.getGameTime();
            settle(c, MAN, 5, now, RandomSource.create(11));
            c.stock.add(BREAD, 300);
            c.stock.add(PAPER, 30);
            c.stock.add(BOOK, 20);
            library(h, c);
            // housed folk are content enough not to steal the paper and books this test counts (JusticeTests)
            ColonyTests.choose(level, c, ColonyTests.house(h, 24, 4, 5), ColonyTests.DORMITORY);
            post(h, c);
            check(Research.queue(level, c, RingRealms.id("woodworking")) == null, "woodworking not queued");
            check(Research.queue(level, c, RingRealms.id("machinery")) == null, "machinery not queued");
            ColonySim.advance(level, c, now + DAY);
            check(machinists(c) == 0, "a machine operator before the research");
            check(c.living().stream().anyMatch(p -> RingRealms.id("scholar").equals(p.job)), "no scholar");
            ColonySim.advance(level, c, now + 15 * DAY);
            check(c.research.done.contains(RingRealms.id("woodworking")), "woodworking not done: "
                    + c.research.progress);
            check(c.research.done.contains(RingRealms.id("machinery")), "machinery not done: " + c.research.progress);
            check(c.stock.count(PAPER) == 20, "woodworking (40 points) should cost 10 paper; paper left "
                    + c.stock.count(PAPER));
            check(c.stock.count(BOOK) == 14, "machinery (120 points) should cost 6 books; books left "
                    + c.stock.count(BOOK));
            check(machinists(c) == 1, "machine operators: " + machinists(c));
            check(c.research.queue.isEmpty(), "queue not emptied: " + c.research.queue);
        } finally {
            end(h, c);
        }
        h.succeed();
    }

    /** Dwarven research takes no points from men; once dwarves are the scholars it moves. */
    @GameTest(template = "field")
    public static void raceResearchTakesItsRace(GameTestHelper h) {
        ground(h, 40);
        Colony c = colony(h);
        ServerLevel level = h.getLevel();
        try {
            long now = level.getGameTime();
            settle(c, MAN, 2, now, RandomSource.create(12));
            c.stock.add(BREAD, 200);
            c.stock.add(BOOK, 20);
            library(h, c);
            ResourceLocation delving = RingRealms.id("deep_delving");
            check(Research.queue(level, c, delving) == null, "not queued");
            ColonySim.advance(level, c, now + 3 * DAY);
            check(c.research.progress.getOrDefault(delving, 0.0) == 0, "men worked dwarven research: "
                    + c.research.progress);
            c.colonists.clear();
            settle(c, DWARF, 2, now + 3 * DAY, RandomSource.create(13));
            ColonySim.advance(level, c, now + 4 * DAY);
            check(c.research.progress.getOrDefault(delving, 0.0) > 0, "dwarves made no progress");
        } finally {
            end(h, c);
        }
        h.succeed();
    }

    /** Taking Codified law closes Common custom: its policy stays locked while Codified law's opens. */
    @GameTest(template = "field")
    public static void forkClosesItsRival(GameTestHelper h) {
        Colony c = colony(h);
        ServerLevel level = h.getLevel();
        try {
            ResourceLocation law = RingRealms.id("codified_law");
            ResourceLocation custom = RingRealms.id("common_custom");
            check(Policies.toggle(c, RingRealms.id("council")) != null, "council allowed before the research");
            Research.finish(level, c, RingRealms.id("letters"), Defs.RESEARCH.entries().get(RingRealms.id("letters")));
            Research.finish(level, c, law, Defs.RESEARCH.entries().get(law));
            check(Research.status(level, c, custom).state() == Research.State.CLOSED, "rival not closed");
            check(Research.queue(level, c, custom) != null, "a closed project was queued");
            check(Policies.toggle(c, RingRealms.id("commune")) != null, "the closed path's policy was allowed");
            String why = Policies.toggle(c, RingRealms.id("council"));
            check(why == null, "council refused after the research: " + why);
        } finally {
            end(h, c);
        }
        h.succeed();
    }

    /** Royal charter waits for 50 prestige; Town planning waits for 15 people. */
    @GameTest(template = "field")
    public static void prestigeAndMilestonesGate(GameTestHelper h) {
        Colony c = colony(h);
        ServerLevel level = h.getLevel();
        try {
            long now = level.getGameTime();
            ResourceLocation charter = RingRealms.id("royal_charter");
            ResourceLocation planning = RingRealms.id("town_planning");
            Research.finish(level, c, RingRealms.id("letters"), Defs.RESEARCH.entries().get(RingRealms.id("letters")));
            check(Research.queue(level, c, charter) == null, "charter not queued");
            Research.Status s = Research.status(level, c, charter);
            check(s.state() == Research.State.BLOCKED && s.reason().contains("prestige"), "charter: " + s);
            Prestige.get(level.getServer()).add(c.charter.owner(), 50);
            check(Research.status(level, c, charter).state() == Research.State.QUEUED, "charter still blocked");
            settle(c, MAN, 3, now, RandomSource.create(14));
            check(Research.status(level, c, planning).state() == Research.State.BLOCKED, "planning open at 3 people");
            settle(c, MAN, 12, now, RandomSource.create(15));
            check(Research.status(level, c, planning).state() == Research.State.AVAILABLE,
                    "planning: " + Research.status(level, c, planning));
        } finally {
            end(h, c);
        }
        h.succeed();
    }

    /**
     * A machine post keeps its machine stopped (powered) with no operator; once Machinery is done an operator is
     * posted and it runs; it stops when worn out with no oil, and runs again after a mechanic oils it.
     */
    @GameTest(template = "field")
    public static void machinePostNeedsOperatorAndOil(GameTestHelper h) {
        ground(h, 40);
        Colony c = colony(h);
        ServerLevel level = h.getLevel();
        try {
            long now = level.getGameTime();
            long period = Defs.settings().sim().periodTicks();
            settle(c, MAN, 3, now, RandomSource.create(16));
            c.stock.add(BREAD, 300);
            BlockPos pos = post(h, c);
            ColonySim.advance(level, c, now + period);
            check(powered(h, pos), "machine runs with no operator");
            Research.finish(level, c, RingRealms.id("woodworking"),
                    Defs.RESEARCH.entries().get(RingRealms.id("woodworking")));
            Research.finish(level, c, RingRealms.id("machinery"),
                    Defs.RESEARCH.entries().get(RingRealms.id("machinery")));
            long t = now + 3 * period;
            ColonySim.advance(level, c, t);
            check(machinists(c) == 1, "operators: " + machinists(c));
            check(!powered(h, pos), "machine stopped with an operator");
            MachinePost m = c.machines.get(0);
            t += 6 * DAY;
            ColonySim.advance(level, c, t);
            check(m.wear >= Defs.settings().machines().maxWear(), "wear " + m.wear);
            check(powered(h, pos), "worn-out machine still runs");
            c.stock.add(OIL, 10);
            t += DAY / 2;
            ColonySim.advance(level, c, t);
            check(m.wear < Defs.settings().machines().maxWear(), "not oiled: wear " + m.wear);
            check(!powered(h, pos), "oiled machine still stopped");
            check(c.stock.count(OIL) < 10, "no oil used");
        } finally {
            end(h, c);
        }
        h.succeed();
    }

    /**
     * With Create loaded, the patch is on: the assembly-line precision mechanism recipe is gone and the tinker's job
     * (with its research) is loaded. Without Create, neither the job nor the research exists.
     */
    @GameTest(template = "field")
    public static void createPatch(GameTestHelper h) {
        boolean create = ModList.get().isLoaded(CreateCompat.CREATE);
        boolean tinker = Defs.JOBS.entries().containsKey(RingRealms.id("tinker"));
        boolean research = Defs.RESEARCH.entries().containsKey(RingRealms.id("precision_work"));
        check(tinker == create && research == create, "create " + create + ", tinker " + tinker + ", research "
                + research);
        if (create) {
            var recipe = h.getLevel().getRecipeManager().byKey(
                    ResourceLocation.fromNamespaceAndPath("create", "sequenced_assembly/precision_mechanism"));
            check(recipe.isEmpty(), "Create's precision mechanism recipe is still there");
        }
        h.succeed();
    }
}
