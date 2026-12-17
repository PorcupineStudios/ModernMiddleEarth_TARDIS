package com.porcupinestudios.ringrealms.gametest;

import static com.porcupinestudios.ringrealms.gametest.ColonyTests.check;
import static com.porcupinestudios.ringrealms.gametest.ColonyTests.choose;
import static com.porcupinestudios.ringrealms.gametest.ColonyTests.colony;
import static com.porcupinestudios.ringrealms.gametest.ColonyTests.end;
import static com.porcupinestudios.ringrealms.gametest.ColonyTests.ground;
import static com.porcupinestudios.ringrealms.gametest.ColonyTests.room;
import static com.porcupinestudios.ringrealms.gametest.ColonyTests.settle;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import com.porcupinestudios.ringrealms.RingRealms;
import com.porcupinestudios.ringrealms.body.ColonistEntity;
import com.porcupinestudios.ringrealms.def.Defs;
import com.porcupinestudios.ringrealms.def.Settings;
import com.porcupinestudios.ringrealms.net.JournalLine;
import com.porcupinestudios.ringrealms.sim.Barks;
import com.porcupinestudios.ringrealms.sim.Bodies;
import com.porcupinestudios.ringrealms.sim.ColonyJournal;
import com.porcupinestudios.ringrealms.sim.ColonySim;
import com.porcupinestudios.ringrealms.sim.Events;
import com.porcupinestudios.ringrealms.state.Colonist;
import com.porcupinestudios.ringrealms.state.Colony;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * A colony's life shown to the player (audit B): the journal keeps its events, colonists speak near a watcher and greet
 * the owner, bodies off work sit in the tavern, and none of it changes the colony: a colony whose bodies spent their
 * free hours sitting and talking comes out of a day exactly as the same colony left alone.
 */
@GameTestHolder(RingRealms.MOD_ID)
@PrefixGameTestTemplate(false)
public final class LifeTests {
    /** Free hours: tests in this batch set the hour to the leisure after the day's work. */
    static final String LEISURE = "ringrealms_life_leisure";
    /**
     * Tests that change the settings (every bark said at once) have batches of their own: settings are global, and
     * another test's colony would set them back mid-test.
     */
    static final String TALK = "ringrealms_life_talk";
    static final String PARITY = "ringrealms_life_parity";
    private static final ResourceLocation MAN = RingRealms.id("man");

    private LifeTests() {}

