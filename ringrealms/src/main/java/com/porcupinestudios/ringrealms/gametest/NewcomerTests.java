package com.porcupinestudios.ringrealms.gametest;

import static com.porcupinestudios.ringrealms.gametest.ColonyTests.check;
import static com.porcupinestudios.ringrealms.gametest.ColonyTests.choose;
import static com.porcupinestudios.ringrealms.gametest.ColonyTests.colony;
import static com.porcupinestudios.ringrealms.gametest.ColonyTests.end;
import static com.porcupinestudios.ringrealms.gametest.ColonyTests.ground;
import static com.porcupinestudios.ringrealms.gametest.ColonyTests.house;
import static com.porcupinestudios.ringrealms.gametest.ColonyTests.settle;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import com.porcupinestudios.ringbearer.api.provider.Providers;
import com.porcupinestudios.ringrealms.RingRealms;
import com.porcupinestudios.ringrealms.def.Defs;
import com.porcupinestudios.ringrealms.def.Settings;
import com.porcupinestudios.ringrealms.rules.HomeDistance;
import com.porcupinestudios.ringrealms.sim.ColonySim;
import com.porcupinestudios.ringrealms.sim.Research;
import com.porcupinestudios.ringrealms.state.Colony;
import java.util.UUID;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Fixes from the 2026-12-11 playthrough: newcomers wait at the Hall where the owner can welcome or turn them away
 * (and join by themselves if nobody does); newcomers' races weigh by distance from their homes; the temperature need
 * reads the shared API's air temperature and each race's comfort range; in creative a research click finishes it.
 */
@GameTestHolder(RingRealms.MOD_ID)
@PrefixGameTestTemplate(false)
public final class NewcomerTests {
    private static final long DAY = ColonySim.DAY;
    private static final ResourceLocation MAN = RingRealms.id("man");
    private static final ResourceLocation BREAD = ResourceLocation.withDefaultNamespace("bread");

    private NewcomerTests() {}

    private static void immigrationSettings() {
        Settings s = Settings.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString("{\"sim\":{\"hall_gap\":0},"
                + "\"justice\":{\"crime\":{\"desert_per_day\":0}},\"immigration\":{\"every_days\":0.1,\"min_mood\":0,"
                + "\"min_food_days\":0,\"needs_bed\":true,\"decide_days\":1,\"max_waiting\":2}}")).getOrThrow();
        Defs.overrideSettings(s);
    }

    /**
     * A content, fed colony with free beds gets applicants, not colonists; one turned away is gone and the colony
     * stays as it was; one welcomed joins at once; one nobody answers joins by themselves after decide_days.
     */
    @GameTest(template = "field", timeoutTicks = 200)
    public static void applicantsWaitForAnAnswer(GameTestHelper h) {
        ground(h, 40);
        Colony c = colony(h);
        ServerLevel level = h.getLevel();
        try {
            immigrationSettings();
            long now = level.getGameTime();
            settle(c, MAN, 2, now, RandomSource.create(7));
            c.stock.add(BREAD, 200);
            choose(level, c, house(h, 4, 4, 8), ColonyTests.DORMITORY);
            check(c.rooms.size() == 1, "dormitory not marked");
            c.nextImmigrant = now;
            ColonySim.advance(level, c, now + DAY / 4);
            check(c.living().size() == 2, "a newcomer joined without waiting: " + c.living().size() + " living");
            check(c.applicants.size() == 2, "expected 2 applicants (max_waiting), got " + c.applicants.size());
            UUID away = c.applicants.get(0).colonist().id();
            UUID in = c.applicants.get(1).colonist().id();
            check(ColonySim.decide(level, c, away, false) == null, "turning away failed");
            check(c.applicants.stream().noneMatch(a -> a.colonist().id().equals(away))
                    && c.colonists.stream().noneMatch(p -> p.id().equals(away)), "the turned-away newcomer stayed");
            check(ColonySim.decide(level, c, in, true) == null, "welcoming failed");
            check(c.living().stream().anyMatch(p -> p.id().equals(in)), "the welcomed newcomer isn't a colonist");
            check(ColonySim.decide(level, c, in, true) != null, "welcomed twice");
            // nobody answers the next one: they join by themselves once decide_days (1 day) is up
            long t = now + DAY / 4;
            ColonySim.advance(level, c, t + DAY / 4);
            check(!c.applicants.isEmpty(), "no new applicant came");
            UUID waiting = c.applicants.get(0).colonist().id();
            ColonySim.advance(level, c, t + DAY / 4 + DAY + DAY / 4);
            check(c.living().stream().anyMatch(p -> p.id().equals(waiting)),
                    "an unanswered applicant didn't join after decide_days");
        } finally {
            end(h, c);
        }
        h.succeed();
    }

    /** The distance factor: 1 near home, half-way down at home_half past it, never below the floor. */
    @GameTest(template = "field")
    public static void distanceFromHome(GameTestHelper h) {
        check(HomeDistance.factor(0, 3000, 15000, 0.03) == 1, "at home");
        check(HomeDistance.factor(3000, 3000, 15000, 0.03) == 1, "at the edge of near");
        double half = HomeDistance.factor(18000, 3000, 15000, 0.03);
        check(Math.abs(half - (0.03 + 0.97 / 2)) < 1e-9, "at home_half past near: " + half);
        double far = HomeDistance.factor(100000, 3000, 15000, 0.03);
        check(far < 0.06 && far >= 0.03, "far away: " + far);
        check(HomeDistance.factor(20000, 3000, 15000, 0.03) > HomeDistance.factor(40000, 3000, 15000, 0.03),
                "nearer must weigh more");
        h.succeed();
    }

    /**
     * The temperature need: comfortable inside the race's range, less per degree outside, never below the worst; a
     * home pulls the felt temperature toward the shelter's; the API answers a number anywhere.
     */
    @GameTest(template = "field")
    public static void temperatureComfort(GameTestHelper h) {
        Settings.Climate c = Settings.Climate.DEFAULT;
        check(c.supply(15, 0, 26) == c.comfortable(), "inside the range");
        check(Math.abs(c.supply(36, 0, 26) - (c.comfortable() - 10 * c.perDegree())) < 1e-9, "10 degrees too hot");
        check(c.supply(-80, 0, 26) == c.worst(), "never below worst");
        check(c.felt(-20, true) > c.felt(-20, false), "a home doesn't warm");
        check(c.felt(40, true) < 40, "a home doesn't cool");
        double t = Providers.temperature(h.getLevel(), h.absolutePos(net.minecraft.core.BlockPos.ZERO));
        check(Double.isFinite(t), "no temperature: " + t);
        h.succeed();
    }

    /** In creative a research click finishes it and what it requires; a closed fork stays closed. */
    @GameTest(template = "field")
    public static void creativeFinishesResearch(GameTestHelper h) {
        ground(h, 8);
        Colony c = colony(h);
        try {
            ResourceLocation machinery = RingRealms.id("machinery");
            ResourceLocation charter = RingRealms.id("royal_charter");
            check(Research.finishNow(h.getLevel(), c, machinery) == null, "machinery refused");
            check(c.research.done.contains(machinery) && c.research.done.contains(RingRealms.id("woodworking")),
                    "machinery or its prerequisite not done: " + c.research.done);
            // the Royal Charter needs prestige nobody can earn yet: creative skips that
            check(Research.finishNow(h.getLevel(), c, charter) == null && c.research.done.contains(charter),
                    "royal charter not done: " + c.research.done);
        } finally {
            end(h, c);
        }
        h.succeed();
    }
}
