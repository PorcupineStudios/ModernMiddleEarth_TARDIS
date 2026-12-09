package com.porcupinestudios.ringrealms.body;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.PathFinder;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.pathfinder.PathfindingContext;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;

/**
 * Colonists' pathfinding: as a villager's, but a closed fence gate counts as a door they can open, so they go in and
 * out of fenced farms, pastures and quarries by the gate ({@link ActivityGoal} opens and closes it).
 */
public class ColonistNavigation extends GroundPathNavigation {
    public ColonistNavigation(Mob mob, Level level) {
        super(mob, level);
    }

    @Override
    protected PathFinder createPathFinder(int maxVisitedNodes) {
        this.nodeEvaluator = new Evaluator();
        this.nodeEvaluator.setCanPassDoors(true);
        this.nodeEvaluator.setCanOpenDoors(true);
        return new PathFinder(this.nodeEvaluator, maxVisitedNodes);
    }

    /** Whether a block is a fence gate that is shut. */
    public static boolean shutGate(BlockState s) {
        return s.getBlock() instanceof FenceGateBlock && !s.getValue(FenceGateBlock.OPEN);
    }

    static final class Evaluator extends WalkNodeEvaluator {
        @Override
        public PathType getPathType(PathfindingContext context, int x, int y, int z) {
            BlockState s = context.getBlockState(new BlockPos(x, y, z));
            if (shutGate(s)) {
                return PathType.DOOR_WOOD_CLOSED;
            }
            return super.getPathType(context, x, y, z);
        }
    }
}
