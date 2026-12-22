package com.porcupinestudios.stormlight.gametest;

import com.mojang.authlib.GameProfile;
import com.porcupinestudios.stormlight.StormlightArchive;
import com.porcupinestudios.stormlight.entity.fauna.Fauna;
import com.porcupinestudios.stormlight.entity.fauna.Shalebuck;
import com.porcupinestudios.stormlight.entity.fauna.ShalebuckHerd;
import com.porcupinestudios.stormlight.entity.fauna.ShalebuckMound;
import com.porcupinestudios.stormlight.weather.Highstorms;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Shalebucks' done-when (docs/plans/roshar-fauna.md, Shalebucks): a wild herd spawns whole; it crosses broken ground
 * together; three or more locked make a calm that grows with their number, where the young and players are safe, and
 * fewer make none; a wild herd runs from a crouching player in clear weather but bears one while it readies for a
 * storm; three storms sat out tame it to everyone, and it follows food; a blow breaks the mound.
 */
@GameTestHolder(StormlightArchive.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ShalebuckTests {
    private ShalebuckTests() {}

    private static void floor(GameTestHelper helper, int x1, int z1) {
        // an earlier test's herd in the next plot is near enough to join; every test here has a batch to itself
        List<Shalebuck> left = new ArrayList<>();
        helper.getLevel().getAllEntities().forEach(e -> {
            if (e instanceof Shalebuck s) {
                left.add(s);
            }
        });
        left.forEach(Shalebuck::discard);
        for (int x = 0; x <= x1; x++) {
            for (int z = 0; z <= z1; z++) {
                helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
            }
        }
    }

    /** One herd: {@code grown} of them and {@code young}, round a place (absolute positions, so rotation can't matter). */
    private static List<Shalebuck> herd(GameTestHelper helper, int grown, int young, Vec3 at) {
        List<Shalebuck> out = new ArrayList<>();
        Vec3 c = helper.absoluteVec(at);
        for (int i = 0; i < grown + young; i++) {
            Shalebuck s = Fauna.SHALEBUCK.get().create(helper.getLevel());
            s.moveTo(c.x + (i % 3) * 2 - 2, c.y, c.z + i / 3 * 2 - 2, 0, 0);
            s.setBaby(i >= grown);
            s.setPersistenceRequired();
            helper.getLevel().addFreshEntity(s);
            out.add(s);
        }
        return out;
    }

    /** Clear weather for as long as the test says so, whatever the level's. */
    private static ShalebuckHerd clear(List<Shalebuck> of) {
        ShalebuckHerd h = of.get(0).herd();
        h.setStorm(1e9);
        return h;
    }

    /** A survival player in the level's player list (the helper's own is creative, which animals ignore). */
    private static ServerPlayer player(GameTestHelper helper, Vec3 absolute) {
        var server = helper.getLevel().getServer();
        CommonListenerCookie cookie = CommonListenerCookie.createInitial(
                new GameProfile(UUID.randomUUID(), "test-herder"), false);
        ServerPlayer p = new ServerPlayer(server, helper.getLevel(), cookie.gameProfile(), cookie.clientInformation());
        Connection c = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(c);
        server.getPlayerList().placeNewPlayer(c, p, cookie);
        p.setGameMode(GameType.SURVIVAL);
        p.moveTo(absolute.x, absolute.y, absolute.z, 0, 0);
        return p;
    }

    private static void leave(GameTestHelper helper, ServerPlayer p) {
        helper.getLevel().getServer().getPlayerList().remove(p);
    }

    private static int alive(List<Shalebuck> of) {
        return (int) of.stream().filter(Shalebuck::isAlive).count();
    }

    /** The calm's size for each number locked, and neighbours always half a shell band apart front to back. */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void theCalmGrowsWithEveryOneThatLocks(GameTestHelper helper) {
        double[][] want = {{3, 3, 2}, {4, 4, 2}, {5, 4, 3}, {6, 5, 3}, {9, 7, 4}, {12, 9, 5}};
        for (double[] w : want) {
            AABB calm = ShalebuckMound.zone(Vec3.ZERO, (int) w[0], numbers());
            helper.assertTrue(Math.abs(calm.getZsize() - w[1]) < 0.02 && Math.abs(calm.getXsize() - w[2]) < 0.02,
                    (int) w[0] + " locked: " + calm.getZsize() + " wide, " + calm.getXsize() + " deep");
        }
        for (int n = 3; n <= 12; n++) {
            List<ShalebuckMound.Place> p = ShalebuckMound.places(n, numbers());
            helper.assertTrue(p.size() == n, n + " places: " + p.size());
            for (int i = 1; i < n; i++) {
                if (p.get(i).row() == p.get(i - 1).row()) {
                    double step = Math.abs(p.get(i).x() - p.get(i - 1).x());
                    helper.assertTrue(Math.abs(step - 0.22) < 1e-6, n + " locked: neighbours " + step + " apart");
                }
            }
        }
        helper.succeed();
    }

    private static java.util.function.ToDoubleBiFunction<String, Double> numbers() {
        return (key, fallback) -> com.porcupinestudios.stormlight.entity.fauna.FaunaTuning.of("shalebuck").num(key, fallback);
    }

    /** The one the world spawns brings the rest: five grown or more, with young, all one herd. */
    @GameTest(template = "chasm", timeoutTicks = 60, batch = "shalebucks_spawn")
    public static void aWildHerdSpawnsWhole(GameTestHelper helper) {
        floor(helper, 21, 35);
        Shalebuck first = herd(helper, 1, 0, new Vec3(11, 2, 17)).get(0);
        first.finalizeSpawn(helper.getLevel(), helper.getLevel().getCurrentDifficultyAt(first.blockPosition()),
                MobSpawnType.NATURAL, null);
        helper.runAtTickTime(20, () -> {
            var all = first.herd().members();
            long grown = all.stream().filter(s -> !s.isBaby()).count();
            helper.assertTrue(grown >= 5 && all.size() > grown, grown + " grown of " + all.size());
            helper.assertTrue(!first.herd().tame(), "a wild herd is tame");
            all.forEach(s -> s.discard());
            helper.succeed();
        });
    }

    /**
     * An obstacle course: a wall with one gap, a ledge up and down, boulders, a second gap on the other side. The whole
     * herd, young and all, gets to the far end, and it never strings out.
     */
    @GameTest(template = "chasm", timeoutTicks = 1500, batch = "shalebucks_course")
    public static void theHerdCrossesAnObstacleCourseTogether(GameTestHelper helper) {
        floor(helper, 21, 35);
        for (int x = 0; x <= 21; x++) {
            for (int y = 2; y <= 4; y++) {
                if (x < 5 || x > 7) {
                    helper.setBlock(new BlockPos(x, y, 10), Blocks.STONE); // a wall, a gap at one side
                }
                if (x < 14 || x > 16) {
                    helper.setBlock(new BlockPos(x, y, 25), Blocks.STONE); // and one at the other
                }
            }
            for (int z = 14; z <= 17; z++) {
                helper.setBlock(new BlockPos(x, 2, z), Blocks.STONE); // a ledge
            }
        }
        for (int[] b : new int[][] {{8, 21}, {12, 20}, {4, 21}, {17, 21}}) {
            for (int k = 0; k < 8; k++) {
                helper.setBlock(new BlockPos(b[0] + k % 2, 2 + k / 4, b[1] + k / 2 % 2), Blocks.ANDESITE);
            }
        }
        List<Shalebuck> of = herd(helper, 6, 2, new Vec3(11, 2, 5));
        Vec3 end = helper.absoluteVec(new Vec3(11, 2, 31));
        double[] widest = {0};
        helper.runAtTickTime(5, () -> {
            clear(of).setTame(true);
            of.get(0).herd().tune("wait_ticks", 1e6); // nobody may be left behind to get on
            of.get(0).herd().drive(List.of(end));
        });
        helper.onEachTick(() -> {
            if (helper.getTick() > 10) {
                widest[0] = Math.max(widest[0], of.get(0).herd().spread());
            }
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(helper.getTick() > 20, "not yet");
            StringBuilder where = new StringBuilder();
            boolean all = true;
            for (Shalebuck s : of) {
                double d = s.position().distanceTo(end);
                all &= along(helper, s) > 26.5;
                where.append(String.format(" %.0f", d));
            }
            helper.assertTrue(all, "still to come (" + of.get(0).herd().report() + "):" + where + " toward " + end);
            helper.assertTrue(widest[0] < 16, "it strung out " + widest[0] + " blocks from its middle");
        });
    }

    /** How far along the plot's length it is, whichever way the plot is turned. */
    private static double along(GameTestHelper helper, Shalebuck s) {
        Vec3 from = helper.absoluteVec(new Vec3(11, 2, 0));
        return s.position().subtract(from).dot(helper.absoluteVec(new Vec3(11, 2, 1)).subtract(from));
    }

    /** A bridge three wide over a drop: they go over in file, nobody is shouldered off, and all come out the far side. */
    @GameTest(template = "chasm", timeoutTicks = 1200, batch = "shalebucks_bridge")
    public static void theHerdFilesOverANarrowBridge(GameTestHelper helper) {
        floor(helper, 21, 35);
        for (int z = 0; z <= 34; z++) {
            for (int x = z > 11 && z < 19 ? 10 : 0; x <= (z > 11 && z < 19 ? 12 : 21); x++) {
                for (int y = 2; y <= 5; y++) {
                    helper.setBlock(new BlockPos(x, y, z), Blocks.STONE);
                }
            }
        }
        List<Shalebuck> of = herd(helper, 7, 2, new Vec3(8, 6, 5));
        Vec3 end = helper.absoluteVec(new Vec3(11, 6, 29));
        double deck = helper.absoluteVec(new Vec3(0, 6, 0)).y;
        helper.runAtTickTime(5, () -> {
            clear(of).setTame(true);
            of.get(0).herd().tune("wait_ticks", 1e6); // nobody may be left behind to get on
            of.get(0).herd().drive(List.of(end));
        });
        helper.onEachTick(() -> {
            for (Shalebuck s : of) {
                helper.assertTrue(helper.getTick() < 5 || s.getY() > deck - 0.6, "one fell off the bridge");
            }
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(helper.getTick() > 20, "not yet");
            for (Shalebuck s : of) {
                helper.assertTrue(along(helper, s) > 19.5, "still to come (" + s.herd().state() + ")");
            }
        });
    }

    /** Two walls close together with gaps at opposite ends: a tight double turn, and no standoff in the lane between. */
    @GameTest(template = "chasm", timeoutTicks = 1000, batch = "shalebucks_zigzag")
    public static void theHerdTurnsTwiceBetweenWalls(GameTestHelper helper) {
        floor(helper, 21, 35);
        for (int x = 0; x <= 21; x++) {
            for (int y = 2; y <= 4; y++) {
                for (int d = 0; d < 2; d++) {
                    if (x < 2 || x > 4) {
                        helper.setBlock(new BlockPos(x, y, 12 + d), Blocks.STONE);
                    }
                    if (x < 17 || x > 19) {
                        helper.setBlock(new BlockPos(x, y, 21 + d), Blocks.STONE);
                    }
                }
            }
        }
        List<Shalebuck> of = herd(helper, 7, 2, new Vec3(8, 2, 5));
        Vec3 end = helper.absoluteVec(new Vec3(11, 2, 29));
        helper.runAtTickTime(5, () -> {
            clear(of).setTame(true);
            of.get(0).herd().tune("wait_ticks", 1e6); // nobody may be left behind to get on
            of.get(0).herd().drive(List.of(end));
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(helper.getTick() > 20, "not yet");
            StringBuilder where = new StringBuilder();
            boolean all = true;
            for (Shalebuck s : of) {
                double d = s.position().distanceTo(end);
                all &= along(helper, s) > 23.5;
                where.append(String.format(" %.0f", d));
            }
            helper.assertTrue(all, "still to come (" + of.get(0).herd().report() + "):" + where + " toward " + end);
        });
    }

    /**
     * A storm: four lock and their young huddle behind them, and all live through it, a player with them; two grown and
     * a young one have no mound and die in seconds.
     */
    @GameTest(template = "chasm", timeoutTicks = 900, batch = "shalebucks_storm")
    public static void lockedShellsKeepTheYoungAlive(GameTestHelper helper) {
        floor(helper, 21, 35);
        List<Shalebuck> many = herd(helper, 4, 2, new Vec3(11, 2, 8));
        List<Shalebuck> few = herd(helper, 2, 1, new Vec3(11, 2, 29));
        ServerPlayer[] p = {null};
        helper.runAtTickTime(3, () -> {
            helper.assertTrue(many.get(0).herd() != few.get(0).herd(), "two herds became one");
            for (List<Shalebuck> h : List.of(many, few)) {
                h.get(0).herd().tune("merge_radius", 0);
                h.get(0).herd().setStorm(100.0);
            }
        });
        helper.runAtTickTime(400, () -> {
            ShalebuckHerd h = many.get(0).herd();
            helper.assertTrue(h.lockedTogether() == 4 && h.calms().size() == 1,
                    h.lockedTogether() + " locked, " + h.calms().size() + " calms, " + h.state());
            helper.assertTrue(many.get(0).hemLit(), "the hems don't glow");
            helper.assertTrue(few.get(0).herd().lockedTogether() == 0, "two made a mound");
            for (int i = 4; i < 6; i++) {
                helper.assertTrue(h.calms().get(0).contains(many.get(i).position()) && many.get(i).rig().seated(),
                        "a young one isn't huddled in the calm");
            }
            p[0] = player(helper, h.calms().get(0).getCenter().with(net.minecraft.core.Direction.Axis.Y, many.get(0).getY()));
            helper.assertTrue(Highstorms.exposure(helper.getLevel(), p[0]) == 0, "the player isn't sheltered");
            p[0].moveTo(p[0].getX() - 6, p[0].getY(), p[0].getZ());
            helper.assertTrue(Highstorms.exposure(helper.getLevel(), p[0]) > 0.5,
                    "the calm reaches too far: " + Highstorms.exposure(helper.getLevel(), p[0]));
            leave(helper, p[0]);
            many.get(0).herd().setStorm(0.0);
            few.get(0).herd().setStorm(0.0);
        });
        helper.runAtTickTime(640, () -> {
            helper.assertTrue(alive(many) == 6, alive(many) + " of 6 lived behind the mound");
            helper.assertTrue(alive(few) == 0, alive(few) + " of 3 lived in the open");
            many.get(0).herd().setStorm(1e9);
        });
        helper.runAtTickTime(700, () -> {
            helper.assertTrue(many.get(0).herd().lockedTogether() == 0 && !many.get(0).hemLit(), "still locked after it");
            helper.succeed();
        });
    }

    /** In clear weather a wild herd runs from a player even crouched; a tame one doesn't mind them. */
    @GameTest(template = "chasm", timeoutTicks = 300, batch = "shalebucks_fear")
    public static void aWildHerdRunsFromACrouchingPlayer(GameTestHelper helper) {
        floor(helper, 21, 35);
        List<Shalebuck> of = herd(helper, 5, 1, new Vec3(11, 2, 8));
        ServerPlayer[] p = {null};
        helper.runAtTickTime(5, () -> {
            clear(of).setTame(true);
            p[0] = player(helper, helper.absoluteVec(new Vec3(11, 2, 13)));
            p[0].setPose(Pose.CROUCHING);
        });
        helper.runAtTickTime(60, () -> {
            helper.assertTrue(of.get(0).herd().settled(), "a tame herd took fright: " + of.get(0).herd().state());
            of.get(0).herd().setTame(false);
        });
        helper.runAtTickTime(75, () -> helper.assertTrue(of.get(0).herd().state() == ShalebuckHerd.State.ALARM,
                "no alarm at a crouching player: " + of.get(0).herd().state()));
        helper.runAtTickTime(110, () -> {
            var state = of.get(0).herd().state();
            leave(helper, p[0]);
            helper.assertTrue(state == ShalebuckHerd.State.STAMPEDE, "it didn't run: " + state);
            helper.succeed();
        });
    }

    /**
     * While it readies for a storm a wild herd bears a player crouched behind it; one who stands there scares it off.
     */
    @GameTest(template = "chasm", timeoutTicks = 900, batch = "shalebucks_sneak")
    public static void aReadyingHerdBearsAQuietPlayer(GameTestHelper helper) {
        floor(helper, 21, 35);
        List<Shalebuck> of = herd(helper, 5, 1, new Vec3(11, 2, 17));
        ServerPlayer[] p = {null};
        helper.runAtTickTime(3, () -> of.get(0).herd().setStorm(1000.0));
        helper.runAtTickTime(300, () -> {
            ShalebuckHerd h = of.get(0).herd();
            helper.assertTrue(h.lockedTogether() == 5, h.lockedTogether() + " locked");
            AABB calm = h.calms().get(0);
            p[0] = player(helper, new Vec3(calm.minX + 0.5, of.get(0).getY(), calm.getCenter().z));
            p[0].setPose(Pose.CROUCHING);
        });
        helper.runAtTickTime(560, () -> {
            helper.assertTrue(of.get(0).herd().lockedTogether() == 5 && of.get(0).herd().wariness() < 0.1,
                    "a quiet player scared it: " + of.get(0).herd().wariness());
            p[0].setPose(Pose.STANDING);
            p[0].setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
        });
        double[] most = {0};
        helper.onEachTick(() -> most[0] = Math.max(most[0], of.get(0).herd() == null ? 0 : of.get(0).herd().wariness()));
        helper.runAtTickTime(700, () -> {
            boolean ran = of.get(0).herd().lockedTogether() == 0;
            leave(helper, p[0]);
            helper.assertTrue(ran, "it bore a standing player with a sword: " + of.get(0).herd().wariness()
                    + " " + of.get(0).herd().state() + " locked " + of.get(0).herd().lockedTogether() + " most " + most[0]
                    + " " + p[0].isAlive() + p[0].getPose() + " " + p[0].distanceTo(of.get(0)) + EntitySelector.NO_CREATIVE_OR_SPECTATOR.test(p[0]));
            helper.succeed();
        });
    }

    /** Three storms sat out in the calm tame the herd, to everyone; then it follows whoever holds rockbud. */
    @GameTest(template = "chasm", timeoutTicks = 2400, batch = "shalebucks_tame")
    public static void threeStormsTameTheHerd(GameTestHelper helper) {
        floor(helper, 21, 35);
        List<Shalebuck> of = herd(helper, 4, 1, new Vec3(11, 2, 10));
        ServerPlayer[] p = {null};
        for (int k = 0; k < 3; k++) {
            int t = 3 + k * 400;
            int storm = k + 1;
            helper.runAtTickTime(t, () -> of.get(0).herd().setStorm(200.0));
            helper.runAtTickTime(t + 280, () -> {
                ShalebuckHerd h = of.get(0).herd();
                helper.assertTrue(h.lockedTogether() == 4, "storm " + storm + ": " + h.lockedTogether() + " locked");
                Vec3 at = new Vec3(h.calms().get(0).minX + 0.4, of.get(0).getY(), h.calms().get(0).getCenter().z);
                if (p[0] == null) {
                    p[0] = player(helper, at);
                }
                p[0].moveTo(at);
                p[0].setPose(Pose.CROUCHING);
                h.setStorm(0.0);
            });
            helper.runAtTickTime(t + 340, () -> {
                of.get(0).herd().setStorm(1e9);
            });
            helper.runAtTickTime(t + 345, () -> {
                ShalebuckHerd h = of.get(0).herd();
                helper.assertTrue(h.storms() == storm, "storm " + storm + " counted as " + h.storms());
                helper.assertTrue(h.tame() == (storm == 3), "tame after " + storm + ": " + h.tame());
            });
        }
        Vec3 far = helper.absoluteVec(new Vec3(11, 2, 28));
        helper.runAtTickTime(1200, () -> {
            p[0].setPose(Pose.STANDING);
            p[0].moveTo(of.get(0).herd().middle().add(far.subtract(of.get(0).herd().middle()).normalize().scale(8)));
            p[0].setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(BuiltInRegistries.ITEM.get(StormlightArchive.id("rockbud"))));
        });
        for (int i = 0; i < 6; i++) {
            helper.runAtTickTime(1260 + i * 60, () -> {
                Vec3 way = far.subtract(p[0].position());
                if (way.length() > 3) {
                    p[0].moveTo(p[0].position().add(way.normalize().scale(3)));
                }
            });
        }
        helper.runAtTickTime(1900, () -> {
            double d = of.get(0).herd().middle().distanceTo(far);
            String who = " " + of.get(0).herd().report() + " toward " + far;
            leave(helper, p[0]);
            helper.assertTrue(d < 9, "it didn't follow the food: " + d + " off, " + of.get(0).herd().state() + who);
            helper.assertTrue(of.stream().allMatch(Shalebuck::tame), "one of them is still wild");
            helper.succeed();
        });
    }

    /** A blow on one breaks the mound and loses what trust a wild herd had. */
    @GameTest(template = "chasm", timeoutTicks = 400, batch = "shalebucks_blow")
    public static void aBlowBreaksTheMound(GameTestHelper helper) {
        floor(helper, 21, 35);
        List<Shalebuck> of = herd(helper, 4, 0, new Vec3(11, 2, 17));
        helper.runAtTickTime(3, () -> of.get(0).herd().setStorm(1000.0));
        helper.runAtTickTime(250, () -> {
            helper.assertTrue(of.get(0).herd().lockedTogether() == 4, of.get(0).herd().lockedTogether() + " locked");
            ServerPlayer p = player(helper, of.get(0).position().add(2, 0, 0));
            of.get(0).hurt(p.damageSources().playerAttack(p), 1f);
            leave(helper, p);
            helper.assertTrue(of.get(0).herd().lockedTogether() == 0 && of.get(0).herd().storms() == 0
                    && of.get(0).herd().state() == ShalebuckHerd.State.STAMPEDE, "the mound held: " + of.get(0).herd().state());
            helper.succeed();
        });
    }
}
