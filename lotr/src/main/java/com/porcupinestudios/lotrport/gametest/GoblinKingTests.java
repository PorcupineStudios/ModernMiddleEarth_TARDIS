package com.porcupinestudios.lotrport.gametest;

import com.porcupinestudios.lotrport.LotrPort;
import com.porcupinestudios.lotrport.npc.LotrNpc;
import com.porcupinestudios.lotrport.npc.NpcData;
import com.porcupinestudios.lotrport.npc.RiggedNpc;
import com.porcupinestudios.lotrport.npc.behaviour.ThroneBehaviour;
import com.porcupinestudios.ringbearer.api.rig.Rigs;
import com.porcupinestudios.lotrport.world.delve.DelveFeature;
import com.porcupinestudios.lotrport.world.delve.GoblinRules;
import com.porcupinestudios.lotrport.world.delve.ThroneKings;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * The Great Goblin, king of Goblin Town (Aaron 2026-12-02: "make him sit on his throne typically, rarely but
 * occasionally getting up and walking around ... make him the right size (pretty large) ... make him respawn if
 * killed or if he dies after 5 minutes"). Done when: he is a big rigged creature with a seat pose; Goblin Town's plan
 * has his seat on the dais and a walk round the court, all with head room; seated on a throne he stays sat, gets up,
 * walks his loop and comes back to sit facing out again; when he dies a new king takes the seat after the throne's
 * respawn time (5 minutes in the data), not before.
 */
@GameTestHolder(LotrPort.MOD_ID)
@PrefixGameTestTemplate(false)
public final class GoblinKingTests {
    private static final String EMPTY = "empty";
    private static final ResourceLocation KING = LotrPort.id("great_goblin");

    private GoblinKingTests() {}

    @GameTest(template = EMPTY, batch = "goblin_king")
    public static void greatGoblinIsABigRiggedKing(GameTestHelper helper) {
        helper.assertTrue(NpcData.type(KING).isPresent(), "no NPC type great_goblin");
        helper.assertTrue(Rigs.rigged(KING), "the Great Goblin has no rig");
        ThroneKings.Def def = ThroneKings.defs().get(LotrPort.id("great_goblin"));
        helper.assertTrue(def != null, "no throne_kings/great_goblin.json");
        helper.assertTrue(def.respawnTicks() == 6000, "the king comes back after " + def.respawnTicks()
                + " ticks, not 5 minutes");
        helper.assertTrue(def.delve().equals(LotrPort.id("goblin_town")), "his throne isn't Goblin Town's");
        ThrownTests.inLoadedArea(helper, 4, 4, () -> {
            Vec3 at = helper.absoluteVec(new Vec3(2.5, 2, 2.5));
            LotrNpc npc = LotrNpc.spawn(helper.getLevel(), KING, at.x, at.y, at.z).orElseThrow();
            npc.setNoAi(true);
            helper.assertTrue(npc instanceof RiggedNpc, "the Great Goblin isn't drawn on his rig");
            RiggedNpc king = (RiggedNpc) npc;
            helper.assertTrue(king.skeleton() != null && king.skeleton().def.seat().isPresent(),
                    "the Great Goblin's rig has no seat pose");
            helper.assertTrue(npc.getBbHeight() > 4f && npc.getBbHeight() < 5.5f,
                    "the Great Goblin is " + npc.getBbHeight() + " high, not about 4.5");
            npc.discard();
            helper.succeed();
        });
    }

    /** Goblin Town's plan seats him on the dais and walks him round his court, with room for his crown. */
    @GameTest(template = EMPTY, batch = "delves", timeoutTicks = 400)
    public static void goblinKingHasHisCourt(GameTestHelper helper) {
        var town = DelveFeature.config(helper.getLevel().getServer(), LotrPort.id("goblin_town")).orElseThrow();
        String wrong = GoblinRules.checkThrone(town.spec().getAsJsonObject(), helper.getLevel().getSeed(),
                DelveFeature.ground());
        if (wrong != null) {
            helper.fail("the Great Goblin's court: " + wrong);
        }
        helper.succeed();
    }

    /**
     * A throne built here, facing north: a slab seat, a log back behind it; the floor round it is his court. Returns
     * his home: where he stands to sit, on the floor 0.85 forward of the slab's middle, and a loop of six points.
     */
    private static ThroneBehaviour.Home court(GameTestHelper helper, String key) {
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
                for (int y = 2; y < 10; y++) {
                    helper.setBlock(new BlockPos(x, y, z), Blocks.AIR);
                }
            }
        }
        for (int x = 6; x <= 9; x++) {
            helper.setBlock(new BlockPos(x, 2, 11), Blocks.DARK_OAK_SLAB.defaultBlockState()
                    .setValue(SlabBlock.TYPE, SlabType.BOTTOM));
        }
        for (int x = 5; x <= 10; x++) {
            for (int y = 2; y <= 7; y++) {
                helper.setBlock(new BlockPos(x, y, 12), Blocks.DARK_OAK_LOG);
            }
        }
        Vec3 seat = helper.absoluteVec(new Vec3(8.0, 2.0, 10.65));
        List<Vec3> walk = new ArrayList<>();
        for (double[] p : new double[][] {{8, 7.5}, {3.5, 7.5}, {3.5, 3.5}, {8, 3.5}, {12.5, 3.5}, {12.5, 7.5}}) {
            walk.add(helper.absoluteVec(new Vec3(p[0], 2, p[1])));
        }
        // facing north (-z) whichever way the test structure turned; the seat's yaw is the way out over the court
        Vec3 front = helper.absoluteVec(new Vec3(8.0, 2.0, 5));
        float yaw = (float) Math.toDegrees(Math.atan2(-(front.x - seat.x), front.z - seat.z));
        return new ThroneBehaviour.Home(key, seat, yaw, List.copyOf(walk));
    }

    private static double flat(Vec3 a, Vec3 b) {
        return Math.hypot(a.x - b.x, a.z - b.z);
    }

    /** Seated, he stays sat; told to walk he gets up, walks part of his loop, comes back and sits down facing out. */
    @GameTest(template = EMPTY, batch = "goblin_king_walk", timeoutTicks = 4000)
    public static void goblinKingWalksHisCourtAndSitsAgain(GameTestHelper helper) {
        ThrownTests.inLoadedArea(helper, 15, 15, () -> {
            ServerLevel level = helper.getLevel();
            String key = "gametest_walk_" + helper.absolutePos(BlockPos.ZERO).asLong();
            ThroneBehaviour.Home home = court(helper, key);
            ThroneKings.Def def = new ThroneKings.Def(LotrPort.id("goblin_town"), KING, 6000, 96, 0.85f);
            LotrNpc king = ThroneKings.seat(level, key, def, home, true);
            helper.assertTrue(king != null, "no king was seated");
            // checked each tick inside succeedWhen: onEachTick or runAfterDelay here would add to the test's tick
            // map while the game iterates it (this body runs from runAfterDelay), which crashes the server
            boolean[] left = {false};
            int[] sat = {0};
            String[] wrong = {null};
            helper.succeedWhen(() -> {
                if (wrong[0] == null && !king.isAlive()) {
                    wrong[0] = "the king died: " + king.getLastDamageSource();
                }
                if (wrong[0] == null && ThroneBehaviour.sitProgress(king) >= 1 && sat[0] < 40) {
                    if (flat(king.position(), home.seat()) > 0.3) {
                        wrong[0] = "seated off his seat: " + king.position() + " vs " + home.seat();
                    }
                    if (++sat[0] == 40 && !left[0]) { // sat still for two seconds: now off for a walk
                        ThroneBehaviour.walkNow(king);
                    }
                }
                if (flat(king.position(), home.seat()) > 2.5) {
                    left[0] = true;
                }
                helper.assertTrue(wrong[0] == null, String.valueOf(wrong[0]));
                helper.assertTrue(left[0], "he hasn't walked off yet: " + ThroneBehaviour.phase(king).orElse("-")
                        + " at " + king.position());
                helper.assertTrue(ThroneBehaviour.seated(king) && ThroneBehaviour.sitProgress(king) >= 1,
                        "not sat back down yet: " + ThroneBehaviour.phase(king).orElse("-") + " at "
                                + king.position());
                helper.assertTrue(flat(king.position(), home.seat()) < 0.3, "sat down off his seat: "
                        + king.position() + " vs " + home.seat());
                float off = Math.abs(net.minecraft.util.Mth.wrapDegrees(king.getYRot() - home.yaw()));
                helper.assertTrue(off < 6, "sat facing " + king.getYRot() + ", not " + home.yaw());
                king.discard();
            });
        });
    }

    /** He dies: the seat stays empty for the throne's respawn time, then a new king sits there. */
    @GameTest(template = EMPTY, batch = "goblin_king_respawn", timeoutTicks = 400)
    public static void goblinKingComesBackAfterHisTime(GameTestHelper helper) {
        ThrownTests.inLoadedArea(helper, 15, 15, () -> {
            ServerLevel level = helper.getLevel();
            String key = "gametest_respawn_" + helper.absolutePos(BlockPos.ZERO).asLong();
            ThroneBehaviour.Home home = court(helper, key);
            ThroneKings.Def def = new ThroneKings.Def(LotrPort.id("goblin_town"), KING, 100, 96, 0.85f);
            LotrNpc first = ThroneKings.seat(level, key, def, home, true);
            helper.assertTrue(first != null, "no king was seated");
            UUID firstId = first.getUUID();
            helper.assertTrue(ThroneKings.seat(level, key, def, home, false) == first,
                    "a second king while the first lives");
            first.kill();
            long diedAt = level.getGameTime();
            // timed inside succeedWhen, not runAfterDelay (see goblinKingWalksHisCourtAndSitsAgain)
            String[] wrong = {null};
            boolean[] early = {false};
            helper.succeedWhen(() -> {
                long t = level.getGameTime() - diedAt;
                if (t >= 40 && !early[0]) {
                    early[0] = true;
                    if (ThroneKings.get(level).king(key).map(ThroneKings.King::diedAt).orElse(-1L) < diedAt) {
                        wrong[0] = "his death wasn't recorded";
                    } else if (ThroneKings.seat(level, key, def, home, false) != null) {
                        wrong[0] = "a new king before the respawn time";
                    }
                }
                helper.assertTrue(wrong[0] == null, String.valueOf(wrong[0]));
                helper.assertTrue(t >= 110, "waiting out the respawn time");
                LotrNpc next = ThroneKings.seat(level, key, def, home, false);
                helper.assertTrue(next != null && next.isAlive(), "no new king after the respawn time");
                helper.assertTrue(!next.getUUID().equals(firstId), "the dead king came back");
                helper.assertTrue(ThroneBehaviour.seated(next), "the new king isn't sitting");
                helper.assertTrue(flat(next.position(), home.seat()) < 0.3, "the new king isn't on the seat");
                next.discard();
            });
        });
    }
}
