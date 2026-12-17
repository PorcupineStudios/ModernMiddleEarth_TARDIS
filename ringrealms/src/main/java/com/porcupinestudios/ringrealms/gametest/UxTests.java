package com.porcupinestudios.ringrealms.gametest;

import static com.porcupinestudios.ringrealms.gametest.ColonyTests.HOUSE;
import static com.porcupinestudios.ringrealms.gametest.ColonyTests.check;
import static com.porcupinestudios.ringrealms.gametest.ColonyTests.choose;
import static com.porcupinestudios.ringrealms.gametest.ColonyTests.colony;
import static com.porcupinestudios.ringrealms.gametest.ColonyTests.end;
import static com.porcupinestudios.ringrealms.gametest.ColonyTests.ground;
import static com.porcupinestudios.ringrealms.gametest.ColonyTests.house;
import static com.porcupinestudios.ringrealms.gametest.ColonyTests.settle;

import com.porcupinestudios.ringrealms.RingRealms;
import com.porcupinestudios.ringrealms.def.Defs;
import com.porcupinestudios.ringrealms.net.ColonyView;
import com.porcupinestudios.ringrealms.net.Views;
import com.porcupinestudios.ringrealms.sim.BuildingTypes;
import com.porcupinestudios.ringrealms.sim.Places;
import com.porcupinestudios.ringrealms.sim.Planning;
import com.porcupinestudios.ringrealms.state.Colony;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Buildings without a wiki (plan {@code docs/plans/ring-realms-ux.md}, slices 2, 3 and 5): every unmet requirement says
 * how to meet it and a gap is found where it is; a plaque planned as a type registers itself the moment its building
 * meets it; the colony screen lists every building, broken first; the first-steps list ticks itself off.
 */
@GameTestHolder(RingRealms.MOD_ID)
@PrefixGameTestTemplate(false)
public final class UxTests {
    private UxTests() {}

    private static BuildingTypes.Choice measure(ServerLevel level, Colony c, BlockPos plaque) {
        return BuildingTypes.choice(c, HOUSE, Places.scanRoom(level, plaque), null).orElseThrow();
    }

    private static String xyz(BlockPos p) {
        return p.getX() + " " + p.getY() + " " + p.getZ();
    }

    /** A gap in a wall and a hole in the roof are found where they are; too few beds says how many to add. */
    @GameTest(template = "field")
    public static void fixLinesSayHowToMend(GameTestHelper h) {
        ground(h, 40);
        Colony c = colony(h);
        ServerLevel level = h.getLevel();
        try {
            BlockPos plaque = house(h, 4, 4, 2);
            check(measure(level, c, plaque).fits(), "the test house doesn't fit: " + measure(level, c, plaque).missing());
            // a missing block in the west wall
            BlockPos wall = new BlockPos(4, 2, 7);
            h.setBlock(wall, Blocks.AIR);
            BuildingTypes.Req closed = measure(level, c, plaque).reqs().get(0);
            check(!closed.ok(), "a house with a hole in its wall is closed");
            check(closed.at().map(h.absolutePos(wall)::equals).orElse(false), "the gap was found at "
                    + closed.at().map(BlockPos::toShortString).orElse("nowhere") + ", not the hole at "
                    + h.absolutePos(wall).toShortString() + " (" + closed.text().getString() + ")");
            check(closed.fix().getString().contains(xyz(h.absolutePos(wall))), "the fix doesn't say where: "
                    + closed.fix().getString());
            h.setBlock(wall, Blocks.OAK_PLANKS);
            // a hole in the roof
            BlockPos roof = new BlockPos(5, 4, 6);
            h.setBlock(roof, Blocks.AIR);
            closed = measure(level, c, plaque).reqs().get(0);
            check(!closed.ok() && closed.at().map(h.absolutePos(roof)::equals).orElse(false),
                    "the roof hole was found at " + closed.at().map(BlockPos::toShortString).orElse("nowhere")
                            + ", not " + h.absolutePos(roof).toShortString());
            h.setBlock(roof, Blocks.OAK_PLANKS);
            check(measure(level, c, plaque).fits(), "the mended house doesn't fit");
            // no beds: how many to add
            BlockPos bare = house(h, 20, 4, 0);
            BuildingTypes.Choice none = measure(level, c, bare);
            check(!none.fits(), "a house with no beds fits");
            for (BuildingTypes.Req r : none.reqs()) {
                check(r.ok() || !r.fix().getString().isEmpty(), "no fix for " + r.text().getString());
            }
            check(none.reqs().stream().anyMatch(r -> !r.ok() && r.fix().getString().contains("1 more bed")),
                    "the beds line doesn't say to place 1 more: " + none.reqs().stream()
                            .map(r -> r.fix().getString()).toList());
        } finally {
            end(h, c);
        }
        h.succeed();
    }

