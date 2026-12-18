package com.porcupinestudios.ringbearer.api.navigation;

import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.level.pathfinder.PathFinder;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.pathfinder.PathfindingContext;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.Target;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.AABB;

/**
 * Ground navigation for big creatures (phase 1 of {@code docs/plans/large-creature-navigation.md}): a mob returns this
 * from {@code createNavigation}. While its {@link SizeProfile} applies:
 * <ul>
 * <li>blocks of the profile's {@code crush} tag count as open in its paths, and it breaks them as it walks into them
 * (under {@code mobGriefing}; with the rule off they stay solid in its paths);</li>
 * <li>it steps up the profile's {@code step} times its size;</li>
 * <li>its paths are planned for where its body really stands: vanilla plans a wide mob's path for a footprint whose
 * corner, not middle, is under the mob (half its width off to +x +z), so every path started with a diagonal lurch and
 * ended beside its goal ({@link Evaluator#getStart}, {@link Evaluator#getTarget});</li>
 * <li>it passes a path node once its middle is within half its width of the spot it was heading for (vanilla compares
 * against the node's corner block, so a wide mob going -x or -z had to reach the far edge, and hovered there), and
 * once it has gone past a node on the way to the next;</li>
 * <li>when it makes no progress it works its path out again, then backs off and tries once more, then gives up
 * (vanilla's stuck check just drops the path);</li>
 * <li>its path goes to every client watching it ({@link PathSync}), which steers the body along it between the
 * server's position updates ({@link Steering}), so a big body walks smoothly instead of lurching from update to
 * update.</li>
 * </ul>
 * Otherwise it is vanilla's ground navigation.
 */
public class LargeNavigation extends GroundPathNavigation {
    /** Blocks it may break a tick, so a wall of leaves doesn't vanish at once. */
    private static final int CRUSH_PER_TICK = 6;
    @Nullable
    private Path sent;
    private boolean sentEmpty = true;
    /** Stuck checks: where it was at the last check, when, and how many re-paths in a row got nowhere. */
    @Nullable
    private Vec3 stuckFrom;
    private int stuckTick;
    private int retries;
    /** Ticks between stuck checks, and the least it must move in that time (blocks). */
    private static final int STUCK_TICKS = 60;
    private static final double STUCK_MOVE = 0.75;

    public LargeNavigation(Mob mob, Level level) {
        super(mob, level);
    }

    @Nullable
    SizeProfile active() {
        SizeProfile p = SizeProfile.of(mob);
        return p != null && p.applies(mob) ? p : null;
    }

    @Override
    protected PathFinder createPathFinder(int maxVisitedNodes) {
        this.nodeEvaluator = new Evaluator();
        this.nodeEvaluator.setCanPassDoors(true);
        return new PathFinder(this.nodeEvaluator, maxVisitedNodes);
    }

    /** The step height is set before a path is planned, so the first path already climbs what the mob can climb. */
    @Nullable
    @Override
    protected Path createPath(java.util.Set<BlockPos> targets, int regionOffset, boolean offsetUpward, int accuracy,
            float followRange) {
        if (!level.isClientSide) {
            stepHeight(active());
        }
        return super.createPath(targets, regionOffset, offsetUpward, accuracy, followRange);
    }

    @Override
    public void tick() {
        super.tick();
        SizeProfile p = active();
        if (level.isClientSide) {
            return;
        }
        stepHeight(p);
        if (p == null) {
            return;
        }
        crush(p);
        if (p.syncPath()) {
            Path now = isDone() ? null : path;
            if (now != sent || (now == null) != sentEmpty) {
                sent = now;
                sentEmpty = now == null;
                PathSync.send(mob, now, p.turn());
            }
        }
    }

    @Override
    protected void followThePath() {
        if (active() == null) {
            super.followThePath();
            return;
        }
        Vec3 pos = mob.position();
        float reach = Math.max(0.75f, mob.getBbWidth() * 0.5f);
        maxDistanceToWaypoint = reach;
        double rise = mob.maxUpStep() + 1;
        while (!path.isDone()) {
            Vec3 n = path.getNextEntityPos(mob);
            double dx = n.x - pos.x;
            double dz = n.z - pos.z;
            boolean level = Math.abs(n.y - pos.y) < rise;
            boolean reached = dx * dx + dz * dz < reach * reach;
            boolean passed = false;
            if (!reached && path.getNextNodeIndex() + 1 < path.getNodeCount()) {
                // past it already, heading for the one after (steering cuts corners): it is behind the body
                Vec3 after = path.getEntityPosAtNode(mob, path.getNextNodeIndex() + 1);
                passed = (pos.x - n.x) * (after.x - n.x) + (pos.z - n.z) * (after.z - n.z) > 0
                        && dx * dx + dz * dz < 4 * reach * reach;
            }
            if (level && (reached || passed)) {
                path.advance();
            } else {
                break;
            }
        }
        stuck(pos);
    }

