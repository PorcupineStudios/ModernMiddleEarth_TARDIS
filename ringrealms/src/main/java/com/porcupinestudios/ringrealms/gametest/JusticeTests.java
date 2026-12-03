package com.porcupinestudios.ringrealms.gametest;

import static com.porcupinestudios.ringrealms.gametest.ColonyTests.bed;
import static com.porcupinestudios.ringrealms.gametest.ColonyTests.check;
import static com.porcupinestudios.ringrealms.gametest.ColonyTests.colony;
import static com.porcupinestudios.ringrealms.gametest.ColonyTests.end;
import static com.porcupinestudios.ringrealms.gametest.ColonyTests.ground;
import static com.porcupinestudios.ringrealms.gametest.ColonyTests.house;
import static com.porcupinestudios.ringrealms.gametest.ColonyTests.room;
import static com.porcupinestudios.ringrealms.gametest.ColonyTests.settle;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import com.porcupinestudios.ringrealms.RingRealms;
import com.porcupinestudios.ringrealms.def.Defs;
import com.porcupinestudios.ringrealms.def.Settings;
import com.porcupinestudios.ringrealms.sim.Assign;
import com.porcupinestudios.ringrealms.sim.ColonySim;
import com.porcupinestudios.ringrealms.sim.Places;
import com.porcupinestudios.ringrealms.sim.Society;
import com.porcupinestudios.ringrealms.state.Case;
import com.porcupinestudios.ringrealms.state.Colonist;
import com.porcupinestudios.ringrealms.state.Colony;
import com.porcupinestudios.ringrealms.state.Memory;
import java.util.List;
import java.util.Map;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Phase 3's done-when: prejudice, morality, crime and justice. */
@GameTestHolder(RingRealms.MOD_ID)
@PrefixGameTestTemplate(false)
public final class JusticeTests {
    private static final long DAY = ColonySim.DAY;
    private static final ResourceLocation MAN = RingRealms.id("man");
    private static final ResourceLocation ELF = RingRealms.id("elf");
    private static final ResourceLocation ORC = RingRealms.id("orc");
    private static final ResourceLocation DWARF = RingRealms.id("dwarf");
    private static final ResourceLocation GUARD = RingRealms.id("guard");
    private static final ResourceLocation HANDLER = RingRealms.id("slave_handler");
    private static final ResourceLocation JUDGE = RingRealms.id("judge");
    private static final ResourceLocation BREAD = ResourceLocation.withDefaultNamespace("bread");

    private JusticeTests() {}

    /** One colonist of a race with no traits (traits are rolled; tests want plain people). */
    private static Colonist one(Colony c, ResourceLocation race, long now, RandomSource random) {
        settle(c, race, 1, now, random);
        Colonist p = c.colonists.get(c.colonists.size() - 1);
        p.traits.clear();
        return p;
    }

    private static boolean remembers(Colonist c, String thought) {
        ResourceLocation id = RingRealms.id(thought);
        for (Memory m : c.memories) {
            if (m.thought().equals(id)) {
                return true;
            }
        }
        return false;
    }