    /**
     * A plaque hung as a planned House in an unfinished one waits, listed as planned on the colony screen; mending the
     * wall registers it by itself.
     */
    @GameTest(template = "field", timeoutTicks = 400)
    public static void plannedPlaqueRegistersItself(GameTestHelper h) {
        ground(h, 40);
        Colony c = colony(h);
        ServerLevel level = h.getLevel();
        int wait = Defs.settings().buildings().remeasureTicks();
        BlockPos plaque = house(h, 4, 4, 2);
        BlockPos wall = new BlockPos(4, 2, 7);
        h.setBlock(wall, Blocks.AIR);
        String said = Planning.hang(level, c, plaque, HOUSE).getString();
        check(Places.placeId(c, plaque).isEmpty(), "an unfinished house was registered: " + said);
        check(HOUSE.equals(c.planned.get(plaque)), "the plaque isn't kept as planned: " + said);
        List<ColonyView.BuildingRow> rows = Views.buildings(level, c);
        check(rows.size() == 1 && rows.get(0).state().equals("planned") && !rows.get(0).detail().isEmpty(),
                "the colony screen doesn't list the planned house with what it needs: " + rows);
        h.setBlock(wall, Blocks.OAK_PLANKS);
        h.runAfterDelay(wait + 5, () -> {
            try {
                check(Places.placeId(c, plaque).isPresent(), "the mended house didn't register itself");
                check(c.planned.isEmpty(), "still planned after registering");
                List<ColonyView.BuildingRow> after = Views.buildings(level, c);
                check(after.size() == 1 && after.get(0).state().equals("ok"), "the house isn't listed in use: "
                        + after);
                // breaking its wall puts it first on the list, out of use, saying why
                BlockPos other = house(h, 20, 4, 2);
                choose(level, c, other, HOUSE);
                h.setBlock(wall, Blocks.AIR);
                Places.recheck(level, c);
                List<ColonyView.BuildingRow> broken = Views.buildings(level, c);
                check(broken.size() == 2 && broken.get(0).state().equals("broken")
                        && broken.get(0).plaque() == plaque.asLong() && !broken.get(0).detail().isEmpty(),
                        "the broken house isn't first with its problem: " + broken);
            } finally {
                end(h, c);
            }
            h.succeed();
        });
    }

    /** The first-steps list ticks itself off as the colony gets a home, then a bed for everyone. */
    @GameTest(template = "field")
    public static void firstStepsTickThemselves(GameTestHelper h) {
        ground(h, 40);
        Colony c = colony(h);
        ServerLevel level = h.getLevel();
        try {
            List<ColonyView.Step> steps = Views.steps(level, c);
            check(steps.size() >= 5, "first steps not loaded: " + steps);
            check(steps.stream().noneMatch(ColonyView.Step::done), "a bare colony has steps done: " + steps);
            check(steps.stream().allMatch(s -> !s.hint().isEmpty()), "a step has no hint");
            settle(c, RingRealms.id("man"), 3, level.getGameTime(), RandomSource.create(5));
            choose(level, c, house(h, 4, 4, 2), HOUSE);
            steps = Views.steps(level, c);
            check(steps.get(0).done(), "a home doesn't tick the first step: " + steps.get(0));
            check(!steps.get(1).done(), "two beds for three people tick 'a bed for everyone'");
            choose(level, c, house(h, 20, 4, 2), HOUSE);
            check(Views.steps(level, c).get(1).done(), "four beds for three don't tick 'a bed for everyone'");
        } finally {
            end(h, c);
        }
        h.succeed();
    }
}
