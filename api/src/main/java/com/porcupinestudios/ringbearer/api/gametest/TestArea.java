package com.porcupinestudios.ringbearer.api.gametest;

import com.porcupinestudios.ringbearer.api.RingBearerApi;
import java.lang.reflect.Field;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestInfo;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.WrappedGoal;

/**
 * Keeps the ground round a GameTest ticking. Vanilla forces only the chunks under a test's structure, so with a 1-block
 * template a mob spawned two blocks away can stand in a chunk that never ticks entities: it never moves, never picks a
 * target (2026-12-18: the Cyber cow hunting test failed so about one run in thirty, one cow never having ticked). And a
 * freshly forced chunk takes a few ticks, or many on a busy server, before its entities tick.
 * <p>
 * {@link #whenLoaded} forces the chunks under a box round the plot and runs the test's body once all of them tick
 * entities, or after most of its timeout whatever happens (so a test still fails, with its own message, rather than
 * timing out silent). The chunks stay forced: a later batch's plot can share them (see {@link TestCleanup}).
 */
public final class TestArea {
    /**
     * The least a test may wait for its chunks, in ticks; it may wait up to three quarters of its timeout. A GameTest
     * server ticks as fast as it can while chunks load at their own pace, so on a busy run a forced chunk took over 40
     * ticks to tick entities quite often (17 times in 24 test jobs, 2026-12-18). At most {@link #MAX_WAIT}.
     */
    public static final int MIN_WAIT = 40;
    /** The most a test waits for its chunks, in ticks. */
    public static final int MAX_WAIT = 600;

    private TestArea() {}

    /** Forces the chunks under the box from {@code a} to {@code b} (relative to the test, corners included). */
    public static void load(GameTestHelper helper, BlockPos a, BlockPos b) {
        ServerLevel level = helper.getLevel();
        BlockPos p = helper.absolutePos(a), q = helper.absolutePos(b);
        for (int cx = Math.min(p.getX(), q.getX()) >> 4; cx <= Math.max(p.getX(), q.getX()) >> 4; cx++) {
            for (int cz = Math.min(p.getZ(), q.getZ()) >> 4; cz <= Math.max(p.getZ(), q.getZ()) >> 4; cz++) {
                level.setChunkForced(cx, cz, true);
            }
        }
    }

    /** Whether every chunk under the box ticks entities now. */
    public static boolean ticking(GameTestHelper helper, BlockPos a, BlockPos b) {
        ServerLevel level = helper.getLevel();
        BlockPos p = helper.absolutePos(a), q = helper.absolutePos(b);
        int y = p.getY();
        for (int cx = Math.min(p.getX(), q.getX()) >> 4; cx <= Math.max(p.getX(), q.getX()) >> 4; cx++) {
            for (int cz = Math.min(p.getZ(), q.getZ()) >> 4; cz <= Math.max(p.getZ(), q.getZ()) >> 4; cz++) {
                if (!level.isPositionEntityTicking(new BlockPos((cx << 4) + 8, y, (cz << 4) + 8))) {
                    return false;
                }
            }
        }
        return true;
    }

    /**
     * Forces the box's chunks and runs {@code body} once they tick entities (at the earliest {@code minDelay} ticks
     * from now). Call it from the test function itself: every check is put in the test's schedule now, since the
     * schedule can't take new entries while it runs.
     */
    public static void whenLoaded(GameTestHelper helper, BlockPos a, BlockPos b, int minDelay, Runnable body) {
        load(helper, a, b);
        boolean[] ran = {false};
        int wait = Math.min(MAX_WAIT, Math.max(MIN_WAIT, timeout(helper) * 3 / 4));
        for (int d = Math.max(1, minDelay); d <= wait; d++) {
            boolean last = d == wait;
            helper.runAfterDelay(d, () -> {
                if (!ran[0] && (last || ticking(helper, a, b))) {
                    ran[0] = true;
                    if (!ticking(helper, a, b)) {
                        RingBearerApi.LOG.warn("[gametest] the chunks round {} still don't tick entities after {} ticks",
                                helper.absolutePos(a), wait);
                    }
                    body.run();
                }
            });
        }
    }

    /** The test's timeout in ticks ({@link #MIN_WAIT} if it can't be read). */
    private static int timeout(GameTestHelper helper) {
        try {
            for (Field f : GameTestHelper.class.getDeclaredFields()) {
                if (f.getType() == GameTestInfo.class) {
                    f.setAccessible(true);
                    return ((GameTestInfo) f.get(helper)).getTimeoutTicks();
                }
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            RingBearerApi.LOG.debug("[gametest] can't read a test's timeout", e);
        }
        return MIN_WAIT;
    }

    private static String path(Mob m) {
        var path = m.getNavigation().getPath();
        if (path == null || m.getNavigation().isDone()) {
            return "none";
        }
        return "to " + m.getNavigation().getTargetPos() + " node " + path.getNextNodeIndex() + "/" + path.getNodeCount()
                + " next " + (path.isDone() ? "-" : path.getNextNodePos()) + " reaches " + path.canReach();
    }

    /** What a mob is doing, for a failure message: where, whether it ticks, its running goals and target. */
    public static String describe(Mob m) {
        ServerLevel level = (ServerLevel) m.level();
        var t = m.getTarget();
        return m.getType().getDescriptionId() + " at " + m.blockPosition() + " alive " + m.isAlive() + " ticks "
                + m.tickCount + " ticking " + level.isPositionEntityTicking(m.blockPosition()) + " noAi " + m.isNoAi()
                + " goals " + m.goalSelector.getAvailableGoals().stream().filter(WrappedGoal::isRunning)
                        .map(g -> g.getGoal().getClass().getSimpleName()).toList()
                + " target " + (t == null ? "none" : t.getType().getDescriptionId() + "@" + t.blockPosition())
                + " path " + path(m) + " motion " + m.getDeltaMovement() + " onGround " + m.onGround() + " speed "
                + m.getSpeed() + " wants " + (m.getMoveControl().hasWanted() ? m.getMoveControl().getWantedX() + ","
                        + m.getMoveControl().getWantedZ() : "nothing")
                + (m.isPassenger() ? " riding " + m.getVehicle() : "") + (m.isLeashed() ? " leashed" : "");
    }
}
