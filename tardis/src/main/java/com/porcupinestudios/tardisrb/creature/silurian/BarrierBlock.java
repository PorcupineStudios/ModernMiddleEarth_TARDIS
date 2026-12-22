package com.porcupinestudios.tardisrb.creature.silurian;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.TransparentBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.EntityCollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * An energy barricade: solid to everyone but Silurians, their raptors, and players in a warrior's mask or with a treaty
 * seal. Both sides can tell from what the player carries, so nobody rubber-bands.
 */
public final class BarrierBlock extends TransparentBlock {
    public BarrierBlock(Properties properties) {
        super(properties);
    }

    static boolean passes(Entity entity) {
        return entity instanceof BodyHeat.ColdBlooded || entity instanceof Player p && Shelters.passes(p);
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return context instanceof EntityCollisionContext c && c.getEntity() != null && passes(c.getEntity())
                ? Shapes.empty() : Shapes.block();
    }

    @Override
    protected VoxelShape getVisualShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return Shapes.empty();
    }

    @Override
    protected boolean isPathfindable(BlockState state, PathComputationType type) {
        return false;
    }

    @Override
    public PathType getBlockPathType(BlockState state, BlockGetter level, BlockPos pos, Mob mob) {
        return mob instanceof BodyHeat.ColdBlooded ? PathType.OPEN : PathType.BLOCKED;
    }
}
