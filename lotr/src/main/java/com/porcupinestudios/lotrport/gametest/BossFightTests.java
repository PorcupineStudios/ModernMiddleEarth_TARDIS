package com.porcupinestudios.lotrport.gametest;

import com.porcupinestudios.lotrport.LotrPort;
import com.porcupinestudios.lotrport.npc.LotrNpc;
import com.porcupinestudios.lotrport.npc.RiggedNpc;
import com.porcupinestudios.lotrport.npc.boss.BossFight;
import com.porcupinestudios.lotrport.npc.boss.BossFightDef;
import com.porcupinestudios.lotrport.npc.boss.BossFightEvent;
import com.porcupinestudios.lotrport.npc.boss.BossFights;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * The Great Goblin's boss fight ({@code docs/plans/goblin-king-fight.md}, Aaron 2026-12-02: "big sweeping AOE
 * attacks and hordes of goblins climbing up the sides of the arena jumping in", start/stop hooks easy to call later,
 * multiplayer friendly). Done when: the fight starts and stops through the method with its events, the boss bar lists
 * the players and his health scales with them and goes back; a sweep hits what is in front, not behind and not in the
 * air; a slam's ring hits what is on the ground at its radius, not what jumps it; a wave climbs a raised deck's side
 * and lands on it; hitting him while he holds someone frees them and staggers him. Each test has its own batch, so no
 * other test's players or creatures are near.
 */
@GameTestHolder(LotrPort.MOD_ID)
@PrefixGameTestTemplate(false)
public final class BossFightTests {
    private static final String EMPTY = "empty";
    private static final ResourceLocation KING = LotrPort.id("great_goblin");
    private static final List<BossFightEvent> EVENTS = new CopyOnWriteArrayList<>();
    private static boolean listening;

    private BossFightTests() {}

    private static synchronized void listen() {
        if (!listening) {
            listening = true;
            NeoForge.EVENT_BUS.addListener((BossFightEvent.Start e) -> EVENTS.add(e));
            NeoForge.EVENT_BUS.addListener((BossFightEvent.End e) -> EVENTS.add(e));
        }
    }

