package com.porcupinestudios.tardisrb.creature.sontaran.gear;

import com.porcupinestudios.tardisrb.creature.sontaran.SontaranSettings;
import com.porcupinestudios.tardisrb.creature.sontaran.Sontarans;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ThrowableProjectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;

/** A blaster's bolt: flies straight, passes through its shooter's own side, burns out after a while. */
public final class BlasterBolt extends ThrowableProjectile {
    private float damage;
    private int life = 60;

    public BlasterBolt(EntityType<? extends BlasterBolt> type, Level level) {
        super(type, level);
    }

    public BlasterBolt(LivingEntity shooter, SontaranSettings.Blaster rules) {
        super(Sontarans.BOLT.get(), shooter, shooter.level());
        damage = rules.damage();
        life = rules.life();
        setPos(shooter.getX(), shooter.getEyeY() - 0.2, shooter.getZ());
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {}

    @Override
    protected double getDefaultGravity() {
        return 0;
    }

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide && tickCount > life) {
            discard();
        }
    }

    @Override
    protected boolean canHitEntity(Entity target) {
        return super.canHitEntity(target) && (getOwner() == null || !getOwner().isAlliedTo(target));
    }

    @Override
    protected void onHitEntity(EntityHitResult hit) {
        super.onHitEntity(hit);
        if (!level().isClientSide) {
            hit.getEntity().hurt(damageSources().source(Sontarans.BLASTER_DAMAGE, this, getOwner()), damage);
        }
    }

    @Override
    protected void onHitBlock(BlockHitResult hit) {
        super.onHitBlock(hit);
        if (level() instanceof ServerLevel server) {
            server.sendParticles(ParticleTypes.LAVA, hit.getLocation().x, hit.getLocation().y, hit.getLocation().z, 3,
                    0.05, 0.05, 0.05, 0);
            server.sendParticles(ParticleTypes.SMOKE, hit.getLocation().x, hit.getLocation().y, hit.getLocation().z, 4,
                    0.05, 0.05, 0.05, 0.01);
        }
    }

    @Override
    protected void onHit(HitResult hit) {
        super.onHit(hit);
        if (!level().isClientSide) {
            discard();
        }
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putFloat("damage", damage);
        tag.putInt("life", life);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        damage = tag.getFloat("damage");
        life = tag.getInt("life");
    }
}
