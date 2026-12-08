package com.porcupinestudios.ringrealms.gametest;

import static com.porcupinestudios.ringrealms.gametest.ColonyTests.HOUSE;
import static com.porcupinestudios.ringrealms.gametest.ColonyTests.check;
import static com.porcupinestudios.ringrealms.gametest.ColonyTests.choose;
import static com.porcupinestudios.ringrealms.gametest.ColonyTests.colony;
import static com.porcupinestudios.ringrealms.gametest.ColonyTests.end;
import static com.porcupinestudios.ringrealms.gametest.ColonyTests.ground;
import static com.porcupinestudios.ringrealms.gametest.ColonyTests.house;

import com.porcupinestudios.ringrealms.RingRealms;
import com.porcupinestudios.ringrealms.def.Defs;
import com.porcupinestudios.ringrealms.net.PlaqueLabels;
import com.porcupinestudios.ringrealms.sim.ColonyAccess;
import com.porcupinestudios.ringrealms.sim.Places;
import com.porcupinestudios.ringrealms.sim.Remeasure;
import com.porcupinestudios.ringrealms.state.Colony;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Reaching screens and buildings without a wiki (plan {@code docs/plans/ring-realms-ux.md}, slice 1): the colony
 * screen opens from anywhere in the colony or for its owner from afar, buildings measure themselves when a block in
 * or around them changes, and plaque labels carry the building's state.
 */
@GameTestHolder(RingRealms.MOD_ID)
@PrefixGameTestTemplate(false)
public final class AccessTests {
    private AccessTests() {}

    /** The Ledger and the key show the colony you stand in; away from any colony, only your own. */
    @GameTest(template = "field")
    public static void ledgerFindsTheColony(GameTestHelper h) {
        UUID owner = UUID.randomUUID();
        Colony c = colony(h, owner);
        ServerLevel level = h.getLevel();
        try {
            BlockPos inside = h.absolutePos(new BlockPos(5, 1, 5));
            BlockPos far = inside.offset(Defs.settings().sim().colonyRadius() * 4, 0, 0);
            var server = level.getServer();
            check(ColonyAccess.which(server, level.dimension(), inside, UUID.randomUUID())
                    .map(x -> x.id().equals(c.id())).orElse(false), "a visitor in the colony doesn't see it");
            check(ColonyAccess.which(server, level.dimension(), far, owner)
                    .map(x -> x.id().equals(c.id())).orElse(false), "the owner can't open their colony from afar");
            check(ColonyAccess.which(server, level.dimension(), far, UUID.randomUUID()).isEmpty(),
                    "a stranger far away opened someone's colony");
        } finally {
            end(h, c);
        }
        h.succeed();
    }

    /**
     * Breaking a house's wall puts it out of use by itself, with the problem on its label; mending the wall brings it
     * back, with nobody pressing Measure.
     */
    @GameTest(template = "field", timeoutTicks = 400)
    public static void buildingsMeasureThemselves(GameTestHelper h) {
        ground(h, 40);
        Colony c = colony(h);
        ServerLevel level = h.getLevel();
        int wait = Defs.settings().buildings().remeasureTicks();
        BlockPos plaque = house(h, 4, 4, 2);
        choose(level, c, plaque, HOUSE);
        int id = Places.placeId(c, plaque).orElseThrow();
        check(c.control(id).problem.isEmpty(), "a new house has a problem: " + c.control(id).problem);
        BlockPos wall = new BlockPos(4, 2, 7);
        check(level.getBlockState(h.absolutePos(wall)).is(Blocks.OAK_PLANKS), "no wall where the test expects it");
        h.setBlock(wall, Blocks.AIR);
        check(Remeasure.pending(c, id), "breaking the wall didn't have the house measured");
        h.runAfterDelay(wait + 5, () -> {
            try {
                check(!c.control(id).problem.isEmpty(), "the broken house wasn't measured again");
                check(PlaqueLabels.of(c).stream().anyMatch(l -> l.pos().equals(plaque) && !l.problem().isEmpty()),
                        "the label doesn't show the problem");
                h.setBlock(wall, Blocks.OAK_PLANKS);
            } catch (AssertionError e) {
                end(h, c);
                throw e;
            }
        });
        h.runAfterDelay(2L * wait + 15, () -> {
            try {
                check(c.control(id).problem.isEmpty(), "the mended house still has a problem: "
                        + c.control(id).problem);
                check(PlaqueLabels.of(c).stream().anyMatch(l -> l.pos().equals(plaque) && l.problem().isEmpty()
                        && l.line().startsWith("House")), "the label isn't the mended house's");
            } finally {
                end(h, c);
            }
            h.succeed();
        });
    }
}