    /** The test colonies' settings, with every bark said at once (and greetings at any distance). */
    private static void talkative() {
        Settings s = Settings.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(
                "{\"sim\":{\"hall_gap\":0},\"justice\":{\"crime\":{\"desert_per_day\":0}},"
                        + "\"life\":{\"bark_chance\":1.0,\"bark_cooldown\":0,\"bark_radius\":64,\"greet_radius\":64}}"))
                .getOrThrow();
        Defs.overrideSettings(s);
    }

    /** A tavern (two barrels, three stairs to sit on) with its interior at x 5..11, z 5..9. */
    private static void tavern(GameTestHelper h, Colony c) {
        c.research.done.add(RingRealms.id("brewing"));
        BlockPos plaque = room(h, 4, 4, 12, 10, o -> {
            h.setBlock(6, 1, 9, Blocks.BARREL);
            h.setBlock(7, 1, 9, Blocks.BARREL);
            for (int x : new int[] {6, 8, 10}) {
                h.getLevel().setBlock(h.absolutePos(new BlockPos(x, 1, 7)), Blocks.OAK_STAIRS.defaultBlockState()
                        .setValue(StairBlock.FACING, Direction.NORTH), 2);
            }
        });
        String msg = choose(h.getLevel(), c, plaque, "room:ringrealms:tavern").getString();
        check(c.rooms.size() == 1, "tavern refused: " + msg);
    }

    private static List<ColonistEntity> bodies(ServerLevel level, Colony c) {
        List<ColonistEntity> out = new ArrayList<>();
        for (Colonist p : c.living()) {
            if (Bodies.body(level, c, p.id()) instanceof ColonistEntity b) {
                out.add(b);
            }
        }
        return out;
    }

    /** Events go in the colony's journal in words, the same event about the same colonist once a day, newest first. */
    @GameTest(template = "field")
    public static void journalKeepsEvents(GameTestHelper h) {
        ground(h, 20);
        Colony c = colony(h);
        ServerLevel level = h.getLevel();
        try {
            settle(c, MAN, 2, level.getGameTime(), RandomSource.create(5));
            Colonist a = c.living().get(0);
            Colonist b = c.living().get(1);
            int before = c.journal.entries().size();
            Events.log(level.getServer(), c, Events.ARRIVED, a, MAN.toString());
            Events.log(level.getServer(), c, Events.STARVING, b, "step 3");
            Events.log(level.getServer(), c, Events.STARVING, b, "step 4");
            Events.log(level.getServer(), c, Events.QUARREL, a, b.name());
            check(c.journal.entries().size() == before + 3, "journal holds " + c.journal.entries());
            List<JournalLine> lines = ColonyJournal.latest(c, 10);
            check(lines.get(0).type().equals(Events.QUARREL.toString()) && lines.get(0).detail().equals(b.name()),
                    "newest first: " + lines);
            JournalLine arrived = lines.stream().filter(l -> l.type().equals(Events.ARRIVED.toString())).findFirst()
                    .orElseThrow();
            check(arrived.who().equals(a.name()) && arrived.detail().equals("Man") && arrived.year() == 1,
                    "arrival in words: " + arrived);
            // it is saved with the colony
            Tag tag = Colony.CODEC.encodeStart(level.registryAccess().createSerializationContext(NbtOps.INSTANCE), c)
                    .getOrThrow();
            Colony back = Colony.CODEC.parse(level.registryAccess().createSerializationContext(NbtOps.INSTANCE), tag)
                    .getOrThrow();
            check(back.journal.entries().equals(c.journal.entries()), "journal not saved");
        } finally {
            end(h, c);
        }
        h.succeed();
    }

    /** Off work in the free hours, a colonist goes to the tavern and sits on a seat there. */
    @GameTest(template = "field", batch = LEISURE, timeoutTicks = 1200)
    public static void sitsInTheTavern(GameTestHelper h) {
        ground(h, 40);
        Colony c = colony(h);
        ServerLevel level = h.getLevel();
        settle(c, MAN, 2, level.getGameTime(), RandomSource.create(41));
        tavern(h, c);
        BodyTests.hour(level, 13);
        Bodies.sync(level, c);
        h.succeedWhen(() -> {
            for (ColonistEntity b : bodies(level, c)) {
                BodyTests.until(b.sitting() && level.getBlockState(b.blockPosition()).getBlock() == Blocks.OAK_STAIRS,
                        BodyTests.describe(level, c));
            }
            end(h, c);
        });
    }

    /**
     * Near a watcher bodies speak (up to max_speakers a round), and the owner close by is greeted once for the group,
     * not by everyone at once.
     */
    @GameTest(template = "field", batch = TALK, timeoutTicks = 400)
    public static void colonistsSpeakAndGreet(GameTestHelper h) {
        ground(h, 40);
        Colony c = colony(h);
        ServerLevel level = h.getLevel();
        settle(c, MAN, 2, level.getGameTime(), RandomSource.create(43));
        talkative();
        BodyTests.hour(level, 13);
        Bodies.sync(level, c);
        h.runAfterDelay(5, () -> {
            try {
                List<ColonistEntity> bs = bodies(level, c);
                check(bs.size() == 2, "bodies: " + bs.size());
                Vec3 at = bs.get(0).position();
                int spoke = Barks.chatter(level, c, List.of(at), at, "Aaron");
                check(spoke == 2, "spoke " + spoke);
                long greetings = c.living().stream().map(p -> Barks.last(p.id()))
                        .filter(said -> said != null && said.key().startsWith("ringrealms.bark.greet")).count();
                check(greetings == 1, greetings + " greetings, want one for the group");
                // greeted once: the next round is ordinary talk
                int again = Barks.chatter(level, c, List.of(at), at, "Aaron");
                check(again == 2, "second round spoke " + again + ": " + BodyTests.describe(level, c));
                for (Colonist p : c.living()) {
                    check(!Barks.last(p.id()).key().startsWith("ringrealms.bark.greet"), "greeted twice: "
                            + Barks.last(p.id()) + " at " + level.getGameTime());
                }
            } catch (AssertionError e) {
                h.fail(e.getMessage());
            } finally {
                end(h, c);
            }
            h.succeed();
        });
    }

    /**
     * Watching changes nothing (Aaron, 2026-12-04): a colony whose bodies spent their free hours sitting in the tavern
     * and talking near a watcher comes out of the day exactly as the same colony left alone (its saved form compared
     * whole: people, needs, memories, stores, journal).
     */
    @GameTest(template = "field", batch = PARITY, timeoutTicks = 1200)
    public static void freeHoursChangeNothing(GameTestHelper h) {
        ground(h, 40);
        Colony c = colony(h);
        ServerLevel level = h.getLevel();
        settle(c, MAN, 3, level.getGameTime(), RandomSource.create(47));
        c.stock.add(ResourceLocation.withDefaultNamespace("bread"), 100);
        tavern(h, c);
        talkative();
        BodyTests.hour(level, 13);
        var ops = level.registryAccess().createSerializationContext(NbtOps.INSTANCE);
        Tag start = Colony.CODEC.encodeStart(ops, c).getOrThrow();
        long from = level.getGameTime();
        Bodies.sync(level, c);
        boolean[] sat = {false};
        int[] spoke = {0};
        h.onEachTick(() -> {
            for (ColonistEntity b : bodies(level, c)) {
                sat[0] |= b.sitting();
            }
            if (level.getGameTime() % 20 == 0) {
                List<Vec3> at = new ArrayList<>();
                bodies(level, c).forEach(b -> at.add(b.position()));
                spoke[0] += Barks.chatter(level, c, at, null, "Aaron");
            }
        });
        h.runAfterDelay(400, () -> {
            try {
                check(sat[0], "nobody sat down: " + BodyTests.describe(level, c));
                check(spoke[0] > 0, "nobody spoke");
                Bodies.remove(level, c);
                Colony alone = Colony.CODEC.parse(ops, start).getOrThrow();
                long to = from + ColonySim.DAY;
                ColonySim.advance(level, c, to);
                ColonySim.advance(level, alone, to);
                Tag watched = Colony.CODEC.encodeStart(ops, c).getOrThrow();
                Tag unwatched = Colony.CODEC.encodeStart(ops, alone).getOrThrow();
                check(watched.equals(unwatched), "watched and unwatched differ:\n" + watched + "\n" + unwatched);
            } catch (AssertionError e) {
                h.fail(e.getMessage());
            } finally {
                end(h, c);
            }
            h.succeed();
        });
    }
}
