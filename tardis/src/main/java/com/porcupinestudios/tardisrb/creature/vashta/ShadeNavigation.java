package com.porcupinestudios.tardisrb.creature.vashta;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.pathfinder.PathFinder;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.pathfinder.PathfindingContext;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;

/**
 * Paths through the dark only: lit ground is a wall. A path to prey standing in the light ends at the edge of its
 * light, which is where a swarm waits.
 */
final class ShadeNavigation extends GroundPathNavigation {
    ShadeNavigation(Mob mob, Level level) {
        super(mob, level);
    }

    @Override
    protected PathFinder createPathFinder(int maxVisitedNodes) {
        nodeEvaluator = new Evaluator();
        nodeEvaluator.setCanPassDoors(true);
        return new PathFinder(nodeEvaluator, maxVisitedNodes);
    }

    private final class Evaluator extends WalkNodeEvaluator {
        private final BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();

        @Override
        public PathType getPathType(PathfindingContext context, int x, int y, int z) {
            PathType type = super.getPathType(context, x, y, z);
            return type == PathType.WALKABLE && !Shade.dark(level, at.set(x, y, z)) ? PathType.BLOCKED : type;
        }
    }
}