    /** The fight in the data, with another horde and arena size (no horde: the attack tests stay about the attack). */
    private static BossFightDef def(GameTestHelper helper, BossFightDef.Horde horde, float arena) {
        BossFightDef d = BossFights.defs().get(KING);
        helper.assertTrue(d != null, "no boss_fights/great_goblin.json");
        return new BossFightDef(d.npc(), arena, d.leashTicks(), d.healthPerPlayer(), d.maxHitFraction(),
                d.retargetTicks(), d.speed(), d.phases(), d.attacks(), horde, d.stagger(), d.grab(), d.lines(), d.bar());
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

    private static LotrNpc king(GameTestHelper helper, Vec3 rel) {
        Vec3 at = helper.absoluteVec(rel);
        LotrNpc npc = LotrNpc.spawn(helper.getLevel(), KING, at.x, at.y, at.z).orElseThrow();
        npc.setNoAi(true); // stands where he is put: the tests drive his attacks
        npc.setPersistenceRequired();
        return npc;
    }

    /** The yaw from relative {@code from} towards relative {@code to}, whichever way the test structure turned. */
    private static float yaw(GameTestHelper helper, Vec3 from, Vec3 to) {
        Vec3 a = helper.absoluteVec(from);
        Vec3 b = helper.absoluteVec(to);
        return (float) Math.toDegrees(Math.atan2(-(b.x - a.x), b.z - a.z));
    }

    private static Pig pig(GameTestHelper helper, Vec3 rel, boolean air) {
        Pig p = helper.spawnWithNoFreeWill(EntityType.PIG, rel);
        if (air) {
            p.setNoGravity(true);
        }
        return p;
    }

    private static boolean hurt(Pig p) {
        return p.getHealth() < p.getMaxHealth();
    }

    /** Start and stop through the method: the events, the boss bar, his health scaled with the players and back. */
    @GameTest(template = EMPTY, batch = "boss_fight_start", timeoutTicks = 200)
    public static void bossFightStartsAndStopsThroughTheHooks(GameTestHelper helper) {
        listen();
        ThrownTests.inLoadedArea(helper, 15, 15, () -> {
            clear(helper, 8);
            LotrNpc boss = king(helper, new Vec3(8.5, 1, 8.5));
            List<ServerPlayer> players = new ArrayList<>();
            for (int i = 0; i < 2; i++) {
                ServerPlayer p = helper.makeMockServerPlayerInLevel();
                Vec3 at = helper.absoluteVec(new Vec3(4.5 + i * 7, 1, 3.5));
                p.moveTo(at.x, at.y, at.z, 0, 0);
                players.add(p);
            }
            try {
                double base = boss.getAttributeBaseValue(Attributes.MAX_HEALTH);
                Optional<BossFight> fight = BossFights.start(boss, "gametest");
                helper.assertTrue(fight.isPresent(), "the fight didn't start");
                helper.assertTrue(BossFights.get(boss).orElse(null) == fight.get(), "get() doesn't find it");
                helper.assertTrue(BossFights.start(boss, "again").isEmpty(), "a second fight with the same boss");
                helper.assertTrue(EVENTS.stream().anyMatch(e -> e instanceof BossFightEvent.Start s && s.boss() == boss
                        && s.reason().equals("gametest")), "no Start event with the reason");
                BossFight f = fight.get();
                for (ServerPlayer p : players) {
                    helper.assertTrue(f.players().contains(p.getUUID()), "a player near isn't in the fight");
                    helper.assertTrue(f.bar().getPlayers().contains(p), "a player near doesn't see the boss bar");
                }
                int n = f.players().size();
                double want = base * (1 + f.def().healthPerPlayer() * (n - 1));
                helper.assertTrue(Math.abs(boss.getMaxHealth() - want) < 0.01, "max health " + boss.getMaxHealth()
                        + " with " + n + " players, not " + want);
                helper.assertTrue(boss.getHealth() > base, "his health didn't rise with his max health");
                helper.assertTrue(BossFights.stop(boss, BossFight.Outcome.STOPPED), "stop() found no fight");
                helper.assertTrue(BossFights.get(boss).isEmpty(), "still fighting after stop()");
                helper.assertTrue(EVENTS.stream().anyMatch(e -> e instanceof BossFightEvent.End x && x.boss() == boss
                        && x.outcome() == BossFight.Outcome.STOPPED), "no End event (STOPPED)");
                helper.assertTrue(Math.abs(boss.getMaxHealth() - base) < 0.01, "max health " + boss.getMaxHealth()
                        + " after the fight, not " + base);
                helper.assertTrue(f.bar().getPlayers().isEmpty(), "the boss bar is still shown");
            } finally {
                BossFights.stop(boss, BossFight.Outcome.STOPPED);
                boss.discard();
                players.forEach(p -> helper.getLevel().getServer().getPlayerList().remove(p));
            }
            helper.succeed();
        });
    }

    /** A sweep: what is in front is hit, what is behind isn't, and what is off the ground (jumping) isn't. */
    @GameTest(template = EMPTY, batch = "boss_fight_sweep", timeoutTicks = 200)
    public static void sweepHitsInFrontNotBehindNorInTheAir(GameTestHelper helper) {
        ThrownTests.inLoadedArea(helper, 15, 15, () -> {
            clear(helper, 8);
            Vec3 at = new Vec3(8.5, 1, 6.5);
            LotrNpc boss = king(helper, at);
            Pig front = pig(helper, new Vec3(8.5, 1, 9.5), false);
            Pig behind = pig(helper, new Vec3(8.5, 1, 3.5), false);
            Pig jumping = pig(helper, new Vec3(10.5, 2.6, 8.5), true);
            BossFight f = BossFights.start(boss, def(helper, BossFightDef.Horde.NONE, 14), helper.absoluteVec(at),
                    "gametest").orElseThrow();
            helper.assertTrue(f.forceAttack("sweep", yaw(helper, at, new Vec3(8.5, 1, 9.5))), "no sweep attack");
            int hitTick = f.def().attack("sweep").hitTick();
            long start = helper.getLevel().getGameTime();
            helper.succeedWhen(() -> {
                long t = helper.getLevel().getGameTime() - start;
                helper.assertTrue(t > hitTick + 2, "waiting for the sweep to land");
                String wrong = !hurt(front) ? "the sweep missed what was in front of him"
                        : hurt(behind) ? "the sweep hit what was behind him"
                        : hurt(jumping) ? "the sweep hit what was in the air above it" : null;
                BossFights.stop(boss, BossFight.Outcome.STOPPED);
                boss.discard();
                helper.assertTrue(wrong == null, String.valueOf(wrong));
            });
        });
    }

    /** A slam: its ring spreads over the floor and hits what is on the ground at its radius, not what is in the air. */
    @GameTest(template = EMPTY, batch = "boss_fight_slam", timeoutTicks = 240)
    public static void slamRingHitsTheGroundNotTheAir(GameTestHelper helper) {
        ThrownTests.inLoadedArea(helper, 15, 15, () -> {
            clear(helper, 8);
            Vec3 at = new Vec3(8.5, 1, 3.5);
            LotrNpc boss = king(helper, at);
            BossFightDef def = def(helper, BossFightDef.Horde.NONE, 14);
            BossFightDef.Hit h = def.attack("slam").hit();
            double cz = 3.5 + h.offset(); // where the staff lands, facing +z (relative)
            Pig ground = pig(helper, new Vec3(8.5 - 5, 1, cz), false);
            Pig air = pig(helper, new Vec3(8.5 + 5, 2.6, cz), true);
            BossFight f = BossFights.start(boss, def, helper.absoluteVec(at), "gametest").orElseThrow();
            helper.assertTrue(f.forceAttack("slam", yaw(helper, at, new Vec3(8.5, 1, 12))), "no slam attack");
            // the ring reaches 5 blocks out (ring_start + n * ring_speed) a few ticks after the staff lands
            int reach = def.attack("slam").hitTick() + (int) Math.ceil((5 - h.ringStart()) / h.ringSpeed()) + 4;
            long start = helper.getLevel().getGameTime();
            helper.succeedWhen(() -> {
                long t = helper.getLevel().getGameTime() - start;
                helper.assertTrue(t > reach, "waiting for the ring to spread");
                String wrong = !hurt(ground) ? "the ring passed under what stood on the floor"
                        : hurt(air) ? "the ring hit what was in the air over it" : null;
                BossFights.stop(boss, BossFight.Outcome.STOPPED);
                boss.discard();
                helper.assertTrue(wrong == null, String.valueOf(wrong));
            });
        });
    }

    /**
     * A wave: goblins climb up the side of a raised deck from the drop below and end up on it; one hit while it
     * climbs drops off the face.
     */
    @GameTest(template = EMPTY, batch = "boss_fight_horde", timeoutTicks = 400)
    public static void hordeClimbsUpTheDeckAndJumpsOn(GameTestHelper helper) {
        ThrownTests.inLoadedArea(helper, 15, 15, () -> {
            clear(helper, 12);
            for (int x = 4; x <= 11; x++) { // a plank deck 8 x 8 on a post, 6 above the ground: open all round
                for (int z = 4; z <= 11; z++) {
                    helper.setBlock(new BlockPos(x, 6, z), Blocks.SPRUCE_PLANKS);
                }
            }
            for (int y = 1; y < 6; y++) {
                helper.setBlock(new BlockPos(7, y, 7), Blocks.SPRUCE_LOG);
            }
            Vec3 at = new Vec3(8, 7, 8);
            LotrNpc boss = king(helper, at);
            BossFightDef.Horde horde = new BossFightDef.Horde(
                    List.of(new BossFightDef.Weighted(LotrPort.id("goblin"), 1)), 3, 0, 6, 5, 0.2f, 0.45f, 20, 0.6f,
                    1.35f, 4, 0.03f, 0.6f, 60);
            BossFight f = BossFights.start(boss, def(helper, horde, 6), helper.absoluteVec(at), "gametest")
                    .orElseThrow();
            helper.assertTrue(f.climbPoints() > 0, "no climb points found round the deck's edge");
            helper.assertTrue(f.wave() > 0, "the wave brought no goblins");
            double top = helper.absoluteVec(at).y;
            LotrNpc[] knocked = {null};
            boolean[] dropped = {false};
            helper.succeedWhen(() -> {
                // one is hit while it climbs: it loses its grip and drops
                if (knocked[0] == null) {
                    for (LotrNpc g : f.horde()) {
                        if (knocked[0] == null && g.state(BossFight.CLIMB_STATE) > 0 && g.tickCount > 5) {
                            g.hurt(helper.getLevel().damageSources().generic(), 1);
                            knocked[0] = g;
                        }
                    }
                } else if (!dropped[0]) {
                    dropped[0] = knocked[0].state(BossFight.CLIMB_STATE) == 0 && !knocked[0].isNoGravity();
                }
                helper.assertTrue(dropped[0], "waiting for a climbing goblin to be hit and drop off the face");
                boolean on = false;
                for (LotrNpc g : f.horde()) {
                    Vec3 r = helper.relativeVec(g.position());
                    on |= g.onGround() && Math.abs(g.getY() - top) < 0.3 && r.x > 3.7 && r.x < 12.3 && r.z > 3.7
                            && r.z < 12.3;
                }
                helper.assertTrue(on, "no goblin of the horde has climbed onto the deck yet: " + f.horde().stream()
                        .map(g -> helper.relativeVec(g.position()).toString()).toList());
                BossFights.stop(boss, BossFight.Outcome.STOPPED);
                helper.assertTrue(f.horde().isEmpty(), "the horde stayed after the fight");
                boss.discard();
            });
        });
    }

    /** The horde on the deck spreads over the players: with two players, each has goblins going for them. */
    @GameTest(template = EMPTY, batch = "boss_fight_swarm", timeoutTicks = 300)
    public static void hordeSpreadsOverThePlayers(GameTestHelper helper) {
        ThrownTests.inLoadedArea(helper, 15, 15, () -> {
            clear(helper, 8);
            Vec3 at = new Vec3(8.5, 1, 8.5);
            LotrNpc boss = king(helper, at);
            List<ServerPlayer> players = new ArrayList<>();
            for (double x : new double[] {3.5, 13.5}) {
                ServerPlayer p = helper.makeMockServerPlayerInLevel();
                Vec3 a = helper.absoluteVec(new Vec3(x, 1, 8.5));
                p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL); // targets: not creative
                p.moveTo(a.x, a.y, a.z, 0, 0);
                players.add(p);
            }
            // no drop round this floor: they come in round its edge
            BossFightDef.Horde horde = new BossFightDef.Horde(
                    List.of(new BossFightDef.Weighted(LotrPort.id("goblin"), 1)), 4, 0, 6, 5, 0.2f, 0.45f, 10, 0.6f,
                    1.35f, 3, 0f, 0.6f, 60);
            BossFight f = BossFights.start(boss, def(helper, horde, 4), helper.absoluteVec(at), "gametest")
                    .orElseThrow();
            helper.assertTrue(f.climbPoints() == 0, "climb points on a flat floor: " + f.climbPoints());
            helper.assertTrue(f.wave() == 4, "the wave isn't 4 goblins");
            helper.succeedWhen(() -> {
                List<LotrNpc> h = f.horde();
                helper.assertTrue(h.size() == 4, "waiting for the wave: " + h.size());
                for (ServerPlayer p : players) {
                    long n = h.stream().filter(g -> g.getTarget() == p).count();
                    helper.assertTrue(n >= 1 && n <= 3, "a player has " + n + " of the 4 goblins on them");
                }
                BossFights.stop(boss, BossFight.Outcome.STOPPED);
                boss.discard();
                players.forEach(p -> helper.getLevel().getServer().getPlayerList().remove(p));
            });
        });
    }

