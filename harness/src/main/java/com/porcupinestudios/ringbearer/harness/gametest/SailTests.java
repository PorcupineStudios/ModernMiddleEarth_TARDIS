package com.porcupinestudios.ringbearer.harness.gametest;

import com.porcupinestudios.ringbearer.harness.HarnessMod;
import com.porcupinestudios.ringbearer.harness.sail.KeelBlock;
import com.porcupinestudios.ringbearer.harness.sail.SailBlock;
import com.porcupinestudios.ringbearer.harness.sail.WindSource;
import dev.ryanhcode.sable.api.SubLevelAssemblyHelper;
import dev.ryanhcode.sable.companion.math.BoundingBox3i;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.joml.Vector3dc;

/**
 * Sails on a real Sable ship (harness/docs/sails.md): a 3 x 5 plank raft with a keel and a three-block fore-and-aft
 * sail, in a pool near the world origin (56 x 64, the raft to windward) (Sable's physics loses precision millions of blocks out, where tests go), a
 * fixed wind. Across the wind it sails ahead with little leeway, holding its course upright; close-hauled it gains
 * ground to windward (what tacking is made of); head to wind (in irons) it makes no way.
 */
@GameTestHolder(HarnessMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class SailTests {
    private static final String ARENA = "arena";
    private static final int TICKS = 400;
    private static int pools;

    private SailTests() {}

    /** The raft heads north (-z); the wind blows west (from the east, over the starboard beam). */
    @GameTest(template = ARENA, timeoutTicks = TICKS + 100, batch = "sails_beam")
    public static void beamReachSailsAhead(GameTestHelper helper) {
        sail(helper, new double[] {-8, 0}, true);
    }

    /** Close-hauled: the wind comes from 50 degrees off the starboard bow (past the 40 degree no-go zone). */
    @GameTest(template = ARENA, timeoutTicks = TICKS + 100, batch = "sails_close")
    public static void closeHauledGainsToWindward(GameTestHelper helper) {
        double a = Math.toRadians(50);
        sail(helper, new double[] {-8 * Math.sin(a), 8 * Math.cos(a)}, true);
    }

    /** Head to wind: the wind blows south (from dead ahead). */
    @GameTest(template = ARENA, timeoutTicks = TICKS + 100, batch = "sails_irons")
    public static void inIronsMakesNoWay(GameTestHelper helper) {
        sail(helper, new double[] {0, 8}, false);
    }

    private static void sail(GameTestHelper helper, double[] wind, boolean shouldGo) {
        ServerLevel level = helper.getLevel();
        BlockPos o = new BlockPos(-2048 - 128 * pools++, 60, -2048);
        for (int cx = (o.getX() - 8) >> 4; cx <= (o.getX() + 72) >> 4; cx++) {
            for (int cz = (o.getZ() - 8) >> 4; cz <= (o.getZ() + 72) >> 4; cz++) {
                level.setChunkForced(cx, cz, true);
                level.getChunk(cx, cz);
            }
        }
        // a stone basin 56 x 64, water 4 deep
        for (int x = -1; x <= 56; x++) {
            for (int z = -1; z <= 64; z++) {
                boolean wall = x < 0 || x > 55 || z < 0 || z > 63;
                level.setBlock(o.offset(x, 0, z), Blocks.STONE.defaultBlockState(), 2);
                for (int y = 1; y <= 5; y++) {
                    level.setBlock(o.offset(x, y, z), wall && y <= 4 ? Blocks.STONE.defaultBlockState()
                            : y <= 4 ? Blocks.WATER.defaultBlockState() : Blocks.AIR.defaultBlockState(), 2);
                }
            }
        }
        // the raft near the south end, its deck on the water, heading north
        BlockPos deck = o.offset(42, 4, 50); // to windward: room to make leeway without meeting the wall
        List<BlockPos> blocks = new ArrayList<>();
        for (int x = 0; x < 3; x++) {
            for (int z = 0; z < 5; z++) {
                level.setBlock(deck.offset(x, 0, z), Blocks.OAK_PLANKS.defaultBlockState(), 2);
                blocks.add(deck.offset(x, 0, z));
            }
        }
        for (int z = 1; z <= 3; z++) {
            BlockPos k = deck.offset(1, -1, z);
            level.setBlock(k, HarnessMod.KEEL.get().defaultBlockState().setValue(KeelBlock.FACING, Direction.NORTH), 2);
            blocks.add(k);
        }
        for (int y = 1; y <= 3; y++) {
            BlockPos s = deck.offset(1, y, 2);
            level.setBlock(s, HarnessMod.FORE_AND_AFT_SAIL.get().defaultBlockState()
                    .setValue(SailBlock.FACING, Direction.NORTH), 2);
            blocks.add(s);
        }
        ServerSubLevel ship = SubLevelAssemblyHelper.assembleBlocks(level, deck.offset(1, 0, 2), blocks,
                new BoundingBox3i(deck.getX(), deck.getY() - 1, deck.getZ(), deck.getX() + 2, deck.getY() + 3,
                        deck.getZ() + 4));
        if (ship == null) {
            helper.fail("the raft didn't assemble");
            return;
        }
        WindSource.override = wind;
        Vector3dc start = new org.joml.Vector3d(ship.logicalPose().position());
        helper.runAtTickTime(TICKS, () -> {
            WindSource.override = null;
            Vector3dc end = ship.logicalPose().position();
            double ahead = start.z() - end.z(); // north
            double leeway = Math.abs(end.x() - start.x());
            var bow = ship.logicalPose().transformNormal(new org.joml.Vector3d(0, 0, -1));
            double yaw = Math.toDegrees(Math.atan2(bow.x, -bow.z));
            double heel = Math.toDegrees(Math.asin(Math.clamp(ship.logicalPose().transformNormal(
                    new org.joml.Vector3d(1, 0, 0)).y, -1, 1)));
            com.mojang.logging.LogUtils.getLogger().info("[sails] wind {} {}: {} blocks ahead, {} sideways in {} ticks;"
                    + " heading {} deg off north (+ east), heel {} deg", wind[0], wind[1], Math.round(ahead * 10) / 10.0,
                    Math.round(leeway * 10) / 10.0, TICKS, Math.round(yaw), Math.round(heel));
            if (shouldGo) {
                // ground gained toward where the wind comes from
                double w = Math.hypot(wind[0], wind[1]);
                double upwind = -((end.x() - start.x()) * wind[0] + (end.z() - start.z()) * wind[1]) / w;
                com.mojang.logging.LogUtils.getLogger().info("[sails] {} blocks to windward", Math.round(upwind * 10) / 10.0);
                helper.assertTrue(ahead > 4, "the raft didn't sail ahead: " + ahead);
                helper.assertTrue(leeway < ahead * 0.4, "leeway over ~20 degrees: " + leeway + " against " + ahead);
                helper.assertTrue(Math.abs(yaw) < 25, "the raft didn't hold its course: " + yaw);
                helper.assertTrue(Math.abs(heel) < 30, "the raft heeled over: " + heel);
                if (Math.abs(wind[1]) > 1e-3 && wind[1] > 0) {
                    helper.assertTrue(upwind > 2, "close-hauled, the raft didn't gain to windward: " + upwind);
                }
            } else {
                helper.assertTrue(ahead < 1.5, "the raft sailed into the wind: " + ahead);
            }
            helper.succeed();
        });
    }
}