    /**
     * No progress for a while (it moved under {@link #STUCK_MOVE} in {@link #STUCK_TICKS}): work the path out again;
     * the second time, back off a little first (a big body wedged on a corner); the third, give up the path.
     */
    private void stuck(Vec3 pos) {
        if (stuckFrom == null || path == null) {
            stuckFrom = pos;
            stuckTick = tick;
            return;
        }
        if (tick - stuckTick < STUCK_TICKS) {
            return;
        }
        double moved = Math.sqrt((pos.x - stuckFrom.x) * (pos.x - stuckFrom.x)
                + (pos.z - stuckFrom.z) * (pos.z - stuckFrom.z));
        boolean climbed = Math.abs(pos.y - stuckFrom.y) > 1;
        stuckFrom = pos;
        stuckTick = tick;
        if (moved >= STUCK_MOVE || climbed) {
            retries = 0;
            return;
        }
        retries++;
        if (retries >= 3) {
            retries = 0;
            stop();
            return;
        }
        if (retries == 2) {
            float yaw = mob.getYRot() * Mth.DEG_TO_RAD;
            mob.setDeltaMovement(mob.getDeltaMovement().add(Mth.sin(yaw) * 0.2, 0, -Mth.cos(yaw) * 0.2));
        }
        recomputePath();
    }

    private static final net.minecraft.resources.ResourceLocation STEP =
            com.porcupinestudios.ringbearer.api.RingBearerApi.id("large_step");

    /** While the profile applies, it steps up the profile's step times its size (a modifier on its step height). */
    private void stepHeight(@Nullable SizeProfile p) {
        var attr = mob.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.STEP_HEIGHT);
        if (attr == null) {
            return;
        }
        double want = p == null ? 0 : Math.max(0, p.step() * mob.getScale() - attr.getBaseValue());
        var have = attr.getModifier(STEP);
        if (have == null ? want > 0 : have.amount() != want) {
            attr.removeModifier(STEP);
            if (want > 0) {
                attr.addTransientModifier(new net.minecraft.world.entity.ai.attributes.AttributeModifier(STEP, want,
                        net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE));
            }
        }
    }

    /** Breaks crushable blocks in the way: inside its box and just ahead of it. */
    private void crush(SizeProfile p) {
        TagKey<Block> tag = p.crushTag();
        if (tag == null || !level.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING)) {
            return;
        }
        AABB box = mob.getBoundingBox().inflate(0.3, 0, 0.3).move(mob.getDeltaMovement().multiply(4, 0, 4));
        int broken = 0;
        for (BlockPos pos : BlockPos.betweenClosed(Mth.floor(box.minX), Mth.floor(box.minY + 0.5), Mth.floor(box.minZ),
                Mth.floor(box.maxX), Mth.floor(box.maxY), Mth.floor(box.maxZ))) {
            if (broken >= CRUSH_PER_TICK) {
                return;
            }
            BlockState s = level.getBlockState(pos);
            if (s.is(tag) && level.destroyBlock(pos, true, mob)) {
                broken++;
            }
        }
    }

    /**
     * Vanilla's walking evaluator, with the creature's crushable blocks open (when it may crush them), and its start and
     * goal nodes put where the middle of its body is (see the class comment).
     */
    private final class Evaluator extends WalkNodeEvaluator {
        /**
         * How far the middle of a footprint is from its node: vanilla checks a wide mob's footprint from the node's
         * block toward +x +z, {@code floor(width + 1)} blocks, and walks it to the node plus half that.
         */
        private double half() {
            return Mth.floor(mob.getBbWidth() + 1) * 0.5;
        }

        /** The node whose footprint is centred on {@code (x, z)}. */
        private int corner(double v) {
            return Mth.floor(v - half() + 0.5);
        }

        @Override
        public Node getStart() {
            Node n = super.getStart();
            if (active() == null || mob.getBbWidth() <= 1 || n == null) {
                return n;
            }
            Node centred = getStartNode(new BlockPos(corner(mob.getX()), n.y, corner(mob.getZ())));
            return centred.type == PathType.BLOCKED ? n : centred;
        }

        @Override
        public Target getTarget(double x, double y, double z) {
            if (active() == null || mob.getBbWidth() <= 1) {
                return super.getTarget(x, y, z);
            }
            return super.getTarget(corner(x) + 0.5, y, corner(z) + 0.5);
        }

        @Override
        public PathType getPathType(PathfindingContext context, int x, int y, int z) {
            SizeProfile p = active();
            TagKey<Block> tag = p == null ? null : p.crushTag();
            if (tag != null && level.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING)
                    && context.level().getBlockState(new BlockPos(x, y, z)).is(tag)) {
                BlockState below = context.level().getBlockState(new BlockPos(x, y - 1, z));
                return below.is(tag) || !below.isAir() ? PathType.OPEN : super.getPathType(context, x, y, z);
            }
            return super.getPathType(context, x, y, z);
        }
    }
}