    /** He grabs what is in front; hitting him hard enough meanwhile makes him drop it and stagger. */
    @GameTest(template = EMPTY, batch = "boss_fight_grab", timeoutTicks = 200)
    public static void hittingHimFreesWhomHeHoldsAndStaggersHim(GameTestHelper helper) {
        ThrownTests.inLoadedArea(helper, 15, 15, () -> {
            clear(helper, 8);
            Vec3 at = new Vec3(8.5, 1, 5.5);
            LotrNpc boss = king(helper, at);
            Pig victim = pig(helper, new Vec3(8.5, 1, 7.5), false);
            Pig friend = pig(helper, new Vec3(5.5, 1, 5.5), false);
            BossFight f = BossFights.start(boss, def(helper, BossFightDef.Horde.NONE, 14), helper.absoluteVec(at),
                    "gametest").orElseThrow();
            helper.assertTrue(boss instanceof RiggedNpc, "the Great Goblin isn't rigged");
            helper.assertTrue(f.forceAttack("grab", yaw(helper, at, new Vec3(8.5, 1, 7.5))), "no grab attack");
            int hitTick = f.def().attack("grab").hitTick();
            long start = helper.getLevel().getGameTime();
            boolean[] grabbed = {false};
            String[] wrong = {null};
            helper.succeedWhen(() -> {
                long t = helper.getLevel().getGameTime() - start;
                if (!grabbed[0] && t > hitTick + 2) {
                    if (!f.held().map(victim.getUUID()::equals).orElse(false)) {
                        wrong[0] = "he didn't grab what was in front of him";
                    } else {
                        grabbed[0] = true;
                        boss.hurt(boss.damageSources().mobAttack(friend), f.def().grab().breakDamage() + 1);
                        if (f.held().isPresent()) {
                            wrong[0] = "still holding on after being hit for " + f.def().grab().breakDamage();
                        } else if (!f.staggered()) {
                            wrong[0] = "he let go but didn't stagger";
                        }
                    }
                }
                if (wrong[0] != null || grabbed[0]) {
                    BossFights.stop(boss, BossFight.Outcome.STOPPED);
                    boss.discard();
                }
                helper.assertTrue(wrong[0] == null, String.valueOf(wrong[0]));
                helper.assertTrue(grabbed[0], "waiting for the grab");
            });
        });
    }
}
