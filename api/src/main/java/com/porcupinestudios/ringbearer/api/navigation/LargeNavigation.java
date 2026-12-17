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
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;
import net.minecraft.world.phys.AABB;

/**
 * Ground navigation for big creatures (phase 1 of {@code docs/plans/large-creature-navigation.md}): a mob returns this
 * from {@code createNavigation}. While its {@link SizeProfile} applies:
 * <ul>
 * <li>blocks of the profile's {@code crush} tag count as open in its paths, and it breaks them as it walks into them
 * (under {@code mobGriefing}; with the rule off they stay solid in its paths);</li>
 * <li>it steps up the profile's {@code step} times its size;</li>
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

    /** Vanilla's walking evaluator, with the creature's crushable blocks open (when it may crush them). */
    private final class Evaluator extends WalkNodeEvaluator {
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
