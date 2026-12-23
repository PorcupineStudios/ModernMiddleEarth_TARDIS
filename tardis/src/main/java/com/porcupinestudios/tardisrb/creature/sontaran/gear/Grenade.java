package com.porcupinestudios.tardisrb.creature.sontaran.gear;

import com.porcupinestudios.tardisrb.creature.sontaran.SontaranData;
import com.porcupinestudios.tardisrb.creature.sontaran.Sontarans;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

/** A fragmentation grenade: bounces, rolls to a stop and goes off when its fuse is out. */
public final class Grenade extends ThrowableItemProjectile {
    public Grenade(EntityType<? extends Grenade> type, Level level) {
        super(type, level);
    }

    public Grenade(LivingEntity thrower) {
        super(Sontarans.GRENADE_ENTITY.get(), thrower, thrower.level());
    }

    /** Throws one so it comes down about at a place. */
    public static void lob(LivingEntity thrower, Vec3 at) {
        Grenade g = new Grenade(thrower);
        Vec3 to = at.subtract(g.position());
        double flat = Math.sqrt(to.x * to.x + to.z * to.z);
        double ticks = Math.max(8, flat / 0.75);
        // up enough to be back down at the target's height after that many ticks, against its gravity
        double up = to.y / ticks + g.getDefaultGravity() * ticks / 2;
        g.setDeltaMovement(to.x / ticks, up, to.z / ticks);
        thrower.level().addFreshEntity(g);
        thrower.playSound(SoundEvents.SNOWBALL_THROW, 1f, 0.6f);
    }

    @Override
    protected Item getDefaultItem() {
        return Sontarans.GRENADE.get();
    }

    @Override
    protected double getDefaultGravity() {
        return 0.05;
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) {
            level().addParticle(ParticleTypes.SMOKE, getX(), getY() + 0.2, getZ(), 0, 0.02, 0);
            return;
        }
        var rules = SontaranData.settings().grenade();
        if (tickCount % 8 == 0) {
            playSound(SoundEvents.NOTE_BLOCK_HAT.value(), 0.6f, 1f + (float) tickCount / rules.fuse());
        }
        if (tickCount >= rules.fuse()) {
            level().explode(this, getX(), getY() + 0.1, getZ(), rules.power(), rules.breaksBlocks()
                    ? Level.ExplosionInteraction.MOB : Level.ExplosionInteraction.NONE);
            discard();
        }
    }

    @Override
    protected void onHitEntity(EntityHitResult hit) {
        setDeltaMovement(getDeltaMovement().multiply(-0.15, 0.4, -0.15));
    }

    @Override
    protected void onHitBlock(BlockHitResult hit) {
        super.onHitBlock(hit);
        Vec3 v = getDeltaMovement();
        Direction.Axis axis = hit.getDirection().getAxis();
        Vec3 bounced = new Vec3(axis == Direction.Axis.X ? -v.x * 0.45 : v.x * 0.6,
                axis == Direction.Axis.Y ? -v.y * 0.35 : v.y, axis == Direction.Axis.Z ? -v.z * 0.45 : v.z * 0.6);
        if (hit.getDirection() == Direction.UP && Math.abs(bounced.y) < 0.08) {
            bounced = new Vec3(bounced.x * 0.5, getDefaultGravity(), bounced.z * 0.5); // at rest: held up on the ground
        }
        setDeltaMovement(bounced);
    }
}