    private static Settings settings(String json) {
        return Settings.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(json)).getOrThrow();
    }

    /** An Elf and an Orc sharing a house hate it and quarrel; the lasting hatred outlives acclimation. */
    @GameTest(template = "field", timeoutTicks = 200)
    public static void prejudiceAndQuarrels(GameTestHelper h) {
        ground(h, 40);
        Colony c = colony(h);
        ServerLevel level = h.getLevel();
        try {
            long now = level.getGameTime();
            RandomSource random = RandomSource.create(3);
            Colonist elf = one(c, ELF, now, random);
            Colonist orc = one(c, ORC, now, random);
            Colonist dwarf = one(c, DWARF, now, random);
            ColonyTests.choose(level, c, house(h, 4, 4, 2), ColonyTests.HOUSE);
            Assign.homes(c);
            check(elf.home >= 0 && elf.home == orc.home, "elf and orc not housed together");
            Settings s = Defs.settings();
            check(Society.thoughts(c, elf, s).contains(RingRealms.id("lives_with_hated")), "the elf doesn't mind");
            check(Society.thoughts(c, orc, s).contains(RingRealms.id("lives_with_hated")), "the orc doesn't mind");
            // a dwarf's grudge against elves fades with acclimation; the elf's hatred of orcs lasts
            check(Society.hates(dwarf, elf, s), "a new dwarf doesn't mind elves");
            elf.acclimation = 1;
            dwarf.acclimation = 1;
            check(!Society.hates(dwarf, elf, s), "an acclimated dwarf still hates elves");
            check(Society.hates(elf, orc, s), "an acclimated elf stopped hating orcs");
            // living together they quarrel
            c.stock.add(BREAD, 100);
            for (int d = 1; d <= 10 && !(remembers(elf, "quarrel") || remembers(orc, "quarrel")); d++) {
                Society.step(level, c, now + d * DAY, 1, s, random);
            }
            check(remembers(elf, "quarrel") || remembers(orc, "quarrel") || !elf.alive || !orc.alive,
                    "no quarrel in ten days");
        } finally {
            end(h, c);
        }
        h.succeed();
    }

    /** Morality drifts back to the race's natural morality, and a policy pushes it. */
    @GameTest(template = "field")
    public static void moralityDrifts(GameTestHelper h) {
        ground(h, 8);
        Colony c = colony(h);
        ServerLevel level = h.getLevel();
        try {
            long now = level.getGameTime();
            RandomSource random = RandomSource.create(4);
            Colonist man = one(c, MAN, now, random);
            man.morality = 1;
            Settings s = Defs.settings();
            for (int d = 1; d <= 60; d++) {
                Society.step(level, c, now + d * DAY, 1, s, random);
            }
            double natural = Defs.race(MAN).orElseThrow().extra().morality();
            check(Math.abs(man.morality - natural) < 0.1, "morality " + man.morality + " not back to " + natural);
            double before = man.morality;
            c.policies.add(RingRealms.id("slavery"));
            for (int d = 61; d <= 120; d++) {
                Society.step(level, c, now + d * DAY, 1, s, random);
            }
            check(man.morality < before - 0.03, "slavery didn't push morality: " + before + " -> " + man.morality);
        } finally {
            end(h, c);
        }
        h.succeed();
    }

    /** Guards catch a thief; a magistrate jails them off work for the sentence; the loot comes back. */
    @GameTest(template = "field", timeoutTicks = 200)
    public static void guardsCatchAThief(GameTestHelper h) {
        ground(h, 40);
        Colony c = colony(h);
        ServerLevel level = h.getLevel();
        try {
            long now = level.getGameTime();
            RandomSource random = RandomSource.create(5);
            Colonist thief = one(c, MAN, now, random);
            for (int i = 0; i < 3; i++) {
                Colonist g = one(c, MAN, now, random);
                g.job = GUARD;
            }
            // a cell: a bed behind iron bars
            ColonyTests.choose(level, c, room(h, 4, 4, 8, 9, o -> {
                bed(h, o.getX() + 2, o.getZ() + 2);
                h.setBlock(o.getX() + 3, 1, o.getZ() + 2, Blocks.IRON_BARS);
            }), "room:ringrealms:cell");
            check(c.rooms.size() == 1 && c.rooms.get(0).type().equals(RingRealms.id("cell")),
                    "cell not registered: " + c.rooms);
            check(Society.freeCells(c, Defs.settings()) == 1, "free cells " + Society.freeCells(c, Defs.settings()));
            c.policies.add(RingRealms.id("magistrate"));
            Settings s = Defs.settings();
            c.stock.add(BREAD, 64);
            for (int i = 0; i < 40 && c.justice.open().isEmpty(); i++) {
                Society.steal(level, c, thief, now, s, random);
            }
            check(!c.justice.open().isEmpty(), "forty thefts and nobody saw");
            Case k = c.justice.open().get(0);
            check(k.accused.equals(thief.id()) && k.isTrue(), "wrong case: " + k.crime);
            Society.step(level, c, now + 1, 0.001, s, random);
            check(k.status.equals(Case.GUILTY) && k.punishment.equals("prison"), "verdict " + k.status + " "
                    + k.punishment);
            check(thief.is(Colonist.PRISONER) && !thief.working(), "the thief is not in prison");
            check(thief.loot.isEmpty() && c.stock.count(BREAD) == 64, "the loot didn't come back: " + c.stock.count(BREAD));
            Assign.jobs(c);
            check(thief.job == null, "a prisoner kept a job");
            long out = thief.statusUntil;
            Society.step(level, c, out + 1, 0.001, s, random);
            check(thief.is(Colonist.FREE), "the sentence didn't end");
        } finally {
            end(h, c);
        }
        h.succeed();
    }

    /** An honest, skilled judge convicts the guilty; a corrupt one takes the bribe and acquits. */
    @GameTest(template = "field")
    public static void honestAndCorruptJudges(GameTestHelper h) {
        ground(h, 8);
        Colony c = colony(h);
        ServerLevel level = h.getLevel();
        try {
            long now = level.getGameTime();
            RandomSource random = RandomSource.create(6);
            Colonist thief = one(c, MAN, now, random);
            Colonist honest = one(c, ELF, now, random);
            honest.job = JUDGE;
            honest.morality = 0.8;
            honest.skills.put("law", 20.0);
            Colonist crook = one(c, ORC, now, random);
            crook.job = JUDGE;
            crook.morality = -1;
            crook.skills.put("law", 20.0);
            Settings s = settings("{\"justice\":{\"crime\":{\"corruption\":10}}}");
            int convicted = 0;
            int bought = 0;
            for (int i = 0; i < 20; i++) {
                Case k = Society.open(level, c, Society.THEFT, thief, thief, null, "guard", null, Map.of(), now);
                if (Society.court(k, honest, s, random)) {
                    convicted++;
                }
                if (!Society.court(k, crook, s, random)) {
                    bought++;
                }
            }
            check(convicted >= 18, "the honest judge convicted " + convicted + " of 20");
            check(bought == 20, "the corrupt judge acquitted " + bought + " of 20");
        } finally {
            end(h, c);
        }
        h.succeed();
    }

    /** Slaves keep off free-only jobs and escape without handlers, but not with enough of them. */
    @GameTest(template = "field")
    public static void slavesAndHandlers(GameTestHelper h) {
        ground(h, 8);
        Colony c = colony(h);
        ServerLevel level = h.getLevel();
        try {
            long now = level.getGameTime();
            RandomSource random = RandomSource.create(7);
            Settings s = Defs.settings();
            List<Colonist> slaves = new java.util.ArrayList<>();
            for (int i = 0; i < 4; i++) {
                Colonist p = one(c, MAN, now, random);
                p.status = Colonist.SLAVE;
                slaves.add(p);
            }
            Assign.jobs(c);
            for (Colonist p : slaves) {
                var job = p.job == null ? null : Defs.JOBS.entries().get(p.job);
                check(job == null || !job.freeOnly(), p.name() + " the slave got a free-only job: " + p.job);
            }
            // a handler watches four slaves: none escape
            Colonist handler = one(c, MAN, now, random);
            handler.job = HANDLER;
            for (int d = 1; d <= 10; d++) {
                Society.step(level, c, now + d * DAY, 1, s, random);
            }
            check(slaves.stream().allMatch(p -> p.alive), "a slave escaped a full watch");
            // no handler: they run
            handler.job = null;
            for (int d = 11; d <= 30; d++) {
                Society.step(level, c, now + d * DAY, 1, s, random);
            }
            check(slaves.stream().anyMatch(p -> !p.alive && p.cause.equals("escaped")), "no slave escaped unwatched");
        } finally {
            end(h, c);
        }
        h.succeed();
    }

    /** The miserable desert unless a guard stops them at the gate, which opens a case. */
    @GameTest(template = "field")
    public static void desertersAndTheGate(GameTestHelper h) {
        ground(h, 8);
        Colony c = colony(h);
        ServerLevel level = h.getLevel();
        try {
            long now = level.getGameTime();
            RandomSource random = RandomSource.create(9);
            Settings s = settings("{\"justice\":{\"crime\":{\"desert_per_day\":50,\"guard_catch\":1}}}");
            Colonist runner = one(c, MAN, now, random);
            runner.mood = 0;
            Society.step(level, c, now + DAY, 1, s, random);
            check(!runner.alive && "deserted".equals(runner.cause), "nobody deserted: " + runner.cause);
            Colonist caught = one(c, MAN, now, random);
            caught.mood = 0;
            Colonist guard = one(c, MAN, now, random);
            guard.job = GUARD;
            guard.mood = 100;
            guard.morality = 1; // not for sale
            Society.step(level, c, now + 2 * DAY, 1, s, random);
            check(caught.alive, "the guard let them go");
            check(c.justice.cases.stream().anyMatch(k -> k.accused.equals(caught.id())
                    && k.crime.equals(Society.DESERTION)), "no desertion case");
        } finally {
            end(h, c);
        }
        h.succeed();
    }

    /** An execution grieves the good and pleases the evil. */
    @GameTest(template = "field")
    public static void executionsDivide(GameTestHelper h) {
        ground(h, 8);
        Colony c = colony(h);
        ServerLevel level = h.getLevel();
        try {
            long now = level.getGameTime();
            RandomSource random = RandomSource.create(8);
            Colonist good = one(c, ELF, now, random);
            good.morality = 0.8;
            Colonist evil = one(c, ORC, now, random);
            evil.morality = -0.8;
            Colonist condemned = one(c, MAN, now, random);
            String done = Society.punish(level, c, condemned, Society.MURDER, "execute", now, Defs.settings());
            check(done.equals("execute") && !condemned.alive, "not executed");
            check(remembers(good, "execution_grief") && !remembers(good, "execution_relish"), "the good don't grieve");
            check(remembers(evil, "execution_relish") && !remembers(evil, "execution_grief"), "the evil don't relish");
        } finally {
            end(h, c);
        }
        h.succeed();
    }
}
