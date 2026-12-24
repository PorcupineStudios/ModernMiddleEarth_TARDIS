package com.porcupinestudios.tardisrb.creature.silurian;

import java.util.OptionalInt;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A gravity lift: carries whoever stands on it to the next lift in the same column, up, or down while sneaking. No
 * pair is stored; the column is searched. Going down through solid ground wants a mask, a treaty seal or a shelter that is up.
 */
public final class LiftBlock extends Block {
    private static final VoxelShape SHAPE = box(0, 0, 0, 16, 4, 16);

    public LiftBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    /** The height of the next lift in this column, or none. */
    OptionalInt next(Level level, BlockPos pos, boolean up) {
        BlockPos.MutableBlockPos p = pos.mutable();
        int step = up ? 1 : -1;
        for (int y = pos.getY() + step; y >= level.getMinBuildHeight() && y < level.getMaxBuildHeight(); y += step) {
            if (level.getBlockState(p.setY(y)).is(this)) {
                return OptionalInt.of(y);
            }
        }
        return OptionalInt.empty();
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!(level instanceof ServerLevel server)) {
            return InteractionResult.SUCCESS;
        }
        // with a lift only one way, no need to sneak
        boolean up = !player.isSecondaryUseActive() && next(level, pos, true).isPresent();
        OptionalInt to = next(level, pos, up);
        if (to.isEmpty()) {
            player.displayClientMessage(Component.translatable("tardis_rb.silurian.lift_alone"), true);
            return InteractionResult.CONSUME;
        }
        boolean open = up || player.isCreative() || Shelters.passes(player)
                || Shelters.near(level, pos, 40).map(c -> c.phase().ordinal() >= ShelterPhase.STIRRING.ordinal()).orElse(true);
        if (!open) {
            player.displayClientMessage(Component.translatable("tardis_rb.silurian.lift_locked"), true);
            return InteractionResult.CONSUME;
        }
        ride(server, pos, pos.atY(to.getAsInt()), player);
        return InteractionResult.CONSUME;
    }

    /** Everyone on the pad, the player, and whoever the player leads. */
    private static void ride(ServerLevel server, BlockPos from, BlockPos to, Player player) {
        for (Entity e : server.getEntities((Entity) null, new AABB(from).inflate(6), e -> e == player
                || e instanceof Mob m && m.getLeashHolder() == player
                || e instanceof LivingEntity && new AABB(from).inflate(0.3, 1, 0.3).intersects(e.getBoundingBox()))) {
            if (!e.isPassenger()) {
                e.teleportTo(to.getX() + 0.5, to.getY() + 0.3, to.getZ() + 0.5);
                e.resetFallDistance();
            }
        }
        for (BlockPos p : new BlockPos[] {from, to}) {
            server.sendParticles(ParticleTypes.REVERSE_PORTAL, p.getX() + 0.5, p.getY() + 1, p.getZ() + 0.5, 50, 0.4, 0.9, 0.4, 0.02);
            server.playSound(null, p, SoundEvents.BEACON_POWER_SELECT, SoundSource.BLOCKS, 0.8F, 0.6F);
        }
    }
}
