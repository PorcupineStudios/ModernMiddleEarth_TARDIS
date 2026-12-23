package com.porcupinestudios.tardisrb.creature.teselecta;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.pathfinder.PathFinder;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.pathfinder.PathfindingContext;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;

/** Finding the way about a ship on its floors: nobody climbs over the desks (tag {@code teselecta_furniture}). */
final class DeckNavigation extends GroundPathNavigation {
    DeckNavigation(Mob mob, Level level) {
        super(mob, level);
    }

    @Override
    protected PathFinder createPathFinder(int maxVisited) {
        nodeEvaluator = new WalkNodeEvaluator() {
            @Override
            public PathType getPathType(PathfindingContext context, int x, int y, int z) {
                PathType type = super.getPathType(context, x, y, z);
                return type != PathType.BLOCKED
                        && context.getBlockState(new BlockPos(x, y - 1, z)).is(TeselectaContent.FURNITURE)
                                ? PathType.BLOCKED : type;
            }
        };
        nodeEvaluator.setCanPassDoors(true);
        return new PathFinder(nodeEvaluator, maxVisited);
    }
}
