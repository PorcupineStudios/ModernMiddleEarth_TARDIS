package com.porcupinestudios.lotrport.gametest;

import com.porcupinestudios.lotrport.LotrPort;
import com.porcupinestudios.lotrport.content.goblin.GoblinBlocks;
import com.porcupinestudios.lotrport.npc.LotrNpc;
import com.porcupinestudios.lotrport.npc.chase.BridgeCuts;
import com.porcupinestudios.lotrport.npc.chase.Chase;
import com.porcupinestudios.lotrport.npc.chase.ChaseArea;
import com.porcupinestudios.lotrport.npc.chase.ChaseDef;
import com.porcupinestudios.lotrport.npc.chase.ChaseEvent;
import com.porcupinestudios.lotrport.npc.chase.Chases;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * The goblin town chase ({@code docs/plans/goblin-town-chase.md}, Aaron 2026-12-02: "while you try to escape the
 * goblin towns the goblins chase you like in the chase scene"). Done when: a chase starts and stops through the
 * hooks with its events and bars, a second start in the same town joins it; hunters run a runner down; one that
 * comes out on a level above leaps down onto them without hurting itself, one that comes up a deck's edge climbs over
 * it; a bridge ahead is found, hacked down into two swinging halves and put back whole; getting out ends the chase;
 * enough kills raise the alarm. A box stands in for the town's plan (the real plan is checked by the delve tests).
 * Each test has its own batch.
 */
@GameTestHolder(LotrPort.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ChaseTests {
    private static final String EMPTY = "empty";
    private static final ResourceLocation CHASE = LotrPort.id("goblin_town");
    private static final ResourceLocation GOBLIN = LotrPort.id("goblin");
    private static final List<ChaseEvent> EVENTS = new CopyOnWriteArrayList<>();
    private static boolean listening;

    private ChaseTests() {}

    private static synchronized void listen() {
        if (!listening) {
            listening = true;
            NeoForge.EVENT_BUS.addListener((ChaseEvent.Start e) -> EVENTS.add(e));
            NeoForge.EVENT_BUS.addListener((ChaseEvent.End e) -> EVENTS.add(e));
            NeoForge.EVENT_BUS.addListener((ChaseEvent.RunnerOut e) -> EVENTS.add(e));
        }
    }

    private static ChaseDef data(GameTestHelper helper) {
        ChaseDef d = Chases.defs().get(CHASE);
        helper.assertTrue(d != null, "no chases/goblin_town.json");
        return d;
    }

    /** The chase in the data with no waves of its own (the tests make the hunters) and another pursuit. */
    private static ChaseDef quiet(GameTestHelper helper, ChaseDef.Pursuit pursuit) {
        ChaseDef d = data(helper);
        ChaseDef.Pursuers p = d.pursuers();
        ChaseDef.Pursuers none = new ChaseDef.Pursuers(p.npcs(), 0, 0, 0, 0, 0, 1_000_000, 1_000_000, 1_000_000, 1,
                0);
        return new ChaseDef(d.delves(), d.zones(), d.exits(), d.exitRadius(), d.start(), none, d.spawn(), pursuit,
                ChaseDef.Bridges.NONE, d.end(), d.bar(), d.barTitle(), d.sounds(), d.lines());
    }

    /** The test's own 16 x 12 x 16 as zone "town", one way out at relative {@code exit}. */
    private static ChaseArea box(GameTestHelper helper, String key, Vec3 exit) {
        AABB box = new AABB(helper.absoluteVec(new Vec3(0, 0, 0)), helper.absoluteVec(new Vec3(16, 12, 16)));
        return ChaseArea.box(key + "@" + helper.absolutePos(BlockPos.ZERO), box, "town",
                List.of(helper.absoluteVec(exit)));
    }

    /** Stone floor at y 0 (relative), air above to y {@code top}. */
    private static void clear(GameTestHelper helper, int top) {
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
                for (int y = 1; y <= top; y++) {
                    helper.setBlock(new BlockPos(x, y, z), Blocks.AIR);
                }
            }
        }
    }

    private static ServerPlayer runner(GameTestHelper helper, Vec3 rel) {
        ServerPlayer p = helper.makeMockServerPlayerInLevel();
        p.setGameMode(GameType.SURVIVAL); // creative players aren't chased
        Vec3 a = helper.absoluteVec(rel);
        p.moveTo(a.x, a.y, a.z, 0, 0);
        return p;
    }

    private static void gone(GameTestHelper helper, ServerPlayer p) {
        helper.getLevel().getServer().getPlayerList().remove(p);
    }

    /** Start and stop through the methods: the events, the runner's bar, a second start joining the first. */
    @GameTest(template = EMPTY, batch = "chase_start", timeoutTicks = 200)
    public static void chaseStartsAndStopsThroughTheHooks(GameTestHelper helper) {
        listen();
        ThrownTests.inLoadedArea(helper, 15, 15, () -> {
            clear(helper, 8);
            ChaseDef def = quiet(helper, data(helper).pursuit());
            ChaseArea area = box(helper, "start", new Vec3(15.5, 1, 15.5));
            ServerPlayer a = runner(helper, new Vec3(2.5, 1, 2.5));
            ServerPlayer b = runner(helper, new Vec3(5.5, 1, 2.5));
            try {
                Optional<Chase> chase = Chases.start(helper.getLevel(), def, area, List.of(a), "gametest");
                helper.assertTrue(chase.isPresent(), "the chase didn't start");
                Chase c = chase.get();
                helper.assertTrue(Chases.of(a).orElse(null) == c, "of() doesn't find the runner's chase");
                helper.assertTrue(EVENTS.stream().anyMatch(e -> e instanceof ChaseEvent.Start s && s.chase() == c
                        && s.reason().equals("gametest")), "no Start event with the reason");
                helper.assertTrue(c.bar(a.getUUID()).map(bar -> bar.getPlayers().contains(a)).orElse(false),
                        "the runner doesn't see the bar");
                Optional<Chase> again = Chases.start(helper.getLevel(), def, area, List.of(b), "again");
                helper.assertTrue(again.orElse(null) == c, "a second start in the same town made another chase");
                helper.assertTrue(c.isRunning(b), "the second player didn't join the running chase");
                helper.assertTrue(Chases.stop(c, Chase.Outcome.STOPPED), "stop() found no chase");
                helper.assertTrue(Chases.of(a).isEmpty() && c.ended(), "still chased after stop()");
                helper.assertTrue(EVENTS.stream().anyMatch(e -> e instanceof ChaseEvent.End x && x.chase() == c
                        && x.outcome() == Chase.Outcome.STOPPED), "no End event (STOPPED)");
                helper.assertTrue(c.bar(a.getUUID()).map(bar -> bar.getPlayers().isEmpty()).orElse(false),
                        "the bar is still shown");
            } finally {
                gone(helper, a);
                gone(helper, b);
            }
            helper.succeed();
        });
    }

    /** A hunter out at the far side runs the runner down. */
    @GameTest(template = EMPTY, batch = "chase_run", timeoutTicks = 300)
    public static void huntersRunTheRunnerDown(GameTestHelper helper) {
        ThrownTests.inLoadedArea(helper, 15, 15, () -> {
            clear(helper, 6);
            ChaseDef def = quiet(helper, data(helper).pursuit());
            ServerPlayer p = runner(helper, new Vec3(2.5, 1, 8.5));
            Chase c = Chases.start(helper.getLevel(), def, box(helper, "run", new Vec3(0.5, 1, 0.5)), List.of(p),
                    "gametest").orElseThrow();
            LotrNpc g = c.spawnAt(GOBLIN, helper.absoluteVec(new Vec3(13.5, 1, 8.5)));
            helper.assertTrue(g != null, "no hunter");
            helper.assertTrue(c.style(g) == Chase.Style.RUN, "a hunter on the runner's floor isn't running: "
                    + c.style(g));
            helper.succeedWhen(() -> {
                helper.assertTrue(g.getTarget() == p, "the hunter isn't after the runner");
                helper.assertTrue(g.distanceTo(p) < 3.5, "still " + g.distanceTo(p) + " blocks off");
                Chases.stop(c, Chase.Outcome.STOPPED);
                gone(helper, p);
            });
        });
    }

    /**
     * One out on a deck over the runner leaps down onto them, unhurt; one put at a deck's edge climbs up it and over.
     */
    @GameTest(template = EMPTY, batch = "chase_levels", timeoutTicks = 400)
    public static void huntersLeapDownAndClimbUp(GameTestHelper helper) {
        ThrownTests.inLoadedArea(helper, 15, 15, () -> {
            clear(helper, 10);
            for (int x = 11; x < 16; x++) { // a deck 6 up, open below
                for (int z = 3; z < 14; z++) {
                    helper.setBlock(new BlockPos(x, 6, z), Blocks.OAK_PLANKS);
                }
            }
            ChaseDef d = data(helper);
            ChaseDef.Pursuit pu = d.pursuit();
            ChaseDef.Pursuit eager = new ChaseDef.Pursuit(pu.speed(), pu.catchupDistance(), pu.catchupSpeed(),
                    pu.maxPerTarget(), 0, pu.pounceSpeed(), 0.5f, pu.leapReach(), pu.leapDrop(), pu.loseDistance(),
                    pu.loseTicks(), pu.followRange());
            ChaseDef def = quiet(helper, eager);
            ServerPlayer p = runner(helper, new Vec3(6.5, 1, 8.5));
            Chase c = Chases.start(helper.getLevel(), def, box(helper, "levels", new Vec3(0.5, 1, 0.5)), List.of(p),
                    "gametest").orElseThrow();
            LotrNpc drop = c.spawnAt(GOBLIN, helper.absoluteVec(new Vec3(13.5, 7, 8.5)));
            helper.assertTrue(drop != null && c.style(drop) == Chase.Style.DROP, "the one on the deck isn't a drop");
            // the deck's west edge: the climber comes up the side at x 10
            BlockPos feet = helper.absolutePos(new BlockPos(11, 7, 5));
            BlockPos edge = helper.absolutePos(new BlockPos(10, 7, 5));
            Direction west = Direction.Plane.HORIZONTAL.stream().filter(dir -> feet.relative(dir).equals(edge)).findFirst()
                    .orElseThrow();
            LotrNpc climb = c.climbAt(GOBLIN, feet, west);
            helper.assertTrue(climb != null && c.isClimbing(climb), "no climber on the deck's edge");
            boolean[] over = {false};
            boolean[] down = {false};
            helper.succeedWhen(() -> {
                if (!over[0] && climb.isAlive() && !c.isClimbing(climb)
                        && helper.relativeVec(climb.position()).y > 6.5) {
                    over[0] = true;
                }
                if (!down[0] && drop.onGround() && helper.relativeVec(drop.position()).y < 1.5) {
                    helper.assertTrue(drop.getHealth() >= drop.getMaxHealth(), "the leap hurt it: "
                            + drop.getHealth());
                    down[0] = true;
                }
                helper.assertTrue(over[0], "waiting for the climber to come over the edge: at "
                        + helper.relativeVec(climb.position()));
                helper.assertTrue(down[0], "waiting for the leap down: at " + helper.relativeVec(drop.position()));
                Chases.stop(c, Chase.Outcome.STOPPED);
                gone(helper, p);
            });
        });
    }

    /** A rope bridge ahead is found, hacked down into two halves swinging from its ends, and put back whole. */
    @GameTest(template = EMPTY, batch = "chase_bridge", timeoutTicks = 300)
    public static void bridgeAheadIsCutAndPutBack(GameTestHelper helper) {
        ThrownTests.inLoadedArea(helper, 15, 15, () -> {
            clear(helper, 8);
            for (int x = 0; x < 16; x++) {
                helper.setBlock(new BlockPos(x, 0, 8), Blocks.AIR);
            }
            for (int z = 6; z <= 10; z++) { // two decks 4 up, a rope bridge with rails between
                for (int x : new int[] {0, 1, 2, 13, 14, 15}) {
                    helper.setBlock(new BlockPos(x, 4, z), Blocks.STONE);
                }
            }
            List<BlockPos> laid = new ArrayList<>();
            for (int x = 3; x <= 12; x++) {
                BlockPos deck = new BlockPos(x, 4, 8);
                helper.setBlock(deck, GoblinBlocks.ROPE_BRIDGE.get());
                helper.setBlock(new BlockPos(x, 5, 7), GoblinBlocks.ROPE_RAIL.get());
                helper.setBlock(new BlockPos(x, 5, 9), GoblinBlocks.ROPE_RAIL.get());
                laid.add(helper.absolutePos(deck));
                laid.add(helper.absolutePos(new BlockPos(x, 5, 7)));
                laid.add(helper.absolutePos(new BlockPos(x, 5, 9)));
            }
            ChaseDef.Bridges b = data(helper).bridges();
            ChaseDef.Bridges quick = new ChaseDef.Bridges(1, b.deck(), b.with(), b.maxBlocks(), b.minLength(), 4, 14,
                    b.height(), 1, 5, b.swing(), 2, 1_000_000, 4);
            Vec3 from = helper.absoluteVec(new Vec3(-1.5, 5, 8.5));
            Vec3 east = helper.absoluteVec(new Vec3(1, 0, 0)).subtract(helper.absoluteVec(Vec3.ZERO)).normalize();
            List<BlockPos> found = BridgeCuts.findAhead(helper.getLevel(), from, east, quick);
            helper.assertTrue(found.size() == laid.size() && found.containsAll(laid), "found " + found.size()
                    + " bridge blocks ahead, not the " + laid.size() + " laid");
            helper.assertTrue(BridgeCuts.findAhead(helper.getLevel(), from, east.scale(-1), quick).isEmpty(),
                    "found a bridge behind");
            helper.assertTrue(BridgeCuts.cut(helper.getLevel(), found, quick, "gametest", data(helper)),
                    "it wouldn't cut");
            BlockPos one = laid.get(0);
            helper.assertTrue(BridgeCuts.hacking(helper.getLevel(), one), "not being hacked at");
            boolean[] mended = {false};
            helper.succeedWhen(() -> {
                if (mended[0]) {
                    return;
                }
                helper.assertTrue(laid.stream().allMatch(p -> helper.getLevel().getBlockState(p).isAir()),
                        "the bridge is still there");
                List<BridgeCuts.Cut> cuts = BridgeCuts.at(helper.getLevel(), one);
                helper.assertTrue(cuts.size() == 1, "cuts holding the bridge: " + cuts.size());
                BridgeCuts.Cut cut = cuts.get(0);
                helper.assertTrue(cut.displays().size() == laid.size(), "displays " + cut.displays().size());
                helper.assertTrue(cut.displays().stream().allMatch(id -> helper.getLevel().getEntity(id) != null),
                        "a half's display is missing");
                helper.assertTrue(!cut.swinging(), "still swinging");
                BridgeCuts.mendAll(helper.getLevel());
                helper.assertTrue(laid.stream().allMatch(p -> helper.getLevel().getBlockState(p).is(
                        p.getY() == laid.get(0).getY() ? GoblinBlocks.ROPE_BRIDGE.get()
                                : GoblinBlocks.ROPE_RAIL.get())), "not put back whole");
                helper.assertTrue(cut.displays().stream().allMatch(id -> helper.getLevel().getEntity(id) == null),
                        "displays left after mending");
                mended[0] = true;
            });
        });
    }

    /** Reaching the way out ends the chase: the runner is out (ESCAPED), and the chase with them. */
    @GameTest(template = EMPTY, batch = "chase_escape", timeoutTicks = 200)
    public static void gettingOutEndsTheChase(GameTestHelper helper) {
        listen();
        ThrownTests.inLoadedArea(helper, 15, 15, () -> {
            clear(helper, 6);
            ChaseDef def = quiet(helper, data(helper).pursuit());
            ServerPlayer p = runner(helper, new Vec3(2.5, 1, 2.5));
            Chase c = Chases.start(helper.getLevel(), def, box(helper, "escape", new Vec3(14.5, 1, 14.5)),
                    List.of(p), "gametest").orElseThrow();
            LotrNpc g = c.spawnAt(GOBLIN, helper.absoluteVec(new Vec3(8.5, 1, 2.5)));
            helper.assertTrue(g != null, "no hunter");
            Vec3 out = helper.absoluteVec(new Vec3(14.5, 1, 13.5));
            p.moveTo(out.x, out.y, out.z, 0, 0);
            helper.succeedWhen(() -> {
                helper.assertTrue(c.ended(), "the chase goes on with its only runner at the way out");
                helper.assertTrue(c.outcome() == Chase.Outcome.ESCAPED, "ended " + c.outcome());
                helper.assertTrue(c.runners().get(p.getUUID()) == Chase.RunnerState.ESCAPED, "runner "
                        + c.runners().get(p.getUUID()));
                helper.assertTrue(EVENTS.stream().anyMatch(e -> e instanceof ChaseEvent.RunnerOut r
                        && r.chase() == c && r.state() == Chase.RunnerState.ESCAPED), "no RunnerOut event");
                helper.assertTrue(g.getTarget() == null || g.getTarget() != p, "the hunter is still after them");
                gone(helper, p);
                g.discard();
            });
        });
    }

    /** Killing the town's goblins raises the alarm: the fourth kill within the window starts a chase. */
    @GameTest(template = EMPTY, batch = "chase_alarm", timeoutTicks = 100)
    public static void killsRaiseTheAlarm(GameTestHelper helper) {
        ThrownTests.inLoadedArea(helper, 15, 15, () -> {
            clear(helper, 6);
            ChaseDef def = data(helper);
            ServerPlayer p = runner(helper, new Vec3(8.5, 1, 8.5));
            ChaseArea area = box(helper, "alarm", new Vec3(0.5, 1, 0.5));
            long now = helper.getLevel().getGameTime();
            try {
                int need = def.start().alarmKills();
                helper.assertTrue(need > 1, "alarm_kills " + need);
                for (int i = 1; i < need; i++) {
                    helper.assertTrue(Chases.alarmKill(helper.getLevel(), p, GOBLIN, now + i, area).isEmpty(),
                            "kill " + i + " of " + need + " started a chase");
                }
                Optional<Chase> c = Chases.alarmKill(helper.getLevel(), p, GOBLIN, now + need, area);
                helper.assertTrue(c.isPresent(), "kill " + need + " didn't raise the alarm");
                helper.assertTrue(c.get().isRunning(p) && c.get().reason().equals("alarm"), "not chased by the alarm");
                Chases.stop(c.get(), Chase.Outcome.STOPPED);
            } finally {
                gone(helper, p);
            }
            helper.succeed();
        });
    }
}
